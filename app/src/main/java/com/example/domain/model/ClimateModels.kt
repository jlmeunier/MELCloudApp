package com.example.domain.model

enum class AccountPlatform(val label: String) {
  MELCLOUD_HOME("MELCloud Home"),
  MELCLOUD_CLASSIC("MELCloud Classic"),
}

enum class AcOperationMode(
  val classicApiValue: Int,
  val homeApiValue: String,
  val label: String,
) {
  HEAT(1, "Heat", "Heat"),
  DRY(2, "Dry", "Dry"),
  COOL(3, "Cool", "Cool"),
  FAN(7, "Fan", "Fan"),
  AUTO(8, "Automatic", "Auto");

  companion object {
    fun fromClassicApi(value: Int?): AcOperationMode =
      entries.firstOrNull { it.classicApiValue == value } ?: COOL

    fun fromHomeApi(value: String?): AcOperationMode =
      entries.firstOrNull {
        it.homeApiValue.equals(value, ignoreCase = true) ||
          it.label.equals(value, ignoreCase = true)
      } ?: HEAT
  }
}

enum class AcVaneVertical(
  val classicApiValue: Int,
  val homeApiValue: String,
  val label: String,
) {
  AUTO(0, "Auto", "Auto"),
  POS_1(1, "One", "Top"),
  POS_2(2, "Two", "Upper"),
  POS_3(3, "Three", "Mid"),
  POS_4(4, "Four", "Lower"),
  POS_5(5, "Five", "Bottom"),
  SWING(7, "Swing", "Swing");

  companion object {
    fun fromClassicApi(value: Int?): AcVaneVertical =
      entries.firstOrNull { it.classicApiValue == value } ?: AUTO

    fun fromHomeApi(value: String?): AcVaneVertical {
      if (value.isNullOrBlank()) return AUTO
      return entries.firstOrNull {
        it.homeApiValue.equals(value, ignoreCase = true) ||
          it.classicApiValue.toString() == value
      } ?: AUTO
    }
  }
}

enum class AcVaneHorizontal(
  val classicApiValue: Int,
  val homeApiValue: String,
  val label: String,
) {
  AUTO(0, "Auto", "Auto"),
  POS_1(1, "Left", "Far Left"),
  POS_2(2, "LeftCentre", "Left"),
  POS_3(3, "Centre", "Center"),
  POS_4(4, "RightCentre", "Right"),
  POS_5(5, "Right", "Far Right"),
  SWING(12, "Swing", "Swing");

  companion object {
    fun fromClassicApi(value: Int?): AcVaneHorizontal =
      entries.firstOrNull { it.classicApiValue == value } ?: AUTO

    fun fromHomeApi(value: String?): AcVaneHorizontal {
      if (value.isNullOrBlank()) return AUTO
      val normalized = when (value) {
        "CenterLeft" -> "LeftCentre"
        "Center" -> "Centre"
        "CenterRight" -> "RightCentre"
        else -> value
      }
      return entries.firstOrNull {
        it.homeApiValue.equals(normalized, ignoreCase = true) ||
          it.classicApiValue.toString() == normalized
      } ?: AUTO
    }
  }
}

object MelCloudEffectiveFlags {
  const val POWER = 1L
  const val OPERATION_MODE = 2L
  const val SET_TEMPERATURE = 4L
  const val FAN_SPEED = 8L
  const val VANE_VERTICAL = 16L
  const val VANE_HORIZONTAL = 256L
}

object MelCloudHomeFanSpeed {
  private val wordList = listOf("Auto", "One", "Two", "Three", "Four", "Five")

  fun toHomeApi(speed: Int): String = wordList.getOrElse(speed.coerceIn(0, 5)) { "Auto" }

  fun fromHomeApi(value: String?): Int {
    if (value.isNullOrBlank()) return 0
    value.toIntOrNull()?.let { return it.coerceIn(0, 5) }
    val idx = wordList.indexOfFirst { it.equals(value, ignoreCase = true) }
    return if (idx >= 0) idx else 0
  }
}

data class AirConditionerUnit(
  val deviceId: String,
  val buildingId: String,
  val name: String,
  val buildingName: String,
  val locationLabel: String,
  val isOnline: Boolean,
  val isPowerOn: Boolean,
  val roomTemperature: Double?,
  val targetTemperature: Double,
  val operationMode: AcOperationMode,
  val fanSpeed: Int,
  val numberOfFanSpeeds: Int,
  val vaneVertical: AcVaneVertical,
  val vaneHorizontal: AcVaneHorizontal,
  val canCool: Boolean,
  val canHeat: Boolean,
  val canDry: Boolean,
  val canAuto: Boolean = true,
  val minTemp: Double,
  val maxTemp: Double,
  val tempStep: Double,
  val hasPendingCommand: Boolean,
  val wifiSignalStrength: Int?,
  val lastUpdated: String?,
  val errorMessage: String?,
  val inStandbyMode: Boolean,
) {
  val supportedModes: List<AcOperationMode>
    get() = buildList {
      if (canCool) add(AcOperationMode.COOL)
      if (canHeat) add(AcOperationMode.HEAT)
      if (canDry) add(AcOperationMode.DRY)
      add(AcOperationMode.FAN)
      if (canAuto) add(AcOperationMode.AUTO)
    }
}

data class UserSession(
  val platform: AccountPlatform = AccountPlatform.MELCLOUD_HOME,
  val email: String,
  val displayName: String,
  val accessToken: String,
  val refreshToken: String? = null,
  val tokenExpiryEpochSec: Long = 0L,
  val useFahrenheit: Boolean = false,
) {
  fun isTokenExpiringSoon(nowEpochSec: Long = System.currentTimeMillis() / 1000L): Boolean {
    if (platform != AccountPlatform.MELCLOUD_HOME) return false
    if (tokenExpiryEpochSec <= 0L) return false
    return nowEpochSec >= (tokenExpiryEpochSec - 60L)
  }
}
