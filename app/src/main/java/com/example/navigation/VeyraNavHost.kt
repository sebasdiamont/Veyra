package com.example.navigation

import android.content.Context
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraThemeMode
import com.sebasdiamont.veyra.feature.home.ArchitectureScreen
import com.sebasdiamont.veyra.feature.home.HomeScreen
import com.sebasdiamont.veyra.feature.home.HomeUiState
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute

@Serializable data object ArchitectureRoute

@Composable
fun VeyraNavHost(
  uiState: HomeUiState,
  themeMode: VeyraThemeMode,
  onSelectThemeMode: (VeyraThemeMode) -> Unit,
  onCycleThemeMode: () -> Unit,
  onSignInWithGoogle: (Context) -> Unit = {},
  onSignOut: () -> Unit = {},
  onRequestSync: () -> Unit = {},
  onConfirmClaimUnownedData: () -> Unit = {},
  onDeclineClaimUnownedData: () -> Unit = {},
  onReopenClaimPrompt: () -> Unit = {},
  onDismissAuthError: () -> Unit = {},
  onDismissAuthNotice: () -> Unit = {},
  modifier: Modifier = Modifier,
  navController: NavHostController = rememberNavController(),
) {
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
      )
    }

    composable<ArchitectureRoute> {
      ArchitectureScreen(
        uiState = uiState,
        themeMode = themeMode,
        onSelectThemeMode = onSelectThemeMode,
        onNavigateBack = { navController.popBackStack() },
      )
    }
  }
}
