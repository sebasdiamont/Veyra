package com.sebasdiamont.veyra.core.data.repository

import androidx.room.withTransaction
import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.data.local.HistoryEntryEntity
import com.sebasdiamont.veyra.core.data.local.SyncCheckpointEntity
import com.sebasdiamont.veyra.core.data.local.SyncState
import com.sebasdiamont.veyra.core.data.local.VeyraDatabase

data class ServerTimestampCursor(
  val seconds: Long,
  val nanos: Int,
) : Comparable<ServerTimestampCursor> {
  override fun compareTo(other: ServerTimestampCursor): Int {
    val secCmp = seconds.compareTo(other.seconds)
    return if (secCmp != 0) secCmp else nanos.compareTo(other.nanos)
  }
}

data class RemoteBookmarkPayload(
  val syncId: String,
  val title: String,
  val url: String,
  val folder: String,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
  val deleted: Boolean,
  val deletedAtMillis: Long?,
)

data class RemoteHistoryPayload(
  val syncId: String,
  val title: String,
  val url: String,
  val visitedAtMillis: Long,
  val updatedAtMillis: Long,
  val deleted: Boolean,
  val deletedAtMillis: Long?,
)

/**
 * Pure Room-backed storage boundary used by the synchronization engine to keep conflict
 * resolution, checkpoint advancement, and conditional `SYNCED` acknowledgments transactional.
 */
interface SyncLocalStorage {
  suspend fun getBookmarkCheckpoint(ownerUid: String): ServerTimestampCursor?

  suspend fun getHistoryCheckpoint(ownerUid: String): ServerTimestampCursor?

  suspend fun applyRemoteBookmarksPage(
    ownerUid: String,
    items: List<RemoteBookmarkPayload>,
    maxServerCursor: ServerTimestampCursor?,
  ): Int

  suspend fun applyRemoteHistoryPage(
    ownerUid: String,
    items: List<RemoteHistoryPayload>,
    maxServerCursor: ServerTimestampCursor?,
  ): Int

  suspend fun getPendingBookmarks(ownerUid: String): List<BookmarkEntity>

  suspend fun getPendingHistory(ownerUid: String): List<HistoryEntryEntity>

  suspend fun markBookmarksSynced(ownerUid: String, syncedItems: List<BookmarkEntity>)

  suspend fun markHistorySynced(ownerUid: String, syncedItems: List<HistoryEntryEntity>)
}

class RoomSyncLocalStorage(
  private val database: VeyraDatabase,
) : SyncLocalStorage {
  private val bookmarkDao = database.bookmarkDao()
  private val historyDao = database.historyDao()
  private val checkpointDao = database.syncCheckpointDao()

  override suspend fun getBookmarkCheckpoint(ownerUid: String): ServerTimestampCursor? =
    checkpointDao.getCheckpoint(ownerUid, SyncCheckpointEntity.COLLECTION_BOOKMARKS)?.toCursor()

  override suspend fun getHistoryCheckpoint(ownerUid: String): ServerTimestampCursor? =
    checkpointDao.getCheckpoint(ownerUid, SyncCheckpointEntity.COLLECTION_HISTORY)?.toCursor()

  override suspend fun applyRemoteBookmarksPage(
    ownerUid: String,
    items: List<RemoteBookmarkPayload>,
    maxServerCursor: ServerTimestampCursor?,
  ): Int {
    require(ownerUid.isNotBlank()) { "ownerUid must not be blank" }
    return database.withTransaction {
      var appliedCount = 0
      for (remote in items) {
        if (remote.syncId.isBlank() || (!remote.deleted && remote.url.isBlank())) continue
        val normalizedFolder = remote.folder.ifBlank { BookmarkEntity.DEFAULT_FOLDER }
        val local = bookmarkDao.getByOwnerAndSyncId(ownerUid, remote.syncId)

        if (local == null) {
          val duplicateByUrl =
            if (!remote.deleted) {
              bookmarkDao.getActiveByOwnerAndUrl(ownerUid, remote.url)
            } else {
              null
            }

          if (duplicateByUrl != null) {
            val existingTs = maxOf(duplicateByUrl.updatedAtMillis, duplicateByUrl.deletedAtMillis ?: 0L)
            val remoteTs = maxOf(remote.updatedAtMillis, remote.deletedAtMillis ?: 0L)
            val remoteWinsDuplicate =
              remoteTs > existingTs || (remoteTs == existingTs && remote.syncId > duplicateByUrl.syncId)
            if (remoteWinsDuplicate) {
              bookmarkDao.softDeleteById(
                id = duplicateByUrl.id,
                timestampMillis = maxOf(remoteTs, existingTs),
              )
              bookmarkDao.upsert(
                BookmarkEntity(
                  syncId = remote.syncId,
                  ownerUid = ownerUid,
                  title = remote.title,
                  url = remote.url,
                  folder = normalizedFolder,
                  createdAtMillis = minOf(duplicateByUrl.createdAtMillis, remote.createdAtMillis),
                  updatedAtMillis = remote.updatedAtMillis,
                  syncState = SyncState.SYNCED,
                  isDeleted = false,
                  deletedAtMillis = null,
                )
              )
              appliedCount++
            } else {
              // Keep the winning local bookmark pending and write a tombstone for the redundant remote syncId.
              bookmarkDao.upsert(
                BookmarkEntity(
                  syncId = remote.syncId,
                  ownerUid = ownerUid,
                  title = remote.title,
                  url = remote.url,
                  folder = normalizedFolder,
                  createdAtMillis = remote.createdAtMillis,
                  updatedAtMillis = existingTs,
                  syncState = SyncState.PENDING_DELETE,
                  isDeleted = true,
                  deletedAtMillis = existingTs,
                )
              )
            }
          } else {
            bookmarkDao.upsert(
              BookmarkEntity(
                syncId = remote.syncId,
                ownerUid = ownerUid,
                title = remote.title,
                url = remote.url,
                folder = normalizedFolder,
                createdAtMillis = remote.createdAtMillis,
                updatedAtMillis = remote.updatedAtMillis,
                syncState = SyncState.SYNCED,
                isDeleted = remote.deleted,
                deletedAtMillis = remote.deletedAtMillis,
              )
            )
            if (!remote.deleted) {
              appliedCount++
            }
          }
        } else {
          val localTs = maxOf(local.updatedAtMillis, local.deletedAtMillis ?: 0L)
          val remoteTs = maxOf(remote.updatedAtMillis, remote.deletedAtMillis ?: 0L)
          val alreadyIdentical =
            local.title == remote.title &&
              local.url == remote.url &&
              local.folder == normalizedFolder &&
              local.updatedAtMillis == remote.updatedAtMillis &&
              local.isDeleted == remote.deleted &&
              local.deletedAtMillis == remote.deletedAtMillis

          val remoteWins =
            remoteTs > localTs || (remoteTs == localTs && remote.deleted && !local.isDeleted)

          if (remoteWins) {
            bookmarkDao.upsert(
              local.copy(
                title = remote.title,
                url = remote.url,
                folder = normalizedFolder,
                createdAtMillis = minOf(local.createdAtMillis, remote.createdAtMillis),
                updatedAtMillis = remote.updatedAtMillis,
                syncState = SyncState.SYNCED,
                isDeleted = remote.deleted,
                deletedAtMillis = remote.deletedAtMillis,
              )
            )
            if (!alreadyIdentical) {
              appliedCount++
            }
          } else if (remoteTs == localTs && alreadyIdentical && local.syncState != SyncState.SYNCED) {
            bookmarkDao.upsert(local.copy(syncState = SyncState.SYNCED))
          }
        }
      }

      if (maxServerCursor != null) {
        advanceCheckpointIfNewer(
          ownerUid = ownerUid,
          collectionName = SyncCheckpointEntity.COLLECTION_BOOKMARKS,
          candidate = maxServerCursor,
        )
      }
      appliedCount
    }
  }

  override suspend fun applyRemoteHistoryPage(
    ownerUid: String,
    items: List<RemoteHistoryPayload>,
    maxServerCursor: ServerTimestampCursor?,
  ): Int {
    require(ownerUid.isNotBlank()) { "ownerUid must not be blank" }
    return database.withTransaction {
      var appliedCount = 0
      for (remote in items) {
        if (remote.syncId.isBlank() || (!remote.deleted && remote.url.isBlank())) continue
        val local = historyDao.getByOwnerAndSyncId(ownerUid, remote.syncId)

        if (local == null) {
          historyDao.insert(
            HistoryEntryEntity(
              syncId = remote.syncId,
              ownerUid = ownerUid,
              title = remote.title,
              url = remote.url,
              visitedAtMillis = remote.visitedAtMillis,
              updatedAtMillis = remote.updatedAtMillis,
              syncState = SyncState.SYNCED,
              isDeleted = remote.deleted,
              deletedAtMillis = remote.deletedAtMillis,
            )
          )
          if (!remote.deleted) {
            appliedCount++
          }
        } else {
          val localTs = maxOf(local.updatedAtMillis, local.deletedAtMillis ?: 0L)
          val remoteTs = maxOf(remote.updatedAtMillis, remote.deletedAtMillis ?: 0L)
          val alreadyIdentical =
            local.title == remote.title &&
              local.url == remote.url &&
              local.visitedAtMillis == remote.visitedAtMillis &&
              local.updatedAtMillis == remote.updatedAtMillis &&
              local.isDeleted == remote.deleted &&
              local.deletedAtMillis == remote.deletedAtMillis

          val remoteWins =
            remoteTs > localTs || (remoteTs == localTs && remote.deleted && !local.isDeleted)

          if (remoteWins) {
            historyDao.insert(
              local.copy(
                title = remote.title,
                url = remote.url,
                visitedAtMillis = remote.visitedAtMillis,
                updatedAtMillis = remote.updatedAtMillis,
                syncState = SyncState.SYNCED,
                isDeleted = remote.deleted,
                deletedAtMillis = remote.deletedAtMillis,
              )
            )
            if (!alreadyIdentical) {
              appliedCount++
            }
          } else if (remoteTs == localTs && alreadyIdentical && local.syncState != SyncState.SYNCED) {
            historyDao.insert(local.copy(syncState = SyncState.SYNCED))
          }
        }
      }

      if (maxServerCursor != null) {
        advanceCheckpointIfNewer(
          ownerUid = ownerUid,
          collectionName = SyncCheckpointEntity.COLLECTION_HISTORY,
          candidate = maxServerCursor,
        )
      }
      appliedCount
    }
  }

  override suspend fun getPendingBookmarks(ownerUid: String): List<BookmarkEntity> =
    bookmarkDao.getPendingForOwner(ownerUid)

  override suspend fun getPendingHistory(ownerUid: String): List<HistoryEntryEntity> =
    historyDao.getPendingForOwner(ownerUid)

  override suspend fun markBookmarksSynced(ownerUid: String, syncedItems: List<BookmarkEntity>) {
    if (syncedItems.isEmpty()) return
    database.withTransaction {
      for (item in syncedItems) {
        bookmarkDao.markSyncedIfUnchanged(
          ownerUid = ownerUid,
          syncId = item.syncId,
          expectedUpdatedAtMillis = item.updatedAtMillis,
          expectedSyncState = item.syncState,
        )
      }
    }
  }

  override suspend fun markHistorySynced(ownerUid: String, syncedItems: List<HistoryEntryEntity>) {
    if (syncedItems.isEmpty()) return
    database.withTransaction {
      for (item in syncedItems) {
        historyDao.markSyncedIfUnchanged(
          ownerUid = ownerUid,
          syncId = item.syncId,
          expectedUpdatedAtMillis = item.updatedAtMillis,
          expectedSyncState = item.syncState,
        )
      }
    }
  }

  private suspend fun advanceCheckpointIfNewer(
    ownerUid: String,
    collectionName: String,
    candidate: ServerTimestampCursor,
  ) {
    val existing = checkpointDao.getCheckpoint(ownerUid, collectionName)?.toCursor()
    if (existing == null || candidate > existing) {
      checkpointDao.upsert(
        SyncCheckpointEntity(
          ownerUid = ownerUid,
          collectionName = collectionName,
          lastServerSeconds = candidate.seconds,
          lastServerNanos = candidate.nanos,
          updatedAtMillis = System.currentTimeMillis(),
        )
      )
    }
  }
}

private fun SyncCheckpointEntity.toCursor(): ServerTimestampCursor =
  ServerTimestampCursor(seconds = lastServerSeconds, nanos = lastServerNanos)
