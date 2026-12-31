package com.sebasdiamont.veyra.core.sync

import androidx.annotation.Keep
import com.google.android.gms.tasks.Task
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.Source
import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.data.local.HistoryEntryEntity
import com.sebasdiamont.veyra.core.data.local.SyncState
import com.sebasdiamont.veyra.core.data.repository.RemoteBookmarkPayload
import com.sebasdiamont.veyra.core.data.repository.RemoteHistoryPayload
import com.sebasdiamont.veyra.core.data.repository.ServerTimestampCursor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val USERS_COLLECTION = "users"
private const val BOOKMARKS_SUBCOLLECTION = "bookmarks"
private const val HISTORY_SUBCOLLECTION = "history"
private const val SERVER_UPDATED_AT_FIELD = "serverUpdatedAt"
private const val PULL_PAGE_SIZE = 200L

@Keep
@IgnoreExtraProperties
data class FirestoreBookmarkDocument(
  @DocumentId val id: String = "",
  val ownerUid: String = "",
  val title: String = "",
  val url: String = "",
  val folder: String = BookmarkEntity.DEFAULT_FOLDER,
  val createdAtMillis: Long = 0L,
  val updatedAtMillis: Long = 0L,
  val deleted: Boolean = false,
  val deletedAtMillis: Long? = null,
  @ServerTimestamp val serverUpdatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FirestoreHistoryDocument(
  @DocumentId val id: String = "",
  val ownerUid: String = "",
  val title: String = "",
  val url: String = "",
  val visitedAtMillis: Long = 0L,
  val updatedAtMillis: Long = 0L,
  val deleted: Boolean = false,
  val deletedAtMillis: Long? = null,
  @ServerTimestamp val serverUpdatedAt: Timestamp? = null,
)

/**
 * Real Cloud Firestore transport reading and writing under:
 * - `users/{uid}/bookmarks/{syncId}`
 * - `users/{uid}/history/{syncId}`
 *
 * Uses [Source.SERVER] for incremental server-timestamp pulls so offline or disconnected sync runs
 * fail honestly instead of returning local SDK cache as a false-positive cloud sync.
 */
class FirestoreRemoteSyncStore(
  private val firestore: FirebaseFirestore,
) : RemoteSyncStore {

  override suspend fun pullBookmarkPages(
    uid: String,
    afterCursor: ServerTimestampCursor?,
    onPage: suspend (RemotePullPage<RemoteBookmarkPayload>) -> Unit,
  ) {
    require(uid.isNotBlank()) { "uid must not be blank" }
    val collectionRef =
      firestore.collection(USERS_COLLECTION).document(uid).collection(BOOKMARKS_SUBCOLLECTION)
    var baseQuery: Query =
      collectionRef.orderBy(SERVER_UPDATED_AT_FIELD, Query.Direction.ASCENDING)
    if (afterCursor != null) {
      baseQuery =
        baseQuery.whereGreaterThan(
          SERVER_UPDATED_AT_FIELD,
          Timestamp(afterCursor.seconds, afterCursor.nanos),
        )
    }

    var lastSnapshot: DocumentSnapshot? = null
    while (true) {
      var pageQuery = baseQuery.limit(PULL_PAGE_SIZE)
      if (lastSnapshot != null) {
        pageQuery = pageQuery.startAfter(lastSnapshot)
      }
      val snapshot = pageQuery.get(Source.SERVER).awaitTaskResult()
      if (snapshot.isEmpty) break

      var maxCursor: ServerTimestampCursor? = null
      val payloads =
        snapshot.documents.mapNotNull { doc ->
          val serverTs = doc.getTimestamp(SERVER_UPDATED_AT_FIELD)
          if (serverTs != null) {
            val cursor = ServerTimestampCursor(serverTs.seconds, serverTs.nanoseconds)
            val currentMax = maxCursor
            if (currentMax == null || cursor > currentMax) {
              maxCursor = cursor
            }
          }
          val parsed =
            doc.toObject(
              FirestoreBookmarkDocument::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            ) ?: return@mapNotNull null
          val resolvedSyncId = parsed.id.ifBlank { doc.id }
          RemoteBookmarkPayload(
            syncId = resolvedSyncId,
            title = parsed.title,
            url = parsed.url,
            folder = parsed.folder.ifBlank { BookmarkEntity.DEFAULT_FOLDER },
            createdAtMillis = parsed.createdAtMillis,
            updatedAtMillis = parsed.updatedAtMillis,
            deleted = parsed.deleted,
            deletedAtMillis = parsed.deletedAtMillis,
          )
        }

      onPage(RemotePullPage(records = payloads, maxServerCursor = maxCursor))
      if (snapshot.size() < PULL_PAGE_SIZE) break
      lastSnapshot = snapshot.documents.last()
    }
  }

  override suspend fun pushBookmarks(uid: String, items: List<BookmarkEntity>) {
    if (items.isEmpty()) return
    require(uid.isNotBlank()) { "uid must not be blank" }
    val collectionRef =
      firestore.collection(USERS_COLLECTION).document(uid).collection(BOOKMARKS_SUBCOLLECTION)
    val batch = firestore.batch()
    for (item in items) {
      require(item.ownerUid == uid) {
        "Cross-account write rejected: expected $uid, got ${item.ownerUid}"
      }
      val isDelete = item.isDeleted || item.syncState == SyncState.PENDING_DELETE
      val payload =
        hashMapOf<String, Any?>(
            "ownerUid" to uid,
            "title" to item.title,
            "url" to item.url,
            "folder" to item.folder.ifBlank { BookmarkEntity.DEFAULT_FOLDER },
            "createdAtMillis" to item.createdAtMillis,
            "updatedAtMillis" to item.updatedAtMillis,
            "deleted" to isDelete,
            "deletedAtMillis" to
              if (isDelete) {
                item.deletedAtMillis ?: item.updatedAtMillis
              } else {
                null
              },
            SERVER_UPDATED_AT_FIELD to FieldValue.serverTimestamp(),
          )
          .filterValues { it != null }
      batch.set(collectionRef.document(item.syncId), payload)
    }
    batch.commit().awaitTaskResult()
  }

  override suspend fun pullHistoryPages(
    uid: String,
    afterCursor: ServerTimestampCursor?,
    onPage: suspend (RemotePullPage<RemoteHistoryPayload>) -> Unit,
  ) {
    require(uid.isNotBlank()) { "uid must not be blank" }
    val collectionRef =
      firestore.collection(USERS_COLLECTION).document(uid).collection(HISTORY_SUBCOLLECTION)
    var baseQuery: Query =
      collectionRef.orderBy(SERVER_UPDATED_AT_FIELD, Query.Direction.ASCENDING)
    if (afterCursor != null) {
      baseQuery =
        baseQuery.whereGreaterThan(
          SERVER_UPDATED_AT_FIELD,
          Timestamp(afterCursor.seconds, afterCursor.nanos),
        )
    }

    var lastSnapshot: DocumentSnapshot? = null
    while (true) {
      var pageQuery = baseQuery.limit(PULL_PAGE_SIZE)
      if (lastSnapshot != null) {
        pageQuery = pageQuery.startAfter(lastSnapshot)
      }
      val snapshot = pageQuery.get(Source.SERVER).awaitTaskResult()
      if (snapshot.isEmpty) break

      var maxCursor: ServerTimestampCursor? = null
      val payloads =
        snapshot.documents.mapNotNull { doc ->
          val serverTs = doc.getTimestamp(SERVER_UPDATED_AT_FIELD)
          if (serverTs != null) {
            val cursor = ServerTimestampCursor(serverTs.seconds, serverTs.nanoseconds)
            val currentMax = maxCursor
            if (currentMax == null || cursor > currentMax) {
              maxCursor = cursor
            }
          }
          val parsed =
            doc.toObject(
              FirestoreHistoryDocument::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            ) ?: return@mapNotNull null
          val resolvedSyncId = parsed.id.ifBlank { doc.id }
          RemoteHistoryPayload(
            syncId = resolvedSyncId,
            title = parsed.title,
            url = parsed.url,
            visitedAtMillis = parsed.visitedAtMillis,
            updatedAtMillis = parsed.updatedAtMillis,
            deleted = parsed.deleted,
            deletedAtMillis = parsed.deletedAtMillis,
          )
        }

      onPage(RemotePullPage(records = payloads, maxServerCursor = maxCursor))
      if (snapshot.size() < PULL_PAGE_SIZE) break
      lastSnapshot = snapshot.documents.last()
    }
  }

  override suspend fun pushHistory(uid: String, items: List<HistoryEntryEntity>) {
    if (items.isEmpty()) return
    require(uid.isNotBlank()) { "uid must not be blank" }
    val collectionRef =
      firestore.collection(USERS_COLLECTION).document(uid).collection(HISTORY_SUBCOLLECTION)
    val batch = firestore.batch()
    for (item in items) {
      require(item.ownerUid == uid) {
        "Cross-account write rejected: expected $uid, got ${item.ownerUid}"
      }
      val isDelete = item.isDeleted || item.syncState == SyncState.PENDING_DELETE
      val payload =
        hashMapOf<String, Any?>(
            "ownerUid" to uid,
            "title" to item.title,
            "url" to item.url,
            "visitedAtMillis" to item.visitedAtMillis,
            "updatedAtMillis" to item.updatedAtMillis,
            "deleted" to isDelete,
            "deletedAtMillis" to
              if (isDelete) {
                item.deletedAtMillis ?: item.updatedAtMillis
              } else {
                null
              },
            SERVER_UPDATED_AT_FIELD to FieldValue.serverTimestamp(),
          )
          .filterValues { it != null }
      batch.set(collectionRef.document(item.syncId), payload)
    }
    batch.commit().awaitTaskResult()
  }
}

internal suspend fun <T> Task<T>.awaitTaskResult(): T =
  suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { result ->
      if (continuation.isActive) continuation.resume(result)
    }
    addOnFailureListener { exception ->
      if (continuation.isActive) continuation.resumeWithException(exception)
    }
    addOnCanceledListener {
      if (continuation.isActive) continuation.cancel()
    }
  }
