package com.sebasdiamont.veyra.feature.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sebasdiamont.veyra.core.data.preferences.BrowserPreferences
import com.sebasdiamont.veyra.core.data.preferences.LinkOpenBehavior
import com.sebasdiamont.veyra.core.data.preferences.StartupBehavior
import com.sebasdiamont.veyra.core.data.preferences.ToolbarLayoutEditor
import com.sebasdiamont.veyra.core.data.preferences.ToolbarLayoutMode
import com.sebasdiamont.veyra.core.designsystem.component.VeyraAmbientBackground
import com.sebasdiamont.veyra.core.designsystem.component.VeyraSectionHeader
import com.sebasdiamont.veyra.core.designsystem.component.veyraMinimalSurface
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraAccentPalette
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraCornerStyle
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraSurfaceStyle
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraThemeMode
import com.sebasdiamont.veyra.core.engine.SearchEngineConfig
import com.sebasdiamont.veyra.core.engine.TranslationLanguageOption
import kotlinx.coroutines.delay

@Composable
fun SettingsScreen(
  preferences: BrowserPreferences,
  translationLanguages: List<TranslationLanguageOption>,
  extensionCount: Int = 0,
  onUpdatePreferences: ((BrowserPreferences) -> BrowserPreferences) -> Unit,
  onToggleUltraOptimization: (Boolean) -> Unit = { enabled ->
    onUpdatePreferences { it.withUltraOptimization(enabled) }
  },
  onPickWallpaper: (Uri) -> Unit = {},
  onClearWallpaper: () -> Unit = {},
  onOpenExtensions: () -> Unit = {},
  onOpenAccount: () -> Unit = {},
  onOpenPrivacy: () -> Unit,
  onNavigateBack: () -> Unit,
  contentPadding: PaddingValues = PaddingValues(0.dp),
  modifier: Modifier = Modifier,
) {
  var customSearchDraft by remember(preferences.customSearchTemplate) {
    mutableStateOf(preferences.customSearchTemplate)
  }
  var homePageDraft by remember(preferences.homePageUrl) {
    mutableStateOf(preferences.homePageUrl)
  }
  var fontScaleDraft by remember(preferences.uiFontScale) {
    mutableFloatStateOf(preferences.uiFontScale)
  }
  var wallpaperDimDraft by remember(preferences.homeWallpaperDim) {
    mutableFloatStateOf(preferences.homeWallpaperDim)
  }
  var ultraDraft by remember(preferences.ultraOptimizationEnabled) {
    mutableStateOf(preferences.ultraOptimizationEnabled)
  }

  val wallpaperPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) onPickWallpaper(uri)
    }

  LaunchedEffect(customSearchDraft) {
    val trimmed = customSearchDraft.trim()
    if (trimmed == preferences.customSearchTemplate) return@LaunchedEffect
    if (trimmed.contains(SearchEngineConfig.QUERY_PLACEHOLDER) &&
      (trimmed.startsWith("https://") || trimmed.startsWith("http://"))
    ) {
      delay(400L)
      onUpdatePreferences { prefs -> prefs.copy(customSearchTemplate = trimmed) }
    }
  }

  LaunchedEffect(homePageDraft) {
    val trimmed = homePageDraft.trim()
    if (trimmed == preferences.homePageUrl) return@LaunchedEffect
    delay(400L)
    onUpdatePreferences { prefs -> prefs.copy(homePageUrl = trimmed) }
  }

  val isDark = VeyraTheme.extendedColors.isDark

  VeyraAmbientBackground(modifier = modifier) {
    Box(modifier = Modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.TopCenter) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        item(key = "header") {
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Surface(
              shape = CircleShape,
              color = Color.Transparent,
              modifier =
                Modifier.size(48.dp)
                  .veyraMinimalSurface(cornerRadius = 24.dp),
            ) {
              IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("settings_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
              }
            }
            Text(
              "Ajustes y personalización",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }

        // 0. Ultra Optimization Mode
        item(key = "ultra_optimization") {
          SettingsSectionCard(
            title = "Rendimiento extremo",
            icon = Icons.Outlined.Bolt,
            tint = MaterialTheme.colorScheme.primary,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(
                  text = "Ultra optimización",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Medium,
                )
                Text(
                  text =
                    "Desactiva animaciones, sugerencias, miniaturas, fondo de inicio y extras visuales para máxima fluidez. Al desactivarlo restaura tu configuración exacta.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = ultraDraft,
                onCheckedChange = { enabled ->
                  ultraDraft = enabled
                  onToggleUltraOptimization(enabled)
                },
                modifier = Modifier.testTag("settings_ultra_optimization_switch"),
              )
            }
            if (ultraDraft) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth().testTag("settings_ultra_active_banner"),
              ) {
                Text(
                  text = "Modo ultra optimizado activo: solo funciones esenciales para navegación instantánea.",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
              }
            }
          }
        }

        item(key = "appearance") {

          // 1. Minimalist Appearance & OLED customization
          SettingsSectionCard(
            title = "Apariencia y minimalismo",
            icon = Icons.Outlined.Palette,
            tint = MaterialTheme.colorScheme.primary,
          ) {
            Text("Tema", style = MaterialTheme.typography.labelLarge)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(
                VeyraThemeMode.SYSTEM to "Sistema",
                VeyraThemeMode.LIGHT to "Claro",
                VeyraThemeMode.DARK to "Oscuro",
              ).forEach { (mode, label) ->
                FilterChip(
                  selected = preferences.themeModeKey == mode.name,
                  onClick = { onUpdatePreferences { it.copy(themeModeKey = mode.name) } },
                  label = { Text(label) },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
            }

            SettingsSwitchRow("Negro AMOLED puro (en tema oscuro)", preferences.amoledBlack) { v ->
              onUpdatePreferences { it.copy(amoledBlack = v) }
            }

            Text("Color de acento", style = MaterialTheme.typography.labelLarge)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              VeyraAccentPalette.entries.forEach { palette ->
                val swatch = palette.swatchColor(isDark)
                val isSelected = preferences.accentColorKey == palette.name
                FilterChip(
                  selected = isSelected,
                  onClick = { onUpdatePreferences { it.copy(accentColorKey = palette.name) } },
                  leadingIcon = {
                    Box(
                      modifier =
                        Modifier.size(16.dp)
                          .clip(CircleShape)
                          .background(swatch)
                          .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color =
                              if (isSelected) MaterialTheme.colorScheme.onSurface
                              else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape,
                          ),
                    )
                  },
                  label = { Text(palette.label) },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("accent_chip_${palette.name}"),
                )
              }
            }

            Text("Estilo de superficie", style = MaterialTheme.typography.labelLarge)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              VeyraSurfaceStyle.entries.forEach { style ->
                FilterChip(
                  selected = preferences.surfaceStyleKey == style.name,
                  onClick = { onUpdatePreferences { it.copy(surfaceStyleKey = style.name) } },
                  label = { Text(style.label) },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
            }

            Text("Bordes", style = MaterialTheme.typography.labelLarge)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              VeyraCornerStyle.entries.forEach { corner ->
                FilterChip(
                  selected = preferences.cornerStyleKey == corner.name,
                  onClick = { onUpdatePreferences { it.copy(cornerStyleKey = corner.name) } },
                  label = { Text(corner.label) },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
            }

            HorizontalDivider()
            SettingsSwitchRow("Modo compacto", preferences.compactMode) { v ->
              onUpdatePreferences { it.copy(compactMode = v) }
            }
            SettingsSwitchRow("Animaciones de interfaz", preferences.animationsEnabled) { v ->
              onUpdatePreferences { it.copy(animationsEnabled = v) }
            }

            Column {
              Text(
                text = "Tamaño del texto de la interfaz: ${(fontScaleDraft * 100).toInt()}%",
                style = MaterialTheme.typography.bodyMedium,
              )
              Slider(
                value = fontScaleDraft,
                onValueChange = { fontScaleDraft = it },
                onValueChangeFinished = {
                  val committed = fontScaleDraft
                  if (committed != preferences.uiFontScale) {
                    onUpdatePreferences { it.copy(uiFontScale = committed) }
                  }
                },
                valueRange = 0.85f..1.25f,
                steps = 7,
              )
            }
          }
        }

        // 2. Toolbar Layout, Chrome Gestures & Tabs Customization
        item(key = "toolbar_and_tabs") {
          SettingsSectionCard(
            title = "Barras, gestos y pestañas",
            icon = Icons.Outlined.ViewAgenda,
            tint = MaterialTheme.colorScheme.secondary,
          ) {
            Text("Preajuste de barra", style = MaterialTheme.typography.labelLarge)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ToolbarLayoutMode.entries.forEach { mode ->
                FilterChip(
                  selected = preferences.toolbarLayout == mode,
                  onClick = {
                    onUpdatePreferences { ToolbarLayoutEditor.applyLayoutPreset(it, mode) }
                  },
                  label = { Text(mode.label) },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("toolbar_layout_${mode.name}"),
                )
              }
            }

            HorizontalDivider()
            SettingsSwitchRow("Deslizar buscador izq/der para cambiar pestaña", preferences.omniboxSwipeSwitchTabs) { v ->
              onUpdatePreferences { it.copy(omniboxSwipeSwitchTabs = v) }
            }
            SettingsSwitchRow("Deslizar buscador abajo para abrir pestañas", preferences.omniboxSwipeDownOpensTabs) { v ->
              onUpdatePreferences { it.copy(omniboxSwipeDownOpensTabs = v) }
            }
            SettingsSwitchRow("Deslizar barra inferior para cambiar pestaña", preferences.swipeBottomBarSwitchTabs) { v ->
              onUpdatePreferences { it.copy(swipeBottomBarSwitchTabs = v) }
            }
            SettingsSwitchRow("Auto-ocultar barra inferior al leer", preferences.autoHideToolbar) { v ->
              onUpdatePreferences { it.copy(autoHideToolbar = v) }
            }

            HorizontalDivider()
            Text("Vista de pestañas", style = MaterialTheme.typography.labelLarge)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(2 to "2 columnas", 3 to "3 columnas").forEach { (cols, label) ->
                FilterChip(
                  selected = preferences.tabGridColumns == cols,
                  onClick = { onUpdatePreferences { it.copy(tabGridColumns = cols) } },
                  label = { Text(label) },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
            }
            SettingsSwitchRow("Buscador en vista de pestañas", preferences.showTabSearchBar) { v ->
              onUpdatePreferences { it.copy(showTabSearchBar = v) }
            }
            SettingsSwitchRow("Controles abajo en vista de pestañas", preferences.tabSwitcherControlsBottom) { v ->
              onUpdatePreferences { it.copy(tabSwitcherControlsBottom = v) }
            }

            HorizontalDivider()
            SettingsSwitchRow("Botón Inicio en barra superior", preferences.showBarHomeButton) { v ->
              onUpdatePreferences {
                ToolbarLayoutEditor.applyLayoutPreset(it.copy(showBarHomeButton = v), it.toolbarLayout)
              }
            }
            SettingsSwitchRow("Botón Adelante en barra inferior", preferences.showBarForwardButton) { v ->
              onUpdatePreferences {
                ToolbarLayoutEditor.applyLayoutPreset(it.copy(showBarForwardButton = v), it.toolbarLayout)
              }
            }
            SettingsSwitchRow("Botón Marcadores en barra inferior", preferences.showBarBookmarksButton) { v ->
              onUpdatePreferences {
                ToolbarLayoutEditor.applyLayoutPreset(it.copy(showBarBookmarksButton = v), it.toolbarLayout)
              }
            }
            SettingsSwitchRow("Botón rápido Extensiones en barra", preferences.showBarExtensionsButton) { v ->
              onUpdatePreferences {
                ToolbarLayoutEditor.applyLayoutPreset(it.copy(showBarExtensionsButton = v), it.toolbarLayout)
              }
            }

            OutlinedButton(
              onClick = { onUpdatePreferences { ToolbarLayoutEditor.resetToFactory(it) } },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_reset_toolbar_button"),
            ) {
              Text("Restablecer barras y menú de fábrica")
            }
          }
        }

        // 3. Start Page Modules & Custom Wallpaper
        item(key = "home_and_wallpaper") {
          SettingsSectionCard(
            title = "Pantalla de inicio y fondo",
            icon = Icons.Outlined.Home,
            tint = MaterialTheme.colorScheme.tertiary,
          ) {
            SettingsSwitchRow("Mostrar logo de Veyra", preferences.showHomeBrandMark) { v ->
              onUpdatePreferences { it.copy(showHomeBrandMark = v) }
            }
            SettingsSwitchRow("Mostrar accesos rápidos", preferences.showHomeQuickActions) { v ->
              onUpdatePreferences { it.copy(showHomeQuickActions = v) }
            }
            SettingsSwitchRow("Mostrar favoritos guardados", preferences.showHomeFavorites) { v ->
              onUpdatePreferences { it.copy(showHomeFavorites = v) }
            }
            HorizontalDivider()
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilledTonalButton(
                onClick = {
                  wallpaperPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                  )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_pick_wallpaper_button"),
              ) {
                Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("Elegir fondo")
              }
              if (preferences.homeWallpaperPath.isNotBlank()) {
                OutlinedButton(
                  onClick = onClearWallpaper,
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("settings_clear_wallpaper_button"),
                ) {
                  Text("Quitar")
                }
              }
            }
            if (preferences.homeWallpaperPath.isNotBlank()) {
              Column {
                Text(
                  text = "Oscurecimiento del fondo: ${(wallpaperDimDraft * 100).toInt()}%",
                  style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                  value = wallpaperDimDraft,
                  onValueChange = { wallpaperDimDraft = it },
                  onValueChangeFinished = {
                    val committed = wallpaperDimDraft
                    if (committed != preferences.homeWallpaperDim) {
                      onUpdatePreferences { it.copy(homeWallpaperDim = committed) }
                    }
                  },
                  valueRange = 0f..0.85f,
                )
              }
            }
          }
        }

        // 4. Extensions Shortcut
        item(key = "extensions") {
          SettingsSectionCard(
            title = "Extensiones (.xpi)",
            icon = Icons.Outlined.Extension,
            tint = MaterialTheme.colorScheme.primary,
          ) {
            Text(
              text =
                if (extensionCount == 0) "Instala complementos reales en GeckoView (uBlock Origin, Dark Reader, archivos .xpi locales o URL)."
                else "$extensionCount extensiones instaladas en el motor GeckoView.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
              onClick = onOpenExtensions,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_open_extensions_button"),
            ) {
              Icon(Icons.Outlined.Extension, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.size(8.dp))
              Text("Gestionar extensiones")
            }
          }
        }

        // 5. Search Engine
        item(key = "search_engine") {
          SettingsSectionCard(
            title = "Motor de búsqueda",
            icon = Icons.Outlined.Search,
            tint = MaterialTheme.colorScheme.primary,
          ) {
            val engineOptions =
              listOf(
                "GOOGLE" to "Google",
                "DUCK_DUCK_GO" to "DuckDuckGo",
                "BING" to "Bing",
                "ECOSIA" to "Ecosia",
                "CUSTOM" to "Personalizado",
              )
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              engineOptions.forEach { (key, label) ->
                FilterChip(
                  selected = preferences.searchEngineKey == key,
                  onClick = { onUpdatePreferences { it.copy(searchEngineKey = key) } },
                  label = { Text(label) },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("engine_chip_$key"),
                )
              }
            }
            if (preferences.searchEngineKey == "CUSTOM") {
              OutlinedTextField(
                value = customSearchDraft,
                onValueChange = { customSearchDraft = it },
                label = { Text("Plantilla URL (usa {query})") },
                placeholder = { Text("https://ejemplo.com/search?q={query}") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }

        // 6. Navigation & Startup
        item(key = "navigation_startup") {
          SettingsSectionCard(
            title = "Inicio y navegación",
            icon = Icons.Outlined.Public,
            tint = MaterialTheme.colorScheme.tertiary,
          ) {
            OutlinedTextField(
              value = homePageDraft,
              onValueChange = { homePageDraft = it },
              label = { Text("Página de inicio (opcional)") },
              placeholder = { Text("https://...") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Text("Al iniciar Veyra", style = MaterialTheme.typography.labelLarge)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              StartupBehavior.entries.forEach { behavior ->
                FilterChip(
                  selected = preferences.startupBehavior == behavior,
                  onClick = {
                    onUpdatePreferences {
                      it.copy(
                        startupBehavior = behavior,
                        restoreTabsOnStart = behavior == StartupBehavior.RESTORE_SESSION,
                      )
                    }
                  },
                  label = { Text(behavior.label) },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
            }
            Text("Enlaces externos", style = MaterialTheme.typography.labelLarge)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              LinkOpenBehavior.entries.forEach { mode ->
                FilterChip(
                  selected = preferences.linkOpenBehavior == mode,
                  onClick = { onUpdatePreferences { it.copy(linkOpenBehavior = mode) } },
                  label = { Text(mode.label) },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
            }
            HorizontalDivider()
            SettingsSwitchRow("Sugerencias de búsqueda", preferences.searchSuggestionsEnabled) { v ->
              onUpdatePreferences { it.copy(searchSuggestionsEnabled = v) }
            }
            SettingsSwitchRow("Sugerencias del historial", preferences.historySuggestionsEnabled) { v ->
              onUpdatePreferences { it.copy(historySuggestionsEnabled = v) }
            }
            SettingsSwitchRow("Abrir enlaces externos en Veyra", preferences.openExternalLinksInVeyra) { v ->
              onUpdatePreferences { it.copy(openExternalLinksInVeyra = v) }
            }
            SettingsSwitchRow("Avisar descargas duplicadas", preferences.warnDuplicateDownloads) { v ->
              onUpdatePreferences { it.copy(warnDuplicateDownloads = v) }
            }
          }
        }

        // 7. Translation default
        item(key = "translation") {
          SettingsSectionCard(
            title = "Idioma de traducción predeterminado",
            icon = Icons.Outlined.Translate,
            tint = MaterialTheme.colorScheme.secondary,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              translationLanguages.take(10).forEach { lang ->
                FilterChip(
                  selected = preferences.translationTargetLang == lang.code,
                  onClick = { onUpdatePreferences { it.copy(translationTargetLang = lang.code) } },
                  label = { Text(lang.displayName) },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
            }
          }
        }

        // 8. Account & Privacy shortcuts
        item(key = "account_and_privacy") {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
              onClick = onOpenAccount,
              shape = RoundedCornerShape(18.dp),
              modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("settings_open_account_button"),
            ) {
              Icon(Icons.Outlined.AccountCircle, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.size(8.dp))
              Text("Cuenta y sincronización")
            }

            OutlinedButton(
              onClick = onOpenPrivacy,
              shape = RoundedCornerShape(18.dp),
              modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("settings_open_privacy_button"),
            ) {
              Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.size(8.dp))
              Text("Abrir Privacidad y seguridad")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SettingsSectionCard(
  title: String,
  icon: ImageVector,
  tint: Color,
  content: @Composable () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth().veyraMinimalSurface(),
    shape = RoundedCornerShape(VeyraTheme.uiStyle.cardRadius()),
    color = Color.Transparent,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      VeyraSectionHeader(icon = icon, title = title, tint = tint)
      content()
    }
  }
}

@Composable
private fun SettingsSwitchRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
