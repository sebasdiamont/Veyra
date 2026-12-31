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
    LIMIT 200
    """
  )
  fun observeForOwner(ownerUid: String?): Flow<List<BookmarkEntity>>

  @Query(
    """
    SELECT * FROM bookmarks
    WHERE isDeleted = 0
      AND ((:ownerUid IS NULL AND ownerUid IS NULL) OR ownerUid = :ownerUid)
    ORDER BY updatedAtMillis DESC
    LIMIT :limit OFFSET :offset
    """
  )
  fun observeForOwnerPaged(ownerUid: String?, limit: Int, offset: Int): Flow<List<BookmarkEntity>>

  @Query(
    """
    SELECT * FROM bookmarks
    WHERE isDeleted = 0
      AND ((:ownerUid IS NULL AND ownerUid IS NULL) OR ownerUid = :ownerUid)
      AND (title LIKE '%' || :escapedQuery || '%' ESCAPE '\' OR url LIKE '%' || :escapedQuery || '%' ESCAPE '\')
    ORDER BY updatedAtMillis DESC
    LIMIT :limit
    """
  )
  fun searchForOwner(
    ownerUid: String?,
    escapedQuery: String,
    limit: Int = DEFAULT_QUERY_LIMIT,
  ): Flow<List<BookmarkEntity>>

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
    SET title = :title,
        url = :url,
        folder = :folder,
        updatedAtMillis = :timestampMillis,
        syncState = 'PENDING_UPSERT'
    WHERE id = :id
    """
  )
  suspend fun updateDetails(
    id: Long,
    title: String,
    url: String,
    folder: String,
    timestampMillis: Long,
  )

  @Query("UPDATE bookmarks SET isFavorite = :isFavorite WHERE id = :id")
  suspend fun setFavorite(id: Long, isFavorite: Boolean)

  @Query("UPDATE bookmarks SET useCount = useCount + 1 WHERE id = :id")
  suspend fun incrementUseCount(id: Long)

  @Query(
    """
    UPDATE bookmarks
    SET folder = :newFolder,
        updatedAtMillis = :timestampMillis,
        syncState = 'PENDING_UPSERT'
    WHERE id = :id
    """
  )
  suspend fun moveToFolder(id: Long, newFolder: String, timestampMillis: Long)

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
    LIMIT 200
    """
  )
  fun observeForOwner(ownerUid: String?): Flow<List<HistoryEntryEntity>>

  @Query(
    """
    SELECT * FROM history_entries
    WHERE isDeleted = 0
      AND ((:ownerUid IS NULL AND ownerUid IS NULL) OR ownerUid = :ownerUid)
    ORDER BY visitedAtMillis DESC
    LIMIT :limit OFFSET :offset
    """
  )
  fun observeForOwnerPaged(ownerUid: String?, limit: Int, offset: Int): Flow<List<HistoryEntryEntity>>

  @Query(
    """
    SELECT * FROM history_entries
    WHERE isDeleted = 0
      AND ((:ownerUid IS NULL AND ownerUid IS NULL) OR ownerUid = :ownerUid)
      AND (title LIKE '%' || :escapedQuery || '%' ESCAPE '\' OR url LIKE '%' || :escapedQuery || '%' ESCAPE '\')
    ORDER BY visitedAtMillis DESC
    LIMIT :limit
    """
  )
  fun searchForOwner(
    ownerUid: String?,
    escapedQuery: String,
    limit: Int = DEFAULT_QUERY_LIMIT,
  ): Flow<List<HistoryEntryEntity>>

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

  @Query("DELETE FROM history_entries WHERE ownerUid IS NULL AND visitedAtMillis >= :sinceMillis")
  suspend fun clearUnownedSince(sinceMillis: Long)

  @Query(
    """
    UPDATE history_entries
    SET isDeleted = 1,
        deletedAtMillis = :timestampMillis,
        updatedAtMillis = :timestampMillis,
        syncState = 'PENDING_DELETE'
    WHERE ownerUid = :ownerUid AND isDeleted = 0 AND visitedAtMillis >= :sinceMillis
    """
  )
  suspend fun softClearForOwnerSince(ownerUid: String, sinceMillis: Long, timestampMillis: Long)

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

@Dao
interface BookmarkFolderDao {
  @Query(
    """
    SELECT * FROM bookmark_folders
    WHERE ((:ownerUid IS NULL AND ownerUid IS NULL) OR ownerUid = :ownerUid)
    ORDER BY name COLLATE NOCASE ASC
    LIMIT 200
    """
  )
  fun observeForOwner(ownerUid: String?): Flow<List<BookmarkFolderEntity>>

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insert(folder: BookmarkFolderEntity): Long

  @Query("DELETE FROM bookmark_folders WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface ReadingListDao {
  @Query(
    """
    SELECT * FROM reading_list
    WHERE ((:ownerUid IS NULL AND ownerUid IS NULL) OR ownerUid = :ownerUid)
    ORDER BY isRead ASC, savedAtMillis DESC
    LIMIT 200
    """
  )
  fun observeForOwner(ownerUid: String?): Flow<List<ReadingListItemEntity>>

  @Query(
    """
    SELECT * FROM reading_list
    WHERE ((:ownerUid IS NULL AND ownerUid IS NULL) OR ownerUid = :ownerUid)
      AND (title LIKE '%' || :escapedQuery || '%' ESCAPE '\' OR url LIKE '%' || :escapedQuery || '%' ESCAPE '\')
    ORDER BY isRead ASC, savedAtMillis DESC
    LIMIT :limit
    """
  )
  fun searchForOwner(
    ownerUid: String?,
    escapedQuery: String,
    limit: Int = DEFAULT_QUERY_LIMIT,
  ): Flow<List<ReadingListItemEntity>>

  @Query(
    """
    SELECT * FROM reading_list
    WHERE ((:ownerUid IS NULL AND ownerUid IS NULL) OR ownerUid = :ownerUid)
      AND url = :url
    LIMIT 1
    """
  )
  suspend fun findByOwnerAndUrl(ownerUid: String?, url: String): ReadingListItemEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: ReadingListItemEntity): Long

  @Query("UPDATE reading_list SET isRead = :isRead, readAtMillis = :readAtMillis WHERE id = :id")
  suspend fun setReadStatus(id: Long, isRead: Boolean, readAtMillis: Long?)

  @Query("DELETE FROM reading_list WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface DownloadDao {
  @Query("SELECT * FROM downloads ORDER BY createdAtMillis DESC")
  fun observeAll(): Flow<List<DownloadRecordEntity>>

  @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): DownloadRecordEntity?

  @Query("SELECT * FROM downloads WHERE sourceUrl = :url AND status IN ('COMPLETED', 'DOWNLOADING', 'WAITING') LIMIT 1")
  suspend fun findActiveOrCompletedByUrl(url: String): DownloadRecordEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(record: DownloadRecordEntity): Long

  @Query("DELETE FROM downloads WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM downloads WHERE status IN ('COMPLETED', 'CANCELLED', 'ERROR')")
  suspend fun clearFinished()
}

@Dao
interface SavedTabDao {
  @Query("SELECT * FROM saved_tabs ORDER BY sortOrder ASC")
  suspend fun getAllTabs(): List<SavedTabEntity>

  @Query("SELECT * FROM tab_groups ORDER BY sortOrder ASC")
  suspend fun getAllGroups(): List<TabGroupEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTabs(tabs: List<SavedTabEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertGroups(groups: List<TabGroupEntity>)

  @Query("DELETE FROM saved_tabs")
  suspend fun clearTabs()

  @Query("DELETE FROM saved_tabs WHERE tabId NOT IN (:activeTabIds)")
  suspend fun deleteTabsNotIn(activeTabIds: List<String>)

  @Query("DELETE FROM tab_groups")
  suspend fun clearGroups()

  @Query("DELETE FROM tab_groups WHERE groupId NOT IN (:activeGroupIds)")
  suspend fun deleteGroupsNotIn(activeGroupIds: List<String>)

  @Transaction
  suspend fun syncSession(
    groupsChanged: Boolean,
    groups: List<TabGroupEntity>,
    dirtyTabs: List<SavedTabEntity>,
    activeTabIds: List<String>,
  ) {
    if (groupsChanged) {
      if (groups.isEmpty()) {
        clearGroups()
      } else {
        deleteGroupsNotIn(groups.map { it.groupId })
        upsertGroups(groups)
      }
    }
    if (activeTabIds.isEmpty()) {
      clearTabs()
    } else {
      deleteTabsNotIn(activeTabIds)
      if (dirtyTabs.isNotEmpty()) {
        upsertTabs(dirtyTabs)
      }
    }
  }

  @Transaction
  suspend fun replaceSession(groups: List<TabGroupEntity>, tabs: List<SavedTabEntity>) {
    clearTabs()
    clearGroups()
    if (groups.isNotEmpty()) upsertGroups(groups)
    if (tabs.isNotEmpty()) upsertTabs(tabs)
  }
}

private const val DEFAULT_QUERY_LIMIT = 200

@Dao
interface SitePermissionDao {
  @Query("SELECT * FROM site_permissions ORDER BY origin ASC, permissionKey ASC")
  fun observeAll(): Flow<List<SitePermissionRecordEntity>>

  @Query("SELECT * FROM site_permissions WHERE origin = :origin AND permissionKey = :permissionKey LIMIT 1")
  suspend fun get(origin: String, permissionKey: String): SitePermissionRecordEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(record: SitePermissionRecordEntity)

  @Query("DELETE FROM site_permissions WHERE origin = :origin AND permissionKey = :permissionKey")
  suspend fun delete(origin: String, permissionKey: String)

  @Query("DELETE FROM site_permissions")
  suspend fun clearAll()
}
