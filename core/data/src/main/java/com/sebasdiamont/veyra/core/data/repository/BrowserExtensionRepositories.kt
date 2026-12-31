package com.sebasdiamont.veyra.core.data.repository

import com.sebasdiamont.veyra.core.data.local.BookmarkDao
import com.sebasdiamont.veyra.core.data.local.BookmarkFolderDao
import com.sebasdiamont.veyra.core.data.local.BookmarkFolderEntity
import com.sebasdiamont.veyra.core.data.local.DownloadDao
import com.sebasdiamont.veyra.core.data.local.DownloadRecordEntity
import com.sebasdiamont.veyra.core.data.local.HistoryDao
import com.sebasdiamont.veyra.core.data.local.ReadingListDao
import com.sebasdiamont.veyra.core.data.local.ReadingListItemEntity
import com.sebasdiamont.veyra.core.data.local.SavedTabDao
import com.sebasdiamont.veyra.core.data.local.SavedTabEntity
import com.sebasdiamont.veyra.core.data.local.SitePermissionDao
import com.sebasdiamont.veyra.core.data.local.SitePermissionRecordEntity
import com.sebasdiamont.veyra.core.data.local.TabGroupEntity
import kotlinx.coroutines.flow.Flow

/** Extended local library repository (folders, bookmark editing/favorites, reading list, history range clearing). */
class BrowserLibraryRepository(
  private val bookmarkDao: BookmarkDao,
  private val historyDao: HistoryDao,
  private val folderDao: BookmarkFolderDao,
  private val readingListDao: ReadingListDao,
) {
  fun observeFoldersForOwner(ownerUid: String?): Flow<List<BookmarkFolderEntity>> =
    folderDao.observeForOwner(ownerUid?.takeIf { it.isNotBlank() })

  suspend fun createFolder(
    ownerUid: String?,
    name: String,
    parentFolderName: String? = null,
  ): Long {
    val cleanName = name.trim()
    if (cleanName.isBlank()) return -1L
    return folderDao.insert(
      BookmarkFolderEntity(
        ownerUid = ownerUid?.takeIf { it.isNotBlank() },
        name = cleanName,
        parentFolderName = parentFolderName?.trim()?.takeIf { it.isNotBlank() },
      )
    )
  }

  suspend fun deleteFolder(id: Long) = folderDao.deleteById(id)

  suspend fun updateBookmarkDetails(id: Long, title: String, url: String, folder: String) {
    val cleanUrl = url.trim()
    if (cleanUrl.isBlank()) return
    bookmarkDao.updateDetails(
      id = id,
      title = title.trim().ifBlank { cleanUrl },
      url = cleanUrl,
      folder = folder.trim().ifBlank { "General" },
      timestampMillis = System.currentTimeMillis(),
    )
  }

  suspend fun moveBookmarkToFolder(id: Long, folder: String) =
    bookmarkDao.moveToFolder(
      id = id,
      newFolder = folder.trim().ifBlank { "General" },
      timestampMillis = System.currentTimeMillis(),
    )

  suspend fun setBookmarkFavorite(id: Long, isFavorite: Boolean) =
    bookmarkDao.setFavorite(id = id, isFavorite = isFavorite)

  suspend fun recordBookmarkUsage(id: Long) = bookmarkDao.incrementUseCount(id = id)

  fun observeReadingListForOwner(ownerUid: String?): Flow<List<ReadingListItemEntity>> =
    readingListDao.observeForOwner(ownerUid?.takeIf { it.isNotBlank() })

  suspend fun saveToReadingList(ownerUid: String?, title: String, url: String): Long {
    val normalizedOwner = ownerUid?.takeIf { it.isNotBlank() }
    val cleanUrl = url.trim()
    val cleanTitle = title.trim().ifBlank { cleanUrl }
    val existing = readingListDao.findByOwnerAndUrl(normalizedOwner, cleanUrl)
    val item =
      existing?.copy(title = cleanTitle)
        ?: ReadingListItemEntity(
          ownerUid = normalizedOwner,
          title = cleanTitle,
          url = cleanUrl,
          savedAtMillis = System.currentTimeMillis(),
        )
    return readingListDao.upsert(item)
  }

  suspend fun setReadingListReadStatus(id: Long, isRead: Boolean) =
    readingListDao.setReadStatus(
      id = id,
      isRead = isRead,
      readAtMillis = if (isRead) System.currentTimeMillis() else null,
    )

  suspend fun deleteReadingListItem(id: Long) = readingListDao.deleteById(id)

  suspend fun clearHistorySince(ownerUid: String?, sinceMillis: Long?) {
    val normalizedOwner = ownerUid?.takeIf { it.isNotBlank() }
    if (sinceMillis == null || sinceMillis <= 0L) {
      if (normalizedOwner == null) {
        historyDao.clearUnowned()
      } else {
        historyDao.softClearForOwner(normalizedOwner, System.currentTimeMillis())
      }
    } else {
      if (normalizedOwner == null) {
        historyDao.clearUnownedSince(sinceMillis)
      } else {
        historyDao.softClearForOwnerSince(normalizedOwner, sinceMillis, System.currentTimeMillis())
      }
    }
  }
}

/** Local persistence for download records backed by Room. */
class BrowserDownloadsRepository(
  private val downloadDao: DownloadDao,
) {
  val downloads: Flow<List<DownloadRecordEntity>> = downloadDao.observeAll()

  suspend fun getById(id: Long): DownloadRecordEntity? = downloadDao.getById(id)

  suspend fun findDuplicateByUrl(url: String): DownloadRecordEntity? =
    downloadDao.findActiveOrCompletedByUrl(url.trim())

  suspend fun upsert(record: DownloadRecordEntity): Long = downloadDao.upsert(record)

  suspend fun delete(id: Long) = downloadDao.deleteById(id)

  suspend fun clearFinished() = downloadDao.clearFinished()
}

/** Local persistence for normal (non-private) tabs and tab groups across restarts. */
class BrowserTabPersistenceRepository(
  private val savedTabDao: SavedTabDao,
) {
  suspend fun loadGroups(): List<TabGroupEntity> = savedTabDao.getAllGroups()

  suspend fun loadTabs(): List<SavedTabEntity> = savedTabDao.getAllTabs()

  suspend fun saveSession(groups: List<TabGroupEntity>, tabs: List<SavedTabEntity>) =
    savedTabDao.replaceSession(groups, tabs)

  suspend fun syncSession(
    groupsChanged: Boolean,
    groups: List<TabGroupEntity>,
    dirtyTabs: List<SavedTabEntity>,
    activeTabIds: List<String>,
  ) = savedTabDao.syncSession(groupsChanged, groups, dirtyTabs, activeTabIds)

  suspend fun clearAll() {
    savedTabDao.clearTabs()
    savedTabDao.clearGroups()
  }
}

/** Local persistence for per-origin site permissions (camera, mic, location, notifications, popups). */
class BrowserSitePermissionsRepository(
  private val dao: SitePermissionDao,
) {
  val permissions: Flow<List<SitePermissionRecordEntity>> = dao.observeAll()

  suspend fun get(origin: String, permissionKey: String): SitePermissionRecordEntity? =
    dao.get(origin.trim().lowercase(), permissionKey)

  suspend fun set(origin: String, permissionKey: String, decision: String) =
    dao.upsert(
      SitePermissionRecordEntity(
        origin = origin.trim().lowercase(),
        permissionKey = permissionKey,
        decision = decision,
        updatedAtMillis = System.currentTimeMillis(),
      )
    )

  suspend fun revoke(origin: String, permissionKey: String) =
    dao.delete(origin.trim().lowercase(), permissionKey)

  suspend fun clearAll() = dao.clearAll()
}
