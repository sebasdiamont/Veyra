package com.sebasdiamont.veyra.core.designsystem.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class VeyraThemeMode {
  SYSTEM,
  LIGHT,
  DARK,
}

@Immutable
data class VeyraExtendedColors(
  val glowPrimary: Color,
  val glowSecondary: Color,
  val isDark: Boolean,
)

private val LocalVeyraExtendedColors =
  staticCompositionLocalOf {
    VeyraExtendedColors(
      glowPrimary = VeyraDarkGlowPrimary,
      glowSecondary = VeyraDarkGlowSecondary,
      isDark = true,
    )
  }

val VeyraDarkColorScheme: ColorScheme =
  darkColorScheme(
    primary = VeyraDarkPrimary,
    onPrimary = VeyraDarkOnPrimary,
    primaryContainer = VeyraDarkPrimaryContainer,
    onPrimaryContainer = VeyraDarkOnPrimaryContainer,
    secondary = VeyraDarkSecondary,
    onSecondary = VeyraDarkOnSecondary,
    secondaryContainer = VeyraDarkSecondaryContainer,
    onSecondaryContainer = VeyraDarkOnSecondaryContainer,
    tertiary = VeyraDarkTertiary,
    onTertiary = VeyraDarkOnTertiary,
    tertiaryContainer = VeyraDarkTertiaryContainer,
    onTertiaryContainer = VeyraDarkOnTertiaryContainer,
    background = VeyraDarkBackground,
    onBackground = VeyraDarkOnBackground,
    surface = VeyraDarkSurface,
    onSurface = VeyraDarkOnSurface,
    onSurfaceVariant = VeyraDarkOnSurfaceVariant,
    surfaceContainerLowest = VeyraDarkSurfaceContainerLowest,
    surfaceContainerLow = VeyraDarkSurfaceContainerLow,
    surfaceContainer = VeyraDarkSurfaceContainer,
    surfaceContainerHigh = VeyraDarkSurfaceContainerHigh,
    surfaceContainerHighest = VeyraDarkSurfaceContainerHighest,
    outline = VeyraDarkOutline,
    outlineVariant = VeyraDarkOutlineVariant,
    error = VeyraDarkError,
    onError = VeyraDarkOnError,
  )

val VeyraLightColorScheme: ColorScheme =
  lightColorScheme(
    primary = VeyraLightPrimary,
    onPrimary = VeyraLightOnPrimary,
    primaryContainer = VeyraLightPrimaryContainer,
    onPrimaryContainer = VeyraLightOnPrimaryContainer,
    secondary = VeyraLightSecondary,
    onSecondary = VeyraLightOnSecondary,
    secondaryContainer = VeyraLightSecondaryContainer,
    onSecondaryContainer = VeyraLightOnSecondaryContainer,
    tertiary = VeyraLightTertiary,
    onTertiary = VeyraLightOnTertiary,
    tertiaryContainer = VeyraLightTertiaryContainer,
    onTertiaryContainer = VeyraLightOnTertiaryContainer,
    background = VeyraLightBackground,
    onBackground = VeyraLightOnBackground,
    surface = VeyraLightSurface,
    onSurface = VeyraLightOnSurface,
    onSurfaceVariant = VeyraLightOnSurfaceVariant,
    surfaceContainerLowest = VeyraLightSurfaceContainerLowest,
    surfaceContainerLow = VeyraLightSurfaceContainerLow,
    surfaceContainer = VeyraLightSurfaceContainer,
    surfaceContainerHigh = VeyraLightSurfaceContainerHigh,
    surfaceContainerHighest = VeyraLightSurfaceContainerHighest,
    outline = VeyraLightOutline,
    outlineVariant = VeyraLightOutlineVariant,
    error = VeyraLightError,
    onError = VeyraLightOnError,
  )

object VeyraTheme {
  val extendedColors: VeyraExtendedColors
    @Composable get() = LocalVeyraExtendedColors.current
}

/**
 * Root theme for Veyra. Intentionally uses Veyra's own curated purple palette instead of wallpaper
 * dynamic colors to preserve brand identity across devices.
 */
@Composable
fun VeyraTheme(
  themeMode: VeyraThemeMode = VeyraThemeMode.SYSTEM,
  content: @Composable () -> Unit,
) {
  val systemDark = isSystemInDarkTheme()
  val useDark =
    when (themeMode) {
      VeyraThemeMode.SYSTEM -> systemDark
      VeyraThemeMode.LIGHT -> false
      VeyraThemeMode.DARK -> true
    }

  val colorScheme = if (useDark) VeyraDarkColorScheme else VeyraLightColorScheme
  val extendedColors =
    if (useDark) {
      VeyraExtendedColors(
        glowPrimary = VeyraDarkGlowPrimary,
        glowSecondary = VeyraDarkGlowSecondary,
        isDark = true,
      )
    } else {
      VeyraExtendedColors(
        glowPrimary = VeyraLightGlowPrimary,
        glowSecondary = VeyraLightGlowSecondary,
        isDark = false,
      )
    }

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window
      if (window != null) {
        val insetsController = WindowCompat.getInsetsController(window, view)
        insetsController.isAppearanceLightStatusBars = !useDark
        insetsController.isAppearanceLightNavigationBars = !useDark
      }
    }
  }

  CompositionLocalProvider(LocalVeyraExtendedColors provides extendedColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = VeyraTypography,
      shapes = VeyraShapes,
      content = content,
    )
  }
}
