package com.example.engine

import com.sebasdiamont.veyra.core.engine.BrowserSessionManager
import com.sebasdiamont.veyra.core.engine.BrowserTabId
import com.sebasdiamont.veyra.core.engine.BrowserTabState
import com.sebasdiamont.veyra.core.engine.PersistedTabSnapshot
import com.sebasdiamont.veyra.core.engine.TabSessionFactory
import com.sebasdiamont.veyra.core.engine.TabSessionHandle
import com.sebasdiamont.veyra.core.engine.UrlInputParser
import com.sebasdiamont.veyra.core.engine.UrlParseResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.geckoview.GeckoSession

class BrowserSessionManagerTest {

  private class FakeTabSessionHandle(
    override val id: BrowserTabId,
    initialUrl: String,
    createdAtMillis: Long,
    private val onStateChanged: (BrowserTabState) -> Unit,
    private val onCloseRequested: (BrowserTabId) -> Unit,
  ) : TabSessionHandle {
    private val _state =
      MutableStateFlow(
        BrowserTabState(
          id = id,
          url = initialUrl,
          createdAtMillis = createdAtMillis,
          lastActiveAtMillis = createdAtMillis,
        )
      )
    override val state: StateFlow<BrowserTabState> = _state.asStateFlow()

    val loadedUris = mutableListOf<String>()
    var openCount = 0
    var goBackCount = 0
    var goForwardCount = 0
    var reloadCount = 0
    var stopCount = 0
    var closeCount = 0
    var lastActiveFlag: Boolean? = null
    var lastPriorityHighFlag: Boolean? = null
    var flushCount = 0
    var hibernateCount = 0
    var stubFlushedState: String? = null
    var acceptRestoredSessionState: Boolean = false
    val restoredStates = mutableListOf<String>()
    var newWindowCallbackRef: ((String) -> GeckoSession?)? = null

    override fun open() {
      openCount++
      emitUpdate { it.copy(isSessionOpen = true) }
    }

    override fun loadUri(uri: String) {
      open()
      loadedUris.add(uri)
      emitUpdate { it.copy(url = uri, isLoading = true, progress = 10, error = null) }
    }

    override fun goBack() {
      goBackCount++
    }

    override fun goForward() {
      goForwardCount++
    }

    override fun reload() {
      reloadCount++
    }

    override fun stop() {
      stopCount++
      emitUpdate { it.copy(isLoading = false) }
    }

    override fun close() {
      closeCount++
      emitUpdate { it.copy(isSessionOpen = false, isLoading = false) }
    }

    override fun markActive(timestampMillis: Long) {
      emitUpdate { it.copy(lastActiveAtMillis = timestampMillis) }
    }

    override fun setSessionActive(active: Boolean) {
      lastActiveFlag = active
    }

    override fun setPriorityHigh(high: Boolean) {
      lastPriorityHighFlag = high
    }

    override fun flushSessionState(): String? {
      flushCount++
      return stubFlushedState
    }

    override fun restoreSessionStateWithResult(serialized: String): Boolean {
      restoredStates.add(serialized)
      return acceptRestoredSessionState
    }

    override fun hibernate() {
      hibernateCount++
      emitUpdate { it.copy(isSessionOpen = false, isLoading = false) }
    }

    override fun asGeckoSessionOrNull(): GeckoSession? = null

    fun simulateTitleChange(title: String) {
      emitUpdate { it.copy(title = title) }
    }

    fun simulatePageFinish() {
      emitUpdate { it.copy(isLoading = false, progress = 100) }
    }

    fun requestCloseFromContent() {
      onCloseRequested(id)
    }

    private fun emitUpdate(transform: (BrowserTabState) -> BrowserTabState) {
      var updated: BrowserTabState? = null
      _state.update { current -> transform(current).also { updated = it } }
      updated?.let(onStateChanged)
    }
  }

  private class Harness {
    var now = 1_000L
    private var nextId = 1
    val createdHandles = LinkedHashMap<BrowserTabId, FakeTabSessionHandle>()

    val manager =
      BrowserSessionManager(
        sessionFactory =
          TabSessionFactory { tabId, initialUrl, createdAtMillis, onStateChanged, _, onCloseRequested ->
            FakeTabSessionHandle(
                id = tabId,
                initialUrl = initialUrl,
                createdAtMillis = createdAtMillis,
                onStateChanged = onStateChanged,
                onCloseRequested = onCloseRequested,
              )
              .also { createdHandles[tabId] = it }
          },
        urlInputParser = UrlInputParser(),
        clockMillis = { now },
        tabIdGenerator = { BrowserTabId("tab-${nextId++}") },
      )
  }

  @Test
  fun `create select and close tabs maintain deterministic active tab and close handles`() {
    val harness = Harness()
    val tab1 = harness.manager.createTab(initialUrl = "https://example.com")
    harness.now = 2_000L
    val tab2 = harness.manager.createTab(select = false, openImmediately = true)
    harness.now = 3_000L
    val tab3 = harness.manager.createTab(initialUrl = "https://mozilla.org")

    assertEquals(3, harness.manager.snapshot.value.tabs.size)
    assertEquals(tab3, harness.manager.snapshot.value.activeTabId)

    harness.now = 4_000L
    assertTrue(harness.manager.selectTab(tab2))
    assertEquals(tab2, harness.manager.snapshot.value.activeTabId)
    assertEquals(4_000L, harness.manager.getTabState(tab2)?.lastActiveAtMillis)
    assertFalse(harness.manager.selectTab(BrowserTabId("missing")))

    // Closing middle active tab selects next neighbor (tab3).
    assertTrue(harness.manager.closeTab(tab2))
    assertEquals(1, harness.createdHandles[tab2]?.closeCount)
    assertEquals(tab3, harness.manager.snapshot.value.activeTabId)

    // Closing last tab in list selects previous neighbor (tab1).
    assertTrue(harness.manager.closeTab(tab3))
    assertEquals(tab1, harness.manager.snapshot.value.activeTabId)

    // Closing remaining tab leaves activeTab null.
    assertTrue(harness.manager.closeTab(tab1))
    assertNull(harness.manager.snapshot.value.activeTabId)
    assertTrue(harness.manager.snapshot.value.tabs.isEmpty())
    assertFalse(harness.manager.closeTab(tab1))
  }

  @Test
  fun `loadInput resolves url or search creates active tab when empty and ignores rejected input`() {
    val harness = Harness()

    val rejected = harness.manager.loadInput("javascript:alert(1)")
    assertTrue(rejected is UrlParseResult.Rejected)
    assertTrue(harness.manager.snapshot.value.tabs.isEmpty())

    val loadResult = harness.manager.loadInput("example.org/docs")
    assertEquals(UrlParseResult.LoadUrl("https://example.org/docs"), loadResult)
    val activeId = harness.manager.snapshot.value.activeTabId
    assertNotNull(activeId)
    assertEquals(listOf("https://example.org/docs"), harness.createdHandles[activeId]?.loadedUris)

    val searchResult = harness.manager.loadInput("kotlin multiplataforma")
    assertEquals(
      UrlParseResult.Search(
        query = "kotlin multiplataforma",
        url = "https://www.google.com/search?q=kotlin%20multiplataforma",
      ),
      searchResult,
    )
    assertEquals(
      listOf(
        "https://example.org/docs",
        "https://www.google.com/search?q=kotlin%20multiplataforma",
      ),
      harness.createdHandles[activeId]?.loadedUris,
    )
  }

  @Test
  fun `navigation actions delegate cleanly and delegate state updates flow into snapshot`() {
    val harness = Harness()
    val tabId = harness.manager.createTab(initialUrl = "https://example.com")
    val handle = harness.createdHandles.getValue(tabId)

    harness.manager.goBack()
    harness.manager.goForward()
    harness.manager.reload()
    harness.manager.stop()

    assertEquals(1, handle.goBackCount)
    assertEquals(1, handle.goForwardCount)
    assertEquals(1, handle.reloadCount)
    assertEquals(1, handle.stopCount)

    handle.simulateTitleChange("Example Domain")
    handle.simulatePageFinish()

    val active = harness.manager.activeTab
    assertNotNull(active)
    assertEquals("Example Domain", active?.title)
    assertFalse(active!!.isLoading)
    assertEquals(100, active.progress)
  }

  @Test
  fun `onCloseRequest from content and closeAllTabs dispose every session`() {
    val harness = Harness()
    val tab1 = harness.manager.createTab(openImmediately = true)
    val tab2 = harness.manager.createTab(openImmediately = true)

    harness.createdHandles.getValue(tab1).requestCloseFromContent()
    assertEquals(1, harness.createdHandles[tab1]?.closeCount)
    assertEquals(tab2, harness.manager.snapshot.value.activeTabId)

    harness.manager.closeAllTabs()
    assertEquals(1, harness.createdHandles[tab2]?.closeCount)
    assertNull(harness.manager.activeTab)
    assertTrue(harness.manager.snapshot.value.tabs.isEmpty())
  }

  @Test
  fun `goBack closes child tab with openerTabId when history is empty and returns to opener`() {
    val harness = Harness()
    val openerTab = harness.manager.createTab(initialUrl = "https://www.google.com/search?q=veyra")
    val childTab =
      harness.manager.createTab(
        initialUrl = "https://mozilla.org",
        select = true,
        openerTabId = openerTab,
      )

    assertEquals(childTab, harness.manager.snapshot.value.activeTabId)
    assertTrue(harness.manager.canGoBackOrReturnToOpener(childTab))

    // Without native history, goBack closes the child tab and restores the opener tab.
    harness.manager.goBack(childTab)
    assertEquals(1, harness.createdHandles[childTab]?.closeCount)
    assertEquals(openerTab, harness.manager.snapshot.value.activeTabId)
    assertNull(harness.manager.getTabState(childTab))
    assertFalse(harness.manager.canGoBackOrReturnToOpener(openerTab))

    // Even when canGoBack flag is stale, goBack delegates to the active handle.
    harness.manager.goBack(openerTab)
    assertEquals(1, harness.createdHandles[openerTab]?.goBackCount)
  }

  @Test
  fun `only foreground active tab receives active and high priority hints`() {
    val harness = Harness()
    val tab1 = harness.manager.createTab(initialUrl = "https://example.com")
    val tab2 = harness.manager.createTab(initialUrl = "https://mozilla.org", select = true)
    val h1 = harness.createdHandles.getValue(tab1)
    val h2 = harness.createdHandles.getValue(tab2)

    assertEquals(false, h1.lastActiveFlag)
    assertEquals(false, h1.lastPriorityHighFlag)
    assertEquals(true, h2.lastActiveFlag)
    assertEquals(true, h2.lastPriorityHighFlag)

    // Backgrounding the app suspends all sessions.
    harness.manager.setAppInForeground(false)
    assertEquals(false, h1.lastActiveFlag)
    assertEquals(false, h1.lastPriorityHighFlag)
    assertEquals(false, h2.lastActiveFlag)
    assertEquals(false, h2.lastPriorityHighFlag)

    // Returning to foreground resumes only the active tab.
    harness.manager.setAppInForeground(true)
    assertEquals(false, h1.lastActiveFlag)
    assertEquals(true, h2.lastActiveFlag)
    assertEquals(true, h2.lastPriorityHighFlag)

    // Selecting tab1 swaps priority cleanly.
    harness.manager.selectTab(tab1)
    assertEquals(true, h1.lastActiveFlag)
    assertEquals(true, h1.lastPriorityHighFlag)
    assertEquals(false, h2.lastActiveFlag)
    assertEquals(false, h2.lastPriorityHighFlag)
  }

  @Test
  fun `exportPersistableTabs flushes lazy session state and closes preserve flushed state`() {
    val harness = Harness()
    val tab1 = harness.manager.createTab(initialUrl = "https://example.com")
    val h1 = harness.createdHandles.getValue(tab1)
    h1.stubFlushedState = "{\"entries\":[\"https://example.com\"]}"

    val exported = harness.manager.exportPersistableTabs()
    assertEquals(1, exported.size)
    assertEquals("{\"entries\":[\"https://example.com\"]}", exported.first().sessionState)
    assertEquals(1, h1.flushCount)

    // Closing the tab flushes state for recently-closed restore without continuous serialization.
    harness.manager.closeTab(tab1)
    assertEquals(2, h1.flushCount)
    assertEquals(
      "{\"entries\":[\"https://example.com\"]}",
      harness.manager.snapshot.value.recentlyClosedTabs.firstOrNull()?.serializedSessionState,
    )
  }

  @Test
  fun `restorePersistedSession preserves valid session state without calling loadUri and opens only active tab`() {
    var acceptState = true
    var nextId = 1
    val handles = LinkedHashMap<BrowserTabId, FakeTabSessionHandle>()
    val manager =
      BrowserSessionManager(
        sessionFactory =
          TabSessionFactory { tabId, initialUrl, createdAtMillis, onStateChanged, _, onCloseRequested ->
            FakeTabSessionHandle(
                id = tabId,
                initialUrl = initialUrl,
                createdAtMillis = createdAtMillis,
                onStateChanged = onStateChanged,
                onCloseRequested = onCloseRequested,
              )
              .also {
                it.acceptRestoredSessionState = acceptState
                handles[tabId] = it
              }
          },
        tabIdGenerator = { BrowserTabId("tab-${nextId++}") },
      )

    val saved =
      listOf(
        PersistedTabSnapshot(
          tabId = "bg",
          url = "https://example.org",
          title = "Background",
          groupId = null,
          sortOrder = 0,
          isDesktopMode = false,
          isActive = false,
          sessionState = "{\"entries\":[\"https://example.org\"]}",
        ),
        PersistedTabSnapshot(
          tabId = "active",
          url = "https://www.google.com/search?q=Wattpad",
          title = "Wattpad",
          groupId = null,
          sortOrder = 1,
          isDesktopMode = false,
          isActive = true,
          sessionState = "{\"entries\":[\"https://www.google.com/search?q=Wattpad\"]}",
        ),
      )

    manager.restorePersistedSession(
      savedGroups = emptyList(),
      savedTabs = saved,
      openActiveImmediately = true,
    )

    val bgHandle = handles.getValue(BrowserTabId("bg"))
    val activeHandle = handles.getValue(BrowserTabId("active"))
    assertTrue(bgHandle.loadedUris.isEmpty())
    assertTrue(activeHandle.loadedUris.isEmpty())
    assertEquals(0, bgHandle.openCount)
    assertEquals(1, activeHandle.openCount)
    assertEquals(1, activeHandle.restoredStates.size)
  }

  @Test
  fun `hibernateBackgroundTabs releases only inactive non-private tabs and selectTab wakes them`() {
    val harness = Harness()
    val tab1 = harness.manager.createTab(initialUrl = "https://example.com")
    val tab2 = harness.manager.createTab(initialUrl = "https://wattpad.com", select = true)
    val h1 = harness.createdHandles.getValue(tab1)
    val h2 = harness.createdHandles.getValue(tab2)

    harness.manager.hibernateBackgroundTabs()
    assertEquals(1, h1.hibernateCount)
    assertEquals(0, h2.hibernateCount)
    assertFalse(harness.manager.getTabState(tab1)!!.isSessionOpen)
    assertTrue(harness.manager.getTabState(tab2)!!.isSessionOpen)

    val openBeforeWake = h1.openCount
    assertTrue(harness.manager.selectTab(tab1))
    assertEquals(openBeforeWake + 1, h1.openCount)
  }

  @Test
  fun `intent fallback extraction allows only safe http or https fallbacks`() {
    val safeIntent =
      "intent://open#Intent;scheme=https;package=com.example;S.browser_fallback_url=https%3A%2F%2Fwww.wattpad.com%2Flogin;end"
    assertEquals("https://www.wattpad.com/login", UrlInputParser.extractIntentFallbackUrl(safeIntent))

    val unsafeIntent =
      "intent://open#Intent;S.browser_fallback_url=javascript%3Aalert(1);end"
    assertNull(UrlInputParser.extractIntentFallbackUrl(unsafeIntent))
    assertTrue(UrlInputParser.isSubframeSafeInternalUri("about:srcdoc"))
    assertTrue(UrlInputParser.isTrustedAuthHost("https://accounts.google.com/ServiceLogin"))
    assertFalse(UrlInputParser.isTrustedAuthHost("https://evil-accounts.google.com.attacker.test"))
  }

  @Test
  fun `goBack returns to previous tab in tabBackStack when history is empty and no opener exists`() {
    val harness = Harness()
    val tab1 = harness.manager.createTab(initialUrl = "https://www.google.com/search?q=wattpad")
    val tab2 = harness.manager.createTab(initialUrl = "https://www.wattpad.com", select = true)
    assertEquals(tab2, harness.manager.snapshot.value.activeTabId)
    assertTrue(harness.manager.snapshot.value.hasPreviousTabInStack)
    assertTrue(harness.manager.canGoBackOrReturnToOpener(tab2))

    harness.manager.goBack(tab2)
    assertEquals(tab1, harness.manager.snapshot.value.activeTabId)
    assertNotNull(harness.manager.getTabState(tab2))
    assertFalse(harness.manager.snapshot.value.hasPreviousTabInStack)
  }
}
