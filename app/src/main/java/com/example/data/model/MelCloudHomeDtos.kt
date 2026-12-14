package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class OAuthTokenResponse(
  @Json(name = "access_token") val accessToken: String? = null,
  @Json(name = "refresh_token") val refreshToken: String? = null,
  @Json(name = "expires_in") val expiresIn: Long? = null,
  @Json(name = "token_type") val tokenType: String? = null,
)

@JsonClass(generateAdapter = true)
data class ParResponse(
  @Json(name = "request_uri") val requestUri: String? = null,
  @Json(name = "expires_in") val expiresIn: Long? = null,
)

@JsonClass(generateAdapter = true)
data class HomeUserContextDto(
  @Json(name = "buildings") val buildings: List<HomeBuildingDto>? = null,
  @Json(name = "guestBuildings") val guestBuildings: List<HomeBuildingDto>? = null,
)

@JsonClass(generateAdapter = true)
data class HomeBuildingDto(
  @Json(name = "id") val id: String,
  @Json(name = "name") val name: String? = null,
  @Json(name = "airToAirUnits") val airToAirUnits: List<HomeAtaUnitDto>? = null,
)

@JsonClass(generateAdapter = true)
data class HomeAtaUnitDto(
  @Json(name = "id") val id: String,
  @Json(name = "givenDisplayName") val givenDisplayName: String? = null,
  @Json(name = "timeZone") val timeZone: String? = null,
  @Json(name = "settings") val settings: List<HomeSettingDto>? = null,
  @Json(name = "capabilities") val capabilities: HomeAtaCapabilitiesDto? = null,
  @Json(name = "rssi") val rssi: Int? = null,
)

@JsonClass(generateAdapter = true)
data class HomeSettingDto(
  @Json(name = "name") val name: String,
  @Json(name = "value") val value: String? = null,
)

@JsonClass(generateAdapter = true)
data class HomeAtaCapabilitiesDto(
  @Json(name = "numberOfFanSpeeds") val numberOfFanSpeeds: Int? = null,
  @Json(name = "minTempHeat") val minTempHeat: Double? = null,
  @Json(name = "maxTempHeat") val maxTempHeat: Double? = null,
  @Json(name = "minTempCoolDry") val minTempCoolDry: Double? = null,
  @Json(name = "maxTempCoolDry") val maxTempCoolDry: Double? = null,
  @Json(name = "minTempAutomatic") val minTempAutomatic: Double? = null,
  @Json(name = "maxTempAutomatic") val maxTempAutomatic: Double? = null,
  @Json(name = "hasHalfDegreeIncrements") val hasHalfDegreeIncrements: Boolean? = null,
  @Json(name = "hasCoolOperationMode") val hasCoolOperationMode: Boolean? = null,
  @Json(name = "hasHeatOperationMode") val hasHeatOperationMode: Boolean? = null,
  @Json(name = "hasAutoOperationMode") val hasAutoOperationMode: Boolean? = null,
  @Json(name = "hasDryOperationMode") val hasDryOperationMode: Boolean? = null,
)

data class HomeAtaControlUpdate(
  val power: Boolean? = null,
  val operationMode: String? = null,
  val setFanSpeed: String? = null,
  val vaneHorizontalDirection: String? = null,
  val vaneVerticalDirection: String? = null,
  val setTemperature: Double? = null,
)
