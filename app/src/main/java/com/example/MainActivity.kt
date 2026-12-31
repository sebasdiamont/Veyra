package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.navigation.VeyraNavHost
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraThemeMode
import com.sebasdiamont.veyra.feature.home.HomeViewModel

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val container = (application as VeyraApplication).container

    setContent {
      var themeMode by rememberSaveable { mutableStateOf(VeyraThemeMode.SYSTEM) }
      val homeViewModel: HomeViewModel =
        viewModel(
          factory =
            HomeViewModel.Factory(
              geckoRuntimeProvider = container.geckoRuntimeProvider,
              localBrowserRepository = container.localBrowserRepository,
              authSessionProvider = container.authSessionProvider,
              cloudSyncGateway = container.cloudSyncGateway,
              appVersionName = BuildConfig.VERSION_NAME,
              applicationId = BuildConfig.APPLICATION_ID,
              connectivityMonitor = container.connectivityMonitor,
            )
        )
      val uiState by homeViewModel.uiState.collectAsStateWithLifecycle()

      VeyraTheme(themeMode = themeMode) {
        Scaffold(
          modifier = Modifier.fillMaxSize(),
          containerColor = Color.Transparent,
        ) { innerPadding ->
          VeyraNavHost(
            uiState = uiState,
            themeMode = themeMode,
            onSelectThemeMode = { themeMode = it },
            onCycleThemeMode = {
              themeMode =
                when (themeMode) {
                  VeyraThemeMode.SYSTEM -> VeyraThemeMode.DARK
                  VeyraThemeMode.DARK -> VeyraThemeMode.LIGHT
                  VeyraThemeMode.LIGHT -> VeyraThemeMode.SYSTEM
                }
            },
            onSignInWithGoogle = homeViewModel::signInWithGoogle,
            onSignOut = homeViewModel::signOut,
            onRequestSync = homeViewModel::requestSync,
            onConfirmClaimUnownedData = homeViewModel::confirmClaimUnownedData,
            onDeclineClaimUnownedData = homeViewModel::declineClaimUnownedData,
            onReopenClaimPrompt = homeViewModel::reopenClaimPrompt,
            onDismissAuthError = homeViewModel::dismissAuthError,
            onDismissAuthNotice = homeViewModel::dismissAuthNotice,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
          )
        }
      }
    }
  }
}
