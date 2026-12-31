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

class VeyraRoomConverters {
  @TypeConverter
  fun fromSyncState(state: SyncState): String = state.name

  @TypeConverter
  fun toSyncState(raw: String): SyncState =
    SyncState.entries.firstOrNull { it.name == raw } ?: SyncState.PENDING_UPSERT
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
