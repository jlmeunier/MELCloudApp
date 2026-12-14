package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DeviceDetailScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.viewmodel.AuthState
import com.example.ui.viewmodel.ClimateViewModel
import com.example.ui.viewmodel.DevicesUiState
import kotlinx.serialization.Serializable

@Serializable
data object DashboardRoute

@Serializable
data class DeviceDetailRoute(val deviceId: String)

@Composable
fun AeroRemoteApp(
  viewModel: ClimateViewModel,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(viewModel) {
    viewModel.events.collect { message ->
      snackbarHostState.showSnackbar(message)
    }
  }

  when (val auth = uiState.authState) {
    AuthState.Checking -> {
      Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator()
      }
    }

    AuthState.SignedOut -> {
      LoginScreen(
        selectedPlatform = uiState.selectedPlatform,
        email = uiState.emailInput,
        isSigningIn = uiState.isSigningIn,
        errorMessage = uiState.loginError,
        onPlatformChange = viewModel::onPlatformChanged,
        onEmailChange = viewModel::onEmailChanged,
        onSignIn = viewModel::signIn,
        modifier = modifier,
      )
    }

    is AuthState.SignedIn -> {
      val navController = rememberNavController()
      NavHost(
        navController = navController,
        startDestination = DashboardRoute,
        modifier = modifier.fillMaxSize(),
      ) {
        composable<DashboardRoute> {
          DashboardScreen(
            session = auth.session,
            devicesState = uiState.devicesState,
            isRefreshing = uiState.isRefreshing,
            isBulkUpdating = uiState.isBulkUpdating,
            updatingDeviceIds = uiState.updatingDeviceIds,
            snackbarHostState = snackbarHostState,
            onRefresh = viewModel::refreshDevices,
            onTogglePower = viewModel::togglePower,
            onAllUnitsPower = viewModel::setAllUnitsPower,
            onOpenUnitDetail = { deviceId ->
              navController.navigate(DeviceDetailRoute(deviceId))
            },
            onSignOut = viewModel::signOut,
          )
        }

        composable<DeviceDetailRoute> { backStackEntry ->
          val route = backStackEntry.toRoute<DeviceDetailRoute>()
          val units = (uiState.devicesState as? DevicesUiState.Success)?.units.orEmpty()
          val unit = units.firstOrNull { it.deviceId == route.deviceId }

          DeviceDetailScreen(
            unit = unit,
            useFahrenheit = auth.session.useFahrenheit,
            isUpdating = route.deviceId in uiState.updatingDeviceIds,
            snackbarHostState = snackbarHostState,
            onBack = { navController.popBackStack() },
            onRefresh = { viewModel.refreshSingleUnit(route.deviceId) },
            onTogglePower = { viewModel.togglePower(route.deviceId) },
            onAdjustTemperature = { delta -> viewModel.adjustTemperature(route.deviceId, delta) },
            onSelectMode = { mode -> viewModel.setOperationMode(route.deviceId, mode) },
            onSelectFanSpeed = { speed -> viewModel.setFanSpeed(route.deviceId, speed) },
            onSelectVaneVertical = { vane -> viewModel.setVaneVertical(route.deviceId, vane) },
            onSelectVaneHorizontal = { vane -> viewModel.setVaneHorizontal(route.deviceId, vane) },
          )
        }
      }
    }
  }
}
