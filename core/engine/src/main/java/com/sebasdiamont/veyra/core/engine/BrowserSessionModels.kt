package com.sebasdiamont.veyra.core.engine

import android.content.Context
import android.net.Uri
import java.io.InputStream
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import kotlinx.coroutines.flow.StateFlow
import org.mozilla.geckoview.GeckoSession

/** Stable identifier for a browser tab across session updates and UI recompositions. */
@JvmInline
value class BrowserTabId(val value: String) {
  companion object {
    fun newId(): BrowserTabId = BrowserTabId(UUID.randomUUID().toString())
  }
}

/** Stable identifier for a visual tab group. */
@JvmInline
value class TabGroupId(val value: String) {
  companion object {
    fun newId(): TabGroupId = TabGroupId(UUID.randomUUID().toString())
  }
}

/** Color key for a tab group (mapped to Material theme colors in UI layers). */
enum class TabGroupColor(val label: String) {
  PURPLE("Morado"),
  INDIGO("Índigo"),
  TEAL("Turquesa"),
  ROSE("Rosa"),
  AMBER("Ámbar"),
  SLATE("Pizarra"),
}

/** Metadata describing a named group of browser tabs. */
data class TabGroup(
  val id: TabGroupId,
  val name: String,
  val color: TabGroupColor = TabGroupColor.PURPLE,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

/** Snapshot kept in memory so a recently closed tab can be restored. */
data class ClosedTabSnapshot(
  val url: String,
  val title: String,
  val isDesktopMode: Boolean = false,
  val groupId: TabGroupId? = null,
  val serializedSessionState: String? = null,
  val closedAtMillis: Long = System.currentTimeMillis(),
)

/** High-level transport security state derived from GeckoView's SecurityInformation. */
enum class BrowserSecurityStatus {
  UNKNOWN,
  INSECURE,
  SECURE,
  MIXED_CONTENT,
  SECURITY_EXCEPTION,
}

/** Real X.509 certificate metadata extracted from GeckoView's SecurityInformation. */
data class CertificateInfo(
  val subject: String? = null,
  val issuer: String? = null,
  val validFromMillis: Long? = null,
  val validToMillis: Long? = null,
)

/** Immutable snapshot of the active page's security indicators. */
data class BrowserSecurityState(
  val status: BrowserSecurityStatus = BrowserSecurityStatus.UNKNOWN,
  val host: String? = null,
  val origin: String? = null,
  val isException: Boolean = false,
  val certificate: CertificateInfo? = null,
)

/** Real Enhanced Tracking Protection level backed by GeckoView's ContentBlocking.Settings. */
enum class TrackingProtectionMode(val label: String) {
  OFF("Desactivada"),
  STANDARD("Estándar"),
  STRICT("Estricta"),
}

/** Supported site permission categories controlled per origin and globally. */
enum class BrowserPermissionKind(val key: String, val label: String) {
  CAMERA("camera", "Cámara"),
  MICROPHONE("microphone", "Micrófono"),
  LOCATION("location", "Ubicación"),
  NOTIFICATIONS("notifications", "Notificaciones"),
  POPUPS("popups", "Ventanas emergentes"),
}

enum class PermissionDecision(val label: String) {
  ASK("Preguntar"),
  ALLOW("Permitir"),
  BLOCK("Bloquear"),
}

/** Data categories mapped to GeckoView StorageController.ClearFlags and local Room storage. */
data class BrowsingDataSelection(
  val history: Boolean = true,
  val cookies: Boolean = true,
  val cache: Boolean = true,
  val siteData: Boolean = false,
  val permissions: Boolean = false,
)

/** State of GeckoView's in-page text search (`SessionFinder`). */
data class FindInPageState(
  val isActive: Boolean = false,
  val query: String = "",
  val currentMatch: Int = 0,
  val totalMatches: Int = 0,
  val found: Boolean = false,
  val wrapped: Boolean = false,
)

/** Supported language option returned by GeckoView TranslationsController or defaults. */
data class TranslationLanguageOption(
  val code: String,
  val displayName: String,
)

/** Active page translation state for inline GeckoView translation. */
data class PageTranslationState(
  val isOfferAvailable: Boolean = false,
  val isEngineSupported: Boolean = true,
  val detectedSourceLang: String? = null,
  val selectedSourceLang: String = "auto",
  val targetLang: String = "es",
  val isTranslated: Boolean = false,
  val isTranslating: Boolean = false,
  val originalUrl: String? = null,
  val errorMessage: String? = null,
)

/** Real download metadata forwarded from GeckoView's ContentDelegate.onExternalResponse. */
data class IncomingDownload(
  val uri: String,
  val suggestedFileName: String,
  val mimeType: String?,
  val contentLengthBytes: Long,
  val statusCode: Int,
  val inputStream: InputStream?,
  val requestHeaders: Map<String, String> = emptyMap(),
  val isPrivate: Boolean = false,
)

/** Long-press target forwarded from GeckoView's ContentDelegate.onContextMenu. */
data class PageContextMenuTarget(
  val linkUri: String? = null,
  val linkText: String? = null,
  val srcUri: String? = null,
  val altText: String? = null,
  val isImage: Boolean = false,
  val isVideo: Boolean = false,
  val isAudio: Boolean = false,
)

/** Text selection action request forwarded from GeckoView's SelectionActionDelegate. */
data class TextSelectionTarget(
  val text: String,
  val isEditable: Boolean = false,
  val isPassword: Boolean = false,
)

/** Active permission prompt waiting for a real user decision. */
data class PendingPermissionPrompt(
  val origin: String,
  val kind: BrowserPermissionKind,
  val onDecision: (allow: Boolean, remember: Boolean) -> Unit,
)

enum class ChoicePromptMode {
  MENU,
  SINGLE,
  MULTIPLE,
}

data class ChoicePromptItem(
  val id: String,
  val label: String,
  val selected: Boolean = false,
  val disabled: Boolean = false,
  val isGroupHeader: Boolean = false,
  val isSeparator: Boolean = false,
  val indentLevel: Int = 0,
)

/** Interactive web page prompt forwarded from GeckoView's [org.mozilla.geckoview.GeckoSession.PromptDelegate]. */
sealed interface PendingWebPrompt {
  data class Alert(
    val title: String,
    val message: String,
    val onDismiss: () -> Unit,
  ) : PendingWebPrompt

  data class Confirm(
    val title: String,
    val message: String,
    val positiveLabel: String = "Aceptar",
    val negativeLabel: String = "Cancelar",
    val onDecision: (accepted: Boolean) -> Unit,
  ) : PendingWebPrompt

  data class TextInput(
    val title: String,
    val message: String,
    val defaultValue: String,
    val onConfirm: (String) -> Unit,
    val onDismiss: () -> Unit,
  ) : PendingWebPrompt

  data class Choice(
    val title: String,
    val message: String,
    val mode: ChoicePromptMode,
    val items: List<ChoicePromptItem>,
    val onConfirmIds: (List<String>) -> Unit,
    val onDismiss: () -> Unit,
  ) : PendingWebPrompt

  data class Auth(
    val title: String,
    val message: String,
    val hostOrRealm: String,
    val isProxy: Boolean,
    val isOnlyPassword: Boolean,
    val previousFailed: Boolean,
    val initialUsername: String,
    val initialPassword: String,
    val onConfirm: (username: String, password: String) -> Unit,
    val onDismiss: () -> Unit,
  ) : PendingWebPrompt

  data class FilePicker(
    val title: String,
    val allowMultiple: Boolean,
    val mimeTypes: List<String>,
    val onSelectUris: (Context, List<Uri>) -> Unit,
    val onDismiss: () -> Unit,
  ) : PendingWebPrompt
}

/** Error categories mapped from GeckoView's WebRequestError and session lifecycle events. */
enum class BrowserErrorCategory {
  UNKNOWN,
  NETWORK,
  SECURITY,
  CONTENT,
  URI,
  PROXY,
  SAFE_BROWSING,
  SESSION_TERMINATED,
}

/** Structured load or session failure exposed to UI layers without leaking raw internals. */
data class BrowserLoadError(
  val category: BrowserErrorCategory,
  val code: Int? = null,
  val uri: String? = null,
  val message: String,
  val isSessionTerminated: Boolean = false,
)

/** Immutable state of a single browser tab backed by a GeckoView session. */
data class BrowserTabState(
  val id: BrowserTabId,
  val url: String = "",
  val title: String = "",
  val isLoading: Boolean = false,
  val progress: Int = 0,
  val canGoBack: Boolean = false,
  val canGoForward: Boolean = false,
  val security: BrowserSecurityState = BrowserSecurityState(),
  val error: BrowserLoadError? = null,
  val isSessionOpen: Boolean = false,
  val isPrivate: Boolean = false,
  val isDesktopMode: Boolean = false,
  val groupId: TabGroupId? = null,
  val serializedSessionState: String? = null,
  val findState: FindInPageState = FindInPageState(),
  val translation: PageTranslationState = PageTranslationState(),
  val isReaderModeActive: Boolean = false,
  val blockedTrackersCount: Int = 0,
  val openerTabId: BrowserTabId? = null,
  val navigationId: Long = 0L,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val lastActiveAtMillis: Long = createdAtMillis,
) {
  val displayTitle: String
    get() = title.trim().ifBlank { url.trim() }

  val domain: String
    get() = UrlInputParser.extractDomain(url)
}

/** Snapshot serialized for restoring normal (non-private) tabs across app restarts. */
data class PersistedTabSnapshot(
  val tabId: String,
  val url: String,
  val title: String,
  val groupId: String?,
  val sortOrder: Int,
  val isDesktopMode: Boolean,
  val isActive: Boolean,
  val sessionState: String?,
)

/** Reactive aggregate snapshot exposed by [BrowserSessionManager] for multi-tab UIs. */
data class BrowserSessionSnapshot(
  val tabs: List<BrowserTabState> = emptyList(),
  val activeTabId: BrowserTabId? = null,
  val groups: List<TabGroup> = emptyList(),
  val recentlyClosedTabs: List<ClosedTabSnapshot> = emptyList(),
  val hasPreviousTabInStack: Boolean = false,
) {
  val activeTab: BrowserTabState?
    get() = activeTabId?.let { id -> tabs.firstOrNull { it.id == id } }

  val normalTabs: List<BrowserTabState>
    get() = tabs.filterNot { it.isPrivate }

  val privateTabs: List<BrowserTabState>
    get() = tabs.filter { it.isPrivate }
}

/** Configurable search engine definition used when user input is not a valid web address. */
data class SearchEngineConfig(
  val name: String,
  val searchUrlTemplate: String,
) {
  init {
    require(searchUrlTemplate.contains(QUERY_PLACEHOLDER)) {
      "Search URL template must contain $QUERY_PLACEHOLDER"
    }
    require(
      searchUrlTemplate.startsWith("https://") || searchUrlTemplate.startsWith("http://")
    ) {
      "Search URL template must use http or https scheme"
    }
  }

  fun buildSearchUrl(query: String): String {
    val encoded =
      URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name()).replace("+", "%20")
    return searchUrlTemplate.replace(QUERY_PLACEHOLDER, encoded)
  }

  companion object {
    const val QUERY_PLACEHOLDER: String = "{query}"

    val DUCK_DUCK_GO: SearchEngineConfig =
      SearchEngineConfig(
        name = "DuckDuckGo",
        searchUrlTemplate = "https://duckduckgo.com/?q=$QUERY_PLACEHOLDER",
      )

    val GOOGLE: SearchEngineConfig =
      SearchEngineConfig(
        name = "Google",
        searchUrlTemplate = "https://www.google.com/search?q=$QUERY_PLACEHOLDER",
      )

    val BING: SearchEngineConfig =
      SearchEngineConfig(
        name = "Bing",
        searchUrlTemplate = "https://www.bing.com/search?q=$QUERY_PLACEHOLDER",
      )

    val ECOSIA: SearchEngineConfig =
      SearchEngineConfig(
        name = "Ecosia",
        searchUrlTemplate = "https://www.ecosia.org/search?q=$QUERY_PLACEHOLDER",
      )

    val PRESETS: List<SearchEngineConfig> = listOf(GOOGLE, DUCK_DUCK_GO, BING, ECOSIA)

    val DEFAULT: SearchEngineConfig = GOOGLE

    fun fromKey(key: String, customTemplate: String? = null): SearchEngineConfig =
      when (key.uppercase()) {
        "DUCK_DUCK_GO" -> DUCK_DUCK_GO
        "GOOGLE" -> GOOGLE
        "BING" -> BING
        "ECOSIA" -> ECOSIA
        "CUSTOM" -> {
          val candidate = customTemplate?.trim().orEmpty()
          if (candidate.contains(QUERY_PLACEHOLDER) &&
            (candidate.startsWith("https://") || candidate.startsWith("http://"))
          ) {
            SearchEngineConfig(name = "Personalizado", searchUrlTemplate = candidate)
          } else {
            DEFAULT
          }
        }
        else -> GOOGLE
      }
  }
}

/** Outcome of classifying raw omnibox text into navigation, search, or rejection. */
sealed interface UrlParseResult {
  data class LoadUrl(val url: String) : UrlParseResult

  data class Search(val query: String, val url: String) : UrlParseResult

  data class Rejected(val rawInput: String, val reason: String) : UrlParseResult
}

/** Callbacks used by [GeckoTabSessionController] to delegate downloads, prompts, and context actions. */
interface BrowserSessionCallbacks {
  fun onDownloadRequested(download: IncomingDownload) = Unit

  fun onContextMenuRequested(tabId: BrowserTabId, target: PageContextMenuTarget) = Unit

  fun onTextSelectionRequested(tabId: BrowserTabId, target: TextSelectionTarget) = Unit

  fun onExternalAppUriRequested(uri: String) = Unit

  fun onPermissionPromptRequested(prompt: PendingPermissionPrompt) = Unit

  fun onWebPromptRequested(prompt: PendingWebPrompt) = Unit

  fun onFullScreenChanged(tabId: BrowserTabId, isFullScreen: Boolean) = Unit

  fun onAndroidPermissionsRequested(
    permissions: List<String>,
    onResult: (granted: Boolean) -> Unit,
  ) {
    onResult(false)
  }

  fun onXpiExtensionRequested(uri: String) = Unit

  fun resolveStoredPermission(origin: String, kind: BrowserPermissionKind): PermissionDecision =
    PermissionDecision.ASK

  fun hasExplicitPermissionOverride(origin: String, kind: BrowserPermissionKind): Boolean = false

  fun isPopupBlockingEnabled(): Boolean = true

  fun isTrackingProtectionEnabled(): Boolean = true
}

/**
 * Abstraction over a single tab's underlying browsing session so [BrowserSessionManager] can be
 * tested on the JVM while running real [GeckoSession] instances in production.
 */
interface TabSessionHandle {
  val id: BrowserTabId
  val state: StateFlow<BrowserTabState>

  fun open()

  fun loadUri(uri: String)

  fun goBack()

  fun canGoBack(): Boolean = state.value.canGoBack

  fun goForward()

  fun reload()

  fun reloadBypassCache() = reload()

  fun stop()

  fun close()

  fun markActive(timestampMillis: Long)

  fun setDesktopMode(enabled: Boolean) = Unit

  fun findInPage(query: String, backwards: Boolean = false) = Unit

  fun clearFindInPage() = Unit

  fun translatePage(sourceLang: String?, targetLang: String) = Unit

  fun restoreOriginalLanguage() = Unit

  fun restoreSessionState(serialized: String) = Unit

  /** Returns `true` when [serialized] was valid and queued/applied so callers avoid wiping history. */
  fun restoreSessionStateWithResult(serialized: String): Boolean {
    restoreSessionState(serialized)
    return false
  }

  /** Creates and returns an unopened [GeckoSession] with delegates attached for `onNewSession`. */
  fun prepareNewWindowSession(): GeckoSession? = null

  fun setReaderModeActive(active: Boolean) = Unit

  fun setGroupId(groupId: TabGroupId?) = Unit

  /** Mirrors GeckoView's `setActive` so background tabs suspend non-essential rendering work. */
  fun setSessionActive(active: Boolean) = Unit

  /** Mirrors GeckoView's `setPriorityHint` so Android's LMK protects the visible foreground tab. */
  fun setPriorityHigh(high: Boolean) = Unit

  /** Lazily serializes the current session state only when persisting or restoring a closed tab. */
  fun flushSessionState(): String? = state.value.serializedSessionState

  /** Releases native GeckoSession when backgrounded to free memory while preserving state. */
  fun hibernate() = Unit

  fun asGeckoSessionOrNull(): GeckoSession?
}

/** Factory used by [BrowserSessionManager] to instantiate tab session controllers. */
fun interface TabSessionFactory {
  fun create(
    tabId: BrowserTabId,
    initialUrl: String,
    createdAtMillis: Long,
    onStateChanged: (BrowserTabState) -> Unit,
    onNewTabRequested: (String) -> GeckoSession?,
    onCloseRequested: (BrowserTabId) -> Unit,
  ): TabSessionHandle
}

/** Extended factory supporting private tabs, desktop mode, and group assignment. */
interface AdvancedTabSessionFactory : TabSessionFactory {
  fun createAdvanced(
    tabId: BrowserTabId,
    initialUrl: String,
    createdAtMillis: Long,
    isPrivate: Boolean,
    isDesktopMode: Boolean,
    groupId: TabGroupId?,
    onStateChanged: (BrowserTabState) -> Unit,
    onNewTabRequested: (String, Boolean) -> GeckoSession?,
    onCloseRequested: (BrowserTabId) -> Unit,
  ): TabSessionHandle

  override fun create(
    tabId: BrowserTabId,
    initialUrl: String,
    createdAtMillis: Long,
    onStateChanged: (BrowserTabState) -> Unit,
    onNewTabRequested: (String) -> GeckoSession?,
    onCloseRequested: (BrowserTabId) -> Unit,
  ): TabSessionHandle =
    createAdvanced(
      tabId = tabId,
      initialUrl = initialUrl,
      createdAtMillis = createdAtMillis,
      isPrivate = false,
      isDesktopMode = false,
      groupId = null,
      onStateChanged = onStateChanged,
      onNewTabRequested = { uri, _ -> onNewTabRequested(uri) },
      onCloseRequested = onCloseRequested,
    )
}
