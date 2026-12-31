package com.sebasdiamont.veyra.core.sync

import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.data.local.HistoryEntryEntity
import com.sebasdiamont.veyra.core.data.repository.RemoteBookmarkPayload
import com.sebasdiamont.veyra.core.data.repository.RemoteHistoryPayload
import com.sebasdiamont.veyra.core.data.repository.ServerTimestampCursor

data class RemotePullPage<T>(
  val records: List<T>,
  val maxServerCursor: ServerTimestampCursor?,
)

data class SyncSummary(
  val uploadedCount: Int,
  val downloadedCount: Int,
  val completedAtMillis: Long,
)

/**
 * Remote synchronization transport contract implemented by Cloud Firestore in production and
 * replaceable with deterministic multi-device fakes in JVM unit tests.
 */
interface RemoteSyncStore {
  suspend fun pullBookmarkPages(
    uid: String,
    afterCursor: ServerTimestampCursor?,
    onPage: suspend (RemotePullPage<RemoteBookmarkPayload>) -> Unit,
  )

  suspend fun pushBookmarks(uid: String, items: List<BookmarkEntity>)

  suspend fun pullHistoryPages(
    uid: String,
    afterCursor: ServerTimestampCursor?,
    onPage: suspend (RemotePullPage<RemoteHistoryPayload>) -> Unit,
  )

  suspend fun pushHistory(uid: String, items: List<HistoryEntryEntity>)
}
