package com.sebasdiamont.veyra.core.data.repository

import com.sebasdiamont.veyra.core.data.local.BookmarkDao
import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.data.local.HistoryDao
import com.sebasdiamont.veyra.core.data.local.HistoryEntryEntity
import com.sebasdiamont.veyra.core.data.local.SyncState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/** Local persistence contract for bookmarks and browsing history backed by Room. */
interface LocalBrowserRepository {
  val bookmarks: Flow<List<BookmarkEntity>>
  val bookmarkCount: Flow<Int>
  val history: Flow<List<HistoryEntryEntity>>
  val historyCount: Flow<Int>
  val unownedBookmarkCount: Flow<Int>
  val unownedHistoryCount: Flow<Int>

  fun observeBookmarksForOwner(ownerUid: String?): Flow<List<BookmarkEntity>>

  fun searchBookmarksForOwner(ownerUid: String?, query: String): Flow<List<BookmarkEntity>> =
    observeBookmarksForOwner(ownerUid)

  fun observeBookmarkCountForOwner(ownerUid: String?): Flow<Int>

  fun observeHistoryForOwner(ownerUid: String?): Flow<List<HistoryEntryEntity>>

  fun searchHistoryForOwner(ownerUid: String?, query: String): Flow<List<HistoryEntryEntity>> =
    observeHistoryForOwner(ownerUid)

  fun observeHistoryCountForOwner(ownerUid: String?): Flow<Int>

  fun observePendingSyncCountForOwner(ownerUid: String?): Flow<Int>

  suspend fun saveBookmark(bookmark: BookmarkEntity): Long

  suspend fun saveBookmarkForOwner(
    ownerUid: String?,
    title: String,
    url: String,
    folder: String = BookmarkEntity.DEFAULT_FOLDER,
  ): Long

  suspend fun deleteBookmark(id: Long)

  suspend fun recordVisit(entry: HistoryEntryEntity): Long

  suspend fun recordVisitForOwner(
    ownerUid: String?,
    title: String,
    url: String,
  ): Long

  suspend fun deleteHistoryEntry(id: Long)

  suspend fun clearHistory(ownerUid: String? = null)

  suspend fun claimUnownedDataForAccount(ownerUid: String): Int
}

class RoomLocalBrowserRepository(
  private val bookmarkDao: BookmarkDao,
  private val historyDao: HistoryDao,
) : LocalBrowserRepository {
  override val bookmarks: Flow<List<BookmarkEntity>> = bookmarkDao.observeAll()
  override val bookmarkCount: Flow<Int> = bookmarkDao.observeCount()
  override val history: Flow<List<HistoryEntryEntity>> = historyDao.observeAll()
  override val historyCount: Flow<Int> = historyDao.observeCount()
  override val unownedBookmarkCount: Flow<Int> = bookmarkDao.observeUnownedCount()
  override val unownedHistoryCount: Flow<Int> = historyDao.observeUnownedCount()

  override fun observeBookmarksForOwner(ownerUid: String?): Flow<List<BookmarkEntity>> =
    bookmarkDao.observeForOwner(ownerUid)

  override fun searchBookmarksForOwner(ownerUid: String?, query: String): Flow<List<BookmarkEntity>> {
    val trimmed = query.trim()
    return if (trimmed.isEmpty()) {
      bookmarkDao.observeForOwner(ownerUid)
    } else {
      bookmarkDao.searchForOwner(ownerUid, escapeLikeQuery(trimmed))
    }
  }

  override fun observeBookmarkCountForOwner(ownerUid: String?): Flow<Int> =
    bookmarkDao.observeCountForOwner(ownerUid)

  override fun observeHistoryForOwner(ownerUid: String?): Flow<List<HistoryEntryEntity>> =
    historyDao.observeForOwner(ownerUid)

  override fun searchHistoryForOwner(ownerUid: String?, query: String): Flow<List<HistoryEntryEntity>> {
    val trimmed = query.trim()
    return if (trimmed.isEmpty()) {
      historyDao.observeForOwner(ownerUid)
    } else {
      historyDao.searchForOwner(ownerUid, escapeLikeQuery(trimmed))
    }
  }

  override fun observeHistoryCountForOwner(ownerUid: String?): Flow<Int> =
    historyDao.observeCountForOwner(ownerUid)

  private fun escapeLikeQuery(raw: String): String =
    raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

  override fun observePendingSyncCountForOwner(ownerUid: String?): Flow<Int> =
    if (ownerUid.isNullOrBlank()) {
      flowOf(0)
    } else {
      combine(
        bookmarkDao.observePendingCountForOwner(ownerUid),
        historyDao.observePendingCountForOwner(ownerUid),
      ) { pendingBookmarks, pendingHistory -> pendingBookmarks + pendingHistory }
    }

  override suspend fun saveBookmark(bookmark: BookmarkEntity): Long = bookmarkDao.upsert(bookmark)

  override suspend fun saveBookmarkForOwner(
    ownerUid: String?,
    title: String,
    url: String,
    folder: String,
  ): Long {
    val normalizedOwner = ownerUid?.takeIf { it.isNotBlank() }
    val normalizedUrl = url.trim()
    val normalizedTitle = title.trim().ifBlank { normalizedUrl }
    val normalizedFolder = folder.trim().ifBlank { BookmarkEntity.DEFAULT_FOLDER }
    val now = System.currentTimeMillis()
    val existing = bookmarkDao.getActiveByOwnerAndUrl(normalizedOwner, normalizedUrl)
    val entity =
      if (existing != null) {
        existing.copy(
          title = normalizedTitle,
          folder = normalizedFolder,
          updatedAtMillis = maxOf(now, existing.updatedAtMillis + 1L),
          syncState = SyncState.PENDING_UPSERT,
        )
      } else {
        BookmarkEntity(
          ownerUid = normalizedOwner,
          title = normalizedTitle,
          url = normalizedUrl,
          folder = normalizedFolder,
          createdAtMillis = now,
          updatedAtMillis = now,
          syncState = SyncState.PENDING_UPSERT,
        )
      }
    return bookmarkDao.upsert(entity)
  }

  override suspend fun deleteBookmark(id: Long) =
    bookmarkDao.deleteSmart(id = id, timestampMillis = System.currentTimeMillis())

  override suspend fun recordVisit(entry: HistoryEntryEntity): Long = historyDao.insert(entry)

  override suspend fun recordVisitForOwner(
    ownerUid: String?,
    title: String,
    url: String,
  ): Long {
    val now = System.currentTimeMillis()
    val normalizedUrl = url.trim()
    val normalizedTitle = title.trim().ifBlank { normalizedUrl }
    return historyDao.insert(
      HistoryEntryEntity(
        ownerUid = ownerUid?.takeIf { it.isNotBlank() },
        title = normalizedTitle,
        url = normalizedUrl,
        visitedAtMillis = now,
        updatedAtMillis = now,
        syncState = SyncState.PENDING_UPSERT,
      )
    )
  }

  override suspend fun deleteHistoryEntry(id: Long) =
    historyDao.deleteSmart(id = id, timestampMillis = System.currentTimeMillis())

  override suspend fun clearHistory(ownerUid: String?) {
    if (ownerUid == null) {
      historyDao.clearUnowned()
    } else {
      historyDao.softClearForOwner(
        ownerUid = ownerUid,
        timestampMillis = System.currentTimeMillis(),
      )
    }
  }

  override suspend fun claimUnownedDataForAccount(ownerUid: String): Int {
    require(ownerUid.isNotBlank()) { "ownerUid must not be blank when claiming unowned records" }
    val now = System.currentTimeMillis()
    val claimedBookmarks = bookmarkDao.claimUnowned(ownerUid = ownerUid, timestampMillis = now)
    val claimedHistory = historyDao.claimUnowned(ownerUid = ownerUid, timestampMillis = now)
    return claimedBookmarks + claimedHistory
  }
}
