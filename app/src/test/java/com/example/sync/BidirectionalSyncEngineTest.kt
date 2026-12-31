package com.example.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.data.local.HistoryEntryEntity
import com.sebasdiamont.veyra.core.data.local.SyncState
import com.sebasdiamont.veyra.core.data.local.VeyraDatabase
import com.sebasdiamont.veyra.core.data.repository.RemoteBookmarkPayload
import com.sebasdiamont.veyra.core.data.repository.RemoteHistoryPayload
import com.sebasdiamont.veyra.core.data.repository.RoomLocalBrowserRepository
import com.sebasdiamont.veyra.core.data.repository.RoomSyncLocalStorage
import com.sebasdiamont.veyra.core.data.repository.ServerTimestampCursor
import com.sebasdiamont.veyra.core.sync.RemotePullPage
import com.sebasdiamont.veyra.core.sync.RemoteSyncStore
import com.sebasdiamont.veyra.core.sync.VeyraSyncEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BidirectionalSyncEngineTest {

  private fun createDeviceStack(
    name: String,
    remoteStore: RemoteSyncStore,
    maxBatchSize: Int = 400,
  ): DeviceStack {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db =
      Room.inMemoryDatabaseBuilder(context, VeyraDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    val repo = RoomLocalBrowserRepository(db.bookmarkDao(), db.historyDao())
    val storage = RoomSyncLocalStorage(db)
    val engine = VeyraSyncEngine(storage, remoteStore, maxBatchSize = maxBatchSize)
    return DeviceStack(name, db, repo, storage, engine)
  }

  @Test
  fun `two devices sync bookmarks, edits, folders, history, tombstones, and incremental cursors without duplicates`() =
    runTest {
      val remote = InMemoryCloudRemoteSyncStore(pageSize = 2)
      val deviceA = createDeviceStack("A", remote)
      val deviceB = createDeviceStack("B", remote)

      try {
        val uid = "uid_same_account"

        // Unowned local bookmark claimed on Device A
        deviceA.repo.saveBookmarkForOwner(null, "Local Gem", "https://gem.dev", folder = "Lectura")
        deviceA.repo.claimUnownedDataForAccount(uid)

        // Device A creates another bookmark + history
        deviceA.repo.saveBookmarkForOwner(uid, "Kotlin", "https://kotlinlang.org", folder = "Dev")
        deviceA.repo.recordVisitForOwner(uid, "Mozilla", "https://mozilla.org")

        // Device A pushes to cloud
        val syncA1 = deviceA.engine.synchronize(uid) { true }.getOrThrow()
        assertEquals(3, syncA1.uploadedCount)

        // Device B pulls everything from cloud
        val syncB1 = deviceB.engine.synchronize(uid) { true }.getOrThrow()
        assertEquals(3, syncB1.downloadedCount)
        assertEquals(0, syncB1.uploadedCount)

        val bBookmarks = deviceB.repo.observeBookmarksForOwner(uid).first()
        val bHistory = deviceB.repo.observeHistoryForOwner(uid).first()
        assertEquals(2, bBookmarks.size)
        assertEquals("Lectura", bBookmarks.first { it.url == "https://gem.dev" }.folder)
        assertEquals(1, bHistory.size)
        assertEquals("https://mozilla.org", bHistory.first().url)

        // Device B modifies bookmark title & folder and pushes
        val kotlinBookmarkOnB = bBookmarks.first { it.url == "https://kotlinlang.org" }
        deviceB.repo.saveBookmarkForOwner(
          ownerUid = uid,
          title = "Kotlin Oficial",
          url = "https://kotlinlang.org",
          folder = "Favoritos",
        )
        val syncB2 = deviceB.engine.synchronize(uid) { true }.getOrThrow()
        assertEquals(1, syncB2.uploadedCount)

        // Device A pulls modification -> receives same syncId update, zero duplicates
        val syncA2 = deviceA.engine.synchronize(uid) { true }.getOrThrow()
        assertEquals(1, syncA2.downloadedCount)
        val aBookmarksAfterEdit = deviceA.repo.observeBookmarksForOwner(uid).first()
        assertEquals(2, aBookmarksAfterEdit.size)
        val updatedOnA = aBookmarksAfterEdit.first { it.syncId == kotlinBookmarkOnB.syncId }
        assertEquals("Kotlin Oficial", updatedOnA.title)
        assertEquals("Favoritos", updatedOnA.folder)

        // Re-syncing Device A when nothing changed performs 0 uploads and 0 downloads (no loops!)
        val idlePullBefore = remote.pullCalls
        val syncAIdle = deviceA.engine.synchronize(uid) { true }.getOrThrow()
        assertEquals(0, syncAIdle.uploadedCount)
        assertEquals(0, syncAIdle.downloadedCount)
        assertTrue(remote.pullCalls > idlePullBefore)

        // Device A deletes a bookmark offline -> tombstone syncs -> disappears on Device B
        val gemIdOnA = aBookmarksAfterEdit.first { it.url == "https://gem.dev" }.id
        deviceA.repo.deleteBookmark(gemIdOnA)
        deviceA.engine.synchronize(uid) { true }.getOrThrow()
        deviceB.engine.synchronize(uid) { true }.getOrThrow()

        val bBookmarksAfterDelete = deviceB.repo.observeBookmarksForOwner(uid).first()
        assertEquals(1, bBookmarksAfterDelete.size)
        assertFalse(bBookmarksAfterDelete.any { it.url == "https://gem.dev" })

        // Device B clears history -> tombstone syncs -> Device A clears history too
        deviceB.repo.clearHistory(uid)
        deviceB.engine.synchronize(uid) { true }.getOrThrow()
        deviceA.engine.synchronize(uid) { true }.getOrThrow()
        assertEquals(0, deviceA.repo.observeHistoryCountForOwner(uid).first())
      } finally {
        deviceA.db.close()
        deviceB.db.close()
      }
    }

  @Test
  fun `newer remote bookmark beats stale offline local edit and independent offline URL saves deduplicate`() =
    runTest {
      val remote = InMemoryCloudRemoteSyncStore()
      val deviceA = createDeviceStack("A", remote)
      val deviceB = createDeviceStack("B", remote)

      try {
        val uid = "uid_conflict"
        val sharedSyncId = "shared-bookmark-1"

        // Device B saves newer remote version at t = 5000
        deviceB.repo.saveBookmark(
          BookmarkEntity(
            syncId = sharedSyncId,
            ownerUid = uid,
            title = "Título Más Reciente (B)",
            url = "https://conflict.example",
            folder = "Trabajo",
            createdAtMillis = 1000L,
            updatedAtMillis = 5000L,
            syncState = SyncState.PENDING_UPSERT,
          )
        )
        deviceB.engine.synchronize(uid) { true }.getOrThrow()

        // Device A has older offline edit at t = 2000 for same syncId
        deviceA.repo.saveBookmark(
          BookmarkEntity(
            syncId = sharedSyncId,
            ownerUid = uid,
            title = "Título Antiguo Offline (A)",
            url = "https://conflict.example",
            folder = "General",
            createdAtMillis = 1000L,
            updatedAtMillis = 2000L,
            syncState = SyncState.PENDING_UPSERT,
          )
        )

        // Device A syncs: pull-before-push resolves LWW in favor of B (t=5000 > t=2000)
        deviceA.engine.synchronize(uid) { true }.getOrThrow()

        val resolvedOnA = deviceA.repo.observeBookmarksForOwner(uid).first().single()
        assertEquals("Título Más Reciente (B)", resolvedOnA.title)
        assertEquals("Trabajo", resolvedOnA.folder)
        assertEquals(SyncState.SYNCED, resolvedOnA.syncState)

        // Remote must NOT be overwritten by Device A's stale t=2000 edit
        deviceB.engine.synchronize(uid) { true }.getOrThrow()
        assertEquals(
          "Título Más Reciente (B)",
          deviceB.repo.observeBookmarksForOwner(uid).first().single().title,
        )

        // Independent offline bookmark saves for same URL with distinct syncIds converge to 1 row
        deviceA.repo.saveBookmark(
          BookmarkEntity(
            syncId = "offline-url-a",
            ownerUid = uid,
            title = "Same URL A",
            url = "https://dedup.example",
            createdAtMillis = 6000L,
            updatedAtMillis = 6000L,
            syncState = SyncState.PENDING_UPSERT,
          )
        )
        deviceB.repo.saveBookmark(
          BookmarkEntity(
            syncId = "offline-url-b",
            ownerUid = uid,
            title = "Same URL B Newer",
            url = "https://dedup.example",
            createdAtMillis = 6000L,
            updatedAtMillis = 7000L,
            syncState = SyncState.PENDING_UPSERT,
          )
        )
        deviceB.engine.synchronize(uid) { true }.getOrThrow()
        deviceA.engine.synchronize(uid) { true }.getOrThrow()
        deviceB.engine.synchronize(uid) { true }.getOrThrow()

        val finalA = deviceA.repo.observeBookmarksForOwner(uid).first().filter { it.url == "https://dedup.example" }
        val finalB = deviceB.repo.observeBookmarksForOwner(uid).first().filter { it.url == "https://dedup.example" }
        assertEquals(1, finalA.size)
        assertEquals(1, finalB.size)
        assertEquals("Same URL B Newer", finalA.single().title)
        assertEquals("Same URL B Newer", finalB.single().title)
      } finally {
        deviceA.db.close()
        deviceB.db.close()
      }
    }

  @Test
  fun `network error keeps local records PENDING without data loss and recovers on retry across chunks`() =
    runTest {
      val remote = InMemoryCloudRemoteSyncStore()
      val device = createDeviceStack("RetryDevice", remote, maxBatchSize = 2)

      try {
        val uid = "uid_retry"
        repeat(5) { idx ->
          device.repo.saveBookmarkForOwner(uid, "Site $idx", "https://site$idx.example")
        }
        device.repo.recordVisitForOwner(uid, "Visit 1", "https://visit1.example")

        // Fail on the 2nd batch write during push
        remote.failOnPushAttempt = 2
        val failedResult = device.engine.synchronize(uid) { true }
        assertTrue(failedResult.isFailure)

        // All 5 bookmarks + 1 visit MUST remain intact locally; chunk 1 (2 items) synced, rest pending
        assertEquals(5, device.repo.observeBookmarkCountForOwner(uid).first())
        assertEquals(1, device.repo.observeHistoryCountForOwner(uid).first())
        assertEquals(4, device.repo.observePendingSyncCountForOwner(uid).first())

        // Network recovers: retry completes remaining 4 items cleanly without duplicating chunk 1
        remote.failOnPushAttempt = null
        val recoveredResult = device.engine.synchronize(uid) { true }.getOrThrow()
        assertEquals(4, recoveredResult.uploadedCount)
        assertEquals(0, device.repo.observePendingSyncCountForOwner(uid).first())
        assertEquals(5, remote.bookmarkCountFor(uid))
        assertEquals(1, remote.historyCountFor(uid))
      } finally {
        device.db.close()
      }
    }

  @Test
  fun `switching accounts strictly isolates cloud sync per UID`() = runTest {
    val remote = InMemoryCloudRemoteSyncStore()
    val device = createDeviceStack("SharedDevice", remote)

    try {
      // Unowned local data + Account Alpha data + Account Beta data
      device.repo.saveBookmarkForOwner(null, "Unowned", "https://unowned.example")
      device.repo.saveBookmarkForOwner("uid_alpha", "Alpha Only", "https://alpha.example")
      device.repo.saveBookmarkForOwner("uid_beta", "Beta Only", "https://beta.example")

      // Sync Alpha
      val alphaSummary = device.engine.synchronize("uid_alpha") { true }.getOrThrow()
      assertEquals(1, alphaSummary.uploadedCount)
      assertEquals(1, remote.bookmarkCountFor("uid_alpha"))
      assertEquals(0, remote.bookmarkCountFor("uid_beta"))

      // Sync Beta
      val betaSummary = device.engine.synchronize("uid_beta") { true }.getOrThrow()
      assertEquals(1, betaSummary.uploadedCount)
      assertEquals(1, remote.bookmarkCountFor("uid_alpha"))
      assertEquals(1, remote.bookmarkCountFor("uid_beta"))

      // Unowned local data was NEVER uploaded to either account
      assertEquals(1, device.repo.unownedBookmarkCount.first())
    } finally {
      device.db.close()
    }
  }
}

private data class DeviceStack(
  val name: String,
  val db: VeyraDatabase,
  val repo: RoomLocalBrowserRepository,
  val storage: RoomSyncLocalStorage,
  val engine: VeyraSyncEngine,
)

private class InMemoryCloudRemoteSyncStore(
  private val pageSize: Int = 200,
) : RemoteSyncStore {

  private data class StoredBookmark(
    val syncId: String,
    val ownerUid: String,
    val payload: RemoteBookmarkPayload,
    val cursor: ServerTimestampCursor,
  )

  private data class StoredHistory(
    val syncId: String,
    val ownerUid: String,
    val payload: RemoteHistoryPayload,
    val cursor: ServerTimestampCursor,
  )

  private val bookmarksByUser = mutableMapOf<String, LinkedHashMap<String, StoredBookmark>>()
  private val historyByUser = mutableMapOf<String, LinkedHashMap<String, StoredHistory>>()
  private var serverClockNanos = 1_000L
  private var pushAttemptCounter = 0

  var failOnPushAttempt: Int? = null
  var pullCalls: Int = 0
    private set

  private fun nextServerCursor(): ServerTimestampCursor {
    serverClockNanos += 1_000L
    return ServerTimestampCursor(
      seconds = serverClockNanos / 1_000_000_000L + 1_700_000_000L,
      nanos = (serverClockNanos % 1_000_000_000L).toInt(),
    )
  }

  fun bookmarkCountFor(uid: String): Int = bookmarksByUser[uid]?.size ?: 0

  fun historyCountFor(uid: String): Int = historyByUser[uid]?.size ?: 0

  override suspend fun pullBookmarkPages(
    uid: String,
    afterCursor: ServerTimestampCursor?,
    onPage: suspend (RemotePullPage<RemoteBookmarkPayload>) -> Unit,
  ) {
    pullCalls++
    val docs =
      bookmarksByUser[uid]
        ?.values
        ?.filter { afterCursor == null || it.cursor > afterCursor }
        ?.sortedBy { it.cursor }
        .orEmpty()
    for (chunk in docs.chunked(pageSize)) {
      onPage(
        RemotePullPage(
          records = chunk.map { it.payload },
          maxServerCursor = chunk.maxOfOrNull { it.cursor },
        )
      )
    }
  }

  override suspend fun pushBookmarks(uid: String, items: List<BookmarkEntity>) {
    pushAttemptCounter++
    if (failOnPushAttempt == pushAttemptCounter) {
      throw IllegalStateException("Simulated transient network error during bookmark push")
    }
    val userMap = bookmarksByUser.getOrPut(uid) { linkedMapOf() }
    val batchCursor = nextServerCursor()
    for (item in items) {
      require(item.ownerUid == uid)
      val isDelete = item.isDeleted || item.syncState == SyncState.PENDING_DELETE
      userMap[item.syncId] =
        StoredBookmark(
          syncId = item.syncId,
          ownerUid = uid,
          payload =
            RemoteBookmarkPayload(
              syncId = item.syncId,
              title = item.title,
              url = item.url,
              folder = item.folder,
              createdAtMillis = item.createdAtMillis,
              updatedAtMillis = item.updatedAtMillis,
              deleted = isDelete,
              deletedAtMillis = if (isDelete) item.deletedAtMillis ?: item.updatedAtMillis else null,
            ),
          cursor = batchCursor,
        )
    }
  }

  override suspend fun pullHistoryPages(
    uid: String,
    afterCursor: ServerTimestampCursor?,
    onPage: suspend (RemotePullPage<RemoteHistoryPayload>) -> Unit,
  ) {
    pullCalls++
    val docs =
      historyByUser[uid]
        ?.values
        ?.filter { afterCursor == null || it.cursor > afterCursor }
        ?.sortedBy { it.cursor }
        .orEmpty()
    for (chunk in docs.chunked(pageSize)) {
      onPage(
        RemotePullPage(
          records = chunk.map { it.payload },
          maxServerCursor = chunk.maxOfOrNull { it.cursor },
        )
      )
    }
  }

  override suspend fun pushHistory(uid: String, items: List<HistoryEntryEntity>) {
    pushAttemptCounter++
    if (failOnPushAttempt == pushAttemptCounter) {
      throw IllegalStateException("Simulated transient network error during history push")
    }
    val userMap = historyByUser.getOrPut(uid) { linkedMapOf() }
    val batchCursor = nextServerCursor()
    for (item in items) {
      require(item.ownerUid == uid)
      val isDelete = item.isDeleted || item.syncState == SyncState.PENDING_DELETE
      userMap[item.syncId] =
        StoredHistory(
          syncId = item.syncId,
          ownerUid = uid,
          payload =
            RemoteHistoryPayload(
              syncId = item.syncId,
              title = item.title,
              url = item.url,
              visitedAtMillis = item.visitedAtMillis,
              updatedAtMillis = item.updatedAtMillis,
              deleted = isDelete,
              deletedAtMillis = if (isDelete) item.deletedAtMillis ?: item.updatedAtMillis else null,
            ),
          cursor = batchCursor,
        )
    }
  }
}
