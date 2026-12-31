package com.example.home

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.data.local.HistoryEntryEntity
import com.sebasdiamont.veyra.core.data.local.SyncState
import com.sebasdiamont.veyra.core.data.local.VeyraDatabase
import com.sebasdiamont.veyra.core.data.repository.RoomLocalBrowserRepository
import com.sebasdiamont.veyra.core.engine.GeckoRuntimeProvider
import com.sebasdiamont.veyra.core.sync.AuthSessionProvider
import com.sebasdiamont.veyra.core.sync.AuthSessionState
import com.sebasdiamont.veyra.core.sync.CloudSyncGateway
import com.sebasdiamont.veyra.core.sync.SyncStatus
import com.sebasdiamont.veyra.feature.home.HomeUiState
import com.sebasdiamont.veyra.feature.home.HomeViewModel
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeViewModelOwnerIsolationTest {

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
  fun `home view model isolates counts per owner and clears previous account immediately`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db =
        Room.inMemoryDatabaseBuilder(context, VeyraDatabase::class.java)
          .allowMainThreadQueries()
          .setQueryExecutor(testDispatcher.asExecutor())
          .setTransactionExecutor(testDispatcher.asExecutor())
          .build()

      try {
        val repository = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao())
        // 1 unowned bookmark + 1 unowned visit
        repository.saveBookmarkForOwner(
          ownerUid = null,
          title = "Local Unowned",
          url = "https://local.example",
        )
        repository.recordVisitForOwner(
          ownerUid = null,
          title = "Local Visit",
          url = "https://local-visit.example",
        )

        // 2 bookmarks + 1 visit for Account Alpha
        repository.saveBookmarkForOwner(
          ownerUid = "uid_alpha",
          title = "Alpha 1",
          url = "https://alpha1.example",
        )
        repository.saveBookmarkForOwner(
          ownerUid = "uid_alpha",
          title = "Alpha 2",
          url = "https://alpha2.example",
        )
        repository.recordVisitForOwner(
          ownerUid = "uid_alpha",
          title = "Alpha Visit",
          url = "https://alpha-visit.example",
        )

        // 1 bookmark + 3 visits for Account Beta
        repository.saveBookmark(
          BookmarkEntity(
            ownerUid = "uid_beta",
            title = "Beta 1",
            url = "https://beta1.example",
            createdAtMillis = 10L,
            updatedAtMillis = 10L,
            syncState = SyncState.SYNCED,
          )
        )
        repeat(3) { idx ->
          repository.recordVisit(
            HistoryEntryEntity(
              ownerUid = "uid_beta",
              title = "Beta Visit $idx",
              url = "https://beta$idx.example",
              visitedAtMillis = 20L + idx,
              updatedAtMillis = 20L + idx,
              syncState = SyncState.SYNCED,
            )
          )
        }

        val fakeGateway = FakeAuthAndSyncGateway(AuthSessionState.SignedOut)
        val viewModel =
          HomeViewModel(
            geckoRuntimeProvider = GeckoRuntimeProvider(context),
            localBrowserRepository = repository,
            authSessionProvider = fakeGateway,
            cloudSyncGateway = fakeGateway,
            appVersionName = "0.1.0",
            applicationId = "com.sebasdiamont.veyra",
          )

        val collectedStates = mutableListOf<HomeUiState>()
        val collectJob = launch { viewModel.uiState.collect { collectedStates.add(it) } }
        advanceUntilIdle()

        // Signed out: shows ONLY unowned local records (1 bookmark, 1 visit)
        var state = viewModel.uiState.value
        assertNull(state.activeOwnerUid)
        assertTrue(state.isOwnerDataReady)
        assertEquals(1, state.bookmarkCount)
        assertEquals(1, state.historyCount)
        assertEquals(1, state.unownedBookmarkCount)
        assertEquals(1, state.unownedHistoryCount)

        // Sign in as Account Alpha: shows ONLY Alpha counts (2 bookmarks, 1 visit)
        fakeGateway.setSession(
          AuthSessionState.SignedIn(uid = "uid_alpha", displayName = "Alpha", email = "a@x.com")
        )
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertEquals("uid_alpha", state.activeOwnerUid)
        assertTrue(state.isOwnerDataReady)
        assertEquals(2, state.bookmarkCount)
        assertEquals(1, state.historyCount)

        // Switch directly from Alpha to Beta: Beta must NEVER observe Alpha's counts (2, 1)
        val countBeforeSwitch = collectedStates.size
        fakeGateway.setSession(
          AuthSessionState.SignedIn(uid = "uid_beta", displayName = "Beta", email = "b@x.com")
        )
        advanceUntilIdle()

        val statesAfterSwitch = collectedStates.drop(countBeforeSwitch)
        val leakedAlphaIntoBeta =
          statesAfterSwitch.any { it.activeOwnerUid == "uid_beta" && it.bookmarkCount == 2 }
        assertFalse("Alpha bookmark count must never appear under Beta", leakedAlphaIntoBeta)

        state = viewModel.uiState.value
        assertEquals("uid_beta", state.activeOwnerUid)
        assertTrue(state.isOwnerDataReady)
        assertEquals(1, state.bookmarkCount)
        assertEquals(3, state.historyCount)

        // Sign out: UI returns to unowned (1, 1) while Alpha and Beta data stay intact in Room
        fakeGateway.setSession(AuthSessionState.SignedOut)
        advanceUntilIdle()
        state = viewModel.uiState.value
        assertNull(state.activeOwnerUid)
        assertEquals(1, state.bookmarkCount)
        assertEquals(1, state.historyCount)
        assertEquals(2, repository.observeBookmarkCountForOwner("uid_alpha").first())
        assertEquals(1, repository.observeBookmarkCountForOwner("uid_beta").first())
        assertEquals(3, repository.observeHistoryCountForOwner("uid_beta").first())

        collectJob.cancel()
      } finally {
        db.close()
      }
    }
}

private class FakeAuthAndSyncGateway(initialSession: AuthSessionState) :
  AuthSessionProvider, CloudSyncGateway {
  private val _sessionState = MutableStateFlow(initialSession)
  override val sessionState: StateFlow<AuthSessionState> = _sessionState.asStateFlow()

  private val _status = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
  override val status: StateFlow<SyncStatus> = _status.asStateFlow()

  fun setSession(next: AuthSessionState) {
    _sessionState.value = next
  }

  override suspend fun signInWithGoogle(uiContext: Context): Result<AuthSessionState.SignedIn> =
    Result.failure(UnsupportedOperationException("Test fake"))

  override suspend fun signOut() {
    _sessionState.value = AuthSessionState.SignedOut
  }

  override suspend fun requestSync(): Result<Unit> = Result.success(Unit)
}
