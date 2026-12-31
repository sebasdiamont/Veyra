package com.sebasdiamont.veyra.core.engine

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

/** High-level transport security state derived from GeckoView's SecurityInformation. */
enum class BrowserSecurityStatus {
  UNKNOWN,
  INSECURE,
  SECURE,
  MIXED_CONTENT,
  SECURITY_EXCEPTION,
}

/** Immutable snapshot of the active page's security indicators. */
data class BrowserSecurityState(
  val status: BrowserSecurityStatus = BrowserSecurityStatus.UNKNOWN,
  val host: String? = null,
  val origin: String? = null,
  val isException: Boolean = false,
)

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
  val createdAtMillis: Long = System.currentTimeMillis(),
  val lastActiveAtMillis: Long = createdAtMillis,
) {
  val displayTitle: String
    get() = title.trim().ifBlank { url.trim() }
}

/** Reactive aggregate snapshot exposed by [BrowserSessionManager] for multi-tab UIs. */
data class BrowserSessionSnapshot(
  val tabs: List<BrowserTabState> = emptyList(),
  val activeTabId: BrowserTabId? = null,
) {
  val activeTab: BrowserTabState?
    get() = activeTabId?.let { id -> tabs.firstOrNull { it.id == id } }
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

    val DEFAULT: SearchEngineConfig = DUCK_DUCK_GO
  }
}

/** Outcome of classifying raw omnibox text into navigation, search, or rejection. */
sealed interface UrlParseResult {
  data class LoadUrl(val url: String) : UrlParseResult

  data class Search(val query: String, val url: String) : UrlParseResult

  data class Rejected(val rawInput: String, val reason: String) : UrlParseResult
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

  fun goForward()

  fun reload()

  fun stop()

  fun close()

  fun markActive(timestampMillis: Long)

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
