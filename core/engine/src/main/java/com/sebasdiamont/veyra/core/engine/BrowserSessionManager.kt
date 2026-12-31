package com.sebasdiamont.veyra.core.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.GeckoSession

/**
 * Coordinates browser tabs and their underlying session controllers with a single active tab.
 * Designed for multi-tab navigation from day one while keeping zero UI coupling.
 */
class BrowserSessionManager(
  private val sessionFactory: TabSessionFactory,
  private val urlInputParser: UrlInputParser = UrlInputParser(),
  private val clockMillis: () -> Long = System::currentTimeMillis,
  private val tabIdGenerator: () -> BrowserTabId = BrowserTabId::newId,
) {
  constructor(
    runtimeProvider: GeckoRuntimeProvider,
    urlInputParser: UrlInputParser = UrlInputParser(),
    clockMillis: () -> Long = System::currentTimeMillis,
  ) : this(
    sessionFactory =
      TabSessionFactory { tabId, initialUrl, createdAtMillis, onStateChanged, onNewTabRequested, onCloseRequested ->
        GeckoTabSessionController(
          id = tabId,
          runtimeProvider = runtimeProvider,
          initialUrl = initialUrl,
          createdAtMillis = createdAtMillis,
          onStateChanged = onStateChanged,
          onNewTabRequested = onNewTabRequested,
          onCloseRequested = onCloseRequested,
        )
      },
    urlInputParser = urlInputParser,
    clockMillis = clockMillis,
  )

  private val lock = Any()
  private val handles = LinkedHashMap<BrowserTabId, TabSessionHandle>()
  private val tabStates = LinkedHashMap<BrowserTabId, BrowserTabState>()
  private var activeTabId: BrowserTabId? = null

  private val _snapshot = MutableStateFlow(BrowserSessionSnapshot())
  val snapshot: StateFlow<BrowserSessionSnapshot> = _snapshot.asStateFlow()

  val activeTab: BrowserTabState?
    get() = _snapshot.value.activeTab

  /** Creates a new tab, optionally selects it, opens its session, and loads [initialUrl]. */
  fun createTab(
    initialUrl: String? = null,
    select: Boolean = true,
    openImmediately: Boolean = false,
  ): BrowserTabId {
    val tabId = tabIdGenerator()
    val now = clockMillis()
    val normalizedInitialUrl = initialUrl?.trim().orEmpty()

    val handle =
      sessionFactory.create(
        tabId = tabId,
        initialUrl = normalizedInitialUrl,
        createdAtMillis = now,
        onStateChanged = { updated -> handleTabStateChanged(updated) },
        onNewTabRequested = { uri -> handleNewSessionRequest(uri) },
        onCloseRequested = { requestedId -> closeTab(requestedId) },
      )

    synchronized(lock) {
      handles[tabId] = handle
      tabStates[tabId] = handle.state.value
      if (select || activeTabId == null) {
        activeTabId = tabId
        handle.markActive(now)
        tabStates[tabId] = handle.state.value
      }
      publishLocked()
    }

    if (normalizedInitialUrl.isNotEmpty()) {
      handle.loadUri(normalizedInitialUrl)
    } else if (openImmediately) {
      handle.open()
    }

    return tabId
  }

  /** Selects an existing tab as active, returning `false` if the tab does not exist. */
  fun selectTab(tabId: BrowserTabId): Boolean {
    val handle =
      synchronized(lock) {
        val target = handles[tabId] ?: return false
        activeTabId = tabId
        target
      }
    handle.markActive(clockMillis())
    synchronized(lock) {
      if (handles.containsKey(tabId)) {
        tabStates[tabId] = handle.state.value
      }
      publishLocked()
    }
    return true
  }

  /** Closes a tab, releases its underlying session, and updates the active tab deterministically. */
  fun closeTab(tabId: BrowserTabId): Boolean {
    val removedHandle =
      synchronized(lock) {
        val orderedIds = handles.keys.toList()
        val removedIndex = orderedIds.indexOf(tabId)
        if (removedIndex == -1) return false

        val handle = handles.remove(tabId)
        tabStates.remove(tabId)

        if (activeTabId == tabId) {
          val remainingIds = handles.keys.toList()
          activeTabId =
            when {
              remainingIds.isEmpty() -> null
              removedIndex < remainingIds.size -> remainingIds[removedIndex]
              else -> remainingIds.last()
            }
          activeTabId?.let { nextId ->
            handles[nextId]?.markActive(clockMillis())
            handles[nextId]?.let { nextHandle -> tabStates[nextId] = nextHandle.state.value }
          }
        }

        publishLocked()
        handle
      }

    removedHandle?.close()
    return true
  }

  /** Returns the current active tab ID or creates a new blank tab if none exist. */
  fun ensureActiveTab(openImmediately: Boolean = false): BrowserTabId {
    synchronized(lock) {
      activeTabId?.let { existing ->
        if (handles.containsKey(existing)) return existing
      }
    }
    return createTab(select = true, openImmediately = openImmediately)
  }

  /**
   * Parses raw user input (URL vs. search) and dispatches navigation to [tabId] (or the active
   * tab, creating one when needed). Rejected inputs return [UrlParseResult.Rejected] safely.
   */
  fun loadInput(rawInput: String, tabId: BrowserTabId? = null): UrlParseResult {
    val parsed = urlInputParser.parse(rawInput)
    val resolvedUrl =
      when (parsed) {
        is UrlParseResult.LoadUrl -> parsed.url
        is UrlParseResult.Search -> parsed.url
        is UrlParseResult.Rejected -> return parsed
      }

    val targetHandle = resolveOrCreateHandle(tabId)
    targetHandle.loadUri(resolvedUrl)
    return parsed
  }

  fun goBack(tabId: BrowserTabId? = null) {
    resolveHandleOrNull(tabId)?.goBack()
  }

  fun goForward(tabId: BrowserTabId? = null) {
    resolveHandleOrNull(tabId)?.goForward()
  }

  fun reload(tabId: BrowserTabId? = null) {
    resolveHandleOrNull(tabId)?.reload()
  }

  fun stop(tabId: BrowserTabId? = null) {
    resolveHandleOrNull(tabId)?.stop()
  }

  fun getTabState(tabId: BrowserTabId): BrowserTabState? =
    synchronized(lock) { tabStates[tabId] }

  fun getGeckoSessionOrNull(tabId: BrowserTabId? = null): GeckoSession? =
    resolveHandleOrNull(tabId)?.asGeckoSessionOrNull()

  fun closeAllTabs() {
    val toClose =
      synchronized(lock) {
        val list = handles.values.toList()
        handles.clear()
        tabStates.clear()
        activeTabId = null
        publishLocked()
        list
      }
    toClose.forEach { it.close() }
  }

  private fun handleNewSessionRequest(uri: String): GeckoSession? {
    if (!UrlInputParser.isAllowedNavigationUri(uri)) return null
    val newTabId = createTab(initialUrl = null, select = true, openImmediately = true)
    return getGeckoSessionOrNull(newTabId)
  }

  private fun handleTabStateChanged(updated: BrowserTabState) {
    synchronized(lock) {
      if (!handles.containsKey(updated.id)) return
      tabStates[updated.id] = updated
      publishLocked()
    }
  }

  private fun resolveHandleOrNull(tabId: BrowserTabId?): TabSessionHandle? =
    synchronized(lock) {
      val targetId = tabId ?: activeTabId ?: return null
      handles[targetId]
    }

  private fun resolveOrCreateHandle(tabId: BrowserTabId?): TabSessionHandle {
    if (tabId != null) {
      resolveHandleOrNull(tabId)?.let { return it }
    }
    val activeOrCreated = ensureActiveTab(openImmediately = false)
    return synchronized(lock) {
      handles[activeOrCreated]
        ?: error("Expected active tab handle for id=${activeOrCreated.value}")
    }
  }

  private fun publishLocked() {
    _snapshot.value =
      BrowserSessionSnapshot(
        tabs = tabStates.values.toList(),
        activeTabId = activeTabId,
      )
  }
}
