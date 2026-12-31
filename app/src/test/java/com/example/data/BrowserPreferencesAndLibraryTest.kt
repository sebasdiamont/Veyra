package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sebasdiamont.veyra.core.data.local.VeyraDatabase
import com.sebasdiamont.veyra.core.data.preferences.DataStoreBrowserPreferencesStore
import com.sebasdiamont.veyra.core.data.preferences.ReaderThemeMode
import com.sebasdiamont.veyra.core.data.repository.BrowserLibraryRepository
import com.sebasdiamont.veyra.core.data.repository.BrowserSitePermissionsRepository
import com.sebasdiamont.veyra.core.data.repository.RoomLocalBrowserRepository
import com.sebasdiamont.veyra.core.engine.BrowserSessionManager
import com.sebasdiamont.veyra.core.engine.BrowserTabId
import com.sebasdiamont.veyra.core.engine.BrowserTabState
import com.sebasdiamont.veyra.core.engine.TabSessionFactory
import com.sebasdiamont.veyra.core.engine.TabSessionHandle
import com.sebasdiamont.veyra.core.sync.AuthSessionProvider
import com.sebasdiamont.veyra.core.sync.AuthSessionState
import com.sebasdiamont.veyra.feature.home.BrowserViewModel
import java.io.File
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoSession
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserPreferencesAndLibraryTest {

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
  fun `dataStore preferences store persists search engine, theme, accent, and reader settings`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val file = File(context.cacheDir, "prefs_test_${System.nanoTime()}.preferences_pb")
      val dataStore =
        PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
      val store = DataStoreBrowserPreferencesStore(dataStore)

      store.update {
        it.copy(
          searchEngineKey = "ECOSIA",
          accentColorKey = "TEAL",
          readerTheme = ReaderThemeMode.SEPIA,
          readerFontSizeSp = 22,
          blockPopups = false,
          uiFontScale = 1.15f,
        )
      }
      val loaded = store.preferences.first()
      assertEquals("ECOSIA", loaded.searchEngineKey)
      assertEquals("TEAL", loaded.accentColorKey)
      assertEquals(ReaderThemeMode.SEPIA, loaded.readerTheme)
      assertEquals(22, loaded.readerFontSizeSp)
      assertFalse(loaded.blockPopups)
      assertEquals(1.15f, loaded.uiFontScale, 0.001f)
      file.delete()
    }

  @Test
  fun `dataStore persists minimalist style, toolbar layout, wallpaper, and extensions flags`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val file = File(context.cacheDir, "prefs_custom_${System.nanoTime()}.preferences_pb")
      val dataStore =
        PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
      val store = DataStoreBrowserPreferencesStore(dataStore)

      store.update {
        it.copy(
          amoledBlack = true,
          surfaceStyleKey = "FLAT",
          cornerStyleKey = "SHARP",
          compactMode = true,
          toolbarLayout = com.sebasdiamont.veyra.core.data.preferences.ToolbarLayoutMode.BOTTOM_UNIFIED,
          autoHideToolbar = true,
          swipeBottomBarSwitchTabs = false,
          showBarHomeButton = false,
          showBarForwardButton = false,
          showBarBookmarksButton = false,
          showBarExtensionsButton = false,
          showHomeBrandMark = false,
          showHomeQuickActions = false,
          showHomeFavorites = false,
          homeWallpaperPath = "/tmp/wall.jpg",
          homeWallpaperDim = 0.55f,
          extensionsDeveloperMode = true,
        )
      }
      val loaded = store.preferences.first()
      assertTrue(loaded.amoledBlack)
      assertEquals("FLAT", loaded.surfaceStyleKey)
      assertEquals("SHARP", loaded.cornerStyleKey)
      assertTrue(loaded.compactMode)
      assertEquals(com.sebasdiamont.veyra.core.data.preferences.ToolbarLayoutMode.BOTTOM_UNIFIED, loaded.toolbarLayout)
      assertTrue(loaded.autoHideToolbar)
      assertFalse(loaded.swipeBottomBarSwitchTabs)
      assertFalse(loaded.showBarHomeButton)
      assertFalse(loaded.showBarForwardButton)
      assertFalse(loaded.showBarBookmarksButton)
      assertFalse(loaded.showBarExtensionsButton)
      assertFalse(loaded.showHomeBrandMark)
      assertFalse(loaded.showHomeQuickActions)
      assertFalse(loaded.showHomeFavorites)
      assertEquals("/tmp/wall.jpg", loaded.homeWallpaperPath)
      assertEquals(0.55f, loaded.homeWallpaperDim, 0.001f)
      assertTrue(loaded.extensionsDeveloperMode)
      file.delete()
    }

  @Test
  fun `dataStore persists ordered custom home shortcuts and round-trips cleanly`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val file = File(context.cacheDir, "prefs_shortcuts_${System.nanoTime()}.preferences_pb")
      val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
      val store = DataStoreBrowserPreferencesStore(dataStore)
      val shortcuts =
        listOf(
          com.sebasdiamont.veyra.core.data.preferences.HomeShortcutItem(
            id = "s1",
            title = "Wattpad",
            url = "https://www.wattpad.com",
          ),
          com.sebasdiamont.veyra.core.data.preferences.HomeShortcutItem(
            id = "s2",
            title = "GitHub",
            url = "https://github.com",
          ),
        )

      store.update { it.copy(homeShortcuts = shortcuts) }
      val loaded = store.preferences.first()
      assertEquals(shortcuts, loaded.homeShortcuts)

      val encoded = com.sebasdiamont.veyra.core.data.preferences.HomeShortcutItem.encodeList(shortcuts)
      assertEquals(
        shortcuts,
        com.sebasdiamont.veyra.core.data.preferences.HomeShortcutItem.decodeList(encoded),
      )
      file.delete()
    }

  @Test
  fun `toolbar layout editor moves omnibox and shortcuts, enforces limits, reorders menu, and resets`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val file = File(context.cacheDir, "prefs_layout_${System.nanoTime()}.preferences_pb")
      val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
      val store = DataStoreBrowserPreferencesStore(dataStore)

      // Move OMNIBOX to bottom bar right next to TABS, and move HOME to bottom bar
      store.update { current ->
        val afterOmnibox =
          com.sebasdiamont.veyra.core.data.preferences.ToolbarLayoutEditor.moveOrReorder(
            prefs = current,
            item = com.sebasdiamont.veyra.core.data.preferences.BrowserShortcutId.OMNIBOX,
            fromZone = com.sebasdiamont.veyra.core.data.preferences.ToolbarZone.TOP,
            toZone = com.sebasdiamont.veyra.core.data.preferences.ToolbarZone.BOTTOM,
            targetIndex = 4,
          ).preferences
        com.sebasdiamont.veyra.core.data.preferences.ToolbarLayoutEditor.moveOrReorder(
          prefs = afterOmnibox,
          item = com.sebasdiamont.veyra.core.data.preferences.BrowserShortcutId.HOME,
          fromZone = com.sebasdiamont.veyra.core.data.preferences.ToolbarZone.TOP,
          toZone = com.sebasdiamont.veyra.core.data.preferences.ToolbarZone.BOTTOM,
        ).preferences
      }

      val moved = store.preferences.first()
      assertFalse(com.sebasdiamont.veyra.core.data.preferences.BrowserShortcutId.OMNIBOX in moved.topBarItems)
      assertTrue(com.sebasdiamont.veyra.core.data.preferences.BrowserShortcutId.OMNIBOX in moved.bottomBarItems)
      assertTrue(com.sebasdiamont.veyra.core.data.preferences.BrowserShortcutId.HOME in moved.bottomBarItems)

      // Required items cannot be removed or moved to 3-dots menu
      val removeBlocked =
        com.sebasdiamont.veyra.core.data.preferences.ToolbarLayoutEditor.removeShortcut(
          moved,
          com.sebasdiamont.veyra.core.data.preferences.BrowserShortcutId.OMNIBOX,
          com.sebasdiamont.veyra.core.data.preferences.ToolbarZone.BOTTOM,
        )
      assertTrue(removeBlocked.errorMessage != null)
      val menuBlocked =
        com.sebasdiamont.veyra.core.data.preferences.ToolbarLayoutEditor.moveOrReorder(
          moved,
          com.sebasdiamont.veyra.core.data.preferences.BrowserShortcutId.OMNIBOX,
          com.sebasdiamont.veyra.core.data.preferences.ToolbarZone.BOTTOM,
          com.sebasdiamont.veyra.core.data.preferences.ToolbarZone.MENU,
        )
      assertTrue(menuBlocked.errorMessage != null)

      // Reorder 3-dots menu and toggle Chrome gesture + tab grid prefs
      store.update { current ->
        com.sebasdiamont.veyra.core.data.preferences.ToolbarLayoutEditor.reorderMenu(current, 0, 2)
          .copy(
            hasSeenToolbarEditTutorial = true,
            omniboxSwipeSwitchTabs = false,
            omniboxSwipeDownOpensTabs = true,
            tabGridColumns = 3,
            tabSwitcherControlsBottom = true,
          )
      }
      val reordered = store.preferences.first()
      assertTrue(reordered.hasSeenToolbarEditTutorial)
      assertFalse(reordered.omniboxSwipeSwitchTabs)
      assertEquals(3, reordered.tabGridColumns)
      assertTrue(reordered.tabSwitcherControlsBottom)
      assertEquals(
        com.sebasdiamont.veyra.core.data.preferences.BrowserShortcutId.DEFAULT_MENU_ITEMS[0],
        reordered.menuItems[2],
      )

      // Factory reset restores default bars and menu
      store.update { com.sebasdiamont.veyra.core.data.preferences.ToolbarLayoutEditor.resetToFactory(it) }
      val reset = store.preferences.first()
      assertEquals(com.sebasdiamont.veyra.core.data.preferences.BrowserShortcutId.DEFAULT_TOP_BAR, reset.topBarItems)
      assertEquals(com.sebasdiamont.veyra.core.data.preferences.BrowserShortcutId.DEFAULT_BOTTOM_BAR, reset.bottomBarItems)
      assertEquals(com.sebasdiamont.veyra.core.data.preferences.BrowserShortcutId.DEFAULT_MENU_ITEMS, reset.menuItems)
      assertEquals(2, reset.tabGridColumns)
      file.delete()
    }

  @Test
  fun `library supports folders, bookmark editing, favorites, reading list dedup, and permission revocation`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db =
        Room.inMemoryDatabaseBuilder(context, VeyraDatabase::class.java)
          .allowMainThreadQueries()
          .setQueryExecutor(testDispatcher.asExecutor())
          .setTransactionExecutor(testDispatcher.asExecutor())
          .build()
      try {
        val baseRepo = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao())
        val libRepo =
          BrowserLibraryRepository(
            db.bookmarkDao(),
            db.historyDao(),
            db.bookmarkFolderDao(),
            db.readingListDao(),
          )
        val permsRepo = BrowserSitePermissionsRepository(db.sitePermissionDao())

        libRepo.createFolder("uid_a", "Dev", null)
        libRepo.createFolder("uid_a", "Android", "Dev")
        assertEquals(2, libRepo.observeFoldersForOwner("uid_a").first().size)
        assertEquals(0, libRepo.observeFoldersForOwner("uid_b").first().size)

        val bmId = baseRepo.saveBookmarkForOwner("uid_a", "Kotlin", "https://kotlinlang.org")
        libRepo.updateBookmarkDetails(bmId, "Kotlin Docs", "https://kotlinlang.org/docs", "Android")
        libRepo.setBookmarkFavorite(bmId, true)
        libRepo.recordBookmarkUsage(bmId)
        val updated = baseRepo.observeBookmarksForOwner("uid_a").first().single()
        assertEquals("Kotlin Docs", updated.title)
        assertEquals("Android", updated.folder)
        assertTrue(updated.isFavorite)
        assertEquals(1, updated.useCount)

        // Reading list deduplication & toggle
        libRepo.saveToReadingList("uid_a", "Artículo", "https://veyra.dev/article")
        libRepo.saveToReadingList("uid_a", "Artículo actualizado", "https://veyra.dev/article")
        val list = libRepo.observeReadingListForOwner("uid_a").first()
        assertEquals(1, list.size)
        assertEquals("Artículo actualizado", list.first().title)
        assertFalse(list.first().isRead)
        libRepo.setReadingListReadStatus(list.first().id, true)
        assertTrue(libRepo.observeReadingListForOwner("uid_a").first().first().isRead)

        // Site permissions set & revoke
        permsRepo.set("https://meet.example", "camera", "ALLOW")
        assertEquals("ALLOW", permsRepo.get("https://meet.example", "camera")?.decision)
        permsRepo.revoke("https://meet.example", "camera")
        assertNull(permsRepo.get("https://meet.example", "camera"))
      } finally {
        db.close()
      }
    }

  @Test
  fun `private tabs never record history or auto bookmarks`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db =
        Room.inMemoryDatabaseBuilder(context, VeyraDatabase::class.java)
          .allowMainThreadQueries()
          .setQueryExecutor(testDispatcher.asExecutor())
          .setTransactionExecutor(testDispatcher.asExecutor())
          .build()
      try {
        val handles = mutableMapOf<BrowserTabId, PrivateTestHandle>()
        val manager =
          BrowserSessionManager(
            sessionFactory =
              TabSessionFactory { tabId, initialUrl, createdAt, onStateChanged, _, _ ->
                PrivateTestHandle(tabId, initialUrl, createdAt, onStateChanged).also {
                  handles[tabId] = it
                }
              }
          )
        val repo = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao())
        val auth =
          object : AuthSessionProvider {
            override val sessionState: StateFlow<AuthSessionState> =
              MutableStateFlow(AuthSessionState.SignedOut).asStateFlow()

            override suspend fun signInWithGoogle(uiContext: Context) =
              Result.failure<AuthSessionState.SignedIn>(UnsupportedOperationException())

            override suspend fun signOut() = Unit
          }
        val vm =
          BrowserViewModel(
            sessionManager = manager,
            localBrowserRepository = repo,
            authSessionProvider = auth,
            ioDispatcher = testDispatcher,
          )
        val collectJob = launch { vm.uiState.collect {} }

        val privId = manager.createTab(initialUrl = null, select = true, isPrivate = true)
        advanceUntilIdle()
        handles.getValue(privId).finishLoad("https://private.example", "Privado")
        advanceUntilIdle()

        vm.toggleBookmarkForCurrentPage()
        advanceUntilIdle()

        assertTrue(repo.observeHistoryForOwner(null).first().isEmpty())
        assertTrue(repo.observeBookmarksForOwner(null).first().isEmpty())
        collectJob.cancel()
      } finally {
        db.close()
      }
    }

  private class PrivateTestHandle(
    override val id: BrowserTabId,
    initialUrl: String,
    createdAtMillis: Long,
    private val onStateChanged: (BrowserTabState) -> Unit,
  ) : TabSessionHandle {
    private val _state =
      MutableStateFlow(BrowserTabState(id = id, url = initialUrl, createdAtMillis = createdAtMillis))
    override val state: StateFlow<BrowserTabState> = _state.asStateFlow()

    fun finishLoad(url: String, title: String) {
      _state.value = _state.value.copy(url = url, title = title, isLoading = false, progress = 100, isSessionOpen = true)
      onStateChanged(_state.value)
    }

    override fun open() = Unit

    override fun loadUri(uri: String) = Unit

    override fun goBack() = Unit

    override fun goForward() = Unit

    override fun reload() = Unit

    override fun stop() = Unit

    override fun close() = Unit

    override fun markActive(timestampMillis: Long) = Unit

    override fun asGeckoSessionOrNull(): GeckoSession? = null
  }
}
