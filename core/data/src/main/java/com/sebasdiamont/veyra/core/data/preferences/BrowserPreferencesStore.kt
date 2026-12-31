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
import org.json.JSONArray
import org.json.JSONObject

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

enum class ToolbarZone(val label: String) {
  TOP("Barra superior"),
  BOTTOM("Barra inferior"),
  MENU("Menú (⋮)"),
}

enum class BrowserShortcutId(
  val label: String,
  val shortLabel: String,
  val isRequired: Boolean = false,
  val allowsMenu: Boolean = true,
  val isStructural: Boolean = false,
) {
  OMNIBOX("Barra de búsqueda", "Buscador", isRequired = true, allowsMenu = false, isStructural = true),
  OVERFLOW_MENU("Botón de menú (⋮)", "Menú", isRequired = true, allowsMenu = false, isStructural = true),
  BACK("Atrás", "Atrás"),
  FORWARD("Adelante", "Adelante"),
  RELOAD_STOP("Recargar / Detener", "Recargar"),
  HOME("Inicio", "Inicio"),
  TABS("Pestañas", "Pestañas"),
  BOOKMARKS("Marcadores", "Marcadores"),
  ADD_BOOKMARK("Guardar marcador", "Favorito"),
  EXTENSIONS("Extensiones", "Ext."),
  NEW_TAB("Nueva pestaña", "+ Pestaña"),
  NEW_PRIVATE_TAB("Nueva pestaña privada", "Privada"),
  CLOSE_TAB("Cerrar pestaña actual", "Cerrar"),
  REOPEN_TAB("Reabrir pestaña cerrada", "Reabrir"),
  DUPLICATE_TAB("Duplicar pestaña", "Duplicar"),
  SHARE("Compartir página", "Compartir"),
  COPY_URL("Copiar dirección", "Copiar"),
  FIND_IN_PAGE("Buscar en la página", "Buscar"),
  DESKTOP_MODE("Vista de escritorio", "Escritorio"),
  READER_MODE("Modo lector", "Lector"),
  TRANSLATE("Traducir página", "Traducir"),
  SAVE_READING_LIST("Lista de lectura", "Lectura"),
  HISTORY("Historial", "Historial"),
  LIBRARY("Biblioteca", "Biblioteca"),
  DOWNLOADS("Descargas", "Descargas"),
  PRIVACY("Privacidad y seguridad", "Escudo"),
  SITE_INFO("Certificado y HTTPS", "HTTPS"),
  CLEAR_SITE_DATA("Limpiar datos del sitio", "Limpiar"),
  TOGGLE_THEME("Alternar tema", "Tema"),
  SETTINGS("Ajustes", "Ajustes"),
  ;

  val isEssentialInMenu: Boolean
    get() = this == SETTINGS

  companion object {
    const val MAX_BAR_ICONS_WITH_OMNIBOX = 7
    const val MAX_BAR_ICONS_WITHOUT_OMNIBOX = 8

    val DEFAULT_TOP_BAR: List<BrowserShortcutId> =
      listOf(HOME, OMNIBOX, EXTENSIONS, OVERFLOW_MENU)

    val DEFAULT_BOTTOM_BAR: List<BrowserShortcutId> =
      listOf(BACK, FORWARD, RELOAD_STOP, BOOKMARKS, TABS)

    val DEFAULT_MENU_ITEMS: List<BrowserShortcutId> =
      listOf(
        NEW_TAB,
        NEW_PRIVATE_TAB,
        HISTORY,
        COPY_URL,
        SHARE,
        ADD_BOOKMARK,
        SAVE_READING_LIST,
        READER_MODE,
        TRANSLATE,
        FIND_IN_PAGE,
        DESKTOP_MODE,
        EXTENSIONS,
        LIBRARY,
        DOWNLOADS,
        PRIVACY,
        SETTINGS,
      )

    fun encodeList(items: List<BrowserShortcutId>): String =
      items.joinToString(",") { it.name }

    fun decodeBarList(raw: String?, fallback: List<BrowserShortcutId>): List<BrowserShortcutId> {
      if (raw == null) return fallback
      if (raw.isBlank()) return emptyList()
      return raw.split(",")
        .mapNotNull { token -> entries.firstOrNull { it.name == token.trim() } }
        .distinct()
    }

    fun decodeMenuList(raw: String?): List<BrowserShortcutId> {
      if (raw == null) return DEFAULT_MENU_ITEMS
      if (raw.isBlank()) return listOf(SETTINGS)
      val decoded =
        raw.split(",")
          .mapNotNull { token -> entries.firstOrNull { it.name == token.trim() && it.allowsMenu } }
          .distinct()
      return if (SETTINGS in decoded) decoded else decoded + SETTINGS
    }
  }
}

/** Custom user-authored shortcut displayed and ordered on the Home screen. */
data class HomeShortcutItem(
  val id: String,
  val title: String,
  val url: String,
) {
  companion object {
    fun encodeList(items: List<HomeShortcutItem>): String {
      if (items.isEmpty()) return "[]"
      val array = JSONArray()
      items.forEach { item ->
        val obj =
          JSONObject().apply {
            put("id", item.id)
            put("title", item.title)
            put("url", item.url)
          }
        array.put(obj)
      }
      return array.toString()
    }

    fun decodeList(raw: String?): List<HomeShortcutItem> {
      if (raw.isNullOrBlank()) return emptyList()
      return runCatching {
        val array = JSONArray(raw)
        buildList {
          for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val url = obj.optString("url").trim()
            if (url.isBlank()) continue
            val id = obj.optString("id").trim().ifBlank { "sc_${i}_${url.hashCode()}" }
            val title = obj.optString("title").trim().ifBlank { url }
            add(HomeShortcutItem(id = id, title = title, url = url))
          }
        }
      }.getOrDefault(emptyList())
    }
  }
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
  val omniboxSwipeSwitchTabs: Boolean = true,
  val omniboxSwipeDownOpensTabs: Boolean = true,
  val showBarHomeButton: Boolean = true,
  val showBarForwardButton: Boolean = true,
  val showBarBookmarksButton: Boolean = true,
  val showBarExtensionsButton: Boolean = true,
  val topBarItems: List<BrowserShortcutId> = BrowserShortcutId.DEFAULT_TOP_BAR,
  val bottomBarItems: List<BrowserShortcutId> = BrowserShortcutId.DEFAULT_BOTTOM_BAR,
  val menuItems: List<BrowserShortcutId> = BrowserShortcutId.DEFAULT_MENU_ITEMS,
  val hasSeenToolbarEditTutorial: Boolean = false,
  val tabGridColumns: Int = 2,
  val showTabSearchBar: Boolean = true,
  val tabSwitcherControlsBottom: Boolean = false,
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
  val ultraOptimizationEnabled: Boolean = false,
  val ultraOptimizationBackup: String = "",
  val homeShortcuts: List<HomeShortcutItem> = emptyList(),
) {
  /**
   * Toggles "Ultra optimización": when enabled, snapshots visual & non-essential settings before
   * switching to maximum-speed defaults; when disabled, restores every prior setting cleanly.
   */
  fun withUltraOptimization(enabled: Boolean): BrowserPreferences {
    if (enabled == ultraOptimizationEnabled) return this
    return if (enabled) {
      val snapshot =
        listOf(
          "anim=$animationsEnabled",
          "searchSug=$searchSuggestionsEnabled",
          "histSug=$historySuggestionsEnabled",
          "compact=$compactMode",
          "autoHide=$autoHideToolbar",
          "swipeBottom=$swipeBottomBarSwitchTabs",
          "swipeOmni=$omniboxSwipeSwitchTabs",
          "swipeDown=$omniboxSwipeDownOpensTabs",
          "tabSearch=$showTabSearchBar",
          "homeBrand=$showHomeBrandMark",
          "homeActions=$showHomeQuickActions",
          "homeFavs=$showHomeFavorites",
          "tracking=$trackingProtectionMode",
          "popups=$blockPopups",
          "surface=$surfaceStyleKey",
        ).joinToString(";")
      copy(
        ultraOptimizationEnabled = true,
        ultraOptimizationBackup = snapshot,
        animationsEnabled = false,
        searchSuggestionsEnabled = false,
        historySuggestionsEnabled = false,
        compactMode = true,
        autoHideToolbar = false,
        swipeBottomBarSwitchTabs = false,
        omniboxSwipeSwitchTabs = false,
        omniboxSwipeDownOpensTabs = false,
        showTabSearchBar = false,
        showHomeBrandMark = false,
        showHomeQuickActions = false,
        showHomeFavorites = false,
        trackingProtectionMode = "STRICT",
        blockPopups = true,
        surfaceStyleKey = "FLAT",
      )
    } else {
      val parsed =
        ultraOptimizationBackup
          .split(";")
          .mapNotNull { entry ->
            val idx = entry.indexOf('=')
            if (idx <= 0) null else entry.substring(0, idx) to entry.substring(idx + 1)
          }
          .toMap()
      copy(
        ultraOptimizationEnabled = false,
        ultraOptimizationBackup = "",
        animationsEnabled = parsed["anim"]?.toBooleanStrictOrNull() ?: true,
        searchSuggestionsEnabled = parsed["searchSug"]?.toBooleanStrictOrNull() ?: true,
        historySuggestionsEnabled = parsed["histSug"]?.toBooleanStrictOrNull() ?: true,
        compactMode = parsed["compact"]?.toBooleanStrictOrNull() ?: false,
        autoHideToolbar = parsed["autoHide"]?.toBooleanStrictOrNull() ?: false,
        swipeBottomBarSwitchTabs = parsed["swipeBottom"]?.toBooleanStrictOrNull() ?: true,
        omniboxSwipeSwitchTabs = parsed["swipeOmni"]?.toBooleanStrictOrNull() ?: true,
        omniboxSwipeDownOpensTabs = parsed["swipeDown"]?.toBooleanStrictOrNull() ?: true,
        showTabSearchBar = parsed["tabSearch"]?.toBooleanStrictOrNull() ?: true,
        showHomeBrandMark = parsed["homeBrand"]?.toBooleanStrictOrNull() ?: true,
        showHomeQuickActions = parsed["homeActions"]?.toBooleanStrictOrNull() ?: true,
        showHomeFavorites = parsed["homeFavs"]?.toBooleanStrictOrNull() ?: true,
        trackingProtectionMode = parsed["tracking"]?.takeIf { it.isNotBlank() } ?: "STANDARD",
        blockPopups = parsed["popups"]?.toBooleanStrictOrNull() ?: true,
        surfaceStyleKey = parsed["surface"]?.takeIf { it.isNotBlank() } ?: "HAIRLINE",
      )
    }
  }
}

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
      val updated = sanitizeCustomLayout(transform(current))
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
      mutable[KEY_OMNIBOX_SWIPE_TABS] = updated.omniboxSwipeSwitchTabs
      mutable[KEY_OMNIBOX_SWIPE_DOWN_TABS] = updated.omniboxSwipeDownOpensTabs
      mutable[KEY_SHOW_BAR_HOME] = updated.showBarHomeButton
      mutable[KEY_SHOW_BAR_FORWARD] = updated.showBarForwardButton
      mutable[KEY_SHOW_BAR_BOOKMARKS] = updated.showBarBookmarksButton
      mutable[KEY_SHOW_BAR_EXTENSIONS] = updated.showBarExtensionsButton
      mutable[KEY_TOP_BAR_ITEMS] = BrowserShortcutId.encodeList(updated.topBarItems)
      mutable[KEY_BOTTOM_BAR_ITEMS] = BrowserShortcutId.encodeList(updated.bottomBarItems)
      mutable[KEY_MENU_ITEMS] = BrowserShortcutId.encodeList(updated.menuItems)
      mutable[KEY_SEEN_TOOLBAR_EDIT_TUTORIAL] = updated.hasSeenToolbarEditTutorial
      mutable[KEY_TAB_GRID_COLUMNS] = updated.tabGridColumns.coerceIn(2, 3)
      mutable[KEY_SHOW_TAB_SEARCH] = updated.showTabSearchBar
      mutable[KEY_TAB_CONTROLS_BOTTOM] = updated.tabSwitcherControlsBottom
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
      mutable[KEY_ULTRA_OPTIMIZATION_ENABLED] = updated.ultraOptimizationEnabled
      mutable[KEY_ULTRA_OPTIMIZATION_BACKUP] = updated.ultraOptimizationBackup
      mutable[KEY_HOME_SHORTCUTS] = HomeShortcutItem.encodeList(updated.homeShortcuts)
    }
  }

  private fun sanitizeCustomLayout(prefs: BrowserPreferences): BrowserPreferences {
    var top = prefs.topBarItems.distinct()
    var bottom = prefs.bottomBarItems.distinct()
    // Ensure OMNIBOX exists in exactly one bar (prefer existing bar, fallback to top)
    val inTop = BrowserShortcutId.OMNIBOX in top
    val inBottom = BrowserShortcutId.OMNIBOX in bottom
    if (inTop && inBottom) {
      bottom = bottom.filterNot { it == BrowserShortcutId.OMNIBOX }
    } else if (!inTop && !inBottom) {
      top = listOf(BrowserShortcutId.OMNIBOX) + top
    }
    // Ensure OVERFLOW_MENU exists in at least one bar
    val menuInTop = BrowserShortcutId.OVERFLOW_MENU in top
    val menuInBottom = BrowserShortcutId.OVERFLOW_MENU in bottom
    if (menuInTop && menuInBottom) {
      bottom = bottom.filterNot { it == BrowserShortcutId.OVERFLOW_MENU }
    } else if (!menuInTop && !menuInBottom) {
      if (BrowserShortcutId.OMNIBOX in top) {
        top = top + BrowserShortcutId.OVERFLOW_MENU
      } else {
        bottom = bottom + BrowserShortcutId.OVERFLOW_MENU
      }
    }
    var menu = prefs.menuItems.filter { it.allowsMenu }.distinct()
    if (BrowserShortcutId.SETTINGS !in menu) {
      menu = menu + BrowserShortcutId.SETTINGS
    }
    return prefs.copy(
      topBarItems = top,
      bottomBarItems = bottom,
      menuItems = menu,
      tabGridColumns = prefs.tabGridColumns.coerceIn(2, 3),
    )
  }

  private fun Preferences.toBrowserPreferences(): BrowserPreferences {
    val showHome = this[KEY_SHOW_BAR_HOME] ?: true
    val showForward = this[KEY_SHOW_BAR_FORWARD] ?: true
    val showBookmarks = this[KEY_SHOW_BAR_BOOKMARKS] ?: true
    val showExtensions = this[KEY_SHOW_BAR_EXTENSIONS] ?: true
    val layout =
      this[KEY_TOOLBAR_LAYOUT]?.let { raw ->
        ToolbarLayoutMode.entries.firstOrNull { it.name == raw }
      } ?: ToolbarLayoutMode.TOP_AND_BOTTOM

    // Migrate legacy flags seamlessly if custom bar keys haven't been written yet
    val defaultTop =
      if (this[KEY_TOP_BAR_ITEMS] == null) {
        when (layout) {
          ToolbarLayoutMode.TOP_AND_BOTTOM ->
            buildList {
              if (showHome) add(BrowserShortcutId.HOME)
              add(BrowserShortcutId.OMNIBOX)
              if (showExtensions) add(BrowserShortcutId.EXTENSIONS)
              add(BrowserShortcutId.OVERFLOW_MENU)
            }
          ToolbarLayoutMode.BOTTOM_UNIFIED -> emptyList()
          ToolbarLayoutMode.TOP_ONLY ->
            buildList {
              add(BrowserShortcutId.BACK)
              add(BrowserShortcutId.OMNIBOX)
              if (showExtensions) add(BrowserShortcutId.EXTENSIONS)
              add(BrowserShortcutId.TABS)
              add(BrowserShortcutId.OVERFLOW_MENU)
            }
        }
      } else {
        BrowserShortcutId.decodeBarList(this[KEY_TOP_BAR_ITEMS], BrowserShortcutId.DEFAULT_TOP_BAR)
      }

    val defaultBottom =
      if (this[KEY_BOTTOM_BAR_ITEMS] == null) {
        when (layout) {
          ToolbarLayoutMode.TOP_AND_BOTTOM ->
            buildList {
              add(BrowserShortcutId.BACK)
              if (showForward) add(BrowserShortcutId.FORWARD)
              add(BrowserShortcutId.RELOAD_STOP)
              if (showBookmarks) add(BrowserShortcutId.BOOKMARKS)
              add(BrowserShortcutId.TABS)
            }
          ToolbarLayoutMode.BOTTOM_UNIFIED ->
            buildList {
              add(BrowserShortcutId.BACK)
              add(BrowserShortcutId.OMNIBOX)
              if (showExtensions) add(BrowserShortcutId.EXTENSIONS)
              add(BrowserShortcutId.TABS)
              add(BrowserShortcutId.OVERFLOW_MENU)
            }
          ToolbarLayoutMode.TOP_ONLY -> emptyList()
        }
      } else {
        BrowserShortcutId.decodeBarList(this[KEY_BOTTOM_BAR_ITEMS], BrowserShortcutId.DEFAULT_BOTTOM_BAR)
      }

    return sanitizeCustomLayout(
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
        toolbarLayout = layout,
        autoHideToolbar = this[KEY_AUTO_HIDE_TOOLBAR] ?: false,
        swipeBottomBarSwitchTabs = this[KEY_SWIPE_BOTTOM_BAR_TABS] ?: true,
        omniboxSwipeSwitchTabs = this[KEY_OMNIBOX_SWIPE_TABS] ?: true,
        omniboxSwipeDownOpensTabs = this[KEY_OMNIBOX_SWIPE_DOWN_TABS] ?: true,
        showBarHomeButton = showHome,
        showBarForwardButton = showForward,
        showBarBookmarksButton = showBookmarks,
        showBarExtensionsButton = showExtensions,
        topBarItems = defaultTop,
        bottomBarItems = defaultBottom,
        menuItems = BrowserShortcutId.decodeMenuList(this[KEY_MENU_ITEMS]),
        hasSeenToolbarEditTutorial = this[KEY_SEEN_TOOLBAR_EDIT_TUTORIAL] ?: false,
        tabGridColumns = (this[KEY_TAB_GRID_COLUMNS] ?: 2).coerceIn(2, 3),
        showTabSearchBar = this[KEY_SHOW_TAB_SEARCH] ?: true,
        tabSwitcherControlsBottom = this[KEY_TAB_CONTROLS_BOTTOM] ?: false,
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
        ultraOptimizationEnabled = this[KEY_ULTRA_OPTIMIZATION_ENABLED] ?: false,
        ultraOptimizationBackup = this[KEY_ULTRA_OPTIMIZATION_BACKUP] ?: "",
        homeShortcuts = HomeShortcutItem.decodeList(this[KEY_HOME_SHORTCUTS]),
      )
    )
  }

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
    private val KEY_OMNIBOX_SWIPE_TABS = booleanPreferencesKey("omnibox_swipe_switch_tabs")
    private val KEY_OMNIBOX_SWIPE_DOWN_TABS = booleanPreferencesKey("omnibox_swipe_down_opens_tabs")
    private val KEY_SHOW_BAR_HOME = booleanPreferencesKey("show_bar_home_button")
    private val KEY_SHOW_BAR_FORWARD = booleanPreferencesKey("show_bar_forward_button")
    private val KEY_SHOW_BAR_BOOKMARKS = booleanPreferencesKey("show_bar_bookmarks_button")
    private val KEY_SHOW_BAR_EXTENSIONS = booleanPreferencesKey("show_bar_extensions_button")
    private val KEY_TOP_BAR_ITEMS = stringPreferencesKey("top_bar_items")
    private val KEY_BOTTOM_BAR_ITEMS = stringPreferencesKey("bottom_bar_items")
    private val KEY_MENU_ITEMS = stringPreferencesKey("menu_items")
    private val KEY_SEEN_TOOLBAR_EDIT_TUTORIAL = booleanPreferencesKey("has_seen_toolbar_edit_tutorial")
    private val KEY_TAB_GRID_COLUMNS = intPreferencesKey("tab_grid_columns")
    private val KEY_SHOW_TAB_SEARCH = booleanPreferencesKey("show_tab_search_bar")
    private val KEY_TAB_CONTROLS_BOTTOM = booleanPreferencesKey("tab_switcher_controls_bottom")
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
    private val KEY_ULTRA_OPTIMIZATION_ENABLED = booleanPreferencesKey("ultra_optimization_enabled")
    private val KEY_ULTRA_OPTIMIZATION_BACKUP = stringPreferencesKey("ultra_optimization_backup")
    private val KEY_HOME_SHORTCUTS = stringPreferencesKey("home_custom_shortcuts")
  }
}
