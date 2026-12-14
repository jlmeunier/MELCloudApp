package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.SecureSessionStore
import com.example.data.remote.NetworkModule
import com.example.data.remote.OkHttpMelCloudHomeService
import com.example.data.repository.MelCloudRepository
import com.example.ui.navigation.AeroRemoteApp
import com.example.ui.theme.AeroRemoteTheme
import com.example.ui.viewmodel.ClimateViewModel

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val sessionStore = SecureSessionStore(applicationContext)
    val repository = MelCloudRepository(
      homeService = OkHttpMelCloudHomeService(),
      classicApi = NetworkModule.melCloudApi,
      sessionStore = sessionStore,
    )

    setContent {
      AeroRemoteTheme {
        val climateViewModel: ClimateViewModel = viewModel(
          factory = ClimateViewModel.Factory(repository)
        )
        AeroRemoteApp(viewModel = climateViewModel)
      }
    }
  }
}
