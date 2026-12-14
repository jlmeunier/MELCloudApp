package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.SecureSessionStore
import com.example.data.model.AtaDeviceDto
import com.example.data.model.BuildingDto
import com.example.data.model.ClientLoginRequest
import com.example.data.model.ClientLoginResponse
import com.example.data.model.DeviceEntryDto
import com.example.data.model.HomeAtaCapabilitiesDto
import com.example.data.model.HomeAtaControlUpdate
import com.example.data.model.HomeAtaUnitDto
import com.example.data.model.HomeBuildingDto
import com.example.data.model.HomeSettingDto
import com.example.data.model.HomeUserContextDto
import com.example.data.model.LoginDataDto
import com.example.data.model.SetAtaRequest
import com.example.data.model.StructureDto
import com.example.data.remote.HomeTokenBundle
import com.example.data.remote.MelCloudApi
import com.example.data.remote.MelCloudHomeAuthException
import com.example.data.remote.MelCloudHomeService
import com.example.data.remote.MelCloudHomeUnauthorizedException
import com.example.data.repository.MelCloudRepository
import com.example.data.repository.SessionExpiredException
import com.example.domain.model.AcOperationMode
import com.example.domain.model.AccountPlatform
import com.example.domain.model.MelCloudEffectiveFlags
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MelCloudRepositoryTest {

  private class FakeMelCloudHomeService : MelCloudHomeService {
    var lastUpdatedUnitId: String? = null
    var lastControlUpdate: HomeAtaControlUpdate? = null
    var failFirstContextWith401 = false
    var failRefresh = false

    override suspend fun login(email: String, password: String): HomeTokenBundle {
      if (password != "homepass123") {
        throw MelCloudHomeAuthException("Invalid MELCloud Home email or password.")
      }
      return HomeTokenBundle(
        accessToken = "home-access-token-1",
        refreshToken = "home-refresh-token-1",
        expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + 3600L,
      )
    }

    override suspend fun refreshToken(refreshToken: String): HomeTokenBundle {
      if (failRefresh) {
        throw MelCloudHomeUnauthorizedException("Refresh rejected")
      }
      return HomeTokenBundle(
        accessToken = "home-access-token-refreshed",
        refreshToken = "home-refresh-token-2",
        expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + 3600L,
      )
    }

    override suspend fun getContext(accessToken: String): HomeUserContextDto {
      if (failFirstContextWith401 && accessToken == "home-access-token-1") {
        throw MelCloudHomeUnauthorizedException("Expired")
      }
      return HomeUserContextDto(
        buildings = listOf(
          HomeBuildingDto(
            id = "bld-uuid-1",
            name = "My Home",
            airToAirUnits = listOf(
              HomeAtaUnitDto(
                id = "unit-uuid-1",
                givenDisplayName = "Living Room AC",
                timeZone = "Europe/Paris",
                settings = listOf(
                  HomeSettingDto("Power", "False"),
                  HomeSettingDto("OperationMode", "Cool"),
                  HomeSettingDto("SetTemperature", "22.5"),
                  HomeSettingDto("RoomTemperature", "24.0"),
                  HomeSettingDto("SetFanSpeed", "Two"),
                  HomeSettingDto("VaneVerticalDirection", "Auto"),
                  HomeSettingDto("VaneHorizontalDirection", "Centre"),
                ),
                capabilities = HomeAtaCapabilitiesDto(
                  numberOfFanSpeeds = 5,
                  minTempCoolDry = 16.0,
                  maxTempCoolDry = 31.0,
                  hasHalfDegreeIncrements = true,
                ),
              )
            ),
          )
        ),
        guestBuildings = listOf(
          HomeBuildingDto(
            id = "bld-uuid-2",
            name = "Cabin",
            airToAirUnits = listOf(
              HomeAtaUnitDto(
                id = "unit-uuid-2",
                givenDisplayName = "Loft AC",
                settings = listOf(
                  HomeSettingDto("Power", "True"),
                  HomeSettingDto("OperationMode", "Automatic"),
                  HomeSettingDto("SetTemperature", "20.0"),
                ),
              )
            ),
          )
        ),
      )
    }

    override suspend fun updateAtaUnit(
      accessToken: String,
      unitId: String,
      update: HomeAtaControlUpdate,
    ) {
      lastUpdatedUnitId = unitId
      lastControlUpdate = update
    }
  }

  private class FakeClassicMelCloudApi : MelCloudApi {
    var lastSetAtaRequest: SetAtaRequest? = null
    var forceUnauthorized = false

    override suspend fun login(request: ClientLoginRequest): Response<ClientLoginResponse> {
      return if (request.password == "secret123") {
        Response.success(
          ClientLoginResponse(
            errorId = null,
            loginData = LoginDataDto(
              contextKey = "ctx-token-abc",
              name = "Luca",
              useFahrenheit = false,
            ),
          )
        )
      } else {
        Response.success(ClientLoginResponse(errorId = 1, errorMessage = "Invalid credentials"))
      }
    }

    override suspend fun listDevices(contextKey: String): Response<List<BuildingDto>> {
      if (forceUnauthorized) {
        return Response.error(401, "Unauthorized".toResponseBody("text/plain".toMediaType()))
      }
      return Response.success(
        listOf(
          BuildingDto(
            id = 10L,
            name = "Home",
            structure = StructureDto(
              devices = listOf(
                DeviceEntryDto(
                  deviceId = 101L,
                  deviceName = "Classic AC",
                  buildingId = 10L,
                  type = 0,
                  device = AtaDeviceDto(
                    deviceId = 101L,
                    power = false,
                    roomTemperature = 24.5,
                    setTemperature = 21.0,
                    operationMode = AcOperationMode.COOL.classicApiValue,
                  ),
                )
              )
            ),
          )
        )
      )
    }

    override suspend fun getDevice(
      contextKey: String,
      deviceId: Long,
      buildingId: Long,
    ): Response<AtaDeviceDto> = Response.success(AtaDeviceDto(deviceId = deviceId, power = true))

    override suspend fun setAta(
      contextKey: String,
      request: SetAtaRequest,
    ): Response<AtaDeviceDto> {
      lastSetAtaRequest = request
      return Response.success(AtaDeviceDto(deviceId = request.deviceId, power = request.power))
    }
  }

  @Test
  fun `melcloud home login fetches context units and sends sparse power update`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = SecureSessionStore(context)
    store.clearSession(keepPreferences = false)
    val homeService = FakeMelCloudHomeService()
    val repo = MelCloudRepository(homeService, FakeClassicMelCloudApi(), store)

    val session = repo.login(AccountPlatform.MELCLOUD_HOME, "user@example.com", "homepass123")
      .getOrThrow()
    assertEquals(AccountPlatform.MELCLOUD_HOME, session.platform)
    assertNotNull(store.sessionFlow.first())

    val units = repo.fetchAirConditioners(session).getOrThrow()
    assertEquals(2, units.size)
    assertEquals("unit-uuid-1", units[0].deviceId)
    assertFalse(units[0].isPowerOn)
    assertEquals(22.5, units[0].targetTemperature, 0.01)
    assertEquals(2, units[0].fanSpeed)
    assertEquals("Cabin (Shared)", units[1].locationLabel)
    assertEquals(AcOperationMode.AUTO, units[1].operationMode)

    val updated = repo.updateUnit(
      session = session,
      currentUnit = units[0],
      effectiveFlags = MelCloudEffectiveFlags.POWER,
      power = true,
    ).getOrThrow()

    assertTrue(updated.isPowerOn)
    assertEquals("unit-uuid-1", homeService.lastUpdatedUnitId)
    assertEquals(true, homeService.lastControlUpdate?.power)
    assertNull(homeService.lastControlUpdate?.operationMode)
  }

  @Test
  fun `melcloud home auto-refreshes expired token on 401`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = SecureSessionStore(context)
    store.clearSession(keepPreferences = false)
    val homeService = FakeMelCloudHomeService().apply { failFirstContextWith401 = true }
    val repo = MelCloudRepository(homeService, FakeClassicMelCloudApi(), store)

    val session = repo.login(AccountPlatform.MELCLOUD_HOME, "user@example.com", "homepass123")
      .getOrThrow()
    val units = repo.fetchAirConditioners(session).getOrThrow()
    assertEquals(2, units.size)
    assertEquals("home-access-token-refreshed", store.sessionFlow.first()?.accessToken)
  }

  @Test
  fun `classic melcloud unauthorized clears session and throws SessionExpiredException`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = SecureSessionStore(context)
    val classicApi = FakeClassicMelCloudApi().apply { forceUnauthorized = true }
    val repo = MelCloudRepository(FakeMelCloudHomeService(), classicApi, store)

    val session = repo.login(AccountPlatform.MELCLOUD_CLASSIC, "user@example.com", "secret123")
      .getOrThrow()
    val res = repo.fetchAirConditioners(session)
    assertTrue(res.isFailure)
    assertTrue(res.exceptionOrNull() is SessionExpiredException)
  }
}
