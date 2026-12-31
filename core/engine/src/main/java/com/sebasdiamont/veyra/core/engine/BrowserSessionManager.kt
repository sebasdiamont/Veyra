package com.sebasdiamont.veyra.core.engine

import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.GeckoSession

/**
 * Coordinates browser tabs, private tabs, tab groups, recently closed tabs, thumbnails, and
 * persistence snapshots using real [GeckoSession] controllers while remaining UI-free.
 */
class BrowserSessionManager(
  private val sessionFactory: TabSessionFactory,
  private var urlInputParser: UrlInputParser = UrlInputParser(),
  private val clockMillis: () -> Long = System::currentTimeMillis,
  private val tabIdGenerator: () -> BrowserTabId = BrowserTabId::newId,
  private val groupIdGenerator: () -> TabGroupId = TabGroupId::newId,
  private val maxClosedTabHistory: Int = 12,
  private val maxThumbnailsInMemory: Int = 16,
) {
  constructor(
    runtimeProvider: GeckoRuntimeProvider,
    urlInputParser: UrlInputParser = UrlInputParser(),
    clockMillis: () -> Long = System::currentTimeMillis,
    sessionCallbacks: BrowserSessionCallbacks = object : BrowserSessionCallbacks {},
  ) : this(
    sessionFactory =
      object : AdvancedTabSessionFactory {
        override fun createAdvanced(
          tabId: BrowserTabId,
          initialUrl: String,
          createdAtMillis: Long,
          isPrivate: Boolean,
          isDesktopMode: Boolean,
          groupId: TabGroupId?,
          onStateChanged: (BrowserTabState) -> Unit,
          onNewTabRequested: (String, Boolean) -> GeckoSession?,
          onCloseRequested: (BrowserTabId) -> Unit,
        ): TabSessionHandle =
          GeckoTabSessionController(
            id = tabId,
            runtimeProvider = runtimeProvider,
            initialUrl = initialUrl,
            createdAtMillis = createdAtMillis,
            isPrivate = isPrivate,
            initialDesktopMode = isDesktopMode,
            initialGroupId = groupId,
            sessionCallbacks = sessionCallbacks,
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
  private val groups = LinkedHashMap<TabGroupId, TabGroup>()
  private val closedTabs = ArrayDeque<ClosedTabSnapshot>()
  private val tabBackStack = ArrayDeque<BrowserTabId>()
  private val thumbnails = LinkedHashMap<BrowserTabId, Bitmap>(16, 0.75f, true)
  private var activeTabId: BrowserTabId? = null
  private var appInForeground: Boolean = true

  private val _snapshot = MutableStateFlow(BrowserSessionSnapshot())
  val snapshot: StateFlow<BrowserSessionSnapshot> = _snapshot.asStateFlow()

  private val _thumbnailsVersion = MutableStateFlow(0L)
  val thumbnailsVersion: StateFlow<Long> = _thumbnailsVersion.asStateFlow()

  val activeTab: BrowserTabState?
    get() = _snapshot.value.activeTab

  /** Notifies GeckoView sessions when the app moves to/from background to cut CPU, GPU, and RAM use. */
  fun setAppInForeground(inForeground: Boolean) {
    val assignments =
      synchronized(lock) {
        if (appInForeground == inForeground) return
        appInForeground = inForeground
        collectSessionPriorityAssignmentsLocked()
      }
    applySessionPriorityAssignments(assignments)
  }

  fun updateSearchEngine(searchEngine: SearchEngineConfig) {
    urlInputParser = UrlInputParser(searchEngine)
  }

  /** Creates a new tab (normal or private), optionally selects it, and loads [initialUrl]. */
  fun createTab(
    initialUrl: String? = null,
    select: Boolean = true,
    openImmediately: Boolean = false,
    isPrivate: Boolean = false,
    isDesktopMode: Boolean = false,
    groupId: TabGroupId? = null,
    restoredSessionState: String? = null,
    preferredTabId: BrowserTabId? = null,
    openerTabId: BrowserTabId? = null,
  ): BrowserTabId {
    val tabId = preferredTabId ?: tabIdGenerator()
    val now = clockMillis()
    val normalizedInitialUrl = initialUrl?.trim().orEmpty()
    val effectiveGroupId = if (isPrivate) null else groupId

    val handle =
      if (sessionFactory is AdvancedTabSessionFactory) {
        sessionFactory.createAdvanced(
          tabId = tabId,
          initialUrl = normalizedInitialUrl,
          createdAtMillis = now,
          isPrivate = isPrivate,
          isDesktopMode = isDesktopMode,
          groupId = effectiveGroupId,
          onStateChanged = { updated -> handleTabStateChanged(updated) },
          onNewTabRequested = { uri, privateFlag ->
            handleNewSessionRequest(uri, privateFlag, openerTabId = tabId)
          },
          onCloseRequested = { requestedId -> closeTab(requestedId) },
        )
      } else {
        sessionFactory.create(
          tabId = tabId,
          initialUrl = normalizedInitialUrl,
          createdAtMillis = now,
          onStateChanged = { updated -> handleTabStateChanged(updated) },
          onNewTabRequested = { uri ->
            handleNewSessionRequest(uri, false, openerTabId = tabId)
          },
          onCloseRequested = { requestedId -> closeTab(requestedId) },
        )
      }

    val priorityAssignments =
      synchronized(lock) {
        handles[tabId] = handle
        val validOpenerId = openerTabId?.takeIf { it != tabId && handles.containsKey(it) }
        tabStates[tabId] =
          handle.state.value.let { base ->
            if (sessionFactory is AdvancedTabSessionFactory) {
              base.copy(openerTabId = validOpenerId)
            } else {
              base.copy(
                isPrivate = isPrivate,
                isDesktopMode = isDesktopMode,
                groupId = effectiveGroupId,
                openerTabId = validOpenerId,
              )
            }
          }
        if (select || activeTabId == null) {
          val previousActive = activeTabId
          if (previousActive != null && previousActive != tabId && handles.containsKey(previousActive)) {
            pushTabHistoryLocked(previousActive)
          }
          activeTabId = tabId
          handle.markActive(now)
          tabStates[tabId] = mergeLocalMetaLocked(tabId, handle.state.value)
        }
        publishLocked()
        collectSessionPriorityAssignmentsLocked()
      }
    applySessionPriorityAssignments(priorityAssignments)

    val stateRestored =
      if (!restoredSessionState.isNullOrBlank() && !isPrivate) {
        handle.restoreSessionStateWithResult(restoredSessionState)
      } else {
        false
      }

    if (stateRestored) {
      // Avoid calling loadUri right after restoreState so GeckoView preserves history and cache.
      if (openImmediately) {
        handle.open()
      }
    } else if (normalizedInitialUrl.isNotEmpty()) {
      handle.loadUri(normalizedInitialUrl)
    } else if (openImmediately) {
      handle.open()
    }

    return tabId
  }

  /** Selects an existing tab as active, returning `false` if the tab does not exist. */
  fun selectTab(tabId: BrowserTabId): Boolean {
    return selectTabInternal(tabId = tabId, recordHistory = true)
  }

  private fun selectTabInternal(tabId: BrowserTabId, recordHistory: Boolean): Boolean {
    val (handle, shouldWake) =
      synchronized(lock) {
        val target = handles[tabId] ?: return false
        val previousActive = activeTabId
        if (recordHistory && previousActive != null && previousActive != tabId && handles.containsKey(previousActive)) {
          pushTabHistoryLocked(previousActive)
        }
        activeTabId = tabId
        val st = tabStates[tabId]
        val needsOpen = st != null && !st.isSessionOpen && st.url.isNotBlank()
        target to needsOpen
      }
    handle.markActive(clockMillis())
    val assignments =
      synchronized(lock) {
        if (handles.containsKey(tabId)) {
          tabStates[tabId] = mergeLocalMetaLocked(tabId, handle.state.value)
        }
        publishLocked()
        collectSessionPriorityAssignmentsLocked()
      }
    applySessionPriorityAssignments(assignments)
    if (shouldWake) {
      handle.open()
    }
    return true
  }

  /** Closes a single tab, saves a restore snapshot for non-private tabs, and disposes its session. */
  fun closeTab(tabId: BrowserTabId): Boolean {
    val handleToFlush = synchronized(lock) { handles[tabId] }
    val flushedSessionState =
      if (handleToFlush != null && synchronized(lock) { tabStates[tabId]?.isPrivate == false }) {
        handleToFlush.flushSessionState()
      } else {
        null
      }
    val (removedHandle, priorityAssignments) =
      synchronized(lock) {
        val orderedIds = handles.keys.toList()
        val removedIndex = orderedIds.indexOf(tabId)
        if (removedIndex == -1) return false

        val previousState = tabStates[tabId]
        if (previousState != null && !previousState.isPrivate &&
          previousState.url.isNotBlank() &&
          previousState.url != UrlInputParser.ABOUT_BLANK
        ) {
          closedTabs.addFirst(
            ClosedTabSnapshot(
              url = previousState.url,
              title = previousState.displayTitle,
              isDesktopMode = previousState.isDesktopMode,
              groupId = previousState.groupId,
              serializedSessionState = flushedSessionState ?: previousState.serializedSessionState,
              closedAtMillis = clockMillis(),
            )
          )
          while (closedTabs.size > maxClosedTabHistory) {
            closedTabs.removeLast()
          }
        }

        val handle = handles.remove(tabId)
        tabStates.remove(tabId)
        thumbnails.remove(tabId)
        tabBackStack.removeAll { it == tabId }

        // Clear dangling opener references pointing to the closed tab.
        tabStates.entries.toList().forEach { (id, state) ->
          if (state.openerTabId == tabId) {
            tabStates[id] = state.copy(openerTabId = null)
          }
        }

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
            handles[nextId]?.let { nextHandle ->
              tabStates[nextId] = mergeLocalMetaLocked(nextId, nextHandle.state.value)
            }
          }
        }

        publishLocked()
        handle to collectSessionPriorityAssignmentsLocked()
      }

    removedHandle?.close()
    applySessionPriorityAssignments(priorityAssignments)
    bumpThumbnailVersion()
    return true
  }

  /** Closes all tabs except [keepTabId] (preserving normal vs. private scope when requested). */
  fun closeOtherTabs(keepTabId: BrowserTabId, samePrivateScopeOnly: Boolean = false) {
    val toClose =
      synchronized(lock) {
        val keepState = tabStates[keepTabId] ?: return
        val ids =
          tabStates.values
            .filter { tab ->
              tab.id != keepTabId &&
                (!samePrivateScopeOnly || tab.isPrivate == keepState.isPrivate)
            }
            .map { it.id }
        ids
      }
    toClose.forEach { closeTab(it) }
    selectTab(keepTabId)
  }

  /** Restores the most recently closed non-private tab. Returns its new ID, or `null` if none. */
  fun restoreLastClosedTab(): BrowserTabId? {
    val snapshot =
      synchronized(lock) {
        if (closedTabs.isEmpty()) return null
        closedTabs.removeFirst()
      }
    val validGroup = synchronized(lock) { snapshot.groupId?.takeIf { groups.containsKey(it) } }
    val restoredId =
      createTab(
        initialUrl = snapshot.url,
        select = true,
        isPrivate = false,
        isDesktopMode = snapshot.isDesktopMode,
        groupId = validGroup,
        restoredSessionState = snapshot.serializedSessionState,
      )
    synchronized(lock) { publishLocked() }
    return restoredId
  }

  fun closeAllPrivateTabs() {
    val ids = synchronized(lock) { tabStates.values.filter { it.isPrivate }.map { it.id } }
    ids.forEach { closeTab(it) }
  }

  fun ensureActiveTab(openImmediately: Boolean = false): BrowserTabId {
    synchronized(lock) {
      activeTabId?.let { existing ->
        if (handles.containsKey(existing)) return existing
      }
    }
    return createTab(select = true, openImmediately = openImmediately)
  }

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

  fun hasPreviousTabInStack(): Boolean =
    synchronized(lock) {
      val current = activeTabId
      tabBackStack.any { id -> id != current && handles.containsKey(id) }
    }

  fun canGoBackOrReturnToOpener(tabId: BrowserTabId? = null): Boolean =
    synchronized(lock) {
      val targetId = tabId ?: activeTabId ?: return false
      val state = tabStates[targetId] ?: return false
      val handle = handles[targetId]
      val handleCanGoBack = handle?.canGoBack() == true
      if (state.canGoBack || handleCanGoBack) return true
      val openerId = state.openerTabId
      if (openerId != null && handles.containsKey(openerId)) return true
      tabBackStack.any { id -> id != targetId && handles.containsKey(id) }
    }

  /**
   * Navigates back with strict priority:
   * 1) Active tab page history (`canGoBack` / internal fallback stack),
   * 2) Close a child tab spawned by `target="_blank"`/`window.open` and return to opener,
   * 3) Pop the previous tab from [tabBackStack].
   * Always delegates to the active handle if page history may exist natively or via fallback stack.
   */
  fun goBack(tabId: BrowserTabId? = null) {
    val action: Triple<TabSessionHandle?, BrowserTabId?, BrowserTabId?> =
      synchronized(lock) {
        val targetId = tabId ?: activeTabId ?: return
        val state = tabStates[targetId]
        val handle = handles[targetId]
        val openerId = state?.openerTabId?.takeIf { handles.containsKey(it) }
        val handleCanGoBack = handle?.canGoBack() == true
        val effectiveCanGoBack = (state?.canGoBack == true) || handleCanGoBack
        when {
          effectiveCanGoBack ->
            Triple(handle, null, null)
          state != null && !effectiveCanGoBack && openerId != null ->
            Triple(null, targetId, openerId)
          state != null && !effectiveCanGoBack && targetId == activeTabId -> {
            val prevFromStack = popPreviousValidTabLocked(exclude = targetId)
            if (prevFromStack != null) Triple(null, null, prevFromStack)
            else Triple(handle, null, null)
          }
          else ->
            Triple(handle, null, null)
        }
      }
    val (handle, childToClose, targetToSelect) = action
    if (handle != null) {
      handle.goBack()
    } else if (childToClose != null && targetToSelect != null) {
      closeTab(childToClose)
      selectTabInternal(targetToSelect, recordHistory = false)
    } else if (targetToSelect != null) {
      selectTabInternal(targetToSelect, recordHistory = false)
    }
  }

  fun goForward(tabId: BrowserTabId? = null) {
    resolveHandleOrNull(tabId)?.goForward()
  }

  fun reload(tabId: BrowserTabId? = null) {
    resolveHandleOrNull(tabId)?.reload()
  }

  fun reloadBypassCache(tabId: BrowserTabId? = null) {
    resolveHandleOrNull(tabId)?.reloadBypassCache()
  }

  fun stop(tabId: BrowserTabId? = null) {
    resolveHandleOrNull(tabId)?.stop()
  }

  fun setDesktopMode(enabled: Boolean, tabId: BrowserTabId? = null) {
    val targetId = tabId ?: activeTabId ?: return
    resolveHandleOrNull(targetId)?.setDesktopMode(enabled)
    synchronized(lock) {
      tabStates[targetId]?.let { current ->
        tabStates[targetId] = current.copy(isDesktopMode = enabled)
        publishLocked()
      }
    }
  }

  fun findInPage(query: String, backwards: Boolean = false, tabId: BrowserTabId? = null) {
    resolveHandleOrNull(tabId)?.findInPage(query, backwards)
  }

  fun clearFindInPage(tabId: BrowserTabId? = null) {
    resolveHandleOrNull(tabId)?.clearFindInPage()
  }

  fun translatePage(sourceLang: String?, targetLang: String, tabId: BrowserTabId? = null) {
    resolveHandleOrNull(tabId)?.translatePage(sourceLang, targetLang)
  }

  fun restoreOriginalLanguage(tabId: BrowserTabId? = null) {
    resolveHandleOrNull(tabId)?.restoreOriginalLanguage()
  }

  fun setReaderModeActive(active: Boolean, tabId: BrowserTabId? = null) {
    val targetId = tabId ?: activeTabId ?: return
    resolveHandleOrNull(targetId)?.setReaderModeActive(active)
    synchronized(lock) {
      tabStates[targetId]?.let { current ->
        tabStates[targetId] = current.copy(isReaderModeActive = active)
        publishLocked()
      }
    }
  }

  // --- Tab groups ---

  fun createGroup(name: String, color: TabGroupColor = TabGroupColor.PURPLE): TabGroup {
    val group =
      TabGroup(
        id = groupIdGenerator(),
        name = name.trim().ifBlank { "Grupo" },
        color = color,
        createdAtMillis = clockMillis(),
      )
    synchronized(lock) {
      groups[group.id] = group
      publishLocked()
    }
    return group
  }

  fun renameGroup(groupId: TabGroupId, name: String, color: TabGroupColor? = null) {
    synchronized(lock) {
      val current = groups[groupId] ?: return
      groups[groupId] =
        current.copy(
          name = name.trim().ifBlank { current.name },
          color = color ?: current.color,
        )
      publishLocked()
    }
  }

  fun moveTabToGroup(tabId: BrowserTabId, groupId: TabGroupId?) {
    val handle =
      synchronized(lock) {
        val current = tabStates[tabId] ?: return
        if (current.isPrivate) return
        val resolvedGroup = groupId?.takeIf { groups.containsKey(it) }
        tabStates[tabId] = current.copy(groupId = resolvedGroup)
        publishLocked()
        handles[tabId]
      }
    handle?.setGroupId(groupId)
  }

  fun deleteGroup(groupId: TabGroupId) {
    val affectedHandles =
      synchronized(lock) {
        if (groups.remove(groupId) == null) return
        val list = mutableListOf<TabSessionHandle>()
        tabStates.entries.toList().forEach { (id, state) ->
          if (state.groupId == groupId) {
            tabStates[id] = state.copy(groupId = null)
            handles[id]?.let(list::add)
          }
        }
        publishLocked()
        list
      }
    affectedHandles.forEach { it.setGroupId(null) }
  }

  // --- Thumbnails (bounded LRU in memory) ---

  fun storeThumbnail(tabId: BrowserTabId, bitmap: Bitmap) {
    if (bitmap.isRecycled) return
    val stored =
      synchronized(lock) {
        if (!handles.containsKey(tabId)) return@synchronized false
        thumbnails[tabId] = bitmap
        while (thumbnails.size > maxThumbnailsInMemory) {
          val oldestKey = thumbnails.entries.firstOrNull()?.key ?: break
          thumbnails.remove(oldestKey)
        }
        true
      }
    if (stored) bumpThumbnailVersion()
  }

  fun getThumbnail(tabId: BrowserTabId): Bitmap? =
    synchronized(lock) { thumbnails[tabId]?.takeUnless { it.isRecycled } }

  /** Evicts oldest cached tab thumbnails under system memory pressure (`onTrimMemory`). */
  fun trimThumbnails(keepCount: Int) {
    val targetKeep = keepCount.coerceAtLeast(0)
    val removedAny =
      synchronized(lock) {
        var changed = false
        while (thumbnails.size > targetKeep) {
          val oldestKey = thumbnails.entries.firstOrNull()?.key ?: break
          thumbnails.remove(oldestKey)
          changed = true
        }
        changed
      }
    if (removedAny) bumpThumbnailVersion()
  }

  // --- Persistence snapshots (normal tabs only; private tabs are never exported) ---

  fun exportPersistableTabs(): List<PersistedTabSnapshot> {
    val entries =
      synchronized(lock) {
        tabStates.values
          .filterNot { it.isPrivate }
          .mapIndexed { index, tab -> Triple(index, tab, handles[tab.id]) }
      }
    val currentActiveId = synchronized(lock) { activeTabId }
    return entries.map { (index, tab, handle) ->
      PersistedTabSnapshot(
        tabId = tab.id.value,
        url = tab.url,
        title = tab.title,
        groupId = tab.groupId?.value,
        sortOrder = index,
        isDesktopMode = tab.isDesktopMode,
        isActive = tab.id == currentActiveId,
        sessionState = handle?.flushSessionState() ?: tab.serializedSessionState,
      )
    }
  }

  fun exportGroups(): List<TabGroup> = synchronized(lock) { groups.values.toList() }

  fun restorePersistedSession(
    savedGroups: List<TabGroup>,
    savedTabs: List<PersistedTabSnapshot>,
    openActiveImmediately: Boolean = false,
  ) {
    if (savedTabs.isEmpty()) return
    synchronized(lock) {
      if (handles.isNotEmpty()) return
      savedGroups.forEach { groups[it.id] = it }
    }
    val ordered = savedTabs.sortedBy { it.sortOrder }
    val activeSnap = ordered.firstOrNull { it.isActive } ?: ordered.last()
    var restoredActiveId: BrowserTabId? = null
    ordered.forEach { snap ->
      val preferredId = BrowserTabId(snap.tabId)
      val groupId = snap.groupId?.let { TabGroupId(it) }?.takeIf { synchronized(lock) { groups.containsKey(it) } }
      val isSelected = snap.tabId == activeSnap.tabId
      createTab(
        initialUrl = snap.url.takeIf { it.isNotBlank() },
        select = isSelected,
        openImmediately = openActiveImmediately && isSelected,
        isPrivate = false,
        isDesktopMode = snap.isDesktopMode,
        groupId = groupId,
        restoredSessionState = snap.sessionState,
        preferredTabId = preferredId,
      )
      synchronized(lock) {
        tabStates[preferredId]?.let { tabStates[preferredId] = it.copy(title = snap.title) }
      }
      if (isSelected) restoredActiveId = preferredId
    }
    if (restoredActiveId != null) {
      selectTab(restoredActiveId)
    } else {
      synchronized(lock) { publishLocked() }
    }
  }

  /** Releases native sessions of inactive non-private tabs while keeping their saved state intact. */
  fun hibernateBackgroundTabs() {
    val backgroundHandles =
      synchronized(lock) {
        val currentActive = activeTabId
        handles.entries
          .filter { (id, _) -> id != currentActive && tabStates[id]?.isPrivate == false }
          .map { it.value }
      }
    backgroundHandles.forEach { it.hibernate() }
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
        thumbnails.clear()
        tabBackStack.clear()
        activeTabId = null
        publishLocked()
        list
      }
    toClose.forEach { it.close() }
    bumpThumbnailVersion()
  }

  private fun handleNewSessionRequest(
    uri: String,
    isPrivate: Boolean,
    openerTabId: BrowserTabId,
  ): GeckoSession? {
    val trimmed = uri.trim()
    val allowed = trimmed.isEmpty() || UrlInputParser.isAllowedNavigationUri(trimmed)
    if (!allowed) return null
    val newTabId =
      createTab(
        initialUrl = null,
        select = true,
        openImmediately = false,
        isPrivate = isPrivate,
        openerTabId = openerTabId,
      )
    val handle = synchronized(lock) { handles[newTabId] } ?: return null
    // GeckoView requires onNewSession to return a freshly created, UNOPENED GeckoSession.
    val newSession = handle.prepareNewWindowSession() ?: return null
    if (trimmed.isNotEmpty() && !trimmed.equals(UrlInputParser.ABOUT_BLANK, ignoreCase = true)) {
      synchronized(lock) {
        tabStates[newTabId]?.let {
          tabStates[newTabId] = it.copy(url = trimmed, isLoading = true, progress = 5)
          publishLocked()
        }
      }
    }
    return newSession
  }

  private fun handleTabStateChanged(updated: BrowserTabState) {
    synchronized(lock) {
      if (!handles.containsKey(updated.id)) return
      val merged = mergeLocalMetaLocked(updated.id, updated)
      if (tabStates[updated.id] == merged) return
      tabStates[updated.id] = merged
      publishLocked()
    }
  }

  private fun mergeLocalMetaLocked(tabId: BrowserTabId, incoming: BrowserTabState): BrowserTabState {
    val existing = tabStates[tabId] ?: return incoming
    val preservedOpener =
      existing.openerTabId?.takeIf { handles.containsKey(it) && it != tabId }
    if (sessionFactory is AdvancedTabSessionFactory) {
      return if (incoming.openerTabId == preservedOpener) incoming
      else incoming.copy(openerTabId = preservedOpener)
    }
    return incoming.copy(
      isPrivate = existing.isPrivate,
      isDesktopMode = existing.isDesktopMode,
      groupId = existing.groupId,
      isReaderModeActive = existing.isReaderModeActive,
      openerTabId = preservedOpener,
    )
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

  private fun bumpThumbnailVersion() {
    _thumbnailsVersion.value += 1L
  }

  private fun collectSessionPriorityAssignmentsLocked(): List<Pair<TabSessionHandle, Boolean>> =
    handles.entries.map { (id, handle) ->
      handle to (appInForeground && id == activeTabId)
    }

  private fun applySessionPriorityAssignments(assignments: List<Pair<TabSessionHandle, Boolean>>) {
    assignments.forEach { (handle, isForegroundActive) ->
      handle.setSessionActive(isForegroundActive)
      handle.setPriorityHigh(isForegroundActive)
    }
  }

  private fun pushTabHistoryLocked(tabId: BrowserTabId) {
    tabBackStack.removeAll { it == tabId }
    tabBackStack.addLast(tabId)
    while (tabBackStack.size > MAX_TAB_BACK_STACK) {
      tabBackStack.removeFirst()
    }
  }

  private fun popPreviousValidTabLocked(exclude: BrowserTabId): BrowserTabId? {
    while (tabBackStack.isNotEmpty()) {
      val candidate = tabBackStack.removeLast()
      if (candidate != exclude && handles.containsKey(candidate)) {
        return candidate
      }
    }
    return null
  }

  private fun publishLocked() {
    val current = activeTabId
    val hasPrevTab = tabBackStack.any { id -> id != current && handles.containsKey(id) }
    _snapshot.value =
      BrowserSessionSnapshot(
        tabs = tabStates.values.toList(),
        activeTabId = activeTabId,
        groups = groups.values.toList(),
        recentlyClosedTabs = closedTabs.toList(),
        hasPreviousTabInStack = hasPrevTab,
      )
  }

  companion object {
    private const val MAX_TAB_BACK_STACK = 24
  }
}
