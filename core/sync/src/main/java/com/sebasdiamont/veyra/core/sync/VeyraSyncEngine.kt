package com.sebasdiamont.veyra.core.sync

import com.sebasdiamont.veyra.core.data.repository.SyncLocalStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Coordinates single-flight bidirectional synchronization between Room ([SyncLocalStorage]) and
 * Cloud Firestore ([RemoteSyncStore]).
 *
 * Concurrency & safety guarantees:
 * - Concurrent calls for the same `uid` coalesce onto the active flight so duplicate network pulls
 *   and batch pushes never happen simultaneously.
 * - Pull runs incrementally before push using persisted server-timestamp cursors and atomic Room
 *   LWW conflict resolution.
 * - Room `SYNCED` acknowledgments and page commits execute inside [NonCancellable] once the remote
 *   response has been confirmed, preventing half-acknowledged batches on cancellation.
 */
class VeyraSyncEngine(
  private val localStorage: SyncLocalStorage,
  private val remoteStore: RemoteSyncStore,
  private val maxBatchSize: Int = DEFAULT_MAX_BATCH_SIZE,
) {
  private val executionMutex = Mutex()
  private val flightLock = Any()
  private var inFlightUid: String? = null
  private var inFlightDeferred: CompletableDeferred<Result<SyncSummary>>? = null

  suspend fun synchronize(
    uid: String,
    isActiveUid: () -> Boolean,
  ): Result<SyncSummary> {
    if (uid.isBlank() || !isActiveUid()) {
      return Result.failure(
        IllegalStateException("Debes iniciar sesión con Google antes de sincronizar.")
      )
    }

    var createdDeferred: CompletableDeferred<Result<SyncSummary>>? = null
    val existingFlight: CompletableDeferred<Result<SyncSummary>>? =
      synchronized(flightLock) {
        val current = inFlightDeferred
        if (current != null && !current.isCompleted && inFlightUid == uid) {
          current
        } else {
          val next = CompletableDeferred<Result<SyncSummary>>()
          inFlightUid = uid
          inFlightDeferred = next
          createdDeferred = next
          null
        }
      }

    if (existingFlight != null) {
      return existingFlight.await()
    }

    val ownDeferred = createdDeferred!!
    val result =
      try {
        executeSynchronize(uid, isActiveUid)
      } catch (e: CancellationException) {
        ownDeferred.cancel(e)
        clearFlight(ownDeferred)
        throw e
      }
    ownDeferred.complete(result)
    clearFlight(ownDeferred)
    return result
  }

  private fun clearFlight(deferred: CompletableDeferred<Result<SyncSummary>>) {
    synchronized(flightLock) {
      if (inFlightDeferred === deferred) {
        inFlightDeferred = null
        inFlightUid = null
      }
    }
  }

  private suspend fun executeSynchronize(
    uid: String,
    isActiveUid: () -> Boolean,
  ): Result<SyncSummary> =
    executionMutex.withLock {
      try {
        ensureActiveUid(isActiveUid)

        var downloadedCount = 0
        var uploadedCount = 0

        // 1. Pull remote bookmarks incrementally using persisted server cursor
        val bookmarkCursor = localStorage.getBookmarkCheckpoint(uid)
        remoteStore.pullBookmarkPages(uid, bookmarkCursor) { page ->
          ensureActiveUid(isActiveUid)
          downloadedCount +=
            withContext(NonCancellable) {
              localStorage.applyRemoteBookmarksPage(
                ownerUid = uid,
                items = page.records,
                maxServerCursor = page.maxServerCursor,
              )
            }
        }

        ensureActiveUid(isActiveUid)

        // 2. Pull remote history incrementally using persisted server cursor
        val historyCursor = localStorage.getHistoryCheckpoint(uid)
        remoteStore.pullHistoryPages(uid, historyCursor) { page ->
          ensureActiveUid(isActiveUid)
          downloadedCount +=
            withContext(NonCancellable) {
              localStorage.applyRemoteHistoryPage(
                ownerUid = uid,
                items = page.records,
                maxServerCursor = page.maxServerCursor,
              )
            }
        }

        ensureActiveUid(isActiveUid)

        // 3. Push pending bookmarks belonging strictly to `uid` in safe batch chunks
        val pendingBookmarks =
          localStorage.getPendingBookmarks(uid).filter { it.ownerUid == uid }
        for (chunk in pendingBookmarks.chunked(maxBatchSize)) {
          ensureActiveUid(isActiveUid)
          remoteStore.pushBookmarks(uid, chunk)
          withContext(NonCancellable) {
            localStorage.markBookmarksSynced(uid, chunk)
          }
          uploadedCount += chunk.size
        }

        // 4. Push pending history entries belonging strictly to `uid` in safe batch chunks
        val pendingHistory =
          localStorage.getPendingHistory(uid).filter { it.ownerUid == uid }
        for (chunk in pendingHistory.chunked(maxBatchSize)) {
          ensureActiveUid(isActiveUid)
          remoteStore.pushHistory(uid, chunk)
          withContext(NonCancellable) {
            localStorage.markHistorySynced(uid, chunk)
          }
          uploadedCount += chunk.size
        }

        Result.success(
          SyncSummary(
            uploadedCount = uploadedCount,
            downloadedCount = downloadedCount,
            completedAtMillis = System.currentTimeMillis(),
          )
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  private fun ensureActiveUid(isActiveUid: () -> Boolean) {
    if (!isActiveUid()) {
      throw CancellationException("La sesión activa cambió durante la sincronización.")
    }
  }

  companion object {
    const val DEFAULT_MAX_BATCH_SIZE = 400
  }
}
