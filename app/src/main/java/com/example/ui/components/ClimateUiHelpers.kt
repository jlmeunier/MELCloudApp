package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.domain.model.AcOperationMode
import java.util.Locale

fun AcOperationMode.icon(): ImageVector = when (this) {
  AcOperationMode.COOL -> Icons.Rounded.AcUnit
  AcOperationMode.HEAT -> Icons.Rounded.WbSunny
  AcOperationMode.DRY -> Icons.Rounded.WaterDrop
  AcOperationMode.FAN -> Icons.Rounded.Air
  AcOperationMode.AUTO -> Icons.Rounded.AutoAwesome
}

fun formatTemperature(celsius: Double?, useFahrenheit: Boolean = false): String {
  if (celsius == null) return "--°"
  val value = if (useFahrenheit) celsius * 9.0 / 5.0 + 32.0 else celsius
  val unit = if (useFahrenheit) "°F" else "°C"
  return if (value % 1.0 == 0.0) {
    String.format(Locale.US, "%.0f%s", value, unit)
  } else {
    String.format(Locale.US, "%.1f%s", value, unit)
  }
}

fun formatFanSpeedLabel(speed: Int): String = when (speed) {
  0 -> "Auto"
  else -> "Lvl $speed"
}
