package com.sebasdiamont.veyra.core.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import java.util.UUID

enum class SyncState {
  PENDING_UPSERT,
  PENDING_DELETE,
  SYNCED,
}

enum class DownloadStatus {
  WAITING,
  DOWNLOADING,
  COMPLETED,
  CANCELLED,
  ERROR,
}

class VeyraRoomConverters {
  @TypeConverter
  fun fromSyncState(state: SyncState): String = state.name

  @TypeConverter
  fun toSyncState(raw: String): SyncState =
    SyncState.entries.firstOrNull { it.name == raw } ?: SyncState.PENDING_UPSERT

  @TypeConverter
  fun fromDownloadStatus(status: DownloadStatus): String = status.name

  @TypeConverter
  fun toDownloadStatus(raw: String): DownloadStatus =
    DownloadStatus.entries.firstOrNull { it.name == raw } ?: DownloadStatus.ERROR
}

@Entity(
  tableName = "bookmarks",
  indices = [
    Index(value = ["ownerUid", "syncId"], unique = true),
    Index(value = ["ownerUid", "isDeleted", "updatedAtMillis"]),
    Index(value = ["syncState"]),
  ],
)
data class BookmarkEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val syncId: String = UUID.randomUUID().toString(),
  val ownerUid: String? = null,
  val title: String,
  val url: String,
  val folder: String = DEFAULT_FOLDER,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
  val syncState: SyncState = SyncState.PENDING_UPSERT,
  val isDeleted: Boolean = false,
  val deletedAtMillis: Long? = null,
  val isFavorite: Boolean = false,
  val useCount: Int = 0,
) {
  companion object {
    const val DEFAULT_FOLDER = "General"
  }
}

@Entity(
  tableName = "history_entries",
  indices = [
    Index(value = ["ownerUid", "syncId"], unique = true),
    Index(value = ["ownerUid", "isDeleted", "visitedAtMillis"]),
    Index(value = ["syncState"]),
  ],
)
data class HistoryEntryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val syncId: String = UUID.randomUUID().toString(),
  val ownerUid: String? = null,
  val title: String,
  val url: String,
  val visitedAtMillis: Long,
  val updatedAtMillis: Long = visitedAtMillis,
  val syncState: SyncState = SyncState.PENDING_UPSERT,
  val isDeleted: Boolean = false,
  val deletedAtMillis: Long? = null,
)

@Entity(
  tableName = "sync_checkpoints",
  primaryKeys = ["ownerUid", "collectionName"],
)
data class SyncCheckpointEntity(
  val ownerUid: String,
  val collectionName: String,
  val lastServerSeconds: Long,
  val lastServerNanos: Int,
  val updatedAtMillis: Long,
) {
  companion object {
    const val COLLECTION_BOOKMARKS = "bookmarks"
    const val COLLECTION_HISTORY = "history"
  }
}

@Entity(
  tableName = "bookmark_folders",
  indices = [Index(value = ["ownerUid", "name"], unique = true)],
)
data class BookmarkFolderEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val ownerUid: String? = null,
  val name: String,
  val parentFolderName: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "reading_list",
  indices = [Index(value = ["ownerUid", "url"], unique = true)],
)
data class ReadingListItemEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val ownerUid: String? = null,
  val title: String,
  val url: String,
  val isRead: Boolean = false,
  val savedAtMillis: Long = System.currentTimeMillis(),
  val readAtMillis: Long? = null,
)

@Entity(
  tableName = "downloads",
  indices = [Index(value = ["createdAtMillis"])],
)
data class DownloadRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val fileName: String,
  val sourceUrl: String,
  val mimeType: String? = null,
  val contentUri: String? = null,
  val localPath: String? = null,
  val totalBytes: Long = -1L,
  val downloadedBytes: Long = 0L,
  val speedBytesPerSec: Long = 0L,
  val status: DownloadStatus = DownloadStatus.WAITING,
  val errorMessage: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val completedAtMillis: Long? = null,
)

@Entity(tableName = "saved_tabs")
data class SavedTabEntity(
  @PrimaryKey val tabId: String,
  val url: String,
  val title: String,
  val groupId: String? = null,
  val sortOrder: Int = 0,
  val isDesktopMode: Boolean = false,
  val isActive: Boolean = false,
  val sessionState: String? = null,
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "tab_groups")
data class TabGroupEntity(
  @PrimaryKey val groupId: String,
  val name: String,
  val colorKey: String,
  val sortOrder: Int = 0,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "site_permissions",
  primaryKeys = ["origin", "permissionKey"],
)
data class SitePermissionRecordEntity(
  val origin: String,
  val permissionKey: String,
  val decision: String,
  val updatedAtMillis: Long = System.currentTimeMillis(),
)
