package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.MelCloudRepository
import com.example.data.repository.SessionExpiredException
import com.example.domain.model.AcOperationMode
import com.example.domain.model.AcVaneHorizontal
import com.example.domain.model.AcVaneVertical
import com.example.domain.model.AccountPlatform
import com.example.domain.model.AirConditionerUnit
import com.example.domain.model.MelCloudEffectiveFlags
import com.example.domain.model.UserSession
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AuthState {
  data object Checking : AuthState
  data object SignedOut : AuthState
  data class SignedIn(val session: UserSession) : AuthState
}

sealed interface DevicesUiState {
  data object Idle : DevicesUiState
  data object Loading : DevicesUiState
  data class Success(val units: List<AirConditionerUnit>) : DevicesUiState
  data class Error(val message: String) : DevicesUiState
}

data class ClimateUiState(
  val authState: AuthState = AuthState.Checking,
  val selectedPlatform: AccountPlatform = AccountPlatform.MELCLOUD_HOME,
  val emailInput: String = "",
  val isSigningIn: Boolean = false,
  val loginError: String? = null,
  val devicesState: DevicesUiState = DevicesUiState.Idle,
  val isRefreshing: Boolean = false,
  val updatingDeviceIds: Set<String> = emptySet(),
  val isBulkUpdating: Boolean = false,
)

class ClimateViewModel(
  private val repository: MelCloudRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ClimateUiState())
  val uiState: StateFlow<ClimateUiState> = _uiState.asStateFlow()

  private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val events: SharedFlow<String> = _events.asSharedFlow()

  init {
    restoreSession()
    observeSessionUpdates()
  }

  private fun observeSessionUpdates() {
    viewModelScope.launch {
      repository.sessionFlow.collect { updatedSession ->
        if (updatedSession != null && _uiState.value.authState is AuthState.SignedIn) {
          _uiState.update { it.copy(authState = AuthState.SignedIn(updatedSession)) }
        }
      }
    }
  }

  private fun restoreSession() {
    viewModelScope.launch {
      val lastEmail = repository.getLastEmail().orEmpty()
      val lastPlatform = repository.getLastPlatform()
      val session = repository.sessionFlow.first()
      if (session != null) {
        _uiState.update {
          it.copy(
            authState = AuthState.SignedIn(session),
            selectedPlatform = session.platform,
            emailInput = session.email,
            devicesState = DevicesUiState.Loading,
          )
        }
        loadDevices(session, showFullLoader = true)
      } else {
        _uiState.update {
          it.copy(
            authState = AuthState.SignedOut,
            selectedPlatform = lastPlatform,
            emailInput = lastEmail,
          )
        }
      }
    }
  }

  fun onPlatformChanged(platform: AccountPlatform) {
    _uiState.update { it.copy(selectedPlatform = platform, loginError = null) }
  }

  fun onEmailChanged(email: String) {
    _uiState.update { it.copy(emailInput = email, loginError = null) }
  }

  fun signIn(email: String, password: String) {
    if (_uiState.value.isSigningIn) return
    val platform = _uiState.value.selectedPlatform
    viewModelScope.launch {
      _uiState.update { it.copy(isSigningIn = true, loginError = null) }
      repository.login(platform, email, password)
        .onSuccess { session ->
          _uiState.update {
            it.copy(
              authState = AuthState.SignedIn(session),
              emailInput = session.email,
              isSigningIn = false,
              loginError = null,
              devicesState = DevicesUiState.Loading,
            )
          }
          loadDevices(session, showFullLoader = true)
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isSigningIn = false,
              loginError = error.message ?: "Sign-in failed.",
            )
          }
        }
    }
  }

  fun signOut() {
    viewModelScope.launch {
      repository.logout()
      _uiState.update {
        it.copy(
          authState = AuthState.SignedOut,
          devicesState = DevicesUiState.Idle,
          updatingDeviceIds = emptySet(),
          isRefreshing = false,
          loginError = null,
        )
      }
    }
  }

  fun refreshDevices() {
    val session = (_uiState.value.authState as? AuthState.SignedIn)?.session ?: return
    if (_uiState.value.isRefreshing) return
    viewModelScope.launch {
      val hasExisting = _uiState.value.devicesState is DevicesUiState.Success
      loadDevices(session, showFullLoader = !hasExisting)
    }
  }

  fun refreshSingleUnit(deviceId: String) {
    val session = (_uiState.value.authState as? AuthState.SignedIn)?.session ?: return
    val currentUnit = currentUnits().firstOrNull { it.deviceId == deviceId } ?: return
    viewModelScope.launch {
      setDeviceBusy(deviceId, busy = true)
      repository.refreshUnit(session, currentUnit)
        .onSuccess { updated -> replaceUnit(updated) }
        .onFailure { handleCommandFailure(it) }
      setDeviceBusy(deviceId, busy = false)
    }
  }

  fun togglePower(deviceId: String) {
    val unit = currentUnits().firstOrNull { it.deviceId == deviceId } ?: return
    sendCommand(
      unit = unit,
      effectiveFlags = MelCloudEffectiveFlags.POWER,
      power = !unit.isPowerOn,
      successMessage = if (!unit.isPowerOn) "${unit.name} switched ON" else "${unit.name} switched OFF",
    )
  }

  fun setAllUnitsPower(powerOn: Boolean) {
    val session = (_uiState.value.authState as? AuthState.SignedIn)?.session ?: return
    val targets = currentUnits().filter { it.isOnline && it.isPowerOn != powerOn }
    if (targets.isEmpty()) {
      _events.tryEmit(
        if (powerOn) "All online units are already ON." else "All online units are already OFF."
      )
      return
    }
    viewModelScope.launch {
      _uiState.update { state ->
        state.copy(
          isBulkUpdating = true,
          updatingDeviceIds = state.updatingDeviceIds + targets.map { it.deviceId },
        )
      }
      val results = targets.map { unit ->
        async {
          repository.updateUnit(
            session = session,
            currentUnit = unit,
            effectiveFlags = MelCloudEffectiveFlags.POWER,
            power = powerOn,
          )
        }
      }.awaitAll()

      var successCount = 0
      var authExpired = false
      results.forEach { res ->
        res.onSuccess { updated ->
          successCount++
          replaceUnit(updated)
        }.onFailure { err ->
          if (err is SessionExpiredException) authExpired = true
        }
      }

      _uiState.update { state ->
        state.copy(
          isBulkUpdating = false,
          updatingDeviceIds = state.updatingDeviceIds - targets.map { it.deviceId }.toSet(),
        )
      }

      if (authExpired) {
        handleSessionExpired("Your session expired. Please sign in again.")
      } else if (successCount == targets.size) {
        _events.tryEmit(
          if (powerOn) "Switched ON $successCount unit(s)" else "Switched OFF $successCount unit(s)"
        )
      } else {
        _events.tryEmit("Updated $successCount of ${targets.size} units.")
      }
    }
  }

  fun adjustTemperature(deviceId: String, delta: Double) {
    val unit = currentUnits().firstOrNull { it.deviceId == deviceId } ?: return
    val nextTemp = (unit.targetTemperature + delta).coerceIn(unit.minTemp, unit.maxTemp)
    setTargetTemperature(deviceId, nextTemp)
  }

  fun setTargetTemperature(deviceId: String, targetTemp: Double) {
    val unit = currentUnits().firstOrNull { it.deviceId == deviceId } ?: return
    val rounded = if (unit.tempStep == 0.5) {
      kotlin.math.round(targetTemp * 2.0) / 2.0
    } else {
      kotlin.math.round(targetTemp)
    }.coerceIn(unit.minTemp, unit.maxTemp)
    sendCommand(
      unit = unit,
      effectiveFlags = MelCloudEffectiveFlags.SET_TEMPERATURE,
      targetTemperature = rounded,
    )
  }

  fun setOperationMode(deviceId: String, mode: AcOperationMode) {
    val unit = currentUnits().firstOrNull { it.deviceId == deviceId } ?: return
    sendCommand(
      unit = unit,
      effectiveFlags = MelCloudEffectiveFlags.OPERATION_MODE,
      operationMode = mode,
    )
  }

  fun setFanSpeed(deviceId: String, fanSpeed: Int) {
    val unit = currentUnits().firstOrNull { it.deviceId == deviceId } ?: return
    sendCommand(
      unit = unit,
      effectiveFlags = MelCloudEffectiveFlags.FAN_SPEED,
      fanSpeed = fanSpeed.coerceIn(0, unit.numberOfFanSpeeds),
    )
  }

  fun setVaneVertical(deviceId: String, vane: AcVaneVertical) {
    val unit = currentUnits().firstOrNull { it.deviceId == deviceId } ?: return
    sendCommand(
      unit = unit,
      effectiveFlags = MelCloudEffectiveFlags.VANE_VERTICAL,
      vaneVertical = vane,
    )
  }

  fun setVaneHorizontal(deviceId: String, vane: AcVaneHorizontal) {
    val unit = currentUnits().firstOrNull { it.deviceId == deviceId } ?: return
    sendCommand(
      unit = unit,
      effectiveFlags = MelCloudEffectiveFlags.VANE_HORIZONTAL,
      vaneHorizontal = vane,
    )
  }

  private fun sendCommand(
    unit: AirConditionerUnit,
    effectiveFlags: Long,
    power: Boolean = unit.isPowerOn,
    operationMode: AcOperationMode = unit.operationMode,
    targetTemperature: Double = unit.targetTemperature,
    fanSpeed: Int = unit.fanSpeed,
    vaneVertical: AcVaneVertical = unit.vaneVertical,
    vaneHorizontal: AcVaneHorizontal = unit.vaneHorizontal,
    successMessage: String? = null,
  ) {
    val session = (_uiState.value.authState as? AuthState.SignedIn)?.session ?: return
    viewModelScope.launch {
      setDeviceBusy(unit.deviceId, busy = true)
      repository.updateUnit(
        session = session,
        currentUnit = unit,
        effectiveFlags = effectiveFlags,
        power = power,
        operationMode = operationMode,
        targetTemperature = targetTemperature,
        fanSpeed = fanSpeed,
        vaneVertical = vaneVertical,
        vaneHorizontal = vaneHorizontal,
      )
        .onSuccess { updated ->
          replaceUnit(updated)
          if (successMessage != null) {
            _events.tryEmit(successMessage)
          }
        }
        .onFailure { handleCommandFailure(it) }
      setDeviceBusy(unit.deviceId, busy = false)
    }
  }

  private suspend fun loadDevices(session: UserSession, showFullLoader: Boolean) {
    _uiState.update {
      it.copy(
        isRefreshing = true,
        devicesState = if (showFullLoader) DevicesUiState.Loading else it.devicesState,
      )
    }
    repository.fetchAirConditioners(session)
      .onSuccess { units ->
        _uiState.update {
          it.copy(
            isRefreshing = false,
            devicesState = DevicesUiState.Success(units),
          )
        }
      }
      .onFailure { error ->
        if (error is SessionExpiredException) {
          handleSessionExpired(error.message ?: "Session expired. Please sign in again.")
        } else {
          val hasExisting = _uiState.value.devicesState is DevicesUiState.Success
          _uiState.update {
            it.copy(
              isRefreshing = false,
              devicesState = if (hasExisting) it.devicesState else DevicesUiState.Error(
                error.message ?: "Unable to fetch devices."
              ),
            )
          }
          if (hasExisting) {
            _events.tryEmit(error.message ?: "Unable to refresh devices.")
          }
        }
      }
  }

  private fun handleCommandFailure(error: Throwable) {
    if (error is SessionExpiredException) {
      handleSessionExpired(error.message ?: "Session expired. Please sign in again.")
    } else {
      _events.tryEmit(error.message ?: "Failed to update air conditioner.")
    }
  }

  private fun handleSessionExpired(message: String) {
    _uiState.update {
      it.copy(
        authState = AuthState.SignedOut,
        devicesState = DevicesUiState.Idle,
        isRefreshing = false,
        updatingDeviceIds = emptySet(),
        loginError = message,
      )
    }
  }

  private fun setDeviceBusy(deviceId: String, busy: Boolean) {
    _uiState.update { state ->
      val next = if (busy) state.updatingDeviceIds + deviceId else state.updatingDeviceIds - deviceId
      state.copy(updatingDeviceIds = next)
    }
  }

  private fun replaceUnit(updated: AirConditionerUnit) {
    _uiState.update { state ->
      val currentSuccess = state.devicesState as? DevicesUiState.Success ?: return@update state
      val updatedList = currentSuccess.units.map { if (it.deviceId == updated.deviceId) updated else it }
      state.copy(devicesState = DevicesUiState.Success(updatedList))
    }
  }

  private fun currentUnits(): List<AirConditionerUnit> =
    (_uiState.value.devicesState as? DevicesUiState.Success)?.units.orEmpty()

  class Factory(private val repository: MelCloudRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      if (modelClass.isAssignableFrom(ClimateViewModel::class.java)) {
        return ClimateViewModel(repository) as T
      }
      throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
  }
}
