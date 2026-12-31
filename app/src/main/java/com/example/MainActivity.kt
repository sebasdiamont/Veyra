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
import com.sebasdiamont.veyra.feature.home.BrowserViewModel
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
      val browserViewModel: BrowserViewModel =
        viewModel(
          factory =
            BrowserViewModel.Factory(
              sessionManager = container.browserSessionManager,
              localBrowserRepository = container.localBrowserRepository,
              authSessionProvider = container.authSessionProvider,
            )
        )
      val uiState by homeViewModel.uiState.collectAsStateWithLifecycle()
      val browserUiState by browserViewModel.uiState.collectAsStateWithLifecycle()

      VeyraTheme(themeMode = themeMode) {
        Scaffold(
          modifier = Modifier.fillMaxSize(),
          containerColor = Color.Transparent,
        ) { innerPadding ->
          VeyraNavHost(
            uiState = uiState,
            browserUiState = browserUiState,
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
            resolveGeckoSession = browserViewModel::getGeckoSessionOrNull,
            onEnsureActiveTab = browserViewModel::ensureActiveTab,
            onSubmitBrowserInput = browserViewModel::submitInput,
            onBrowserGoBack = browserViewModel::goBack,
            onBrowserGoForward = browserViewModel::goForward,
            onBrowserReloadOrStop = browserViewModel::reloadOrStop,
            onBrowserRetryCurrentTab = browserViewModel::reload,
            onNewTab = { browserViewModel.openNewTab() },
            onSelectTab = browserViewModel::selectTab,
            onCloseTab = browserViewModel::closeTab,
            onToggleBookmarkCurrentPage = browserViewModel::toggleBookmarkForCurrentPage,
            onOpenBookmark = browserViewModel::openBookmark,
            onDeleteBookmark = browserViewModel::deleteBookmark,
            onDismissBrowserInputError = browserViewModel::dismissInputError,
            onDismissBrowserNotice = browserViewModel::dismissNotice,
            onSignInWithGoogle = homeViewModel::signInWithGoogle,
            onSignOut = homeViewModel::signOut,
            onRequestSync = homeViewModel::requestSync,
            onConfirmClaimUnownedData = homeViewModel::confirmClaimUnownedData,
            onDeclineClaimUnownedData = homeViewModel::declineClaimUnownedData,
            onReopenClaimPrompt = homeViewModel::reopenClaimPrompt,
            onDismissAuthError = homeViewModel::dismissAuthError,
            onDismissAuthNotice = homeViewModel::dismissAuthNotice,
            contentPadding = innerPadding,
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
    }
  }
}
