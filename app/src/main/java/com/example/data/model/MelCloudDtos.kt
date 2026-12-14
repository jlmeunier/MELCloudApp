package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ClientLoginRequest(
  @Json(name = "Email") val email: String,
  @Json(name = "Password") val password: String,
  @Json(name = "Language") val language: Int = 0,
  @Json(name = "AppVersion") val appVersion: String = "1.23.4.0",
  @Json(name = "Persist") val persist: Boolean = true,
  @Json(name = "CaptchaResponse") val captchaResponse: String? = null,
)

@JsonClass(generateAdapter = true)
data class ClientLoginResponse(
  @Json(name = "ErrorId") val errorId: Int? = null,
  @Json(name = "ErrorMessage") val errorMessage: String? = null,
  @Json(name = "LoginData") val loginData: LoginDataDto? = null,
)

@JsonClass(generateAdapter = true)
data class LoginDataDto(
  @Json(name = "ContextKey") val contextKey: String? = null,
  @Json(name = "Name") val name: String? = null,
  @Json(name = "UseFahrenheit") val useFahrenheit: Boolean? = null,
  @Json(name = "Expiry") val expiry: String? = null,
)

@JsonClass(generateAdapter = true)
data class BuildingDto(
  @Json(name = "ID") val id: Long,
  @Json(name = "Name") val name: String? = null,
  @Json(name = "AddressLine1") val addressLine1: String? = null,
  @Json(name = "City") val city: String? = null,
  @Json(name = "Structure") val structure: StructureDto? = null,
)

@JsonClass(generateAdapter = true)
data class StructureDto(
  @Json(name = "Devices") val devices: List<DeviceEntryDto>? = null,
  @Json(name = "Floors") val floors: List<FloorDto>? = null,
  @Json(name = "Areas") val areas: List<AreaDto>? = null,
)

@JsonClass(generateAdapter = true)
data class FloorDto(
  @Json(name = "ID") val id: Long? = null,
  @Json(name = "Name") val name: String? = null,
  @Json(name = "Devices") val devices: List<DeviceEntryDto>? = null,
  @Json(name = "Areas") val areas: List<AreaDto>? = null,
)

@JsonClass(generateAdapter = true)
data class AreaDto(
  @Json(name = "ID") val id: Long? = null,
  @Json(name = "Name") val name: String? = null,
  @Json(name = "Devices") val devices: List<DeviceEntryDto>? = null,
)

@JsonClass(generateAdapter = true)
data class DeviceEntryDto(
  @Json(name = "DeviceID") val deviceId: Long,
  @Json(name = "DeviceName") val deviceName: String? = null,
  @Json(name = "BuildingID") val buildingId: Long,
  @Json(name = "Type") val type: Int? = null,
  @Json(name = "Device") val device: AtaDeviceDto? = null,
)

@JsonClass(generateAdapter = true)
data class AtaDeviceDto(
  @Json(name = "DeviceID") val deviceId: Long? = null,
  @Json(name = "DeviceType") val deviceType: Int? = null,
  @Json(name = "Power") val power: Boolean? = null,
  @Json(name = "RoomTemperature") val roomTemperature: Double? = null,
  @Json(name = "SetTemperature") val setTemperature: Double? = null,
  @Json(name = "SetFanSpeed") val setFanSpeed: Int? = null,
  @Json(name = "FanSpeed") val fanSpeed: Int? = null,
  @Json(name = "ActualFanSpeed") val actualFanSpeed: Int? = null,
  @Json(name = "OperationMode") val operationMode: Int? = null,
  @Json(name = "VaneVertical") val vaneVertical: Int? = null,
  @Json(name = "VaneVerticalDirection") val vaneVerticalDirection: Int? = null,
  @Json(name = "VaneHorizontal") val vaneHorizontal: Int? = null,
  @Json(name = "VaneHorizontalDirection") val vaneHorizontalDirection: Int? = null,
  @Json(name = "EffectiveFlags") val effectiveFlags: Long? = null,
  @Json(name = "HasPendingCommand") val hasPendingCommand: Boolean? = null,
  @Json(name = "Offline") val offline: Boolean? = null,
  @Json(name = "LastCommunication") val lastCommunication: String? = null,
  @Json(name = "LastTimeStamp") val lastTimeStamp: String? = null,
  @Json(name = "CanCool") val canCool: Boolean? = null,
  @Json(name = "CanDry") val canDry: Boolean? = null,
  @Json(name = "CanHeat") val canHeat: Boolean? = null,
  @Json(name = "NumberOfFanSpeeds") val numberOfFanSpeeds: Int? = null,
  @Json(name = "MinTempCoolDry") val minTempCoolDry: Double? = null,
  @Json(name = "MaxTempCoolDry") val maxTempCoolDry: Double? = null,
  @Json(name = "MinTempHeat") val minTempHeat: Double? = null,
  @Json(name = "MaxTempHeat") val maxTempHeat: Double? = null,
  @Json(name = "MinTempAutomatic") val minTempAutomatic: Double? = null,
  @Json(name = "MaxTempAutomatic") val maxTempAutomatic: Double? = null,
  @Json(name = "HasHalfDegreeIncrements") val hasHalfDegreeIncrements: Boolean? = null,
  @Json(name = "WifiSignalStrength") val wifiSignalStrength: Int? = null,
  @Json(name = "ErrorMessage") val errorMessage: String? = null,
  @Json(name = "ErrorCode") val errorCode: Int? = null,
  @Json(name = "InStandbyMode") val inStandbyMode: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class SetAtaRequest(
  @Json(name = "DeviceID") val deviceId: Long,
  @Json(name = "EffectiveFlags") val effectiveFlags: Long,
  @Json(name = "Power") val power: Boolean,
  @Json(name = "SetTemperature") val setTemperature: Double,
  @Json(name = "OperationMode") val operationMode: Int,
  @Json(name = "SetFanSpeed") val setFanSpeed: Int,
  @Json(name = "VaneHorizontal") val vaneHorizontal: Int,
  @Json(name = "VaneVertical") val vaneVertical: Int,
  @Json(name = "HasPendingCommand") val hasPendingCommand: Boolean = true,
)
