package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AcOperationMode
import com.example.domain.model.AcVaneHorizontal
import com.example.domain.model.AcVaneVertical
import com.example.domain.model.AirConditionerUnit
import com.example.ui.components.formatFanSpeedLabel
import com.example.ui.components.formatTemperature
import com.example.ui.components.icon
import com.example.ui.theme.modeAccentColor
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceDetailScreen(
  unit: AirConditionerUnit?,
  useFahrenheit: Boolean,
  isUpdating: Boolean,
  snackbarHostState: SnackbarHostState,
  onBack: () -> Unit,
  onRefresh: () -> Unit,
  onTogglePower: () -> Unit,
  onAdjustTemperature: (Double) -> Unit,
  onSelectMode: (AcOperationMode) -> Unit,
  onSelectFanSpeed: (Int) -> Unit,
  onSelectVaneVertical: (AcVaneVertical) -> Unit,
  onSelectVaneHorizontal: (AcVaneHorizontal) -> Unit,
  modifier: Modifier = Modifier,
) {
  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets.safeDrawing,
    containerColor = MaterialTheme.colorScheme.background,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.background,
        ),
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("detail_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Back to dashboard",
            )
          }
        },
        title = {
          Column {
            Text(
              text = unit?.name ?: "Unit Control",
              style = MaterialTheme.typography.titleLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (unit != null) {
              Text(
                text = unit.locationLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        },
        actions = {
          IconButton(
            onClick = onRefresh,
            enabled = unit != null && !isUpdating,
            modifier = Modifier.testTag("unit_refresh_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = "Refresh unit status",
            )
          }
        },
      )
    },
  ) { innerPadding ->
    if (unit == null) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "Air conditioner unit not found.",
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      return@Scaffold
    }

    val accentColor = modeAccentColor(unit.operationMode, unit.isPowerOn)

    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      val isWide = maxWidth >= 720.dp

      Column(
        modifier = Modifier
          .widthIn(max = 1080.dp)
          .fillMaxSize()
      ) {
        if (isUpdating) {
          LinearProgressIndicator(
            color = accentColor,
            modifier = Modifier.fillMaxWidth(),
          )
        }

        Column(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          if (isWide) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(20.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp),
              ) {
                ThermostatHeroCard(
                  unit = unit,
                  accentColor = accentColor,
                  useFahrenheit = useFahrenheit,
                  isUpdating = isUpdating,
                  onTogglePower = onTogglePower,
                  onAdjustTemperature = onAdjustTemperature,
                )
              }
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp),
              ) {
                ClimateSettingsSection(
                  unit = unit,
                  accentColor = accentColor,
                  isUpdating = isUpdating,
                  onSelectMode = onSelectMode,
                  onSelectFanSpeed = onSelectFanSpeed,
                  onSelectVaneVertical = onSelectVaneVertical,
                  onSelectVaneHorizontal = onSelectVaneHorizontal,
                )
                UnitDiagnosticsCard(unit = unit)
              }
            }
          } else {
            ThermostatHeroCard(
              unit = unit,
              accentColor = accentColor,
              useFahrenheit = useFahrenheit,
              isUpdating = isUpdating,
              onTogglePower = onTogglePower,
              onAdjustTemperature = onAdjustTemperature,
            )
            ClimateSettingsSection(
              unit = unit,
              accentColor = accentColor,
              isUpdating = isUpdating,
              onSelectMode = onSelectMode,
              onSelectFanSpeed = onSelectFanSpeed,
              onSelectVaneVertical = onSelectVaneVertical,
              onSelectVaneHorizontal = onSelectVaneHorizontal,
            )
            UnitDiagnosticsCard(unit = unit)
          }

          Spacer(modifier = Modifier.height(16.dp))
        }
      }
    }
  }
}

@Composable
private fun ThermostatHeroCard(
  unit: AirConditionerUnit,
  accentColor: Color,
  useFahrenheit: Boolean,
  isUpdating: Boolean,
  onTogglePower: () -> Unit,
  onAdjustTemperature: (Double) -> Unit,
) {
  val powerButtonColor by animateColorAsState(
    targetValue = if (unit.isPowerOn) accentColor else MaterialTheme.colorScheme.surfaceVariant,
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "detail_power_bg",
  )

  Card(
    shape = RoundedCornerShape(30.dp),
    border = BorderStroke(
      1.2.dp,
      if (unit.isPowerOn) accentColor.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
    ),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(
          Brush.radialGradient(
            colors = if (unit.isPowerOn) {
              listOf(
                accentColor.copy(alpha = 0.16f),
                MaterialTheme.colorScheme.surface,
              )
            } else {
              listOf(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                MaterialTheme.colorScheme.surface,
              )
            }
          )
        )
        .padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Top Status Chips
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          color = if (unit.isOnline) {
            MaterialTheme.colorScheme.surfaceVariant
          } else {
            MaterialTheme.colorScheme.errorContainer
          },
          shape = RoundedCornerShape(50),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = if (unit.isOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
              contentDescription = null,
              tint = if (unit.isOnline) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.error
              },
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = if (unit.isOnline) "Wi-Fi Connected" else "Offline",
              style = MaterialTheme.typography.labelMedium,
              color = if (unit.isOnline) {
                MaterialTheme.colorScheme.onSurfaceVariant
              } else {
                MaterialTheme.colorScheme.error
              },
            )
          }
        }

        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(50),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Rounded.Thermostat,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = "Room ${formatTemperature(unit.roomTemperature, useFahrenheit)}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(20.dp))

      // Custom Canvas Thermostat Arc Gauge
      val trackColor = MaterialTheme.colorScheme.surfaceVariant
      val progress = ((unit.targetTemperature - unit.minTemp) / (unit.maxTemp - unit.minTemp))
        .toFloat()
        .coerceIn(0f, 1f)

      Box(
        modifier = Modifier.size(230.dp),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val strokeWidth = 18.dp.toPx()
          val inset = strokeWidth / 2f + 8.dp.toPx()
          val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
          val topLeft = Offset(inset, inset)
          val startAngle = 135f
          val sweepTotal = 270f

          // Background Track
          drawArc(
            color = trackColor,
            startAngle = startAngle,
            sweepAngle = sweepTotal,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
          )

          // Active Progress Arc
          drawArc(
            color = if (unit.isPowerOn) accentColor else trackColor.copy(alpha = 0.9f),
            startAngle = startAngle,
            sweepAngle = sweepTotal * progress,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
          )

          // Dial Knob Indicator
          val knobAngleRad = Math.toRadians((startAngle + sweepTotal * progress).toDouble())
          val radius = arcSize.width / 2f
          val cx = center.x + (radius * cos(knobAngleRad)).toFloat()
          val cy = center.y + (radius * sin(knobAngleRad)).toFloat()
          drawCircle(
            color = Color.White,
            radius = strokeWidth * 0.42f,
            center = Offset(cx, cy),
          )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = if (unit.isPowerOn) unit.operationMode.label.uppercase() else "STANDBY",
            style = MaterialTheme.typography.labelMedium,
            color = if (unit.isPowerOn) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = formatTemperature(unit.targetTemperature, useFahrenheit),
            style = MaterialTheme.typography.displayLarge,
            color = if (unit.isPowerOn) {
              MaterialTheme.colorScheme.onSurface
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "${formatTemperature(unit.minTemp, useFahrenheit)} – ${formatTemperature(unit.maxTemp, useFahrenheit)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Tactile +/- Temperature Controls
      Row(
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FilledTonalIconButton(
          onClick = { onAdjustTemperature(-unit.tempStep) },
          enabled = unit.isOnline && !isUpdating && unit.targetTemperature > unit.minTemp,
          modifier = Modifier
            .size(56.dp)
            .testTag("temp_decrease_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Remove,
            contentDescription = "Decrease target temperature",
            modifier = Modifier.size(28.dp),
          )
        }

        Text(
          text = "Step ${unit.tempStep}°",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        FilledTonalIconButton(
          onClick = { onAdjustTemperature(unit.tempStep) },
          enabled = unit.isOnline && !isUpdating && unit.targetTemperature < unit.maxTemp,
          modifier = Modifier
            .size(56.dp)
            .testTag("temp_increase_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = "Increase target temperature",
            modifier = Modifier.size(28.dp),
          )
        }
      }

      Spacer(modifier = Modifier.height(22.dp))

      // Primary Power Switch Button
      Button(
        onClick = onTogglePower,
        enabled = unit.isOnline && !isUpdating,
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = powerButtonColor,
          contentColor = if (unit.isPowerOn) Color.White else MaterialTheme.colorScheme.onSurface,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .height(56.dp)
          .testTag("detail_power_button"),
      ) {
        if (isUpdating) {
          CircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            strokeWidth = 2.5.dp,
            color = if (unit.isPowerOn) Color.White else MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(12.dp))
          Text("Sending Command...")
        } else {
          Icon(
            imageVector = Icons.Rounded.PowerSettingsNew,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = if (unit.isPowerOn) "POWER ON — TAP TO TURN OFF" else "STANDBY — TAP TO TURN ON",
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClimateSettingsSection(
  unit: AirConditionerUnit,
  accentColor: Color,
  isUpdating: Boolean,
  onSelectMode: (AcOperationMode) -> Unit,
  onSelectFanSpeed: (Int) -> Unit,
  onSelectVaneVertical: (AcVaneVertical) -> Unit,
  onSelectVaneHorizontal: (AcVaneHorizontal) -> Unit,
) {
  // Operation Mode Card
  Card(
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Operation Mode",
        style = MaterialTheme.typography.titleMedium,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        unit.supportedModes.forEach { mode ->
          val selected = unit.operationMode == mode
          FilterChip(
            selected = selected,
            enabled = unit.isOnline && !isUpdating,
            onClick = { onSelectMode(mode) },
            label = { Text(mode.label) },
            leadingIcon = {
              Icon(
                imageVector = mode.icon(),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = accentColor.copy(alpha = 0.16f),
              selectedLabelColor = accentColor,
              selectedLeadingIconColor = accentColor,
            ),
            modifier = Modifier.testTag("mode_${mode.name.lowercase()}"),
          )
        }
      }
    }
  }

  // Fan Speed Card
  Card(
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Fan Speed",
        style = MaterialTheme.typography.titleMedium,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val speeds = (0..unit.numberOfFanSpeeds).toList()
        speeds.forEach { speed ->
          val selected = unit.fanSpeed == speed
          FilterChip(
            selected = selected,
            enabled = unit.isOnline && !isUpdating,
            onClick = { onSelectFanSpeed(speed) },
            label = { Text(formatFanSpeedLabel(speed)) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = accentColor.copy(alpha = 0.16f),
              selectedLabelColor = accentColor,
            ),
            modifier = Modifier.testTag("fan_speed_$speed"),
          )
        }
      }
    }
  }

  // Airflow Louvers (Vertical & Horizontal Vanes)
  Card(
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Rounded.SwapVert,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "Vertical Louver",
          style = MaterialTheme.typography.titleMedium,
        )
      }
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AcVaneVertical.entries.forEach { vane ->
          FilterChip(
            selected = unit.vaneVertical == vane,
            enabled = unit.isOnline && !isUpdating,
            onClick = { onSelectVaneVertical(vane) },
            label = { Text(vane.label) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = accentColor.copy(alpha = 0.16f),
              selectedLabelColor = accentColor,
            ),
            modifier = Modifier.testTag("vane_v_${vane.classicApiValue}"),
          )
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Rounded.SwapHoriz,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "Horizontal Louver",
          style = MaterialTheme.typography.titleMedium,
        )
      }
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AcVaneHorizontal.entries.forEach { vane ->
          FilterChip(
            selected = unit.vaneHorizontal == vane,
            enabled = unit.isOnline && !isUpdating,
            onClick = { onSelectVaneHorizontal(vane) },
            label = { Text(vane.label) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = accentColor.copy(alpha = 0.16f),
              selectedLabelColor = accentColor,
            ),
            modifier = Modifier.testTag("vane_h_${vane.classicApiValue}"),
          )
        }
      }
    }
  }
}

@Composable
private fun UnitDiagnosticsCard(unit: AirConditionerUnit) {
  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = "Unit Telemetry",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = "Device ID: ${unit.deviceId} • Building: ${unit.buildingName}",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      unit.wifiSignalStrength?.let { rssi ->
        Text(
          text = "Wi-Fi Signal: $rssi dBm",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      unit.lastUpdated?.let { ts ->
        Text(
          text = "Last MELCloud sync: $ts",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (unit.hasPendingCommand) {
        Text(
          text = "Pending command queued for indoor unit",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      unit.errorMessage?.let { err ->
        Text(
          text = "Unit alert: $err",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}
