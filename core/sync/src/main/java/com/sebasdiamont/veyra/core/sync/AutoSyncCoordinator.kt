package com.sebasdiamont.veyra.core.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private data class AutoSyncInputs(
  val foreground: Boolean,
  val online: Boolean,
  val activeUid: String?,
  val pendingCount: Int,
)

private data class SyncEpochKey(
  val uid: String,
  val onlineEpoch: Long,
  val foregroundEpoch: Long,
)

/**
 * Coordinates lifecycle-aware automatic synchronization whenever Veyra is in the foreground,
 * internet connectivity is available, and an authenticated user session is active.
 *
 * Guarantees:
 * - Never depends on a single UI screen remaining open.
 * - Never syncs when signed out (`activeUid == null`) or for unowned (`ownerUid == null`) records.
 * - Prevents duplicate concurrent executions and failure retry loops via epoch tracking + debounce.
 */
class AutoSyncCoordinator(
  private val scope: CoroutineScope,
  private val isForeground: Flow<Boolean>,
  private val connectivityMonitor: ConnectivityMonitor,
  private val authSessionProvider: AuthSessionProvider,
  private val cloudSyncGateway: CloudSyncGateway,
  private val observePendingCount: (String) -> Flow<Int>,
  private val debounceMillis: Long = DEFAULT_DEBOUNCE_MILLIS,
) {
  private var coordinatorJob: Job? = null
  private var scheduledSyncJob: Job? = null

  @OptIn(ExperimentalCoroutinesApi::class)
  fun start() {
    if (coordinatorJob != null) return

    val pendingCountFlow: Flow<Int> =
      authSessionProvider.sessionState
        .map { it.activeOwnerUid }
        .distinctUntilChanged()
        .flatMapLatest { uid ->
          if (uid.isNullOrBlank()) flowOf(0) else observePendingCount(uid)
        }
        .distinctUntilChanged()

    coordinatorJob =
      scope.launch {
        var previousOnline = false
        var previousForeground = false
        var onlineEpoch = 0L
        var foregroundEpoch = 0L
        var lastSyncedEpoch: SyncEpochKey? = null
        var lastAttemptedPending: Pair<SyncEpochKey, Int>? = null

        combine(
            isForeground.distinctUntilChanged(),
            connectivityMonitor.isOnline,
            authSessionProvider.sessionState.map { it.activeOwnerUid }.distinctUntilChanged(),
            pendingCountFlow,
          ) { foreground, online, activeUid, pendingCount ->
            AutoSyncInputs(
              foreground = foreground,
              online = online,
              activeUid = activeUid,
              pendingCount = pendingCount,
            )
          }
          .collect { input ->
            if (input.online && !previousOnline) {
              onlineEpoch++
            }
            if (input.foreground && !previousForeground) {
              foregroundEpoch++
            }
            previousOnline = input.online
            previousForeground = input.foreground

            val uid = input.activeUid
            if (!input.foreground || !input.online || uid.isNullOrBlank()) {
              scheduledSyncJob?.cancel()
              scheduledSyncJob = null
              if (uid.isNullOrBlank()) {
                lastSyncedEpoch = null
                lastAttemptedPending = null
              }
              return@collect
            }

            if (input.pendingCount == 0) {
              lastAttemptedPending = null
            }

            val epochKey =
              SyncEpochKey(
                uid = uid,
                onlineEpoch = onlineEpoch,
                foregroundEpoch = foregroundEpoch,
              )

            val hasNewEpoch = lastSyncedEpoch != epochKey
            val hasNewPendingWork =
              input.pendingCount > 0 && lastAttemptedPending != (epochKey to input.pendingCount)

            if (!hasNewEpoch && !hasNewPendingWork) {
              return@collect
            }

            if (cloudSyncGateway.status.value is SyncStatus.Syncing) {
              return@collect
            }

            val triggerPendingSnapshot = input.pendingCount
            lastSyncedEpoch = epochKey
            if (triggerPendingSnapshot > 0) {
              lastAttemptedPending = epochKey to triggerPendingSnapshot
            }

            scheduledSyncJob?.cancel()
            scheduledSyncJob =
              scope.launch {
                if (debounceMillis > 0L && !hasNewEpoch) {
                  delay(debounceMillis)
                }
                if (
                  authSessionProvider.sessionState.value.activeOwnerUid == uid &&
                    connectivityMonitor.isOnline.value
                ) {
                  cloudSyncGateway.requestSync()
                }
              }
          }
      }
  }

  fun stop() {
    scheduledSyncJob?.cancel()
    scheduledSyncJob = null
    coordinatorJob?.cancel()
    coordinatorJob = null
  }

  companion object {
    const val DEFAULT_DEBOUNCE_MILLIS = 600L
  }
}
