package com.example.engine

import com.sebasdiamont.veyra.core.engine.AdvancedTabSessionFactory
import com.sebasdiamont.veyra.core.engine.BrowserSessionManager
import com.sebasdiamont.veyra.core.engine.BrowserTabId
import com.sebasdiamont.veyra.core.engine.BrowserTabState
import com.sebasdiamont.veyra.core.engine.SearchEngineConfig
import com.sebasdiamont.veyra.core.engine.TabGroupColor
import com.sebasdiamont.veyra.core.engine.TabGroupId
import com.sebasdiamont.veyra.core.engine.TabSessionHandle
import com.sebasdiamont.veyra.core.engine.UrlInputParser
import com.sebasdiamont.veyra.core.engine.UrlParseResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.geckoview.GeckoSession

class BrowserExpansionEngineTest {

  @Test
  fun `url parser recognizes external app schemes and extracts domains`() {
    assertTrue(UrlInputParser.isExternalAppScheme("mailto:hola@veyra.dev"))
    assertTrue(UrlInputParser.isExternalAppScheme("tel:+123456789"))
    assertTrue(UrlInputParser.isExternalAppScheme("sms:5551234"))
    assertTrue(UrlInputParser.isExternalAppScheme("geo:0,0?q=Madrid"))
    assertFalse(UrlInputParser.isExternalAppScheme("https://veyra.dev"))
    assertFalse(UrlInputParser.isExternalAppScheme("javascript:alert(1)"))

    assertEquals("mozilla.org", UrlInputParser.extractDomain("https://www.mozilla.org/es/"))
    assertEquals("docs.veyra.dev", UrlInputParser.extractDomain("http://docs.veyra.dev:8080/guide"))
    assertEquals("", UrlInputParser.extractDomain("about:blank"))
  }

  @Test
  fun `search engine presets and custom template build valid URLs`() {
    val bing = SearchEngineConfig.fromKey("BING")
    assertTrue(bing.buildSearchUrl("kotlin multiplatform").startsWith("https://www.bing.com/search?q="))

    val ecosia = SearchEngineConfig.fromKey("ECOSIA")
    assertTrue(ecosia.buildSearchUrl("privacidad").startsWith("https://www.ecosia.org/search?q="))

    val custom = SearchEngineConfig.fromKey("CUSTOM", "https://search.example/find?term={query}")
    assertEquals("https://search.example/find?term=veyra%20app", custom.buildSearchUrl("veyra app"))

    // Invalid custom template falls back safely to default DuckDuckGo
    val fallback = SearchEngineConfig.fromKey("CUSTOM", "javascript:alert('{query}')")
    assertEquals(SearchEngineConfig.DUCK_DUCK_GO, fallback)

    val parser = UrlInputParser(custom)
    val parsed = parser.parse("navegador android")
    assertTrue(parsed is UrlParseResult.Search)
    assertEquals("https://search.example/find?term=navegador%20android", (parsed as UrlParseResult.Search).url)
  }

  @Test
  fun `private tabs are excluded from persistence and closed tabs restore works for normal tabs`() {
    val handles = mutableMapOf<BrowserTabId, RecordingTabHandle>()
    val manager =
      BrowserSessionManager(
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
              RecordingTabHandle(tabId, initialUrl, isPrivate, isDesktopMode, groupId, onStateChanged)
                .also { handles[tabId] = it }
          }
      )

    val normalA = manager.createTab(initialUrl = "https://alpha.example", select = true)
    val normalB = manager.createTab(initialUrl = "https://beta.example", select = false)
    val priv = manager.createTab(initialUrl = "https://secret.example", select = true, isPrivate = true)

    assertEquals(normalA, handles.getValue(normalA).id)
    assertEquals(2, manager.snapshot.value.normalTabs.size)
    assertEquals(1, manager.snapshot.value.privateTabs.size)

    // Private tab must NEVER be exported for persistence
    val exported = manager.exportPersistableTabs()
    assertEquals(2, exported.size)
    assertTrue(exported.none { it.url.contains("secret.example") })

    // Closing a private tab must NOT add it to recently closed history
    assertTrue(manager.closeTab(priv))
    assertTrue(manager.snapshot.value.recentlyClosedTabs.isEmpty())

    // Closing a normal tab records it and allows restore
    assertTrue(manager.closeTab(normalB))
    assertEquals(1, manager.snapshot.value.recentlyClosedTabs.size)
    val restoredId = manager.restoreLastClosedTab()
    assertNotNull(restoredId)
    assertEquals("https://beta.example", manager.getTabState(restoredId!!)?.url)
  }

  @Test
  fun `tab groups create rename move delete and close other tabs work cleanly`() {
    val handles = mutableMapOf<BrowserTabId, RecordingTabHandle>()
    val manager =
      BrowserSessionManager(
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
              RecordingTabHandle(tabId, initialUrl, isPrivate, isDesktopMode, groupId, onStateChanged)
                .also { handles[tabId] = it }
          }
      )

    val group = manager.createGroup("Trabajo", TabGroupColor.INDIGO)
    val tab1 = manager.createTab("https://one.example", groupId = group.id)
    val tab2 = manager.createTab("https://two.example")
    val tab3 = manager.createTab("https://three.example")

    manager.renameGroup(group.id, "Estudio", TabGroupColor.TEAL)
    assertEquals("Estudio", manager.snapshot.value.groups.first().name)
    assertEquals(TabGroupColor.TEAL, manager.snapshot.value.groups.first().color)

    manager.moveTabToGroup(tab2, group.id)
    assertEquals(group.id, manager.getTabState(tab2)?.groupId)

    manager.deleteGroup(group.id)
    assertNull(manager.getTabState(tab1)?.groupId)
    assertNull(manager.getTabState(tab2)?.groupId)

    manager.closeOtherTabs(tab3)
    assertEquals(1, manager.snapshot.value.tabs.size)
    assertEquals(tab3, manager.snapshot.value.activeTabId)
    assertTrue(handles.getValue(tab1).closed)
    assertTrue(handles.getValue(tab2).closed)
    assertFalse(handles.getValue(tab3).closed)
  }

  private class RecordingTabHandle(
    override val id: BrowserTabId,
    initialUrl: String,
    isPrivate: Boolean,
    isDesktopMode: Boolean,
    groupId: TabGroupId?,
    private val onStateChanged: (BrowserTabState) -> Unit,
  ) : TabSessionHandle {
    private val _state =
      MutableStateFlow(
        BrowserTabState(
          id = id,
          url = initialUrl,
          isPrivate = isPrivate,
          isDesktopMode = isDesktopMode,
          groupId = groupId,
          isSessionOpen = true,
        )
      )
    override val state: StateFlow<BrowserTabState> = _state.asStateFlow()
    var closed = false

    override fun open() = Unit

    override fun loadUri(uri: String) {
      _state.value = _state.value.copy(url = uri, isSessionOpen = true)
      onStateChanged(_state.value)
    }

    override fun goBack() = Unit

    override fun goForward() = Unit

    override fun reload() = Unit

    override fun stop() = Unit

    override fun close() {
      closed = true
    }

    override fun markActive(timestampMillis: Long) {
      _state.value = _state.value.copy(lastActiveAtMillis = timestampMillis)
      onStateChanged(_state.value)
    }

    override fun setGroupId(groupId: TabGroupId?) {
      _state.value = _state.value.copy(groupId = groupId)
      onStateChanged(_state.value)
    }

    override fun asGeckoSessionOrNull(): GeckoSession? = null
  }
}
