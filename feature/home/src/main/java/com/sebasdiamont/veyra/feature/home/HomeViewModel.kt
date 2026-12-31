package com.sebasdiamont.veyra.feature.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sebasdiamont.veyra.core.data.repository.LocalBrowserRepository
import com.sebasdiamont.veyra.core.engine.BrowserEngineConfig
import com.sebasdiamont.veyra.core.engine.BrowserEngineState
import com.sebasdiamont.veyra.core.engine.GeckoRuntimeProvider
import com.sebasdiamont.veyra.core.sync.AlwaysOnlineConnectivityMonitor
import com.sebasdiamont.veyra.core.sync.AuthSessionProvider
import com.sebasdiamont.veyra.core.sync.AuthSessionState
import com.sebasdiamont.veyra.core.sync.CloudSyncGateway
import com.sebasdiamont.veyra.core.sync.ConnectivityMonitor
import com.sebasdiamont.veyra.core.sync.FirebaseIntegrationRequirements
import com.sebasdiamont.veyra.core.sync.SyncStatus
import com.sebasdiamont.veyra.core.sync.activeOwnerUid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PendingUnownedClaim(
  val ownerUid: String,
  val accountLabel: String,
  val unownedBookmarkCount: Int,
  val unownedHistoryCount: Int,
) {
  val totalCount: Int
    get() = unownedBookmarkCount + unownedHistoryCount
}

data class HomeUiState(
  val engineName: String = BrowserEngineConfig.ENGINE_NAME,
  val engineVersion: String = "",
  val engineState: BrowserEngineState = BrowserEngineState.NotInitialized,
  val activeOwnerUid: String? = null,
  val isOwnerDataReady: Boolean = false,
  val bookmarkCount: Int = 0,
  val historyCount: Int = 0,
  val unownedBookmarkCount: Int = 0,
  val unownedHistoryCount: Int = 0,
  val pendingSyncCount: Int = 0,
  val isOnline: Boolean = true,
  val lastSyncedAtMillis: Long? = null,
  val authSessionState: AuthSessionState = AuthSessionState.NotConfigured,
  val syncStatus: SyncStatus = SyncStatus.PendingConfiguration,
  val isAuthBusy: Boolean = false,
  val isClaimBusy: Boolean = false,
  val authErrorMessage: String? = null,
  val authStatusNotice: String? = null,
  val pendingUnownedClaim: PendingUnownedClaim? = null,
  val isUnownedClaimDeclinedForSession: Boolean = false,
  val pendingFirebaseItems: List<String> = FirebaseIntegrationRequirements.pendingItems,
  val appVersionName: String = "",
  val applicationId: String = "",
)

private data class OwnerScopedSnapshot(
  val ownerUid: String?,
  val isReady: Boolean,
  val bookmarkCount: Int,
  val historyCount: Int,
  val pendingSyncCount: Int,
)

private data class AuthInteractionState(
  val isAuthBusy: Boolean,
  val isClaimBusy: Boolean,
  val authErrorMessage: String?,
  val authStatusNotice: String?,
  val declinedClaimUids: Set<String>,
  val lastSyncedAtByUid: Map<String, Long>,
)

class HomeViewModel(
  private val geckoRuntimeProvider: GeckoRuntimeProvider,
  private val localBrowserRepository: LocalBrowserRepository,
  private val authSessionProvider: AuthSessionProvider,
  private val cloudSyncGateway: CloudSyncGateway,
  private val appVersionName: String,
  private val applicationId: String,
  private val connectivityMonitor: ConnectivityMonitor = AlwaysOnlineConnectivityMonitor,
) : ViewModel() {

  private val isAuthBusyFlow = MutableStateFlow(false)
  private val isClaimBusyFlow = MutableStateFlow(false)
  private val authErrorMessageFlow = MutableStateFlow<String?>(null)
  private val authStatusNoticeFlow = MutableStateFlow<String?>(null)
  private val declinedClaimUidsFlow = MutableStateFlow<Set<String>>(emptySet())
  private val lastSyncedAtByUidFlow = MutableStateFlow<Map<String, Long>>(emptyMap())

  init {
    viewModelScope.launch {
      var previousOwnerUid: String? = authSessionProvider.sessionState.value.activeOwnerUid
      authSessionProvider.sessionState
        .map { it.activeOwnerUid }
        .distinctUntilChanged()
        .collect { currentOwnerUid ->
          if (currentOwnerUid != previousOwnerUid) {
            previousOwnerUid?.let { priorUid ->
              declinedClaimUidsFlow.update { it - priorUid }
            }
            authStatusNoticeFlow.value = null
            previousOwnerUid = currentOwnerUid
          }
        }
    }
    viewModelScope.launch {
      cloudSyncGateway.status.collect { status ->
        if (status is SyncStatus.Synced) {
          val activeUid = authSessionProvider.sessionState.value.activeOwnerUid
          if (!activeUid.isNullOrBlank()) {
            lastSyncedAtByUidFlow.update { it + (activeUid to status.lastSyncedAtMillis) }
          }
        }
      }
    }
  }

  private val authInteractionFlow: Flow<AuthInteractionState> =
    combine(
      combine(
        isAuthBusyFlow,
        isClaimBusyFlow,
        authErrorMessageFlow,
        authStatusNoticeFlow,
        declinedClaimUidsFlow,
      ) { isAuthBusy, isClaimBusy, errorMessage, statusNotice, declinedUids ->
        AuthInteractionState(
          isAuthBusy = isAuthBusy,
          isClaimBusy = isClaimBusy,
          authErrorMessage = errorMessage,
          authStatusNotice = statusNotice,
          declinedClaimUids = declinedUids,
          lastSyncedAtByUid = emptyMap(),
        )
      },
      lastSyncedAtByUidFlow,
    ) { base, syncedMap ->
      base.copy(lastSyncedAtByUid = syncedMap)
    }

  @OptIn(ExperimentalCoroutinesApi::class)
  private val ownerScopedSnapshotFlow: Flow<OwnerScopedSnapshot> =
    authSessionProvider.sessionState
      .map { it.activeOwnerUid }
      .distinctUntilChanged()
      .flatMapLatest { ownerUid ->
        combine(
            localBrowserRepository.observeBookmarkCountForOwner(ownerUid),
            localBrowserRepository.observeHistoryCountForOwner(ownerUid),
            localBrowserRepository.observePendingSyncCountForOwner(ownerUid),
          ) { bookmarkCount, historyCount, pendingSyncCount ->
            OwnerScopedSnapshot(
              ownerUid = ownerUid,
              isReady = true,
              bookmarkCount = bookmarkCount,
              historyCount = historyCount,
              pendingSyncCount = pendingSyncCount,
            )
          }
          .onStart {
            // Immediately clear previous account counts while Room loads the new owner's slice.
            emit(
              OwnerScopedSnapshot(
                ownerUid = ownerUid,
                isReady = false,
                bookmarkCount = 0,
                historyCount = 0,
                pendingSyncCount = 0,
              )
            )
          }
      }

  val uiState: StateFlow<HomeUiState> =
    combine(
        geckoRuntimeProvider.state,
        ownerScopedSnapshotFlow,
        localBrowserRepository.unownedBookmarkCount,
        localBrowserRepository.unownedHistoryCount,
        authSessionProvider.sessionState,
        cloudSyncGateway.status,
        authInteractionFlow,
        connectivityMonitor.isOnline,
      ) { values ->
        val engineState = values[0] as BrowserEngineState
        val ownerSnapshot = values[1] as OwnerScopedSnapshot
        val unownedBookmarks = values[2] as Int
        val unownedHistory = values[3] as Int
        val authState = values[4] as AuthSessionState
        val syncStatus = values[5] as SyncStatus
        val interaction = values[6] as AuthInteractionState
        val isOnline = values[7] as Boolean

        val expectedOwnerUid = authState.activeOwnerUid
        val snapshotMatchesOwner = ownerSnapshot.ownerUid == expectedOwnerUid
        val ownerReady = snapshotMatchesOwner && ownerSnapshot.isReady
        val totalUnowned = unownedBookmarks + unownedHistory
        val signedInState = authState as? AuthSessionState.SignedIn
        val isDeclinedForActiveAccount =
          signedInState != null && signedInState.uid in interaction.declinedClaimUids

        val pendingClaim =
          if (signedInState != null && ownerReady && totalUnowned > 0 && !isDeclinedForActiveAccount) {
            PendingUnownedClaim(
              ownerUid = signedInState.uid,
              accountLabel =
                signedInState.email?.takeIf { it.isNotBlank() }
                  ?: signedInState.displayName?.takeIf { it.isNotBlank() }
                  ?: "tu cuenta de Google",
              unownedBookmarkCount = unownedBookmarks,
              unownedHistoryCount = unownedHistory,
            )
          } else {
            null
          }

        HomeUiState(
          engineName = BrowserEngineConfig.ENGINE_NAME,
          engineVersion = geckoRuntimeProvider.engineVersion.substringBefore(".20"),
          engineState = engineState,
          activeOwnerUid = expectedOwnerUid,
          isOwnerDataReady = ownerReady,
          bookmarkCount = if (snapshotMatchesOwner) ownerSnapshot.bookmarkCount else 0,
          historyCount = if (snapshotMatchesOwner) ownerSnapshot.historyCount else 0,
          unownedBookmarkCount = unownedBookmarks,
          unownedHistoryCount = unownedHistory,
          pendingSyncCount = if (snapshotMatchesOwner) ownerSnapshot.pendingSyncCount else 0,
          isOnline = isOnline,
          lastSyncedAtMillis = expectedOwnerUid?.let { interaction.lastSyncedAtByUid[it] },
          authSessionState = authState,
          syncStatus = syncStatus,
          isAuthBusy = interaction.isAuthBusy,
          isClaimBusy = interaction.isClaimBusy,
          authErrorMessage = interaction.authErrorMessage,
          authStatusNotice = interaction.authStatusNotice,
          pendingUnownedClaim = pendingClaim,
          isUnownedClaimDeclinedForSession = isDeclinedForActiveAccount && totalUnowned > 0,
          pendingFirebaseItems = FirebaseIntegrationRequirements.pendingItems,
          appVersionName = appVersionName,
          applicationId = applicationId,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue =
          HomeUiState(
            engineName = BrowserEngineConfig.ENGINE_NAME,
            engineVersion = geckoRuntimeProvider.engineVersion.substringBefore(".20"),
            appVersionName = appVersionName,
            applicationId = applicationId,
          ),
      )

  fun signInWithGoogle(uiContext: Context) {
    if (isAuthBusyFlow.value || isClaimBusyFlow.value) return
    authErrorMessageFlow.value = null
    authStatusNoticeFlow.value = null
    isAuthBusyFlow.value = true
    viewModelScope.launch {
      try {
        authSessionProvider.signInWithGoogle(uiContext).onFailure { error ->
          authErrorMessageFlow.value =
            error.message?.takeIf { it.isNotBlank() }
              ?: "No se pudo iniciar sesión con Google."
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        authErrorMessageFlow.value =
          e.message?.takeIf { it.isNotBlank() } ?: "No se pudo iniciar sesión con Google."
      } finally {
        isAuthBusyFlow.value = false
      }
    }
  }

  fun signOut() {
    if (isAuthBusyFlow.value || isClaimBusyFlow.value) return
    authErrorMessageFlow.value = null
    authStatusNoticeFlow.value = null
    isAuthBusyFlow.value = true
    viewModelScope.launch {
      try {
        authSessionProvider.signOut()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        authErrorMessageFlow.value =
          e.message?.takeIf { it.isNotBlank() } ?: "No se pudo cerrar sesión correctamente."
      } finally {
        isAuthBusyFlow.value = false
      }
    }
  }

  fun confirmClaimUnownedData() {
    if (isClaimBusyFlow.value || isAuthBusyFlow.value) return
    val currentUid = authSessionProvider.sessionState.value.activeOwnerUid ?: return
    authErrorMessageFlow.value = null
    isClaimBusyFlow.value = true
    viewModelScope.launch {
      try {
        val claimedCount = localBrowserRepository.claimUnownedDataForAccount(currentUid)
        declinedClaimUidsFlow.update { it - currentUid }
        authStatusNoticeFlow.value =
          if (claimedCount > 0) {
            "Se incorporaron $claimedCount elementos locales a tu cuenta."
          } else {
            null
          }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        authErrorMessageFlow.value =
          e.message?.takeIf { it.isNotBlank() }
            ?: "No se pudieron incorporar los datos locales."
      } finally {
        isClaimBusyFlow.value = false
      }
    }
  }

  fun declineClaimUnownedData() {
    val currentUid = authSessionProvider.sessionState.value.activeOwnerUid ?: return
    declinedClaimUidsFlow.update { it + currentUid }
  }

  fun reopenClaimPrompt() {
    val currentUid = authSessionProvider.sessionState.value.activeOwnerUid ?: return
    declinedClaimUidsFlow.update { it - currentUid }
  }

  fun dismissAuthError() {
    authErrorMessageFlow.value = null
  }

  fun dismissAuthNotice() {
    authStatusNoticeFlow.value = null
  }

  fun requestSync() {
    if (isAuthBusyFlow.value || isClaimBusyFlow.value) return
    if (cloudSyncGateway.status.value is SyncStatus.Syncing) return
    if (authSessionProvider.sessionState.value.activeOwnerUid == null) return
    viewModelScope.launch {
      cloudSyncGateway.requestSync()
    }
  }

  class Factory(
    private val geckoRuntimeProvider: GeckoRuntimeProvider,
    private val localBrowserRepository: LocalBrowserRepository,
    private val authSessionProvider: AuthSessionProvider,
    private val cloudSyncGateway: CloudSyncGateway,
    private val appVersionName: String,
    private val applicationId: String,
    private val connectivityMonitor: ConnectivityMonitor = AlwaysOnlineConnectivityMonitor,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(HomeViewModel::class.java)) {
        "Unknown ViewModel class: ${modelClass.name}"
      }
      return HomeViewModel(
        geckoRuntimeProvider = geckoRuntimeProvider,
        localBrowserRepository = localBrowserRepository,
        authSessionProvider = authSessionProvider,
        cloudSyncGateway = cloudSyncGateway,
        appVersionName = appVersionName,
        applicationId = applicationId,
        connectivityMonitor = connectivityMonitor,
      ) as T
    }
  }
}
