package com.example.data.repository

import com.example.data.local.SecureSessionStore
import com.example.data.model.AtaDeviceDto
import com.example.data.model.BuildingDto
import com.example.data.model.ClientLoginRequest
import com.example.data.model.DeviceEntryDto
import com.example.data.model.HomeAtaControlUpdate
import com.example.data.model.HomeAtaUnitDto
import com.example.data.model.HomeBuildingDto
import com.example.data.model.HomeUserContextDto
import com.example.data.model.SetAtaRequest
import com.example.data.remote.MelCloudApi
import com.example.data.remote.MelCloudHomeApiException
import com.example.data.remote.MelCloudHomeAuthException
import com.example.data.remote.MelCloudHomeService
import com.example.data.remote.MelCloudHomeUnauthorizedException
import com.example.domain.model.AcOperationMode
import com.example.domain.model.AcVaneHorizontal
import com.example.domain.model.AcVaneVertical
import com.example.domain.model.AccountPlatform
import com.example.domain.model.AirConditionerUnit
import com.example.domain.model.MelCloudEffectiveFlags
import com.example.domain.model.MelCloudHomeFanSpeed
import com.example.domain.model.UserSession
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException

class SessionExpiredException(
  message: String = "Your session has expired. Please sign in again."
) : Exception(message)

class MelCloudApiException(message: String) : Exception(message)

class MelCloudRepository(
  private val homeService: MelCloudHomeService,
  private val classicApi: MelCloudApi,
  private val sessionStore: SecureSessionStore,
) {

  private val refreshMutex = Mutex()

  val sessionFlow: Flow<UserSession?> = sessionStore.sessionFlow

  suspend fun getLastEmail(): String? = sessionStore.getLastEmail()

  suspend fun getLastPlatform(): AccountPlatform = sessionStore.getLastPlatform()

  suspend fun login(
    platform: AccountPlatform,
    email: String,
    password: String,
  ): Result<UserSession> {
    val trimmedEmail = email.trim()
    if (trimmedEmail.isEmpty() || !trimmedEmail.contains("@")) {
      return Result.failure(MelCloudApiException("Please enter a valid email address."))
    }
    if (password.isBlank()) {
      return Result.failure(MelCloudApiException("Please enter your password."))
    }

    return when (platform) {
      AccountPlatform.MELCLOUD_HOME -> loginHome(trimmedEmail, password)
      AccountPlatform.MELCLOUD_CLASSIC -> loginClassic(trimmedEmail, password)
    }
  }

  private suspend fun loginHome(email: String, password: String): Result<UserSession> {
    return runCatching {
      val tokens = homeService.login(email, password)
      val session = UserSession(
        platform = AccountPlatform.MELCLOUD_HOME,
        email = email,
        displayName = email,
        accessToken = tokens.accessToken,
        refreshToken = tokens.refreshToken,
        tokenExpiryEpochSec = tokens.expiresAtEpochSec,
        useFahrenheit = false,
      )
      sessionStore.saveSession(session)
      session
    }.recoverCatching { throw mapError(it) }
  }

  private suspend fun loginClassic(email: String, password: String): Result<UserSession> {
    return runCatching {
      val response = classicApi.login(
        ClientLoginRequest(email = email, password = password)
      )
      if (!response.isSuccessful) {
        throw MelCloudApiException(
          when (response.code()) {
            401, 403 -> "Invalid MELCloud email or password."
            429 -> "Too many login attempts. Please wait a moment and try again."
            else -> "Unable to sign in (HTTP ${response.code()})."
          }
        )
      }
      val body = response.body()
        ?: throw MelCloudApiException("Empty response received from MELCloud.")
      if (body.errorId != null && body.errorId != 0) {
        val reason = body.errorMessage?.takeIf { it.isNotBlank() }
          ?: when (body.errorId) {
            1 -> "Invalid email or password."
            6 -> "Account temporarily locked after failed attempts."
            else -> "MELCloud rejected the login (error ${body.errorId})."
          }
        throw MelCloudApiException(reason)
      }
      val contextKey = body.loginData?.contextKey?.takeIf { it.isNotBlank() }
        ?: throw MelCloudApiException("MELCloud did not return an active session token.")

      val session = UserSession(
        platform = AccountPlatform.MELCLOUD_CLASSIC,
        email = email,
        displayName = body.loginData.name?.takeIf { it.isNotBlank() } ?: email,
        accessToken = contextKey,
        refreshToken = null,
        tokenExpiryEpochSec = 0L,
        useFahrenheit = body.loginData.useFahrenheit ?: false,
      )
      sessionStore.saveSession(session)
      session
    }.recoverCatching { throw mapError(it) }
  }

  suspend fun logout() {
    sessionStore.clearSession(keepPreferences = true)
  }

  suspend fun fetchAirConditioners(session: UserSession): Result<List<AirConditionerUnit>> {
    return when (session.platform) {
      AccountPlatform.MELCLOUD_HOME -> runCatching {
        val ctx = executeWithHomeRefresh(session) { token ->
          homeService.getContext(token)
        }
        extractHomeAtaUnits(ctx)
      }.recoverCatching { throw mapError(it) }

      AccountPlatform.MELCLOUD_CLASSIC -> runCatching {
        val response = classicApi.listDevices(session.accessToken)
        if (response.code() == 401 || response.code() == 403) {
          sessionStore.clearSession(keepPreferences = true)
          throw SessionExpiredException()
        }
        if (!response.isSuccessful) {
          throw MelCloudApiException("Could not load units from MELCloud (HTTP ${response.code()}).")
        }
        extractClassicAtaUnits(response.body().orEmpty())
      }.recoverCatching { throw mapError(it) }
    }
  }

  suspend fun refreshUnit(
    session: UserSession,
    currentUnit: AirConditionerUnit,
  ): Result<AirConditionerUnit> {
    return when (session.platform) {
      AccountPlatform.MELCLOUD_HOME -> fetchAirConditioners(session).mapCatching { list ->
        list.firstOrNull { it.deviceId == currentUnit.deviceId } ?: currentUnit
      }

      AccountPlatform.MELCLOUD_CLASSIC -> runCatching {
        val devId = currentUnit.deviceId.toLongOrNull()
          ?: throw MelCloudApiException("Invalid device ID.")
        val bldId = currentUnit.buildingId.toLongOrNull()
          ?: throw MelCloudApiException("Invalid building ID.")
        val response = classicApi.getDevice(
          contextKey = session.accessToken,
          deviceId = devId,
          buildingId = bldId,
        )
        if (response.code() == 401 || response.code() == 403) {
          sessionStore.clearSession(keepPreferences = true)
          throw SessionExpiredException()
        }
        if (!response.isSuccessful) {
          throw MelCloudApiException("Could not refresh unit status (HTTP ${response.code()}).")
        }
        val dto = response.body()
          ?: throw MelCloudApiException("Unit state missing in server response.")
        mergeClassicDtoIntoUnit(currentUnit, dto)
      }.recoverCatching { throw mapError(it) }
    }
  }

  suspend fun updateUnit(
    session: UserSession,
    currentUnit: AirConditionerUnit,
    effectiveFlags: Long,
    power: Boolean = currentUnit.isPowerOn,
    operationMode: AcOperationMode = currentUnit.operationMode,
    targetTemperature: Double = currentUnit.targetTemperature,
    fanSpeed: Int = currentUnit.fanSpeed,
    vaneVertical: AcVaneVertical = currentUnit.vaneVertical,
    vaneHorizontal: AcVaneHorizontal = currentUnit.vaneHorizontal,
  ): Result<AirConditionerUnit> {
    val clampedTemp = targetTemperature.coerceIn(currentUnit.minTemp, currentUnit.maxTemp)

    return when (session.platform) {
      AccountPlatform.MELCLOUD_HOME -> runCatching {
        val update = HomeAtaControlUpdate(
          power = if ((effectiveFlags and MelCloudEffectiveFlags.POWER) != 0L) power else null,
          operationMode = if ((effectiveFlags and MelCloudEffectiveFlags.OPERATION_MODE) != 0L) {
            operationMode.homeApiValue
          } else null,
          setTemperature = if ((effectiveFlags and MelCloudEffectiveFlags.SET_TEMPERATURE) != 0L) {
            clampedTemp
          } else null,
          setFanSpeed = if ((effectiveFlags and MelCloudEffectiveFlags.FAN_SPEED) != 0L) {
            MelCloudHomeFanSpeed.toHomeApi(fanSpeed)
          } else null,
          vaneVerticalDirection = if ((effectiveFlags and MelCloudEffectiveFlags.VANE_VERTICAL) != 0L) {
            vaneVertical.homeApiValue
          } else null,
          vaneHorizontalDirection = if ((effectiveFlags and MelCloudEffectiveFlags.VANE_HORIZONTAL) != 0L) {
            vaneHorizontal.homeApiValue
          } else null,
        )

        executeWithHomeRefresh(session) { token ->
          homeService.updateAtaUnit(token, currentUnit.deviceId, update)
        }

        currentUnit.copy(
          isPowerOn = power,
          operationMode = operationMode,
          targetTemperature = clampedTemp,
          fanSpeed = fanSpeed,
          vaneVertical = vaneVertical,
          vaneHorizontal = vaneHorizontal,
          hasPendingCommand = false,
        )
      }.recoverCatching { throw mapError(it) }

      AccountPlatform.MELCLOUD_CLASSIC -> runCatching {
        val devId = currentUnit.deviceId.toLongOrNull()
          ?: throw MelCloudApiException("Invalid device ID.")
        val request = SetAtaRequest(
          deviceId = devId,
          effectiveFlags = effectiveFlags,
          power = power,
          setTemperature = clampedTemp,
          operationMode = operationMode.classicApiValue,
          setFanSpeed = fanSpeed,
          vaneHorizontal = vaneHorizontal.classicApiValue,
          vaneVertical = vaneVertical.classicApiValue,
          hasPendingCommand = true,
        )
        val response = classicApi.setAta(session.accessToken, request)
        if (response.code() == 401 || response.code() == 403) {
          sessionStore.clearSession(keepPreferences = true)
          throw SessionExpiredException()
        }
        if (!response.isSuccessful) {
          throw MelCloudApiException("Failed to send command to unit (HTTP ${response.code()}).")
        }
        val updatedDto = response.body()
        if (updatedDto != null) {
          mergeClassicDtoIntoUnit(currentUnit, updatedDto).copy(
            isPowerOn = updatedDto.power ?: power,
            operationMode = updatedDto.operationMode?.let { AcOperationMode.fromClassicApi(it) } ?: operationMode,
            targetTemperature = updatedDto.setTemperature ?: clampedTemp,
            fanSpeed = updatedDto.setFanSpeed ?: updatedDto.fanSpeed ?: fanSpeed,
            vaneVertical = (updatedDto.vaneVertical ?: updatedDto.vaneVerticalDirection)
              ?.let { AcVaneVertical.fromClassicApi(it) } ?: vaneVertical,
            vaneHorizontal = (updatedDto.vaneHorizontal ?: updatedDto.vaneHorizontalDirection)
              ?.let { AcVaneHorizontal.fromClassicApi(it) } ?: vaneHorizontal,
            hasPendingCommand = updatedDto.hasPendingCommand ?: true,
          )
        } else {
          currentUnit.copy(
            isPowerOn = power,
            operationMode = operationMode,
            targetTemperature = clampedTemp,
            fanSpeed = fanSpeed,
            vaneVertical = vaneVertical,
            vaneHorizontal = vaneHorizontal,
            hasPendingCommand = true,
          )
        }
      }.recoverCatching { throw mapError(it) }
    }
  }

  private suspend fun <T> executeWithHomeRefresh(
    session: UserSession,
    block: suspend (accessToken: String) -> T,
  ): T {
    var activeSession = session
    if (activeSession.isTokenExpiringSoon() && !activeSession.refreshToken.isNullOrBlank()) {
      activeSession = refreshHomeSession(activeSession)
    }
    return try {
      block(activeSession.accessToken)
    } catch (_: MelCloudHomeUnauthorizedException) {
      val refreshTok = activeSession.refreshToken
      if (refreshTok.isNullOrBlank()) {
        sessionStore.clearSession(keepPreferences = true)
        throw SessionExpiredException("Your MELCloud Home session expired. Please sign in again.")
      }
      val refreshed = refreshHomeSession(activeSession)
      try {
        block(refreshed.accessToken)
      } catch (_: MelCloudHomeUnauthorizedException) {
        sessionStore.clearSession(keepPreferences = true)
        throw SessionExpiredException("Your MELCloud Home session expired. Please sign in again.")
      }
    }
  }

  private suspend fun refreshHomeSession(session: UserSession): UserSession {
    return refreshMutex.withLock {
      val refreshTok = session.refreshToken
        ?: throw SessionExpiredException("Your MELCloud Home session expired. Please sign in again.")
      val bundle = try {
        homeService.refreshToken(refreshTok)
      } catch (_: MelCloudHomeUnauthorizedException) {
        sessionStore.clearSession(keepPreferences = true)
        throw SessionExpiredException("Your MELCloud Home session expired. Please sign in again.")
      }
      val updated = session.copy(
        accessToken = bundle.accessToken,
        refreshToken = bundle.refreshToken ?: refreshTok,
        tokenExpiryEpochSec = bundle.expiresAtEpochSec,
      )
      sessionStore.saveSession(updated)
      updated
    }
  }

  private fun mapError(error: Throwable): Throwable = when (error) {
    is SessionExpiredException, is MelCloudApiException -> error
    is MelCloudHomeAuthException -> MelCloudApiException(error.message ?: "Authentication failed.")
    is MelCloudHomeUnauthorizedException -> SessionExpiredException()
    is MelCloudHomeApiException -> MelCloudApiException(error.message ?: "MELCloud Home request failed.")
    is IOException -> MelCloudApiException("Network error. Check your Wi-Fi or mobile connection.")
    is HttpException -> MelCloudApiException("Server error (HTTP ${error.code()}).")
    else -> MelCloudApiException(error.message ?: "Unexpected error communicating with MELCloud.")
  }

  companion object {
    fun extractHomeAtaUnits(context: HomeUserContextDto): List<AirConditionerUnit> {
      val units = mutableListOf<AirConditionerUnit>()
      context.buildings.orEmpty().forEach { building ->
        collectBuildingUnits(building, isGuest = false, out = units)
      }
      context.guestBuildings.orEmpty().forEach { building ->
        collectBuildingUnits(building, isGuest = true, out = units)
      }
      return units.distinctBy { it.deviceId }
    }

    private fun collectBuildingUnits(
      building: HomeBuildingDto,
      isGuest: Boolean,
      out: MutableList<AirConditionerUnit>,
    ) {
      val buildingName = building.name?.takeIf { it.isNotBlank() } ?: "Home"
      val locationLabel = if (isGuest) "$buildingName (Shared)" else buildingName
      building.airToAirUnits.orEmpty().forEach { dto ->
        out += mapHomeUnit(dto, building.id, buildingName, locationLabel)
      }
    }

    private fun mapHomeUnit(
      dto: HomeAtaUnitDto,
      buildingId: String,
      buildingName: String,
      locationLabel: String,
    ): AirConditionerUnit {
      val settings = dto.settings.orEmpty().associate { it.name to it.value }
      val mode = AcOperationMode.fromHomeApi(settings["OperationMode"])
      val caps = dto.capabilities
      val (minT, maxT) = when (mode) {
        AcOperationMode.HEAT -> (caps?.minTempHeat ?: 10.0) to (caps?.maxTempHeat ?: 31.0)
        AcOperationMode.AUTO -> (caps?.minTempAutomatic ?: caps?.minTempCoolDry ?: 16.0) to
          (caps?.maxTempAutomatic ?: caps?.maxTempCoolDry ?: 31.0)
        else -> (caps?.minTempCoolDry ?: 16.0) to (caps?.maxTempCoolDry ?: 31.0)
      }
      val safeBounds = if (minT < maxT) minT to maxT else 16.0 to 31.0
      val step = if (caps?.hasHalfDegreeIncrements == false) 1.0 else 0.5
      val isInError = settings["IsInError"]?.equals("true", ignoreCase = true) == true
      val errorCode = settings["ErrorCode"]?.takeIf { it.isNotBlank() }

      return AirConditionerUnit(
        deviceId = dto.id,
        buildingId = buildingId,
        name = dto.givenDisplayName?.takeIf { it.isNotBlank() } ?: "AC Unit",
        buildingName = buildingName,
        locationLabel = locationLabel,
        isOnline = true,
        isPowerOn = settings["Power"]?.equals("true", ignoreCase = true) == true,
        roomTemperature = settings["RoomTemperature"]?.toDoubleOrNull(),
        targetTemperature = (settings["SetTemperature"]?.toDoubleOrNull() ?: 21.0)
          .coerceIn(safeBounds.first, safeBounds.second),
        operationMode = mode,
        fanSpeed = MelCloudHomeFanSpeed.fromHomeApi(settings["SetFanSpeed"]),
        numberOfFanSpeeds = (caps?.numberOfFanSpeeds ?: 5).coerceIn(1, 5),
        vaneVertical = AcVaneVertical.fromHomeApi(settings["VaneVerticalDirection"]),
        vaneHorizontal = AcVaneHorizontal.fromHomeApi(settings["VaneHorizontalDirection"]),
        canCool = caps?.hasCoolOperationMode ?: true,
        canHeat = caps?.hasHeatOperationMode ?: true,
        canDry = caps?.hasDryOperationMode ?: true,
        canAuto = caps?.hasAutoOperationMode ?: true,
        minTemp = safeBounds.first,
        maxTemp = safeBounds.second,
        tempStep = step,
        hasPendingCommand = false,
        wifiSignalStrength = dto.rssi,
        lastUpdated = dto.timeZone?.let { "Zone: $it" },
        errorMessage = if (isInError) errorCode?.let { "Error code $it" } ?: "Unit error" else null,
        inStandbyMode = settings["InStandbyMode"]?.equals("true", ignoreCase = true) == true,
      )
    }

    fun extractClassicAtaUnits(buildings: List<BuildingDto>): List<AirConditionerUnit> {
      val result = mutableListOf<AirConditionerUnit>()
      for (building in buildings) {
        val buildingName = building.name?.takeIf { it.isNotBlank() } ?: "Home"
        val structure = building.structure ?: continue

        structure.devices.orEmpty().forEach { entry ->
          toClassicAtaUnitOrNull(entry, buildingName, buildingName)?.let(result::add)
        }
        structure.areas.orEmpty().forEach { area ->
          val loc = listOfNotNull(buildingName, area.name?.takeIf { it.isNotBlank() }).joinToString(" • ")
          area.devices.orEmpty().forEach { entry ->
            toClassicAtaUnitOrNull(entry, buildingName, loc)?.let(result::add)
          }
        }
        structure.floors.orEmpty().forEach { floor ->
          val floorLabel = listOfNotNull(buildingName, floor.name?.takeIf { it.isNotBlank() }).joinToString(" • ")
          floor.devices.orEmpty().forEach { entry ->
            toClassicAtaUnitOrNull(entry, buildingName, floorLabel)?.let(result::add)
          }
          floor.areas.orEmpty().forEach { area ->
            val areaLabel = listOfNotNull(
              buildingName,
              floor.name?.takeIf { it.isNotBlank() },
              area.name?.takeIf { it.isNotBlank() },
            ).joinToString(" • ")
            area.devices.orEmpty().forEach { entry ->
              toClassicAtaUnitOrNull(entry, buildingName, areaLabel)?.let(result::add)
            }
          }
        }
      }
      return result.distinctBy { it.deviceId }
    }

    private fun toClassicAtaUnitOrNull(
      entry: DeviceEntryDto,
      buildingName: String,
      locationLabel: String,
    ): AirConditionerUnit? {
      val dto = entry.device ?: return null
      val effectiveType = entry.type ?: dto.deviceType ?: 0
      if (effectiveType != 0) return null

      val mode = AcOperationMode.fromClassicApi(dto.operationMode)
      val (minT, maxT) = classicTempBoundsForMode(dto, mode)
      val step = if (dto.hasHalfDegreeIncrements == false) 1.0 else 0.5

      return AirConditionerUnit(
        deviceId = entry.deviceId.toString(),
        buildingId = entry.buildingId.toString(),
        name = entry.deviceName?.takeIf { it.isNotBlank() } ?: "AC Unit ${entry.deviceId}",
        buildingName = buildingName,
        locationLabel = locationLabel,
        isOnline = dto.offline != true,
        isPowerOn = dto.power == true,
        roomTemperature = dto.roomTemperature,
        targetTemperature = (dto.setTemperature ?: 22.0).coerceIn(minT, maxT),
        operationMode = mode,
        fanSpeed = dto.setFanSpeed ?: dto.fanSpeed ?: 0,
        numberOfFanSpeeds = (dto.numberOfFanSpeeds ?: 5).coerceIn(1, 5),
        vaneVertical = AcVaneVertical.fromClassicApi(dto.vaneVertical ?: dto.vaneVerticalDirection),
        vaneHorizontal = AcVaneHorizontal.fromClassicApi(dto.vaneHorizontal ?: dto.vaneHorizontalDirection),
        canCool = dto.canCool ?: true,
        canHeat = dto.canHeat ?: true,
        canDry = dto.canDry ?: true,
        canAuto = true,
        minTemp = minT,
        maxTemp = maxT,
        tempStep = step,
        hasPendingCommand = dto.hasPendingCommand == true,
        wifiSignalStrength = dto.wifiSignalStrength,
        lastUpdated = dto.lastCommunication ?: dto.lastTimeStamp,
        errorMessage = dto.errorMessage?.takeIf { it.isNotBlank() },
        inStandbyMode = dto.inStandbyMode == true,
      )
    }

    fun mergeClassicDtoIntoUnit(
      current: AirConditionerUnit,
      dto: AtaDeviceDto,
    ): AirConditionerUnit {
      val mode = dto.operationMode?.let { AcOperationMode.fromClassicApi(it) } ?: current.operationMode
      val (minT, maxT) = classicTempBoundsForMode(dto, mode, current.minTemp, current.maxTemp)
      val step = when (dto.hasHalfDegreeIncrements) {
        true -> 0.5
        false -> 1.0
        null -> current.tempStep
      }
      return current.copy(
        isOnline = dto.offline?.not() ?: current.isOnline,
        isPowerOn = dto.power ?: current.isPowerOn,
        roomTemperature = dto.roomTemperature ?: current.roomTemperature,
        targetTemperature = (dto.setTemperature ?: current.targetTemperature).coerceIn(minT, maxT),
        operationMode = mode,
        fanSpeed = dto.setFanSpeed ?: dto.fanSpeed ?: current.fanSpeed,
        numberOfFanSpeeds = (dto.numberOfFanSpeeds ?: current.numberOfFanSpeeds).coerceIn(1, 5),
        vaneVertical = (dto.vaneVertical ?: dto.vaneVerticalDirection)
          ?.let { AcVaneVertical.fromClassicApi(it) } ?: current.vaneVertical,
        vaneHorizontal = (dto.vaneHorizontal ?: dto.vaneHorizontalDirection)
          ?.let { AcVaneHorizontal.fromClassicApi(it) } ?: current.vaneHorizontal,
        canCool = dto.canCool ?: current.canCool,
        canHeat = dto.canHeat ?: current.canHeat,
        canDry = dto.canDry ?: current.canDry,
        minTemp = minT,
        maxTemp = maxT,
        tempStep = step,
        hasPendingCommand = dto.hasPendingCommand ?: current.hasPendingCommand,
        wifiSignalStrength = dto.wifiSignalStrength ?: current.wifiSignalStrength,
        lastUpdated = dto.lastCommunication ?: dto.lastTimeStamp ?: current.lastUpdated,
        errorMessage = dto.errorMessage?.takeIf { it.isNotBlank() },
        inStandbyMode = dto.inStandbyMode ?: current.inStandbyMode,
      )
    }

    private fun classicTempBoundsForMode(
      dto: AtaDeviceDto,
      mode: AcOperationMode,
      fallbackMin: Double = 16.0,
      fallbackMax: Double = 31.0,
    ): Pair<Double, Double> {
      val min = when (mode) {
        AcOperationMode.HEAT -> dto.minTempHeat ?: dto.minTempCoolDry ?: fallbackMin
        AcOperationMode.AUTO -> dto.minTempAutomatic ?: dto.minTempCoolDry ?: fallbackMin
        else -> dto.minTempCoolDry ?: fallbackMin
      }
      val max = when (mode) {
        AcOperationMode.HEAT -> dto.maxTempHeat ?: dto.maxTempCoolDry ?: fallbackMax
        AcOperationMode.AUTO -> dto.maxTempAutomatic ?: dto.maxTempCoolDry ?: fallbackMax
        else -> dto.maxTempCoolDry ?: fallbackMax
      }
      return if (min < max) min to max else fallbackMin to fallbackMax
    }
  }
}
