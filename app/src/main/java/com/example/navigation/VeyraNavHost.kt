package com.example.navigation

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraThemeMode
import com.sebasdiamont.veyra.core.engine.BrowserTabId
import com.sebasdiamont.veyra.feature.home.ArchitectureScreen
import com.sebasdiamont.veyra.feature.home.BrowserScreen
import com.sebasdiamont.veyra.feature.home.BrowserUiState
import com.sebasdiamont.veyra.feature.home.HomeScreen
import com.sebasdiamont.veyra.feature.home.HomeUiState
import kotlinx.serialization.Serializable
import org.mozilla.geckoview.GeckoSession

@Serializable data object HomeRoute

@Serializable data object ArchitectureRoute

@Serializable data object BrowserRoute

@Composable
fun VeyraNavHost(
  uiState: HomeUiState,
  browserUiState: BrowserUiState,
  themeMode: VeyraThemeMode,
  onSelectThemeMode: (VeyraThemeMode) -> Unit,
  onCycleThemeMode: () -> Unit,
  resolveGeckoSession: (BrowserTabId?) -> GeckoSession?,
  onEnsureActiveTab: () -> Unit,
  onSubmitBrowserInput: (String) -> Boolean,
  onBrowserGoBack: () -> Unit,
  onBrowserGoForward: () -> Unit,
  onBrowserReloadOrStop: () -> Unit,
  onBrowserRetryCurrentTab: () -> Unit,
  onNewTab: () -> Unit,
  onSelectTab: (BrowserTabId) -> Unit,
  onCloseTab: (BrowserTabId) -> Unit,
  onToggleBookmarkCurrentPage: () -> Unit,
  onOpenBookmark: (BookmarkEntity) -> Unit,
  onDeleteBookmark: (Long) -> Unit,
  onDismissBrowserInputError: () -> Unit,
  onDismissBrowserNotice: () -> Unit,
  onSignInWithGoogle: (Context) -> Unit = {},
  onSignOut: () -> Unit = {},
  onRequestSync: () -> Unit = {},
  onConfirmClaimUnownedData: () -> Unit = {},
  onDeclineClaimUnownedData: () -> Unit = {},
  onReopenClaimPrompt: () -> Unit = {},
  onDismissAuthError: () -> Unit = {},
  onDismissAuthNotice: () -> Unit = {},
  contentPadding: PaddingValues = PaddingValues(0.dp),
  modifier: Modifier = Modifier,
  navController: NavHostController = rememberNavController(),
) {
  val navigateToBrowser = {
    navController.navigate(BrowserRoute) {
      launchSingleTop = true
    }
  }

  NavHost(
    navController = navController,
    startDestination = HomeRoute,
    modifier = modifier,
    enterTransition = {
      fadeIn(tween(220)) + slideInHorizontally(tween(240)) { it / 12 }
    },
    exitTransition = { fadeOut(tween(180)) },
    popEnterTransition = { fadeIn(tween(200)) },
    popExitTransition = {
      fadeOut(tween(180)) + slideOutHorizontally(tween(220)) { it / 12 }
    },
  ) {
    composable<HomeRoute> {
      HomeScreen(
        uiState = uiState,
        themeMode = themeMode,
        onCycleThemeMode = onCycleThemeMode,
        onOpenArchitecture = { navController.navigate(ArchitectureRoute) },
        onSignInWithGoogle = onSignInWithGoogle,
        onSignOut = onSignOut,
        onRequestSync = onRequestSync,
        onConfirmClaimUnownedData = onConfirmClaimUnownedData,
        onDeclineClaimUnownedData = onDeclineClaimUnownedData,
        onReopenClaimPrompt = onReopenClaimPrompt,
        onDismissAuthError = onDismissAuthError,
        onDismissAuthNotice = onDismissAuthNotice,
        openTabCount = browserUiState.tabCount,
        onSubmitBrowserInput = { input ->
          val accepted = onSubmitBrowserInput(input)
          if (accepted) {
            navigateToBrowser()
          }
          accepted
        },
        onOpenBrowser = {
          onEnsureActiveTab()
          navigateToBrowser()
        },
        modifier = Modifier.fillMaxSize().padding(contentPadding),
      )
    }

    composable<BrowserRoute> {
      BackHandler(enabled = browserUiState.activeTab?.canGoBack == true) {
        onBrowserGoBack()
      }

      BrowserScreen(
        uiState = browserUiState,
        resolveGeckoSession = resolveGeckoSession,
        onEnsureActiveTab = onEnsureActiveTab,
        onSubmitInput = onSubmitBrowserInput,
        onGoBack = onBrowserGoBack,
        onGoForward = onBrowserGoForward,
        onReloadOrStop = onBrowserReloadOrStop,
        onRetryCurrentTab = onBrowserRetryCurrentTab,
        onNewTab = onNewTab,
        onSelectTab = onSelectTab,
        onCloseTab = onCloseTab,
        onToggleBookmarkCurrentPage = onToggleBookmarkCurrentPage,
        onOpenBookmark = onOpenBookmark,
        onDeleteBookmark = onDeleteBookmark,
        onNavigateHome = {
          navController.popBackStack(HomeRoute, inclusive = false)
        },
        onDismissInputError = onDismissBrowserInputError,
        onDismissNotice = onDismissBrowserNotice,
        modifier = Modifier.fillMaxSize(),
      )
    }

    composable<ArchitectureRoute> {
      ArchitectureScreen(
        uiState = uiState,
        themeMode = themeMode,
        onSelectThemeMode = onSelectThemeMode,
        onNavigateBack = { navController.popBackStack() },
        modifier = Modifier.fillMaxSize().padding(contentPadding),
      )
    }
  }
}
