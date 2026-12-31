package com.sebasdiamont.veyra.core.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.veyraPrefsDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "veyra_browser_prefs")

enum class StartupBehavior(val label: String) {
  NEW_TAB("Abrir pestaña nueva"),
  RESTORE_SESSION("Restaurar última sesión"),
}

enum class LinkOpenBehavior(val label: String) {
  CURRENT_TAB("Misma pestaña"),
  NEW_TAB("Pestaña nueva"),
}

enum class ReaderThemeMode(val label: String) {
  LIGHT("Claro"),
  DARK("Oscuro"),
  SEPIA("Sepia"),
}

enum class DefaultPermissionPolicy(val label: String) {
  ASK("Preguntar"),
  BLOCK("Bloquear"),
}

enum class ToolbarLayoutMode(val label: String) {
  TOP_AND_BOTTOM("Arriba y abajo"),
  BOTTOM_UNIFIED("Unificada abajo"),
  TOP_ONLY("Solo arriba"),
}

data class BrowserPreferences(
  val searchEngineKey: String = "GOOGLE",
  val customSearchTemplate: String = "",
  val homePageUrl: String = "",
  val startupBehavior: StartupBehavior = StartupBehavior.RESTORE_SESSION,
  val restoreTabsOnStart: Boolean = true,
  val searchSuggestionsEnabled: Boolean = true,
  val historySuggestionsEnabled: Boolean = true,
  val linkOpenBehavior: LinkOpenBehavior = LinkOpenBehavior.CURRENT_TAB,
  val openExternalLinksInVeyra: Boolean = true,
  val warnDuplicateDownloads: Boolean = true,
  val trackingProtectionMode: String = "STANDARD",
  val blockPopups: Boolean = true,
  val defaultCameraPolicy: DefaultPermissionPolicy = DefaultPermissionPolicy.ASK,
  val defaultMicPolicy: DefaultPermissionPolicy = DefaultPermissionPolicy.ASK,
  val defaultLocationPolicy: DefaultPermissionPolicy = DefaultPermissionPolicy.ASK,
  val defaultNotificationPolicy: DefaultPermissionPolicy = DefaultPermissionPolicy.ASK,
  val themeModeKey: String = "SYSTEM",
  val accentColorKey: String = "PURPLE",
  val amoledBlack: Boolean = false,
  val surfaceStyleKey: String = "HAIRLINE",
  val cornerStyleKey: String = "BALANCED",
  val compactMode: Boolean = false,
  val toolbarLayout: ToolbarLayoutMode = ToolbarLayoutMode.TOP_AND_BOTTOM,
  val autoHideToolbar: Boolean = false,
  val swipeBottomBarSwitchTabs: Boolean = true,
  val showBarHomeButton: Boolean = true,
  val showBarForwardButton: Boolean = true,
  val showBarBookmarksButton: Boolean = true,
  val showBarExtensionsButton: Boolean = true,
  val showHomeBrandMark: Boolean = true,
  val showHomeQuickActions: Boolean = true,
  val showHomeFavorites: Boolean = true,
  val homeWallpaperPath: String = "",
  val homeWallpaperDim: Float = 0.45f,
  val extensionsDeveloperMode: Boolean = false,
  val animationsEnabled: Boolean = true,
  val uiFontScale: Float = 1.0f,
  val readerFontSizeSp: Int = 18,
  val readerWidthDp: Int = 620,
  val readerTheme: ReaderThemeMode = ReaderThemeMode.DARK,
  val translationTargetLang: String = "es",
)

interface BrowserPreferencesStore {
  val preferences: Flow<BrowserPreferences>

  suspend fun update(transform: (BrowserPreferences) -> BrowserPreferences)
}

/** Real DataStore-backed preferences repository for Veyra settings and UI customization. */
class DataStoreBrowserPreferencesStore(
  private val dataStore: DataStore<Preferences>,
) : BrowserPreferencesStore {

  constructor(context: Context) : this(context.applicationContext.veyraPrefsDataStore)

  override val preferences: Flow<BrowserPreferences> =
    dataStore.data
      .catch { exception ->
        if (exception is IOException) {
          emit(emptyPreferences())
        } else {
          throw exception
        }
      }
      .map { prefs -> prefs.toBrowserPreferences() }

  override suspend fun update(transform: (BrowserPreferences) -> BrowserPreferences) {
    dataStore.edit { mutable ->
      val current = mutable.toBrowserPreferences()
      val updated = transform(current)
      mutable[KEY_SEARCH_ENGINE] = updated.searchEngineKey
      mutable[KEY_CUSTOM_SEARCH] = updated.customSearchTemplate
      mutable[KEY_HOME_PAGE] = updated.homePageUrl
      mutable[KEY_STARTUP_BEHAVIOR] = updated.startupBehavior.name
      mutable[KEY_RESTORE_TABS] = updated.restoreTabsOnStart
      mutable[KEY_SEARCH_SUGGESTIONS] = updated.searchSuggestionsEnabled
      mutable[KEY_HISTORY_SUGGESTIONS] = updated.historySuggestionsEnabled
      mutable[KEY_LINK_BEHAVIOR] = updated.linkOpenBehavior.name
      mutable[KEY_EXTERNAL_LINKS_VEYRA] = updated.openExternalLinksInVeyra
      mutable[KEY_WARN_DUP_DOWNLOADS] = updated.warnDuplicateDownloads
      mutable[KEY_TRACKING_MODE] = updated.trackingProtectionMode
      mutable[KEY_BLOCK_POPUPS] = updated.blockPopups
      mutable[KEY_PERM_CAMERA] = updated.defaultCameraPolicy.name
      mutable[KEY_PERM_MIC] = updated.defaultMicPolicy.name
      mutable[KEY_PERM_LOCATION] = updated.defaultLocationPolicy.name
      mutable[KEY_PERM_NOTIFICATIONS] = updated.defaultNotificationPolicy.name
      mutable[KEY_THEME_MODE] = updated.themeModeKey
      mutable[KEY_ACCENT_COLOR] = updated.accentColorKey
      mutable[KEY_AMOLED_BLACK] = updated.amoledBlack
      mutable[KEY_SURFACE_STYLE] = updated.surfaceStyleKey
      mutable[KEY_CORNER_STYLE] = updated.cornerStyleKey
      mutable[KEY_COMPACT_MODE] = updated.compactMode
      mutable[KEY_TOOLBAR_LAYOUT] = updated.toolbarLayout.name
      mutable[KEY_AUTO_HIDE_TOOLBAR] = updated.autoHideToolbar
      mutable[KEY_SWIPE_BOTTOM_BAR_TABS] = updated.swipeBottomBarSwitchTabs
      mutable[KEY_SHOW_BAR_HOME] = updated.showBarHomeButton
      mutable[KEY_SHOW_BAR_FORWARD] = updated.showBarForwardButton
      mutable[KEY_SHOW_BAR_BOOKMARKS] = updated.showBarBookmarksButton
      mutable[KEY_SHOW_BAR_EXTENSIONS] = updated.showBarExtensionsButton
      mutable[KEY_SHOW_HOME_BRAND] = updated.showHomeBrandMark
      mutable[KEY_SHOW_HOME_ACTIONS] = updated.showHomeQuickActions
      mutable[KEY_SHOW_HOME_FAVORITES] = updated.showHomeFavorites
      mutable[KEY_HOME_WALLPAPER_PATH] = updated.homeWallpaperPath
      mutable[KEY_HOME_WALLPAPER_DIM] = updated.homeWallpaperDim.coerceIn(0f, 0.85f)
      mutable[KEY_EXTENSIONS_DEV_MODE] = updated.extensionsDeveloperMode
      mutable[KEY_ANIMATIONS] = updated.animationsEnabled
      mutable[KEY_UI_FONT_SCALE] = updated.uiFontScale.coerceIn(0.85f, 1.3f)
      mutable[KEY_READER_FONT_SIZE] = updated.readerFontSizeSp.coerceIn(13, 28)
      mutable[KEY_READER_WIDTH] = updated.readerWidthDp.coerceIn(320, 820)
      mutable[KEY_READER_THEME] = updated.readerTheme.name
      mutable[KEY_TRANSLATION_LANG] = updated.translationTargetLang
    }
  }

  private fun Preferences.toBrowserPreferences(): BrowserPreferences =
    BrowserPreferences(
      searchEngineKey = this[KEY_SEARCH_ENGINE] ?: "GOOGLE",
      customSearchTemplate = this[KEY_CUSTOM_SEARCH] ?: "",
      homePageUrl = this[KEY_HOME_PAGE] ?: "",
      startupBehavior =
        this[KEY_STARTUP_BEHAVIOR]?.let { raw ->
          StartupBehavior.entries.firstOrNull { it.name == raw }
        } ?: StartupBehavior.RESTORE_SESSION,
      restoreTabsOnStart = this[KEY_RESTORE_TABS] ?: true,
      searchSuggestionsEnabled = this[KEY_SEARCH_SUGGESTIONS] ?: true,
      historySuggestionsEnabled = this[KEY_HISTORY_SUGGESTIONS] ?: true,
      linkOpenBehavior =
        this[KEY_LINK_BEHAVIOR]?.let { raw ->
          LinkOpenBehavior.entries.firstOrNull { it.name == raw }
        } ?: LinkOpenBehavior.CURRENT_TAB,
      openExternalLinksInVeyra = this[KEY_EXTERNAL_LINKS_VEYRA] ?: true,
      warnDuplicateDownloads = this[KEY_WARN_DUP_DOWNLOADS] ?: true,
      trackingProtectionMode = this[KEY_TRACKING_MODE] ?: "STANDARD",
      blockPopups = this[KEY_BLOCK_POPUPS] ?: true,
      defaultCameraPolicy = parsePolicy(this[KEY_PERM_CAMERA]),
      defaultMicPolicy = parsePolicy(this[KEY_PERM_MIC]),
      defaultLocationPolicy = parsePolicy(this[KEY_PERM_LOCATION]),
      defaultNotificationPolicy = parsePolicy(this[KEY_PERM_NOTIFICATIONS]),
      themeModeKey = this[KEY_THEME_MODE] ?: "SYSTEM",
      accentColorKey = this[KEY_ACCENT_COLOR] ?: "PURPLE",
      amoledBlack = this[KEY_AMOLED_BLACK] ?: false,
      surfaceStyleKey = this[KEY_SURFACE_STYLE] ?: "HAIRLINE",
      cornerStyleKey = this[KEY_CORNER_STYLE] ?: "BALANCED",
      compactMode = this[KEY_COMPACT_MODE] ?: false,
      toolbarLayout =
        this[KEY_TOOLBAR_LAYOUT]?.let { raw ->
          ToolbarLayoutMode.entries.firstOrNull { it.name == raw }
        } ?: ToolbarLayoutMode.TOP_AND_BOTTOM,
      autoHideToolbar = this[KEY_AUTO_HIDE_TOOLBAR] ?: false,
      swipeBottomBarSwitchTabs = this[KEY_SWIPE_BOTTOM_BAR_TABS] ?: true,
      showBarHomeButton = this[KEY_SHOW_BAR_HOME] ?: true,
      showBarForwardButton = this[KEY_SHOW_BAR_FORWARD] ?: true,
      showBarBookmarksButton = this[KEY_SHOW_BAR_BOOKMARKS] ?: true,
      showBarExtensionsButton = this[KEY_SHOW_BAR_EXTENSIONS] ?: true,
      showHomeBrandMark = this[KEY_SHOW_HOME_BRAND] ?: true,
      showHomeQuickActions = this[KEY_SHOW_HOME_ACTIONS] ?: true,
      showHomeFavorites = this[KEY_SHOW_HOME_FAVORITES] ?: true,
      homeWallpaperPath = this[KEY_HOME_WALLPAPER_PATH] ?: "",
      homeWallpaperDim = (this[KEY_HOME_WALLPAPER_DIM] ?: 0.45f).coerceIn(0f, 0.85f),
      extensionsDeveloperMode = this[KEY_EXTENSIONS_DEV_MODE] ?: false,
      animationsEnabled = this[KEY_ANIMATIONS] ?: true,
      uiFontScale = (this[KEY_UI_FONT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.3f),
      readerFontSizeSp = (this[KEY_READER_FONT_SIZE] ?: 18).coerceIn(13, 28),
      readerWidthDp = (this[KEY_READER_WIDTH] ?: 620).coerceIn(320, 820),
      readerTheme =
        this[KEY_READER_THEME]?.let { raw ->
          ReaderThemeMode.entries.firstOrNull { it.name == raw }
        } ?: ReaderThemeMode.DARK,
      translationTargetLang = this[KEY_TRANSLATION_LANG] ?: "es",
    )

  private fun parsePolicy(raw: String?): DefaultPermissionPolicy =
    raw?.let { name -> DefaultPermissionPolicy.entries.firstOrNull { it.name == name } }
      ?: DefaultPermissionPolicy.ASK

  companion object {
    private val KEY_SEARCH_ENGINE = stringPreferencesKey("search_engine_key")
    private val KEY_CUSTOM_SEARCH = stringPreferencesKey("custom_search_template")
    private val KEY_HOME_PAGE = stringPreferencesKey("home_page_url")
    private val KEY_STARTUP_BEHAVIOR = stringPreferencesKey("startup_behavior")
    private val KEY_RESTORE_TABS = booleanPreferencesKey("restore_tabs_on_start")
    private val KEY_SEARCH_SUGGESTIONS = booleanPreferencesKey("search_suggestions_enabled")
    private val KEY_HISTORY_SUGGESTIONS = booleanPreferencesKey("history_suggestions_enabled")
    private val KEY_LINK_BEHAVIOR = stringPreferencesKey("link_open_behavior")
    private val KEY_EXTERNAL_LINKS_VEYRA = booleanPreferencesKey("open_external_links_in_veyra")
    private val KEY_WARN_DUP_DOWNLOADS = booleanPreferencesKey("warn_duplicate_downloads")
    private val KEY_TRACKING_MODE = stringPreferencesKey("tracking_protection_mode")
    private val KEY_BLOCK_POPUPS = booleanPreferencesKey("block_popups")
    private val KEY_PERM_CAMERA = stringPreferencesKey("default_perm_camera")
    private val KEY_PERM_MIC = stringPreferencesKey("default_perm_mic")
    private val KEY_PERM_LOCATION = stringPreferencesKey("default_perm_location")
    private val KEY_PERM_NOTIFICATIONS = stringPreferencesKey("default_perm_notifications")
    private val KEY_THEME_MODE = stringPreferencesKey("theme_mode_key")
    private val KEY_ACCENT_COLOR = stringPreferencesKey("accent_color_key")
    private val KEY_AMOLED_BLACK = booleanPreferencesKey("amoled_black")
    private val KEY_SURFACE_STYLE = stringPreferencesKey("surface_style_key")
    private val KEY_CORNER_STYLE = stringPreferencesKey("corner_style_key")
    private val KEY_COMPACT_MODE = booleanPreferencesKey("compact_mode")
    private val KEY_TOOLBAR_LAYOUT = stringPreferencesKey("toolbar_layout")
    private val KEY_AUTO_HIDE_TOOLBAR = booleanPreferencesKey("auto_hide_toolbar")
    private val KEY_SWIPE_BOTTOM_BAR_TABS = booleanPreferencesKey("swipe_bottom_bar_switch_tabs")
    private val KEY_SHOW_BAR_HOME = booleanPreferencesKey("show_bar_home_button")
    private val KEY_SHOW_BAR_FORWARD = booleanPreferencesKey("show_bar_forward_button")
    private val KEY_SHOW_BAR_BOOKMARKS = booleanPreferencesKey("show_bar_bookmarks_button")
    private val KEY_SHOW_BAR_EXTENSIONS = booleanPreferencesKey("show_bar_extensions_button")
    private val KEY_SHOW_HOME_BRAND = booleanPreferencesKey("show_home_brand_mark")
    private val KEY_SHOW_HOME_ACTIONS = booleanPreferencesKey("show_home_quick_actions")
    private val KEY_SHOW_HOME_FAVORITES = booleanPreferencesKey("show_home_favorites")
    private val KEY_HOME_WALLPAPER_PATH = stringPreferencesKey("home_wallpaper_path")
    private val KEY_HOME_WALLPAPER_DIM = floatPreferencesKey("home_wallpaper_dim")
    private val KEY_EXTENSIONS_DEV_MODE = booleanPreferencesKey("extensions_developer_mode")
    private val KEY_ANIMATIONS = booleanPreferencesKey("animations_enabled")
    private val KEY_UI_FONT_SCALE = floatPreferencesKey("ui_font_scale")
    private val KEY_READER_FONT_SIZE = intPreferencesKey("reader_font_size_sp")
    private val KEY_READER_WIDTH = intPreferencesKey("reader_width_dp")
    private val KEY_READER_THEME = stringPreferencesKey("reader_theme")
    private val KEY_TRANSLATION_LANG = stringPreferencesKey("translation_target_lang")
  }
}
