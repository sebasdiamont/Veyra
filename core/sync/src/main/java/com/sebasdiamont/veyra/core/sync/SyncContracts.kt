package com.sebasdiamont.veyra.core.sync

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Real authentication session state. Defaults to [NotConfigured] until a real Firebase project and
 * Google Sign-In via Jetpack Credential Manager are provisioned.
 */
sealed interface AuthSessionState {
  data object NotConfigured : AuthSessionState

  data object SignedOut : AuthSessionState

  data class SignedIn(
    val uid: String,
    val displayName: String?,
    val email: String?,
  ) : AuthSessionState
}

/** Resolves the active local Room owner UID, or `null` when browsing without an account. */
val AuthSessionState.activeOwnerUid: String?
  get() = (this as? AuthSessionState.SignedIn)?.uid?.takeIf { it.isNotBlank() }

/** Explicit synchronization state with no simulated cloud success responses. */
sealed interface SyncStatus {
  data object PendingConfiguration : SyncStatus

  data object Idle : SyncStatus

  data object Syncing : SyncStatus

  data object Offline : SyncStatus

  data class Synced(
    val lastSyncedAtMillis: Long,
    val uploadedCount: Int = 0,
    val downloadedCount: Int = 0,
  ) : SyncStatus

  data class Error(
    val message: String,
    val code: String? = null,
  ) : SyncStatus
}

/** Contract to be implemented by the real Firebase Auth + Credential Manager adapter. */
interface AuthSessionProvider {
  val sessionState: StateFlow<AuthSessionState>

  suspend fun signInWithGoogle(uiContext: Context): Result<AuthSessionState.SignedIn>

  suspend fun signOut()
}

/** Contract to be implemented by the real Cloud Firestore sync adapter once configured. */
interface CloudSyncGateway {
  val status: StateFlow<SyncStatus>

  suspend fun requestSync(): Result<Unit>
}

/**
 * Honest unconfigured default used while Firebase credentials (`google-services.json`, SHA-1,
 * SHA-256) are not yet provisioned. Never fakes authentication or cloud synchronization.
 */
class UnconfiguredCloudSyncGateway : AuthSessionProvider, CloudSyncGateway {
  private val _sessionState = MutableStateFlow<AuthSessionState>(AuthSessionState.NotConfigured)
  override val sessionState: StateFlow<AuthSessionState> = _sessionState.asStateFlow()

  private val _status = MutableStateFlow<SyncStatus>(SyncStatus.PendingConfiguration)
  override val status: StateFlow<SyncStatus> = _status.asStateFlow()

  override suspend fun signInWithGoogle(uiContext: Context): Result<AuthSessionState.SignedIn> =
    Result.failure(
      IllegalStateException("Firebase Authentication aún no está configurado.")
    )

  override suspend fun signOut() {
    _sessionState.value = AuthSessionState.NotConfigured
    _status.value = SyncStatus.PendingConfiguration
  }

  override suspend fun requestSync(): Result<Unit> =
    Result.failure(
      IllegalStateException(
        "Firebase Authentication y Cloud Firestore aún no están configurados."
      )
    )
}

/** Checklist metadata describing what is required to activate real Firebase integration. */
object FirebaseIntegrationRequirements {
  const val AUTH_METHOD: String = "Google Sign-In (Jetpack Credential Manager)"
  const val DATABASE_PRODUCT: String = "Cloud Firestore"
  val pendingItems: List<String> = emptyList()
}
