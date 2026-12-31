package com.sebasdiamont.veyra.core.designsystem.theme

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class VeyraThemeMode {
  SYSTEM,
  LIGHT,
  DARK,
}

enum class VeyraSurfaceStyle(val label: String) {
  HAIRLINE("Borde fino"),
  TONAL("Tonal"),
  FLAT("Plano"),
}

enum class VeyraCornerStyle(val label: String) {
  SHARP("Recto"),
  BALANCED("Suave"),
  PILL("Redondo"),
}

enum class VeyraAccentPalette(val label: String) {
  PURPLE("Morado"),
  INDIGO("Índigo"),
  TEAL("Turquesa"),
  ROSE("Rosa"),
  AMBER("Ámbar");

  fun swatchColor(dark: Boolean): Color =
    when (this) {
      PURPLE -> if (dark) VeyraDarkPrimary else VeyraLightPrimary
      INDIGO -> if (dark) Color(0xFFA6B4FF) else Color(0xFF3949AB)
      TEAL -> if (dark) Color(0xFF6CDAD0) else Color(0xFF006A61)
      ROSE -> if (dark) Color(0xFFFFAEC9) else Color(0xFFAC2F61)
      AMBER -> if (dark) Color(0xFFFFC870) else Color(0xFF8C5A00)
    }
}

@Immutable
data class VeyraExtendedColors(
  val glowPrimary: Color,
  val glowSecondary: Color,
  val isDark: Boolean,
  val animationsEnabled: Boolean = true,
)

@Immutable
data class VeyraUiStyle(
  val surfaceStyle: VeyraSurfaceStyle = VeyraSurfaceStyle.HAIRLINE,
  val cornerStyle: VeyraCornerStyle = VeyraCornerStyle.BALANCED,
  val compactMode: Boolean = false,
  val amoledBlack: Boolean = false,
) {
  fun cardRadius(): Dp =
    when (cornerStyle) {
      VeyraCornerStyle.SHARP -> 10.dp
      VeyraCornerStyle.BALANCED -> 16.dp
      VeyraCornerStyle.PILL -> 22.dp
    }

  fun pillRadius(): Dp =
    when (cornerStyle) {
      VeyraCornerStyle.SHARP -> 10.dp
      VeyraCornerStyle.BALANCED -> 18.dp
      VeyraCornerStyle.PILL -> 28.dp
    }

  fun iconTileRadius(): Dp =
    when (cornerStyle) {
      VeyraCornerStyle.SHARP -> 8.dp
      VeyraCornerStyle.BALANCED -> 12.dp
      VeyraCornerStyle.PILL -> 16.dp
    }
}

private val LocalVeyraExtendedColors =
  staticCompositionLocalOf {
    VeyraExtendedColors(
      glowPrimary = VeyraDarkGlowPrimary,
      glowSecondary = VeyraDarkGlowSecondary,
      isDark = true,
      animationsEnabled = true,
    )
  }

private val LocalVeyraUiStyle = staticCompositionLocalOf { VeyraUiStyle() }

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

  val uiStyle: VeyraUiStyle
    @Composable get() = LocalVeyraUiStyle.current
}

/**
 * Root theme for Veyra. Minimalist by default with optional AMOLED pure black, surface style,
 * corner geometry, density, accent palette, UI scaling, and animation toggles.
 */
@Composable
fun VeyraTheme(
  themeMode: VeyraThemeMode = VeyraThemeMode.SYSTEM,
  accentPalette: VeyraAccentPalette = VeyraAccentPalette.PURPLE,
  amoledBlack: Boolean = false,
  surfaceStyle: VeyraSurfaceStyle = VeyraSurfaceStyle.HAIRLINE,
  cornerStyle: VeyraCornerStyle = VeyraCornerStyle.BALANCED,
  compactMode: Boolean = false,
  uiFontScale: Float = 1.0f,
  animationsEnabled: Boolean = true,
  content: @Composable () -> Unit,
) {
  val systemDark = isSystemInDarkTheme()
  val useDark =
    when (themeMode) {
      VeyraThemeMode.SYSTEM -> systemDark
      VeyraThemeMode.LIGHT -> false
      VeyraThemeMode.DARK -> true
    }

  val baseScheme =
    if (useDark) {
      if (amoledBlack) {
        VeyraDarkColorScheme.copy(
          background = VeyraAmoledBackground,
          surface = VeyraAmoledSurface,
          surfaceContainerLowest = VeyraAmoledSurfaceContainerLowest,
          surfaceContainerLow = VeyraAmoledSurfaceContainerLow,
          surfaceContainer = VeyraAmoledSurfaceContainer,
          surfaceContainerHigh = VeyraAmoledSurfaceContainerHigh,
          surfaceContainerHighest = VeyraAmoledSurfaceContainerHighest,
          outlineVariant = VeyraAmoledOutlineVariant,
        )
      } else {
        VeyraDarkColorScheme
      }
    } else {
      VeyraLightColorScheme
    }

  val colorScheme =
    androidx.compose.runtime.remember(baseScheme, accentPalette, useDark) {
      baseScheme.withAccent(accentPalette, useDark)
    }
  val extendedColors =
    androidx.compose.runtime.remember(useDark, colorScheme.primary, animationsEnabled) {
      if (useDark) {
        VeyraExtendedColors(
          glowPrimary = colorScheme.primary.copy(alpha = 0.08f),
          glowSecondary = VeyraDarkGlowSecondary,
          isDark = true,
          animationsEnabled = animationsEnabled,
        )
      } else {
        VeyraExtendedColors(
          glowPrimary = colorScheme.primary.copy(alpha = 0.06f),
          glowSecondary = VeyraLightGlowSecondary,
          isDark = false,
          animationsEnabled = animationsEnabled,
        )
      }
    }

  val uiStyle =
    androidx.compose.runtime.remember(surfaceStyle, cornerStyle, compactMode, amoledBlack, useDark) {
      VeyraUiStyle(
        surfaceStyle = surfaceStyle,
        cornerStyle = cornerStyle,
        compactMode = compactMode,
        amoledBlack = amoledBlack && useDark,
      )
    }

  val shapes =
    androidx.compose.runtime.remember(cornerStyle) {
      when (cornerStyle) {
        VeyraCornerStyle.SHARP ->
          Shapes(
            extraSmall = RoundedCornerShape(4.dp),
            small = RoundedCornerShape(6.dp),
            medium = RoundedCornerShape(10.dp),
            large = RoundedCornerShape(14.dp),
            extraLarge = RoundedCornerShape(18.dp),
          )
        VeyraCornerStyle.BALANCED -> VeyraShapes
        VeyraCornerStyle.PILL ->
          Shapes(
            extraSmall = RoundedCornerShape(10.dp),
            small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(22.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(36.dp),
          )
      }
    }

  val view = LocalView.current
  val bgArgb = colorScheme.background.toArgb()
  if (!view.isInEditMode) {
    androidx.compose.runtime.LaunchedEffect(view, useDark, bgArgb) {
      val window = (view.context as? Activity)?.window
      if (window != null) {
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.Transparent.toArgb()
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.Transparent.toArgb()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          window.isStatusBarContrastEnforced = false
          window.isNavigationBarContrastEnforced = false
        }
        window.setBackgroundDrawable(ColorDrawable(bgArgb))
        val insetsController = WindowCompat.getInsetsController(window, view)
        insetsController.isAppearanceLightStatusBars = !useDark
        insetsController.isAppearanceLightNavigationBars = !useDark
      }
    }
  }

  val baseDensity = LocalDensity.current
  val clampedScale = uiFontScale.coerceIn(0.85f, 1.3f)
  val scaledDensity =
    androidx.compose.runtime.remember(baseDensity.density, baseDensity.fontScale, clampedScale) {
      Density(
        density = baseDensity.density,
        fontScale = (baseDensity.fontScale * clampedScale),
      )
    }

  CompositionLocalProvider(
    LocalVeyraExtendedColors provides extendedColors,
    LocalVeyraUiStyle provides uiStyle,
    LocalDensity provides scaledDensity,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = VeyraTypography,
      shapes = shapes,
      content = content,
    )
  }
}

private fun ColorScheme.withAccent(accent: VeyraAccentPalette, dark: Boolean): ColorScheme =
  when (accent) {
    VeyraAccentPalette.PURPLE -> this
    VeyraAccentPalette.INDIGO ->
      if (dark) {
        copy(
          primary = Color(0xFFA6B4FF),
          onPrimary = Color(0xFF102063),
          primaryContainer = Color(0xFF283780),
          onPrimaryContainer = Color(0xFFE1E6FF),
        )
      } else {
        copy(
          primary = Color(0xFF3949AB),
          onPrimary = Color(0xFFFFFFFF),
          primaryContainer = Color(0xFFE0E5FF),
          onPrimaryContainer = Color(0xFF101D60),
        )
      }
    VeyraAccentPalette.TEAL ->
      if (dark) {
        copy(
          primary = Color(0xFF6CDAD0),
          onPrimary = Color(0xFF003732),
          primaryContainer = Color(0xFF005048),
          onPrimaryContainer = Color(0xFFB4F3EC),
        )
      } else {
        copy(
          primary = Color(0xFF006A61),
          onPrimary = Color(0xFFFFFFFF),
          primaryContainer = Color(0xFFC2F0E9),
          onPrimaryContainer = Color(0xFF00201D),
        )
      }
    VeyraAccentPalette.ROSE ->
      if (dark) {
        copy(
          primary = Color(0xFFFFAEC9),
          onPrimary = Color(0xFF561330),
          primaryContainer = Color(0xFF732B47),
          onPrimaryContainer = Color(0xFFFFDCE6),
        )
      } else {
        copy(
          primary = Color(0xFFAC2F61),
          onPrimary = Color(0xFFFFFFFF),
          primaryContainer = Color(0xFFFFDCE6),
          onPrimaryContainer = Color(0xFF3E001C),
        )
      }
    VeyraAccentPalette.AMBER ->
      if (dark) {
        copy(
          primary = Color(0xFFFFC870),
          onPrimary = Color(0xFF472C00),
          primaryContainer = Color(0xFF664200),
          onPrimaryContainer = Color(0xFFFFE5B8),
        )
      } else {
        copy(
          primary = Color(0xFF8C5A00),
          onPrimary = Color(0xFFFFFFFF),
          primaryContainer = Color(0xFFFFE7C0),
          onPrimaryContainer = Color(0xFF2D1A00),
        )
      }
  }
