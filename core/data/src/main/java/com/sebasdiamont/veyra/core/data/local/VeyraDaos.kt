package com.sebasdiamont.veyra.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {
  @Query("SELECT * FROM bookmarks WHERE isDeleted = 0 ORDER BY updatedAtMillis DESC")
  fun observeAll(): Flow<List<BookmarkEntity>>

  @Query("SELECT COUNT(*) FROM bookmarks WHERE isDeleted = 0")
  fun observeCount(): Flow<Int>

  @Query(
    """
    SELECT * FROM bookmarks
    WHERE isDeleted = 0
      AND ((:ownerUid IS NULL AND ownerUid IS NULL) OR ownerUid = :ownerUid)
    ORDER BY updatedAtMillis DESC
    """
  )
  fun observeForOwner(ownerUid: String?): Flow<List<BookmarkEntity>>

  @Query(
    """
    SELECT COUNT(*) FROM bookmarks
    WHERE isDeleted = 0
      AND ((:ownerUid IS NULL AND ownerUid IS NULL) OR ownerUid = :ownerUid)
    """
  )
  fun observeCountForOwner(ownerUid: String?): Flow<Int>

  @Query("SELECT COUNT(*) FROM bookmarks WHERE isDeleted = 0 AND ownerUid IS NULL")
  fun observeUnownedCount(): Flow<Int>

  @Query("SELECT * FROM bookmarks WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): BookmarkEntity?

  @Query(
    """
    SELECT * FROM bookmarks
    WHERE ownerUid = :ownerUid AND syncId = :syncId
    LIMIT 1
    """
  )
  suspend fun getByOwnerAndSyncId(ownerUid: String, syncId: String): BookmarkEntity?

  @Query(
    """
    SELECT * FROM bookmarks
    WHERE isDeleted = 0
      AND ((:ownerUid IS NULL AND ownerUid IS NULL) OR ownerUid = :ownerUid)
      AND url = :url
    LIMIT 1
    """
  )
  suspend fun getActiveByOwnerAndUrl(ownerUid: String?, url: String): BookmarkEntity?

  @Query(
    """
    SELECT * FROM bookmarks
    WHERE ownerUid = :ownerUid AND syncState != 'SYNCED'
    """
  )
  suspend fun getPendingForOwner(ownerUid: String): List<BookmarkEntity>

  @Query(
    """
    SELECT COUNT(*) FROM bookmarks
    WHERE ownerUid = :ownerUid AND syncState != 'SYNCED'
    """
  )
  fun observePendingCountForOwner(ownerUid: String): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(bookmark: BookmarkEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(bookmarks: List<BookmarkEntity>)

  @Query("DELETE FROM bookmarks WHERE id = :id")
  suspend fun hardDeleteById(id: Long)

  @Query(
    """
    UPDATE bookmarks
    SET isDeleted = 1,
        deletedAtMillis = :timestampMillis,
        updatedAtMillis = :timestampMillis,
        syncState = 'PENDING_DELETE'
    WHERE id = :id
    """
  )
  suspend fun softDeleteById(id: Long, timestampMillis: Long)

  @Transaction
  suspend fun deleteSmart(id: Long, timestampMillis: Long) {
    val existing = getById(id) ?: return
    if (existing.ownerUid == null) {
      hardDeleteById(id)
    } else {
      softDeleteById(id, timestampMillis)
    }
  }

  @Query(
    """
    UPDATE bookmarks
    SET ownerUid = :ownerUid,
        syncState = 'PENDING_UPSERT',
        updatedAtMillis = CASE WHEN updatedAtMillis < :timestampMillis THEN :timestampMillis ELSE updatedAtMillis END
    WHERE ownerUid IS NULL AND isDeleted = 0
    """
  )
  suspend fun claimUnowned(ownerUid: String, timestampMillis: Long): Int

  @Query(
    """
    UPDATE bookmarks
    SET syncState = 'SYNCED'
    WHERE ownerUid = :ownerUid AND syncId IN (:syncIds)
    """
  )
  suspend fun markSynced(ownerUid: String, syncIds: List<String>)

  @Query(
    """
    UPDATE bookmarks
    SET syncState = 'SYNCED'
    WHERE ownerUid = :ownerUid
      AND syncId = :syncId
      AND updatedAtMillis = :expectedUpdatedAtMillis
      AND syncState = :expectedSyncState
    """
  )
  suspend fun markSyncedIfUnchanged(
    ownerUid: String,
    syncId: String,
    expectedUpdatedAtMillis: Long,
    expectedSyncState: SyncState,
  ): Int
}

@Dao
interface HistoryDao {
  @Query("SELECT * FROM history_entries WHERE isDeleted = 0 ORDER BY visitedAtMillis DESC")
  fun observeAll(): Flow<List<HistoryEntryEntity>>

  @Query("SELECT COUNT(*) FROM history_entries WHERE isDeleted = 0")
  fun observeCount(): Flow<Int>

  @Query(
    """
    SELECT * FROM history_entries
    WHERE isDeleted = 0
      AND ((:ownerUid IS NULL AND ownerUid IS NULL) OR ownerUid = :ownerUid)
    ORDER BY visitedAtMillis DESC
    """
  )
  fun observeForOwner(ownerUid: String?): Flow<List<HistoryEntryEntity>>

  @Query(
    """
    SELECT COUNT(*) FROM history_entries
    WHERE isDeleted = 0
      AND ((:ownerUid IS NULL AND ownerUid IS NULL) OR ownerUid = :ownerUid)
    """
  )
  fun observeCountForOwner(ownerUid: String?): Flow<Int>

  @Query("SELECT COUNT(*) FROM history_entries WHERE isDeleted = 0 AND ownerUid IS NULL")
  fun observeUnownedCount(): Flow<Int>

  @Query(
    """
    SELECT * FROM history_entries
    WHERE ownerUid = :ownerUid AND syncId = :syncId
    LIMIT 1
    """
  )
  suspend fun getByOwnerAndSyncId(ownerUid: String, syncId: String): HistoryEntryEntity?

  @Query(
    """
    SELECT * FROM history_entries
    WHERE ownerUid = :ownerUid AND syncState != 'SYNCED'
    """
  )
  suspend fun getPendingForOwner(ownerUid: String): List<HistoryEntryEntity>

  @Query(
    """
    SELECT COUNT(*) FROM history_entries
    WHERE ownerUid = :ownerUid AND syncState != 'SYNCED'
    """
  )
  fun observePendingCountForOwner(ownerUid: String): Flow<Int>

  @Query("SELECT * FROM history_entries WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): HistoryEntryEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entry: HistoryEntryEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(entries: List<HistoryEntryEntity>)

  @Query("DELETE FROM history_entries WHERE id = :id")
  suspend fun hardDeleteById(id: Long)

  @Query(
    """
    UPDATE history_entries
    SET isDeleted = 1,
        deletedAtMillis = :timestampMillis,
        updatedAtMillis = :timestampMillis,
        syncState = 'PENDING_DELETE'
    WHERE id = :id
    """
  )
  suspend fun softDeleteById(id: Long, timestampMillis: Long)

  @Transaction
  suspend fun deleteSmart(id: Long, timestampMillis: Long) {
    val existing = getById(id) ?: return
    if (existing.ownerUid == null) {
      hardDeleteById(id)
    } else {
      softDeleteById(id, timestampMillis)
    }
  }

  @Query("DELETE FROM history_entries WHERE ownerUid IS NULL")
  suspend fun clearUnowned()

  @Query(
    """
    UPDATE history_entries
    SET isDeleted = 1,
        deletedAtMillis = :timestampMillis,
        updatedAtMillis = :timestampMillis,
        syncState = 'PENDING_DELETE'
    WHERE ownerUid = :ownerUid AND isDeleted = 0
    """
  )
  suspend fun softClearForOwner(ownerUid: String, timestampMillis: Long)

  @Query(
    """
    UPDATE history_entries
    SET ownerUid = :ownerUid,
        syncState = 'PENDING_UPSERT',
        updatedAtMillis = CASE WHEN updatedAtMillis < :timestampMillis THEN :timestampMillis ELSE updatedAtMillis END
    WHERE ownerUid IS NULL AND isDeleted = 0
    """
  )
  suspend fun claimUnowned(ownerUid: String, timestampMillis: Long): Int

  @Query(
    """
    UPDATE history_entries
    SET syncState = 'SYNCED'
    WHERE ownerUid = :ownerUid AND syncId IN (:syncIds)
    """
  )
  suspend fun markSynced(ownerUid: String, syncIds: List<String>)

  @Query(
    """
    UPDATE history_entries
    SET syncState = 'SYNCED'
    WHERE ownerUid = :ownerUid
      AND syncId = :syncId
      AND updatedAtMillis = :expectedUpdatedAtMillis
      AND syncState = :expectedSyncState
    """
  )
  suspend fun markSyncedIfUnchanged(
    ownerUid: String,
    syncId: String,
    expectedUpdatedAtMillis: Long,
    expectedSyncState: SyncState,
  ): Int
}

@Dao
interface SyncCheckpointDao {
  @Query(
    """
    SELECT * FROM sync_checkpoints
    WHERE ownerUid = :ownerUid AND collectionName = :collectionName
    LIMIT 1
    """
  )
  suspend fun getCheckpoint(ownerUid: String, collectionName: String): SyncCheckpointEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(checkpoint: SyncCheckpointEntity)

  @Query("DELETE FROM sync_checkpoints WHERE ownerUid = :ownerUid")
  suspend fun clearForOwner(ownerUid: String)
}
