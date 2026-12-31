package com.example.home

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sebasdiamont.veyra.core.data.local.VeyraDatabase
import com.sebasdiamont.veyra.core.data.preferences.BrowserPreferences
import com.sebasdiamont.veyra.core.data.repository.RoomLocalBrowserRepository
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraSurfaceStyle
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraThemeMode
import com.sebasdiamont.veyra.core.engine.AdvancedTabSessionFactory
import com.sebasdiamont.veyra.core.engine.BrowserErrorCategory
import com.sebasdiamont.veyra.core.engine.BrowserLoadError
import com.sebasdiamont.veyra.core.engine.BrowserSessionManager
import com.sebasdiamont.veyra.core.engine.BrowserTabId
import com.sebasdiamont.veyra.core.engine.BrowserTabState
import com.sebasdiamont.veyra.core.engine.TabGroupId
import com.sebasdiamont.veyra.core.engine.TabSessionFactory
import com.sebasdiamont.veyra.core.engine.TabSessionHandle
import com.sebasdiamont.veyra.core.sync.AuthSessionProvider
import com.sebasdiamont.veyra.core.sync.AuthSessionState
import com.sebasdiamont.veyra.feature.home.BookmarksModalSheet
import com.sebasdiamont.veyra.feature.home.BrowserViewModel
import com.sebasdiamont.veyra.feature.home.HomeScreen
import com.sebasdiamont.veyra.feature.home.HomeUiState
import com.sebasdiamont.veyra.feature.home.TabsModalSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoSession
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserViewModelTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `settled visits record history, skip blank or errors, and suppress redirect duplicates`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = buildInMemoryDatabase(context)
      try {
        var now = 10_000L
        val handles = mutableMapOf<BrowserTabId, FakeTabSessionHandle>()
        val manager =
          BrowserSessionManager(
            sessionFactory = fakeSessionFactory(handles),
            clockMillis = { now },
          )
        val repo = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao())
        val auth = FakeAuthSessionProvider()

        val viewModel =
          BrowserViewModel(
            sessionManager = manager,
            localBrowserRepository = repo,
            authSessionProvider = auth,
            clockMillis = { now },
            redirectDedupWindowMillis = 4_000L,
            ioDispatcher = testDispatcher,
          )

        val collectJob = launch { viewModel.uiState.collect {} }
        val tabId = manager.ensureActiveTab()
        val handle = handles.getValue(tabId)
        advanceUntilIdle()

        // Blank, loading, and errored states must not record history.
        handle.emit(url = "about:blank", title = "Blank", isLoading = false, progress = 100)
        handle.emit(url = "https://veyra.dev", title = "Cargando", isLoading = true, progress = 45)
        handle.emit(
          url = "https://broken.veyra.dev",
          title = "Error",
          isLoading = false,
          progress = 100,
          error = BrowserLoadError(BrowserErrorCategory.NETWORK, message = "Sin red"),
        )
        advanceUntilIdle()
        assertEquals(0, repo.observeHistoryForOwner(null).first().size)

        // First settled visit is recorded.
        handle.emit(url = "https://veyra.dev", title = "Veyra Home", isLoading = false, progress = 100)
        advanceUntilIdle()
        val firstHistory = repo.observeHistoryForOwner(null).first()
        assertEquals(1, firstHistory.size)
        assertEquals("https://veyra.dev", firstHistory.first().url)
        assertEquals("Veyra Home", firstHistory.first().title)
        assertNull(firstHistory.first().ownerUid)

        // Immediate duplicate within dedup window is suppressed.
        now += 1_500L
        handle.emit(url = "https://veyra.dev", title = "Veyra Home", isLoading = true, progress = 20)
        advanceUntilIdle()
        handle.emit(url = "https://veyra.dev", title = "Veyra Home", isLoading = false, progress = 100)
        advanceUntilIdle()
        assertEquals(1, repo.observeHistoryForOwner(null).first().size)

        // After the dedup window elapses, revisiting records a new entry.
        now += 5_000L
        handle.emit(url = "https://veyra.dev", title = "Veyra Updated", isLoading = true, progress = 20)
        advanceUntilIdle()
        handle.emit(url = "https://veyra.dev", title = "Veyra Updated", isLoading = false, progress = 100)
        advanceUntilIdle()
        assertEquals(2, repo.observeHistoryForOwner(null).first().size)

        collectJob.cancel()
      } finally {
        db.close()
      }
    }

  @Test
  fun `bookmarks and history stay strictly isolated by activeOwnerUid`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = buildInMemoryDatabase(context)
      try {
        var now = 20_000L
        val handles = mutableMapOf<BrowserTabId, FakeTabSessionHandle>()
        val manager =
          BrowserSessionManager(
            sessionFactory = fakeSessionFactory(handles),
            clockMillis = { now },
          )
        val repo = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao())
        val auth = FakeAuthSessionProvider()

        val viewModel =
          BrowserViewModel(
            sessionManager = manager,
            localBrowserRepository = repo,
            authSessionProvider = auth,
            clockMillis = { now },
            redirectDedupWindowMillis = 4_000L,
            ioDispatcher = testDispatcher,
          )

        val collectJob = launch { viewModel.uiState.collect {} }
        val tabId = manager.ensureActiveTab()
        val handle = handles.getValue(tabId)
        advanceUntilIdle()

        // Signed out (local unowned scope)
        handle.emit(url = "https://local.veyra.dev", title = "Local", isLoading = false, progress = 100)
        advanceUntilIdle()
        viewModel.toggleBookmarkForCurrentPage()
        advanceUntilIdle()

        assertEquals(1, repo.observeHistoryForOwner(null).first().size)
        assertEquals(1, repo.observeBookmarksForOwner(null).first().size)
        assertEquals(1, viewModel.uiState.value.bookmarks.size)

        // Sign in as Alpha -> local bookmarks disappear from active UI state; same URL is NOT deduped across accounts
        auth.setState(AuthSessionState.SignedIn("uid_alpha", "Alpha", "alpha@veyra.dev"))
        advanceUntilIdle()
        assertEquals("uid_alpha", viewModel.uiState.value.activeOwnerUid)
        assertEquals(0, viewModel.uiState.value.bookmarks.size)

        handle.emit(url = "https://local.veyra.dev", title = "Alpha Visit", isLoading = true, progress = 10)
        handle.emit(url = "https://local.veyra.dev", title = "Alpha Visit", isLoading = false, progress = 100)
        advanceUntilIdle()
        viewModel.toggleBookmarkForCurrentPage()
        advanceUntilIdle()

        assertEquals(1, repo.observeHistoryForOwner("uid_alpha").first().size)
        assertEquals(1, repo.observeBookmarksForOwner("uid_alpha").first().size)
        assertEquals(1, repo.observeBookmarksForOwner(null).first().size)

        // Toggling again removes only Alpha's bookmark
        viewModel.toggleBookmarkForCurrentPage()
        advanceUntilIdle()
        assertEquals(0, repo.observeBookmarksForOwner("uid_alpha").first().size)
        assertEquals(1, repo.observeBookmarksForOwner(null).first().size)

        // Sign in as Beta -> sees neither local nor Alpha records
        auth.setState(AuthSessionState.SignedIn("uid_beta", "Beta", "beta@veyra.dev"))
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.bookmarks.size)
        assertEquals(0, repo.observeHistoryForOwner("uid_beta").first().size)

        collectJob.cancel()
      } finally {
        db.close()
      }
    }

  @Test
  fun `rejects dangerous schemes and manages multiple independent tabs`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = buildInMemoryDatabase(context)
      try {
        val handles = mutableMapOf<BrowserTabId, FakeTabSessionHandle>()
        val manager = BrowserSessionManager(sessionFactory = fakeSessionFactory(handles))
        val repo = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao())
        val auth = FakeAuthSessionProvider()

        val viewModel =
          BrowserViewModel(
            sessionManager = manager,
            localBrowserRepository = repo,
            authSessionProvider = auth,
            ioDispatcher = testDispatcher,
          )
        val collectJob = launch { viewModel.uiState.collect {} }

        assertFalse(viewModel.submitInput("javascript:alert(1)"))
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.inputErrorMessage)

        assertTrue(viewModel.submitInput("https://first.veyra.dev"))
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.inputErrorMessage)
        val firstTabId = viewModel.uiState.value.activeTabId!!

        viewModel.openNewTab("https://second.veyra.dev")
        advanceUntilIdle()
        val secondTabId = viewModel.uiState.value.activeTabId!!
        assertEquals(2, viewModel.uiState.value.tabCount)
        assertFalse(handles.getValue(firstTabId).isClosed)
        assertFalse(handles.getValue(secondTabId).isClosed)

        viewModel.selectTab(firstTabId)
        advanceUntilIdle()
        assertEquals(firstTabId, viewModel.uiState.value.activeTabId)

        viewModel.closeTab(secondTabId)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.tabCount)
        assertTrue(handles.getValue(secondTabId).isClosed)
        assertFalse(handles.getValue(firstTabId).isClosed)

        collectJob.cancel()
      } finally {
        db.close()
      }
    }

  @Test
  fun `search queries and sub-page visits record complete history while private tabs skip history`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = buildInMemoryDatabase(context)
      try {
        var now = 30_000L
        val handles = mutableMapOf<BrowserTabId, FakeTabSessionHandle>()
        val manager = BrowserSessionManager(sessionFactory = fakeSessionFactory(handles), clockMillis = { now })
        val repo = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao())
        val viewModel =
          BrowserViewModel(
            sessionManager = manager,
            localBrowserRepository = repo,
            authSessionProvider = FakeAuthSessionProvider(),
            clockMillis = { now },
            ioDispatcher = testDispatcher,
          )
        val collectJob = launch { viewModel.uiState.collect {} }

        assertTrue(viewModel.submitInput("kotlin compose"))
        advanceUntilIdle()
        val afterSearch = repo.observeHistoryForOwner(null).first()
        assertEquals(1, afterSearch.size)
        assertEquals("Búsqueda: kotlin compose", afterSearch.first().title)
        assertTrue(
          afterSearch.first().url.contains("kotlin%20compose") ||
            afterSearch.first().url.contains("kotlin+compose")
        )

        // Sub-page opened inside search results settles at partial progress (60%) without error
        now += 6_000L
        val tabId = viewModel.uiState.value.activeTabId!!
        handles.getValue(tabId).emit(
          url = "https://developer.android.com/compose",
          title = "Jetpack Compose",
          isLoading = false,
          progress = 60,
        )
        advanceUntilIdle()
        val afterSubPage = repo.observeHistoryForOwner(null).first()
        assertEquals(2, afterSubPage.size)
        assertTrue(afterSubPage.any { it.url == "https://developer.android.com/compose" })

        // Private mode search does not write to history
        viewModel.openNewTab(isPrivate = true)
        advanceUntilIdle()
        now += 6_000L
        assertTrue(viewModel.submitInput("private query"))
        advanceUntilIdle()
        assertEquals(2, repo.observeHistoryForOwner(null).first().size)

        collectJob.cancel()
      } finally {
        db.close()
      }
    }

  @Test
  fun `translateCurrentPage uses inline translation without redirecting and restoreOriginalLanguage restores in place`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = buildInMemoryDatabase(context)
      try {
        val handles = mutableMapOf<BrowserTabId, FakeTabSessionHandle>()
        val manager = BrowserSessionManager(sessionFactory = fakeSessionFactory(handles))
        val viewModel =
          BrowserViewModel(
            sessionManager = manager,
            localBrowserRepository = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao()),
            authSessionProvider = FakeAuthSessionProvider(),
            ioDispatcher = testDispatcher,
          )
        val collectJob = launch { viewModel.uiState.collect {} }

        assertTrue(viewModel.submitInput("https://veyra.dev/docs"))
        advanceUntilIdle()
        val tabId = viewModel.uiState.value.activeTabId!!
        val handle = handles.getValue(tabId)
        handle.emit(
          url = "https://veyra.dev/docs",
          title = "Veyra Docs",
          isLoading = false,
          progress = 100,
        )
        advanceUntilIdle()

        viewModel.translateCurrentPage(sourceLang = "auto", targetLang = "en")
        advanceUntilIdle()
        assertEquals("https://veyra.dev/docs", handle.state.value.url)
        assertFalse(handle.state.value.url.contains("translate.goog"))
        assertEquals("en", handle.lastTranslateTarget)
        assertEquals("auto", handle.lastTranslateSource)

        viewModel.restoreOriginalLanguage()
        advanceUntilIdle()
        assertEquals("https://veyra.dev/docs", handle.state.value.url)
        assertEquals(1, handle.restoreTranslationCount)

        collectJob.cancel()
      } finally {
        db.close()
      }
    }

  @Test
  fun `ultra optimization disables visual extras and restores exact prior preferences when disabled`() {
    val customPrefs =
      BrowserPreferences(
        animationsEnabled = true,
        compactMode = true,
        autoHideToolbar = true,
        omniboxSwipeSwitchTabs = true,
        omniboxSwipeDownOpensTabs = true,
        swipeBottomBarSwitchTabs = true,
        searchSuggestionsEnabled = true,
        historySuggestionsEnabled = true,
        showHomeBrandMark = true,
        showHomeQuickActions = true,
        showHomeFavorites = true,
        showTabSearchBar = true,
        tabGridColumns = 2,
        blockPopups = true,
        trackingProtectionMode = "STRICT",
        surfaceStyleKey = VeyraSurfaceStyle.HAIRLINE.name,
      )

    val optimized = customPrefs.withUltraOptimization(true)
    assertTrue(optimized.ultraOptimizationEnabled)
    assertFalse(optimized.animationsEnabled)
    assertFalse(optimized.searchSuggestionsEnabled)
    assertFalse(optimized.historySuggestionsEnabled)
    assertEquals("STRICT", optimized.trackingProtectionMode)
    assertEquals(VeyraSurfaceStyle.FLAT.name, optimized.surfaceStyleKey)
    assertNotNull(optimized.ultraOptimizationBackup)

    val restored = optimized.withUltraOptimization(false)
    assertFalse(restored.ultraOptimizationEnabled)
    assertEquals(customPrefs, restored)
  }

  @Test
  fun `home omnibox rejects invalid scheme and opens active tabs`() {
    var submitted: String? = null
    var openedBrowserCount = 0

    composeTestRule.setContent {
      VeyraTheme(themeMode = VeyraThemeMode.LIGHT) {
        HomeScreen(
          uiState =
            HomeUiState(
              engineVersion = "162.0",
              appVersionName = "0.1.4",
              applicationId = "com.sebasdiamont.veyra",
            ),
          themeMode = VeyraThemeMode.LIGHT,
          onCycleThemeMode = {},
          onOpenArchitecture = {},
          openTabCount = 2,
          onSubmitBrowserInput = { input ->
            if (input.startsWith("javascript:")) {
              false
            } else {
              submitted = input
              true
            }
          },
          onOpenBrowser = { openedBrowserCount++ },
        )
      }
    }

    composeTestRule.onNodeWithTag("home_open_browser_button").assertIsDisplayed().performClick()
    assertEquals(1, openedBrowserCount)

    composeTestRule.onNodeWithTag("home_omnibox_input").performTextInput("javascript:alert(1)")
    composeTestRule.onNodeWithTag("home_omnibox_submit_button").performClick()
    composeTestRule.onNodeWithTag("home_omnibox_error_text").assertIsDisplayed()
    assertNull(submitted)
  }

  @Test
  fun `home omnibox submits valid input`() {
    var submitted: String? = null

    composeTestRule.setContent {
      VeyraTheme(themeMode = VeyraThemeMode.LIGHT) {
        HomeScreen(
          uiState =
            HomeUiState(
              engineVersion = "162.0",
              appVersionName = "0.1.4",
              applicationId = "com.sebasdiamont.veyra",
            ),
          themeMode = VeyraThemeMode.LIGHT,
          onCycleThemeMode = {},
          onOpenArchitecture = {},
          openTabCount = 1,
          onSubmitBrowserInput = { input ->
            submitted = input
            true
          },
          onOpenBrowser = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("home_omnibox_input").performTextInput("mozilla.org")
    composeTestRule.onNodeWithTag("home_omnibox_submit_button").performClick()
    assertEquals("mozilla.org", submitted)
  }

  @Test
  fun `tabs sheet invokes selection, creation, and close callbacks`() {
    val tabA =
      BrowserTabState(
        id = BrowserTabId("tab_a"),
        url = "https://alpha.veyra.dev",
        title = "Alpha",
        isSessionOpen = true,
      )
    val tabB =
      BrowserTabState(
        id = BrowserTabId("tab_b"),
        url = "https://beta.veyra.dev",
        title = "Beta",
        isSessionOpen = true,
      )
    var selectedTab: BrowserTabId? = null
    var closedTab: BrowserTabId? = null
    var newTabClicks = 0

    composeTestRule.setContent {
      VeyraTheme(themeMode = VeyraThemeMode.DARK) {
        TabsModalSheet(
          tabs = listOf(tabA, tabB),
          activeTabId = tabA.id,
          onSelectTab = { selectedTab = it },
          onCloseTab = { closedTab = it },
          onNewTab = { newTabClicks++ },
          onDismiss = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Alpha").assertIsDisplayed()
    composeTestRule.onNodeWithText("Beta").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tab_item_tab_b").performClick()
    assertEquals(tabB.id, selectedTab)
    composeTestRule.onNodeWithTag("close_tab_button_tab_b").performClick()
    assertEquals(tabB.id, closedTab)
    composeTestRule.onNodeWithTag("tabs_new_tab_button").performClick()
    assertEquals(1, newTabClicks)
  }

  @Test
  fun `bookmarks sheet invokes open and delete callbacks`() {
    val bookmark =
      com.sebasdiamont.veyra.core.data.local.BookmarkEntity(
        id = 7L,
        ownerUid = null,
        title = "Mozilla",
        url = "https://mozilla.org",
        createdAtMillis = 1L,
        updatedAtMillis = 1L,
      )
    var openedBookmarkId: Long? = null
    var deletedBookmarkId: Long? = null

    composeTestRule.setContent {
      VeyraTheme(themeMode = VeyraThemeMode.DARK) {
        BookmarksModalSheet(
          bookmarks = listOf(bookmark),
          isAccountScoped = false,
          canBookmarkCurrentPage = true,
          isCurrentPageBookmarked = false,
          onToggleBookmarkCurrentPage = {},
          onOpenBookmark = { openedBookmarkId = it.id },
          onDeleteBookmark = { deletedBookmarkId = it },
          onDismiss = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Mozilla").assertIsDisplayed()
    composeTestRule.onNodeWithTag("bookmark_item_7").performClick()
    assertEquals(7L, openedBookmarkId)
    composeTestRule.onNodeWithTag("delete_bookmark_button_7").performClick()
    assertEquals(7L, deletedBookmarkId)
  }

  @Test
  fun `scoped flows expose web prompts and fullscreen and persist only dirty tabs after delay`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = buildInMemoryDatabase(context)
      try {
        val handles = mutableMapOf<BrowserTabId, FakeTabSessionHandle>()
        val manager = BrowserSessionManager(sessionFactory = fakeSessionFactory(handles))
        val tabPersistenceRepo =
          com.sebasdiamont.veyra.core.data.repository.BrowserTabPersistenceRepository(
            db.savedTabDao()
          )
        val viewModel =
          BrowserViewModel(
            sessionManager = manager,
            localBrowserRepository = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao()),
            authSessionProvider = FakeAuthSessionProvider(),
            ioDispatcher = testDispatcher,
            tabPersistenceRepository = tabPersistenceRepo,
          )
        val overlayJob = launch { viewModel.overlayState.collect {} }
        val tabsJob = launch { viewModel.tabsState.collect {} }

        // Web prompt dismissal invokes prompt callback and clears scoped overlayState
        var dismissed = false
        viewModel.showWebPrompt(
          com.sebasdiamont.veyra.core.engine.PendingWebPrompt.Alert(
            title = "Aviso",
            message = "Hola",
            onDismiss = { dismissed = true },
          )
        )
        advanceUntilIdle()
        assertNotNull(viewModel.overlayState.value.pendingWebPrompt)

        viewModel.dismissPendingWebPrompt()
        advanceUntilIdle()
        assertTrue(dismissed)
        assertNull(viewModel.overlayState.value.pendingWebPrompt)

        // Fullscreen toggles overlayState.isPageFullScreen per tab
        assertTrue(viewModel.submitInput("https://first.veyra.dev"))
        advanceUntilIdle()
        val firstTabId = viewModel.tabsState.value.activeTabId!!
        viewModel.setFullScreen(firstTabId, true)
        advanceUntilIdle()
        assertTrue(viewModel.overlayState.value.isPageFullScreen)
        viewModel.exitFullScreen()
        advanceUntilIdle()
        assertFalse(viewModel.overlayState.value.isPageFullScreen)

        // Open a second tab and persist immediately as baseline
        viewModel.openNewTab("https://second.veyra.dev")
        advanceUntilIdle()
        val secondTabId = viewModel.tabsState.value.activeTabId!!
        viewModel.persistSessionNow()
        advanceUntilIdle()
        val baselineTabs = db.savedTabDao().getAllTabs().associateBy { it.tabId }
        assertEquals(2, baselineTabs.size)
        val originalFirstUpdatedAt = baselineTabs.getValue(firstTabId.value).updatedAtMillis

        // Update only second tab and trigger immediate persist again: first tab row stays untouched
        handles.getValue(secondTabId).emit(
          url = "https://second.veyra.dev/chapter-2",
          title = "Cap 2",
          isLoading = false,
          progress = 100,
        )
        advanceUntilIdle()
        viewModel.persistSessionNow()
        advanceUntilIdle()

        val afterDirtySync = db.savedTabDao().getAllTabs().associateBy { it.tabId }
        assertEquals(originalFirstUpdatedAt, afterDirtySync.getValue(firstTabId.value).updatedAtMillis)
        assertEquals("https://second.veyra.dev/chapter-2", afterDirtySync.getValue(secondTabId.value).url)

        overlayJob.cancel()
        tabsJob.cancel()
      } finally {
        db.close()
      }
    }

  @Test
  fun `canGoBackNow tracks real subpage stack synchronously without jumping to home early`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = buildInMemoryDatabase(context)
      try {
        val handles = mutableMapOf<BrowserTabId, FakeTabSessionHandle>()
        val manager = BrowserSessionManager(sessionFactory = fakeSessionFactory(handles))
        val viewModel =
          BrowserViewModel(
            sessionManager = manager,
            localBrowserRepository = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao()),
            authSessionProvider = FakeAuthSessionProvider(),
            ioDispatcher = testDispatcher,
          )
        val collectJob = launch { viewModel.uiState.collect {} }

        assertTrue(viewModel.submitInput("https://www.wattpad.com/"))
        advanceUntilIdle()
        val tabId = viewModel.uiState.value.activeTabId!!
        val handle = handles.getValue(tabId)
        assertFalse(viewModel.canGoBackNow())

        handle.emit(
          url = "https://www.wattpad.com/story/1",
          isLoading = false,
          progress = 100,
          canGoBack = true,
        )
        assertTrue(viewModel.canGoBackNow())

        handle.emit(
          url = "https://www.wattpad.com/",
          isLoading = false,
          progress = 100,
          canGoBack = false,
        )
        assertFalse(viewModel.canGoBackNow())

        collectJob.cancel()
      } finally {
        db.close()
      }
    }

  private fun buildInMemoryDatabase(context: Context): VeyraDatabase =
    Room.inMemoryDatabaseBuilder(context, VeyraDatabase::class.java)
      .allowMainThreadQueries()
      .setQueryExecutor(testDispatcher.asExecutor())
      .setTransactionExecutor(testDispatcher.asExecutor())
      .build()

  private fun fakeSessionFactory(
    handles: MutableMap<BrowserTabId, FakeTabSessionHandle>,
  ): TabSessionFactory =
    object : AdvancedTabSessionFactory {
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
          onNewTabRequested = { _, _ -> null },
          onCloseRequested = onCloseRequested,
        )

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
        FakeTabSessionHandle(
          id = tabId,
          initialUrl = initialUrl,
          createdAtMillis = createdAtMillis,
          isPrivate = isPrivate,
          onStateChanged = onStateChanged,
        ).also { handles[tabId] = it }
    }
}

private class FakeAuthSessionProvider : AuthSessionProvider {
  private val _sessionState = MutableStateFlow<AuthSessionState>(AuthSessionState.SignedOut)
  override val sessionState: StateFlow<AuthSessionState> = _sessionState.asStateFlow()

  fun setState(state: AuthSessionState) {
    _sessionState.value = state
  }

  override suspend fun signInWithGoogle(uiContext: Context): Result<AuthSessionState.SignedIn> =
    Result.failure(UnsupportedOperationException())

  override suspend fun signOut() {
    _sessionState.value = AuthSessionState.SignedOut
  }
}

private class FakeTabSessionHandle(
  override val id: BrowserTabId,
  initialUrl: String,
  createdAtMillis: Long,
  private val isPrivate: Boolean = false,
  private val onStateChanged: (BrowserTabState) -> Unit,
) : TabSessionHandle {
  private val _state =
    MutableStateFlow(
      BrowserTabState(
        id = id,
        url = initialUrl,
        isPrivate = isPrivate,
        createdAtMillis = createdAtMillis,
        isSessionOpen = false,
      )
    )
  override val state: StateFlow<BrowserTabState> = _state.asStateFlow()
  var isClosed: Boolean = false
    private set

  fun emit(
    url: String = _state.value.url,
    title: String = _state.value.title,
    isLoading: Boolean = _state.value.isLoading,
    progress: Int = _state.value.progress,
    error: BrowserLoadError? = null,
    isSessionOpen: Boolean = true,
    canGoBack: Boolean = _state.value.canGoBack,
  ) {
    val next =
      _state.value.copy(
        url = url,
        title = title,
        isLoading = isLoading,
        progress = progress,
        error = error,
        isSessionOpen = isSessionOpen,
        canGoBack = canGoBack,
      )
    _state.value = next
    onStateChanged(next)
  }

  override fun open() = emit(isSessionOpen = true)

  override fun loadUri(uri: String) =
    emit(url = uri, isLoading = true, progress = 10, error = null, isSessionOpen = true)

  override fun goBack() = Unit

  override fun goForward() = Unit

  override fun reload() = emit(isLoading = true, progress = 15, error = null)

  override fun stop() = emit(isLoading = false)

  override fun close() {
    isClosed = true
    emit(isLoading = false, isSessionOpen = false)
  }

  override fun markActive(timestampMillis: Long) {
    val next = _state.value.copy(lastActiveAtMillis = timestampMillis)
    _state.value = next
    onStateChanged(next)
  }

  var lastTranslateSource: String? = null
  var lastTranslateTarget: String? = null
  var restoreTranslationCount: Int = 0

  override fun translatePage(sourceLang: String?, targetLang: String) {
    lastTranslateSource = sourceLang
    lastTranslateTarget = targetLang
  }

  override fun restoreOriginalLanguage() {
    restoreTranslationCount++
  }

  override fun asGeckoSessionOrNull(): GeckoSession? = null
}
