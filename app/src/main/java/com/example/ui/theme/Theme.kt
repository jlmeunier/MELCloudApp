package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.domain.model.AcOperationMode

private val DarkColorScheme =
  darkColorScheme(
    primary = IceCyanPrimary,
    onPrimary = Color(0xFF042538),
    primaryContainer = IceCyanContainer,
    onPrimaryContainer = OnIceCyanContainer,
    secondary = MintTealSecondary,
    onSecondary = Color(0xFF052E2B),
    secondaryContainer = MintTealContainer,
    onSecondaryContainer = OnMintTealContainer,
    tertiary = WarmCoralTertiary,
    onTertiary = Color(0xFF3E1904),
    tertiaryContainer = WarmCoralContainer,
    onTertiaryContainer = OnWarmCoralContainer,
    background = MidnightCanvas,
    onBackground = CrispSnowInk,
    surface = ObsidianSurface,
    onSurface = CrispSnowInk,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = SoftSteelInk,
    outline = SubtleBorderDark,
    error = AlertRedDark,
    errorContainer = AlertRedContainerDark,
  )

private val LightColorScheme =
  lightColorScheme(
    primary = CoolSkyPrimary,
    onPrimary = Color.White,
    primaryContainer = CoolSkyContainer,
    onPrimaryContainer = OnCoolSkyContainer,
    secondary = BreezeTealSecondary,
    onSecondary = Color.White,
    secondaryContainer = BreezeTealContainer,
    onSecondaryContainer = OnBreezeTealContainer,
    tertiary = HeatAmberTertiary,
    onTertiary = Color.White,
    tertiaryContainer = HeatAmberContainer,
    onTertiaryContainer = OnHeatAmberContainer,
    background = IceCanvas,
    onBackground = DeepSlateInk,
    surface = PureSurface,
    onSurface = DeepSlateInk,
    surfaceVariant = SlateSurfaceVariant,
    onSurfaceVariant = MutedSlateInk,
    outline = SubtleBorderLight,
    error = AlertRedLight,
    errorContainer = AlertRedContainerLight,
  )

private val AppShapes =
  Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
  )

@Composable
fun modeAccentColor(mode: AcOperationMode, isPowerOn: Boolean): Color {
  if (!isPowerOn) return MaterialTheme.colorScheme.onSurfaceVariant
  return when (mode) {
    AcOperationMode.COOL -> MaterialTheme.colorScheme.primary
    AcOperationMode.HEAT -> MaterialTheme.colorScheme.tertiary
    AcOperationMode.DRY -> MaterialTheme.colorScheme.secondary
    AcOperationMode.FAN -> MaterialTheme.colorScheme.secondary
    AcOperationMode.AUTO -> MaterialTheme.colorScheme.primary
  }
}

@Composable
fun AeroRemoteTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      darkTheme -> DarkColorScheme
      else -> LightColorScheme
    }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = Typography,
    shapes = AppShapes,
    content = content,
  )
}
