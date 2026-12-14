package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AirConditionerUnit
import com.example.domain.model.UserSession
import com.example.ui.components.formatFanSpeedLabel
import com.example.ui.components.formatTemperature
import com.example.ui.components.icon
import com.example.ui.theme.modeAccentColor
import com.example.ui.viewmodel.DevicesUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
  session: UserSession,
  devicesState: DevicesUiState,
  isRefreshing: Boolean,
  isBulkUpdating: Boolean,
  updatingDeviceIds: Set<String>,
  snackbarHostState: SnackbarHostState,
  onRefresh: () -> Unit,
  onTogglePower: (String) -> Unit,
  onAllUnitsPower: (Boolean) -> Unit,
  onOpenUnitDetail: (String) -> Unit,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showSignOutDialog by remember { mutableStateOf(false) }

  if (showSignOutDialog) {
    AlertDialog(
      onDismissRequest = { showSignOutDialog = false },
      title = { Text(stringResource(R.string.dashboard_sign_out_title)) },
      text = { Text(stringResource(R.string.dashboard_sign_out_message)) },
      confirmButton = {
        TextButton(
          onClick = {
            showSignOutDialog = false
            onSignOut()
          },
          modifier = Modifier.testTag("confirm_sign_out_button"),
        ) {
          Text(stringResource(R.string.dashboard_sign_out), color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { showSignOutDialog = false }) {
          Text("Cancel")
        }
      },
    )
  }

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
        title = {
          Column {
            Text(
              text = stringResource(R.string.app_name),
              style = MaterialTheme.typography.headlineMedium,
            )
            Text(
              text = "${session.platform.label} • ${session.displayName}",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        },
        actions = {
          IconButton(
            onClick = onRefresh,
            enabled = !isRefreshing,
            modifier = Modifier.testTag("refresh_devices_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = "Refresh units",
            )
          }
          IconButton(
            onClick = { showSignOutDialog = true },
            modifier = Modifier.testTag("sign_out_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Logout,
              contentDescription = "Sign out",
            )
          }
        },
      )
    },
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      val columns = if (maxWidth >= 600.dp) 2 else 1

      Column(
        modifier = Modifier
          .widthIn(max = 1040.dp)
          .fillMaxSize()
      ) {
        if (isRefreshing || isBulkUpdating) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        when (devicesState) {
          DevicesUiState.Idle,
          DevicesUiState.Loading -> {
            Box(
              modifier = Modifier.fillMaxSize(),
              contentAlignment = Alignment.Center,
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(modifier = Modifier.size(44.dp))
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                  text = "Fetching your MELCloud units...",
                  style = MaterialTheme.typography.bodyLarge,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          is DevicesUiState.Error -> {
            ErrorDevicesView(
              message = devicesState.message,
              onRetry = onRefresh,
            )
          }

          is DevicesUiState.Success -> {
            if (devicesState.units.isEmpty()) {
              EmptyDevicesView(onRefresh = onRefresh)
            } else {
              val units = devicesState.units
              val activeCount = units.count { it.isPowerOn && it.isOnline }
              val onlineCount = units.count { it.isOnline }

              LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
              ) {
                item(span = { GridItemSpan(columns) }) {
                  MasterClimateHeader(
                    activeCount = activeCount,
                    totalCount = units.size,
                    onlineCount = onlineCount,
                    isBulkUpdating = isBulkUpdating,
                    onAllOn = { onAllUnitsPower(true) },
                    onAllOff = { onAllUnitsPower(false) },
                  )
                }

                items(units, key = { it.deviceId }) { unit ->
                  AirConditionerCard(
                    unit = unit,
                    useFahrenheit = session.useFahrenheit,
                    isUpdating = unit.deviceId in updatingDeviceIds,
                    onTogglePower = { onTogglePower(unit.deviceId) },
                    onClick = { onOpenUnitDetail(unit.deviceId) },
                  )
                }

                item(span = { GridItemSpan(columns) }) {
                  Spacer(modifier = Modifier.height(16.dp))
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MasterClimateHeader(
  activeCount: Int,
  totalCount: Int,
  onlineCount: Int,
  isBulkUpdating: Boolean,
  onAllOn: () -> Unit,
  onAllOff: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surface,
    ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 18.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = if (activeCount == 0) "All units in standby" else "$activeCount of $totalCount active",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = "$onlineCount online over Wi-Fi",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(
          onClick = onAllOn,
          enabled = !isBulkUpdating && onlineCount > 0,
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
          modifier = Modifier.testTag("all_on_button"),
        ) {
          Text(stringResource(R.string.dashboard_all_on))
        }
        OutlinedButton(
          onClick = onAllOff,
          enabled = !isBulkUpdating && activeCount > 0,
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
          modifier = Modifier.testTag("all_off_button"),
        ) {
          Text(stringResource(R.string.dashboard_all_off))
        }
      }
    }
  }
}

@Composable
private fun AirConditionerCard(
  unit: AirConditionerUnit,
  useFahrenheit: Boolean,
  isUpdating: Boolean,
  onTogglePower: () -> Unit,
  onClick: () -> Unit,
) {
  val accentColor = modeAccentColor(unit.operationMode, unit.isPowerOn)
  val animatedPowerBg by animateColorAsState(
    targetValue = if (unit.isPowerOn) {
      accentColor
    } else {
      MaterialTheme.colorScheme.surfaceVariant
    },
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "power_bg",
  )
  val animatedPowerIconTint by animateColorAsState(
    targetValue = if (unit.isPowerOn) {
      Color.White
    } else {
      MaterialTheme.colorScheme.onSurfaceVariant
    },
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "power_icon",
  )

  val cardBorderColor = if (unit.isPowerOn && unit.isOnline) {
    accentColor.copy(alpha = 0.45f)
  } else {
    MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
  }

  Card(
    shape = RoundedCornerShape(26.dp),
    border = BorderStroke(1.2.dp, cardBorderColor),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = if (unit.isPowerOn) 3.dp else 1.dp),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(26.dp))
      .clickable(onClick = onClick)
      .testTag("unit_card_${unit.deviceId}"),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(
          if (unit.isPowerOn && unit.isOnline) {
            Brush.linearGradient(
              colors = listOf(
                accentColor.copy(alpha = 0.14f),
                MaterialTheme.colorScheme.surface,
              )
            )
          } else {
            Brush.linearGradient(
              colors = listOf(
                MaterialTheme.colorScheme.surface,
                MaterialTheme.colorScheme.surface,
              )
            )
          }
        )
        .padding(20.dp)
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Header Row: Name + Location + One-Tap Power Button
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = unit.name,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (!unit.isOnline) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                  color = MaterialTheme.colorScheme.errorContainer,
                  shape = RoundedCornerShape(50),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.WifiOff,
                      contentDescription = "Offline",
                      tint = MaterialTheme.colorScheme.error,
                      modifier = Modifier.size(12.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                      text = "Offline",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.error,
                    )
                  }
                }
              }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = unit.locationLabel,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Spacer(modifier = Modifier.width(12.dp))

          // Tactile Master Power Button (52dp target)
          Surface(
            onClick = onTogglePower,
            enabled = unit.isOnline && !isUpdating,
            shape = CircleShape,
            color = animatedPowerBg,
            shadowElevation = if (unit.isPowerOn) 4.dp else 0.dp,
            modifier = Modifier
              .size(52.dp)
              .testTag("power_toggle_${unit.deviceId}"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              if (isUpdating) {
                CircularProgressIndicator(
                  modifier = Modifier.size(22.dp),
                  strokeWidth = 2.5.dp,
                  color = animatedPowerIconTint,
                )
              } else {
                Icon(
                  imageVector = Icons.Rounded.PowerSettingsNew,
                  contentDescription = if (unit.isPowerOn) {
                    "Switch off ${unit.name}"
                  } else {
                    "Switch on ${unit.name}"
                  },
                  tint = animatedPowerIconTint,
                  modifier = Modifier.size(26.dp),
                )
              }
            }
          }
        }

        // Temperature & Mode Readout Row
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Bottom,
        ) {
          Column {
            Text(
              text = if (unit.isPowerOn) "TARGET" else "STANDBY",
              style = MaterialTheme.typography.labelSmall,
              color = if (unit.isPowerOn) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = formatTemperature(unit.targetTemperature, useFahrenheit),
              style = MaterialTheme.typography.displayMedium,
              color = if (unit.isPowerOn) {
                MaterialTheme.colorScheme.onSurface
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            )
          }

          Column(horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Rounded.Thermostat,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = "Room ${formatTemperature(unit.roomTemperature, useFahrenheit)}",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Surface(
                color = if (unit.isPowerOn) {
                  accentColor.copy(alpha = 0.14f)
                } else {
                  MaterialTheme.colorScheme.surfaceVariant
                },
                shape = RoundedCornerShape(50),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = unit.operationMode.icon(),
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(14.dp),
                  )
                  Spacer(modifier = Modifier.width(5.dp))
                  Text(
                    text = unit.operationMode.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor,
                  )
                }
              }

              Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                shape = RoundedCornerShape(50),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Air,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    text = formatFanSpeedLabel(unit.fanSpeed),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }

        // Subtle footer cue to open thermostat controls
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = when {
              unit.errorMessage != null -> unit.errorMessage
              unit.hasPendingCommand -> "Syncing command with unit..."
              unit.isPowerOn -> "Running • Tap for thermostat & louvers"
              else -> "Switched off • Tap for thermostat & louvers"
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (unit.errorMessage != null) {
              MaterialTheme.colorScheme.error
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun EmptyDevicesView(onRefresh: () -> Unit) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(32.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(72.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.AcUnit,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(34.dp),
          )
        }
      }
      Text(
        text = stringResource(R.string.empty_units_title),
        style = MaterialTheme.typography.headlineMedium,
        textAlign = TextAlign.Center,
      )
      Text(
        text = stringResource(R.string.empty_units_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Button(onClick = onRefresh) {
        Icon(imageVector = Icons.Rounded.Refresh, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Refresh Units")
      }
    }
  }
}

@Composable
private fun ErrorDevicesView(
  message: String,
  onRetry: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(32.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.size(72.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.CloudOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(34.dp),
          )
        }
      }
      Text(
        text = "Couldn't reach MELCloud",
        style = MaterialTheme.typography.headlineMedium,
        textAlign = TextAlign.Center,
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Button(
        onClick = onRetry,
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
      ) {
        Icon(imageVector = Icons.Rounded.Refresh, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Try Again")
      }
    }
  }
}
