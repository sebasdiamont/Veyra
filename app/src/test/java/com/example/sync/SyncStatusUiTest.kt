package com.example.sync

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sebasdiamont.veyra.core.data.local.VeyraDatabase
import com.sebasdiamont.veyra.core.data.repository.RoomLocalBrowserRepository
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraThemeMode
import com.sebasdiamont.veyra.core.engine.GeckoRuntimeProvider
import com.sebasdiamont.veyra.core.sync.AuthSessionProvider
import com.sebasdiamont.veyra.core.sync.AuthSessionState
import com.sebasdiamont.veyra.core.sync.CloudSyncGateway
import com.sebasdiamont.veyra.core.sync.ConnectivityMonitor
import com.sebasdiamont.veyra.core.sync.SyncStatus
import com.sebasdiamont.veyra.feature.home.HomeScreen
import com.sebasdiamont.veyra.feature.home.HomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SyncStatusUiTest {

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
  fun `home screen displays real reactive sync states, last sync timestamp, and manual retry`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db =
        Room.inMemoryDatabaseBuilder(context, VeyraDatabase::class.java)
          .allowMainThreadQueries()
          .setQueryExecutor(testDispatcher.asExecutor())
          .setTransactionExecutor(testDispatcher.asExecutor())
          .build()
      try {
        val repo = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao())
        val connectivity = UiMutableConnectivityMonitor(initialOnline = true)
        val gateway = UiControllableGateway()

        val viewModel =
          HomeViewModel(
            geckoRuntimeProvider = GeckoRuntimeProvider(context),
            localBrowserRepository = repo,
            authSessionProvider = gateway,
            cloudSyncGateway = gateway,
            appVersionName = "0.1.0",
            applicationId = "com.sebasdiamont.veyra",
            connectivityMonitor = connectivity,
          )

        composeTestRule.setContent {
          val state by viewModel.uiState.collectAsStateWithLifecycle()
          VeyraTheme(themeMode = VeyraThemeMode.LIGHT) {
            HomeScreen(
              uiState = state,
              themeMode = VeyraThemeMode.LIGHT,
              onCycleThemeMode = {},
              onOpenArchitecture = {},
              onRequestSync = { viewModel.requestSync() },
            )
          }
        }

        // Sign in Alpha
        gateway.setSession(AuthSessionState.SignedIn("uid_alpha", "Sebas Alpha", "alpha@veyra.dev"))
        advanceUntilIdle()
        composeTestRule.waitForIdle()

        // 1. Syncing state
        gateway.setStatus(SyncStatus.Syncing)
        advanceUntilIdle()
        composeTestRule.waitForIdle()
        composeTestRule
          .onNodeWithTag("sync_status_pill")
          .performScrollTo()
          .assertIsDisplayed()
          .assertTextContains("Sincronizando")
        composeTestRule.onNodeWithTag("sync_now_button").performScrollTo().assertIsNotEnabled()

        // 2. Synced state with last timestamp
        gateway.setStatus(
          SyncStatus.Synced(
            lastSyncedAtMillis = 1_760_000_000_000L,
            uploadedCount = 2,
            downloadedCount = 1,
          )
        )
        advanceUntilIdle()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sync_status_pill").assertTextContains("Sincronizado")
        composeTestRule
          .onNodeWithTag("sync_summary_text")
          .performScrollTo()
          .assertTextContains("2 subidos · 1 recibidos", substring = true)
        composeTestRule
          .onNodeWithTag("sync_last_time_text")
          .performScrollTo()
          .assertIsDisplayed()

        // 3. Pending changes state while online
        gateway.setStatus(SyncStatus.Idle)
        repo.saveBookmarkForOwner("uid_alpha", "New Pending", "https://pending.example")
        advanceUntilIdle()
        composeTestRule.waitForIdle()
        composeTestRule
          .onNodeWithTag("sync_status_pill")
          .performScrollTo()
          .assertTextContains("Cambios pendientes")

        // 4. Offline state preserves last sync timestamp and switches action to Reintentar
        connectivity.setOnline(false)
        gateway.setStatus(SyncStatus.Offline)
        advanceUntilIdle()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sync_status_pill").assertTextContains("Sin conexión")
        composeTestRule.onNodeWithTag("sync_last_time_text").assertIsDisplayed()
        composeTestRule.onNodeWithText("Reintentar").performScrollTo().assertIsDisplayed()

        // 5. Sync error state displays message and manual retry triggers gateway.requestSync()
        connectivity.setOnline(true)
        gateway.setStatus(SyncStatus.Error("Error temporal de Firestore", "UNAVAILABLE"))
        advanceUntilIdle()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sync_status_pill").assertTextContains("Error")
        composeTestRule
          .onNodeWithTag("sync_error_text")
          .performScrollTo()
          .assertTextContains("Error temporal de Firestore")
        composeTestRule.onNodeWithTag("sync_now_button").performScrollTo().performClick()
        advanceUntilIdle()
        assertEquals(1, gateway.requestSyncCalls)

        // 6. Account switch isolates lastSyncedAtMillis per UID
        gateway.setStatus(SyncStatus.Idle)
        gateway.setSession(AuthSessionState.SignedIn("uid_beta", "Beta User", "beta@veyra.dev"))
        advanceUntilIdle()
        composeTestRule.waitForIdle()
        assertNull(viewModel.uiState.value.lastSyncedAtMillis)
      } finally {
        db.close()
      }
    }
}

private class UiMutableConnectivityMonitor(initialOnline: Boolean) : ConnectivityMonitor {
  private val _isOnline = MutableStateFlow(initialOnline)
  override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

  fun setOnline(online: Boolean) {
    _isOnline.value = online
  }
}

private class UiControllableGateway : AuthSessionProvider, CloudSyncGateway {
  private val _sessionState = MutableStateFlow<AuthSessionState>(AuthSessionState.SignedOut)
  override val sessionState: StateFlow<AuthSessionState> = _sessionState.asStateFlow()

  private val _status = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
  override val status: StateFlow<SyncStatus> = _status.asStateFlow()

  var requestSyncCalls: Int = 0
    private set

  fun setSession(state: AuthSessionState) {
    _sessionState.value = state
  }

  fun setStatus(next: SyncStatus) {
    _status.value = next
  }

  override suspend fun signInWithGoogle(uiContext: Context): Result<AuthSessionState.SignedIn> =
    Result.failure(UnsupportedOperationException())

  override suspend fun signOut() {
    _sessionState.value = AuthSessionState.SignedOut
  }

  override suspend fun requestSync(): Result<Unit> {
    requestSyncCalls++
    return Result.success(Unit)
  }
}
