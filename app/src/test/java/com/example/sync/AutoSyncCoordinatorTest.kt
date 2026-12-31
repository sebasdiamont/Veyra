package com.example.sync

import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.data.local.HistoryEntryEntity
import com.sebasdiamont.veyra.core.data.local.VeyraDatabase
import com.sebasdiamont.veyra.core.data.repository.RemoteBookmarkPayload
import com.sebasdiamont.veyra.core.data.repository.RemoteHistoryPayload
import com.sebasdiamont.veyra.core.data.repository.RoomLocalBrowserRepository
import com.sebasdiamont.veyra.core.data.repository.RoomSyncLocalStorage
import com.sebasdiamont.veyra.core.data.repository.ServerTimestampCursor
import com.sebasdiamont.veyra.core.sync.AuthSessionProvider
import com.sebasdiamont.veyra.core.sync.AuthSessionState
import com.sebasdiamont.veyra.core.sync.AutoSyncCoordinator
import com.sebasdiamont.veyra.core.sync.CloudSyncGateway
import com.sebasdiamont.veyra.core.sync.ConnectivityMonitor
import com.sebasdiamont.veyra.core.sync.RemotePullPage
import com.sebasdiamont.veyra.core.sync.RemoteSyncStore
import com.sebasdiamont.veyra.core.sync.SyncStatus
import com.sebasdiamont.veyra.core.sync.SyncSummary
import com.sebasdiamont.veyra.core.sync.VeyraSyncEngine
import com.sebasdiamont.veyra.core.sync.activeOwnerUid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutoSyncCoordinatorTest {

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
  fun `auto sync triggers once on connectivity recovery, skips signed out, and avoids retry loops`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = createInMemoryDb(context)
      try {
        val repo = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao())
        val storage = RoomSyncLocalStorage(db)
        val remote = RecordingRemoteSyncStore()
        val engine = VeyraSyncEngine(storage, remote)
        val connectivity = MutableTestConnectivityMonitor(initialOnline = false)
        val isForeground = MutableStateFlow(true)
        val gateway = TestAutoSyncGateway(engine, connectivity)

        val coordinator =
          AutoSyncCoordinator(
            scope = this,
            isForeground = isForeground,
            connectivityMonitor = connectivity,
            authSessionProvider = gateway,
            cloudSyncGateway = gateway,
            observePendingCount = { uid -> repo.observePendingSyncCountForOwner(uid) },
            debounceMillis = 0L,
          )
        try {
          coordinator.start()
          drainAll()

        // 1. Signed out + unowned local data + connectivity recovery -> ZERO syncs
        repo.saveBookmarkForOwner(null, "Local Only", "https://local-only.example")
        connectivity.setOnline(true)
        drainAll()
        assertEquals(0, gateway.requestSyncCalls)
        assertEquals(0, remote.bookmarkPullCount.get())
        assertEquals(1, repo.unownedBookmarkCount.first())

        // 2. Go offline, sign in as Alpha, save a bookmark offline -> stays pending locally, no sync yet
        connectivity.setOnline(false)
        drainAll()
        gateway.setSession(AuthSessionState.SignedIn("uid_alpha", "Alpha", "alpha@veyra.dev"))
        repo.saveBookmarkForOwner("uid_alpha", "Alpha Offline", "https://alpha-offline.example")
        drainAll()
        assertEquals(0, gateway.requestSyncCalls)
        assertEquals(1, repo.observePendingSyncCountForOwner("uid_alpha").first())

        // 3. Connectivity recovers -> auto sync triggers ONCE for Alpha without HomeScreen open
        connectivity.setOnline(true)
        drainAll()
        assertEquals(1, gateway.requestSyncCalls)
        assertEquals(0, repo.observePendingSyncCountForOwner("uid_alpha").first())
        assertEquals(1, remote.bookmarkCountFor("uid_alpha"))
        assertTrue(gateway.status.value is SyncStatus.Synced)

        // Staying online with 0 changes triggers no loop
        drainAll()
        assertEquals(1, gateway.requestSyncCalls)

        // 4. Subsequent local edit while online succeeds -> triggers once; failed edit does NOT loop
        repo.saveBookmarkForOwner("uid_alpha", "Alpha Edit 2", "https://alpha-edit2.example")
        drainAll()
        assertEquals(2, gateway.requestSyncCalls)
        assertEquals(2, remote.bookmarkCountFor("uid_alpha"))

        remote.failNextPush = true
        repo.saveBookmarkForOwner("uid_alpha", "Alpha Fail", "https://alpha-fail.example")
        drainAll()
        assertEquals(3, gateway.requestSyncCalls)
        assertTrue(gateway.status.value is SyncStatus.Error)
        assertEquals(1, repo.observePendingSyncCountForOwner("uid_alpha").first())
        // Re-settling does NOT trigger an infinite error loop
        drainAll()
        assertEquals(3, gateway.requestSyncCalls)

        // 5. Backgrounding skips automatic sync while online; returning to foreground triggers once
        isForeground.value = false
        drainAll()
        repo.saveBookmarkForOwner("uid_alpha", "Background Edit", "https://bg-edit.example")
        drainAll()
        assertEquals(3, gateway.requestSyncCalls)

        isForeground.value = true
        drainAll()
        assertEquals(4, gateway.requestSyncCalls)

        } finally {
          coordinator.stop()
        }
      } finally {
        db.close()
      }
    }

  @Test
  fun `concurrent synchronize calls coalesce onto single flight without duplicate remote pulls`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = createInMemoryDb(context)
      try {
        val repo = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao())
        val storage = RoomSyncLocalStorage(db)
        val remote = RecordingRemoteSyncStore()
        val gate = CompletableDeferred<Unit>()
        remote.pullGate = gate
        val engine = VeyraSyncEngine(storage, remote)

        repo.saveBookmarkForOwner("uid_alpha", "Concurrent Site", "https://concurrent.example")

        val job1 = async { engine.synchronize("uid_alpha") { true } }
        val job2 = async { engine.synchronize("uid_alpha") { true } }
        advanceUntilIdle()

        assertEquals(1, remote.bookmarkPullCount.get())

        gate.complete(Unit)
        val res1 = job1.await().getOrThrow()
        val res2 = job2.await().getOrThrow()

        assertEquals(1, remote.bookmarkPullCount.get())
        assertEquals(1, remote.bookmarkPushCount.get())
        assertEquals(1, res1.uploadedCount)
        assertEquals(res1, res2)
      } finally {
        db.close()
      }
    }

  @Test
  fun `losing connectivity mid-sync transitions to Offline without losing local Room data and recovers cleanly`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = createInMemoryDb(context)
      try {
        val repo = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao())
        val storage = RoomSyncLocalStorage(db)
        val remote = RecordingRemoteSyncStore()
        val pushGate = CompletableDeferred<Unit>()
        remote.pushGate = pushGate
        val engine = VeyraSyncEngine(storage, remote)
        val connectivity = MutableTestConnectivityMonitor(initialOnline = true)
        val isForeground = MutableStateFlow(true)
        val gateway = TestAutoSyncGateway(engine, connectivity)
        gateway.setSession(AuthSessionState.SignedIn("uid_alpha", "Alpha", "alpha@veyra.dev"))

        val coordinator =
          AutoSyncCoordinator(
            scope = this,
            isForeground = isForeground,
            connectivityMonitor = connectivity,
            authSessionProvider = gateway,
            cloudSyncGateway = gateway,
            observePendingCount = { uid -> repo.observePendingSyncCountForOwner(uid) },
            debounceMillis = 0L,
          )
        try {
          coordinator.start()
          drainAll()

        // Save item -> auto-sync starts and suspends inside pushBookmarks
        repo.saveBookmarkForOwner("uid_alpha", "Mid Drop Site", "https://middrop.example")
        drainAll()
        assertEquals(SyncStatus.Syncing, gateway.status.value)

        // Drop connectivity mid-sync -> active sync cancels cleanly into Offline; local row stays PENDING
        connectivity.setOnline(false)
        drainAll()
        assertEquals(SyncStatus.Offline, gateway.status.value)
        assertEquals(1, repo.observeBookmarkCountForOwner("uid_alpha").first())
        assertEquals(1, repo.observePendingSyncCountForOwner("uid_alpha").first())

        // Restore connectivity -> coordinator automatically retries and finishes Synced
        remote.pushGate = null
        connectivity.setOnline(true)
        drainAll()
        assertTrue(gateway.status.value is SyncStatus.Synced)
        assertEquals(0, repo.observePendingSyncCountForOwner("uid_alpha").first())
        assertEquals(1, remote.bookmarkCountFor("uid_alpha"))

        } finally {
          coordinator.stop()
        }
      } finally {
        db.close()
      }
    }

  @Test
  fun `switching account mid-sync cancels active flight before leaking or persisting for wrong UID`() =
    runTest(testDispatcher) {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = createInMemoryDb(context)
      try {
        val repo = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao())
        val storage = RoomSyncLocalStorage(db)
        val remote = RecordingRemoteSyncStore()
        val pullGate = CompletableDeferred<Unit>()
        remote.pullGate = pullGate
        val engine = VeyraSyncEngine(storage, remote)

        repo.saveBookmarkForOwner("uid_alpha", "Alpha Private", "https://alpha-private.example")
        repo.saveBookmarkForOwner("uid_beta", "Beta Private", "https://beta-private.example")

        var currentUid = "uid_alpha"
        val alphaDeferred = async {
          runCatching { engine.synchronize("uid_alpha") { currentUid == "uid_alpha" } }
        }
        advanceUntilIdle()

        currentUid = "uid_beta"
        pullGate.complete(Unit)

        val alphaOutcome = alphaDeferred.await()
        assertTrue(alphaOutcome.exceptionOrNull() is CancellationException)
        assertEquals(0, remote.bookmarkCountFor("uid_alpha"))

        val betaSummary = engine.synchronize("uid_beta") { currentUid == "uid_beta" }.getOrThrow()
        assertEquals(1, betaSummary.uploadedCount)
        assertEquals(1, remote.bookmarkCountFor("uid_beta"))
        assertEquals(0, remote.bookmarkCountFor("uid_alpha"))
      } finally {
        db.close()
      }
    }

  private fun TestScope.drainAll() {
    repeat(3) {
      advanceUntilIdle()
      Shadows.shadowOf(Looper.getMainLooper()).idle()
    }
    advanceUntilIdle()
  }

  private fun createInMemoryDb(context: Context): VeyraDatabase =
    Room.inMemoryDatabaseBuilder(context, VeyraDatabase::class.java)
      .allowMainThreadQueries()
      .setQueryCoroutineContext(testDispatcher)
      .build()
}

private class MutableTestConnectivityMonitor(initialOnline: Boolean) : ConnectivityMonitor {
  private val _isOnline = MutableStateFlow(initialOnline)
  override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

  fun setOnline(online: Boolean) {
    _isOnline.value = online
  }
}

private class TestAutoSyncGateway(
  private val syncEngine: VeyraSyncEngine,
  private val connectivityMonitor: ConnectivityMonitor,
) : AuthSessionProvider, CloudSyncGateway {
  private val _sessionState = MutableStateFlow<AuthSessionState>(AuthSessionState.SignedOut)
  override val sessionState: StateFlow<AuthSessionState> = _sessionState.asStateFlow()

  private val _status = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
  override val status: StateFlow<SyncStatus> = _status.asStateFlow()

  var requestSyncCalls: Int = 0
    private set

  fun setSession(next: AuthSessionState) {
    _sessionState.value = next
    _status.value =
      if (next is AuthSessionState.SignedIn && !connectivityMonitor.isOnline.value) {
        SyncStatus.Offline
      } else {
        SyncStatus.Idle
      }
  }

  override suspend fun signInWithGoogle(uiContext: Context): Result<AuthSessionState.SignedIn> =
    Result.failure(UnsupportedOperationException("Not needed in this test"))

  override suspend fun signOut() {
    _sessionState.value = AuthSessionState.SignedOut
    _status.value = SyncStatus.Idle
  }

  override suspend fun requestSync(): Result<Unit> {
    requestSyncCalls++
    val uid = _sessionState.value.activeOwnerUid
    if (uid.isNullOrBlank()) {
      val msg = "Debes iniciar sesión con Google antes de sincronizar."
      _status.value = SyncStatus.Error(msg, "UNAUTHENTICATED")
      return Result.failure(IllegalStateException(msg))
    }
    if (!connectivityMonitor.isOnline.value) {
      _status.value = SyncStatus.Offline
      return Result.failure(IllegalStateException("Sin conexión"))
    }
    _status.value = SyncStatus.Syncing
    return try {
      val syncResult =
        coroutineScope {
          var syncJob: Job? = null
          val connectivityWatcher =
            launch {
              connectivityMonitor.isOnline.first { !it }
              syncJob?.cancel(CancellationException("Conexión perdida"))
            }
          try {
            var captured: Result<SyncSummary>? = null
            syncJob =
              launch {
                captured = syncEngine.synchronize(uid) { _sessionState.value.activeOwnerUid == uid }
              }
            syncJob.join()
            captured ?: Result.failure(IllegalStateException("Interrumpido"))
          } finally {
            connectivityWatcher.cancel()
          }
        }
      syncResult.fold(
        onSuccess = { summary ->
          _status.value =
            SyncStatus.Synced(
              lastSyncedAtMillis = summary.completedAtMillis,
              uploadedCount = summary.uploadedCount,
              downloadedCount = summary.downloadedCount,
            )
          Result.success(Unit)
        },
        onFailure = { error ->
          _status.value =
            if (!connectivityMonitor.isOnline.value) {
              SyncStatus.Offline
            } else {
              SyncStatus.Error(error.message ?: "Error de sincronización")
            }
          Result.failure(error)
        },
      )
    } catch (e: CancellationException) {
      if (!connectivityMonitor.isOnline.value) {
        _status.value = SyncStatus.Offline
        Result.failure(e)
      } else {
        _status.value = SyncStatus.Idle
        throw e
      }
    }
  }
}

private class RecordingRemoteSyncStore : RemoteSyncStore {
  private data class StoredDoc<T>(val payload: T, val cursor: ServerTimestampCursor)

  private val bookmarksByUser =
    mutableMapOf<String, LinkedHashMap<String, StoredDoc<RemoteBookmarkPayload>>>()
  private val historyByUser =
    mutableMapOf<String, LinkedHashMap<String, StoredDoc<RemoteHistoryPayload>>>()
  private var clockNanos = 1_000L

  val bookmarkPullCount = AtomicInteger(0)
  val bookmarkPushCount = AtomicInteger(0)
  var pullGate: CompletableDeferred<Unit>? = null
  var pushGate: CompletableDeferred<Unit>? = null
  var failNextPush: Boolean = false

  fun bookmarkCountFor(uid: String): Int = bookmarksByUser[uid]?.size ?: 0

  private fun nextCursor(): ServerTimestampCursor {
    clockNanos += 1_000L
    return ServerTimestampCursor(seconds = 1_760_000_000L, nanos = clockNanos.toInt())
  }

  override suspend fun pullBookmarkPages(
    uid: String,
    afterCursor: ServerTimestampCursor?,
    onPage: suspend (RemotePullPage<RemoteBookmarkPayload>) -> Unit,
  ) {
    bookmarkPullCount.incrementAndGet()
    pullGate?.await()
    val items =
      bookmarksByUser[uid]
        ?.values
        ?.filter { afterCursor == null || it.cursor > afterCursor }
        ?.sortedBy { it.cursor }
        .orEmpty()
    if (items.isNotEmpty()) {
      onPage(
        RemotePullPage(
          records = items.map { it.payload },
          maxServerCursor = items.maxOfOrNull { it.cursor },
        )
      )
    }
  }

  override suspend fun pushBookmarks(uid: String, items: List<BookmarkEntity>) {
    bookmarkPushCount.incrementAndGet()
    pushGate?.await()
    if (failNextPush) {
      failNextPush = false
      throw IllegalStateException("Error simulado al subir marcadores")
    }
    val map = bookmarksByUser.getOrPut(uid) { linkedMapOf() }
    val cursor = nextCursor()
    items.forEach { entity ->
      map[entity.syncId] =
        StoredDoc(
          payload =
            RemoteBookmarkPayload(
              syncId = entity.syncId,
              title = entity.title,
              url = entity.url,
              folder = entity.folder,
              createdAtMillis = entity.createdAtMillis,
              updatedAtMillis = entity.updatedAtMillis,
              deleted = entity.isDeleted,
              deletedAtMillis = entity.deletedAtMillis,
            ),
          cursor = cursor,
        )
    }
  }

  override suspend fun pullHistoryPages(
    uid: String,
    afterCursor: ServerTimestampCursor?,
    onPage: suspend (RemotePullPage<RemoteHistoryPayload>) -> Unit,
  ) {
    val items =
      historyByUser[uid]
        ?.values
        ?.filter { afterCursor == null || it.cursor > afterCursor }
        ?.sortedBy { it.cursor }
        .orEmpty()
    if (items.isNotEmpty()) {
      onPage(
        RemotePullPage(
          records = items.map { it.payload },
          maxServerCursor = items.maxOfOrNull { it.cursor },
        )
      )
    }
  }

  override suspend fun pushHistory(uid: String, items: List<HistoryEntryEntity>) {
    if (failNextPush) {
      failNextPush = false
      throw IllegalStateException("Error simulado al subir historial")
    }
    val map = historyByUser.getOrPut(uid) { linkedMapOf() }
    val cursor = nextCursor()
    items.forEach { entity ->
      map[entity.syncId] =
        StoredDoc(
          payload =
            RemoteHistoryPayload(
              syncId = entity.syncId,
              title = entity.title,
              url = entity.url,
              visitedAtMillis = entity.visitedAtMillis,
              updatedAtMillis = entity.updatedAtMillis,
              deleted = entity.isDeleted,
              deletedAtMillis = entity.deletedAtMillis,
            ),
          cursor = cursor,
        )
    }
  }
}
