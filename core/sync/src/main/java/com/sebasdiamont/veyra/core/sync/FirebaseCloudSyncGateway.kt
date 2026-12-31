package com.sebasdiamont.veyra.core.sync

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.annotation.Keep
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.sebasdiamont.veyra.core.data.repository.SyncLocalStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "VeyraFirebaseSync"
private const val USERS_COLLECTION = "users"
private const val DEFAULT_DATABASE_ID = "(default)"

/**
 * Firestore user profile document stored at `users/{uid}`.
 * Uses `@DocumentId`, defaults on all fields, nullable `@ServerTimestamp`, and zero client clock
 * writes.
 */
@Keep
@IgnoreExtraProperties
data class VeyraUserProfile(
  @DocumentId val id: String = "",
  val displayName: String? = null,
  val email: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

/**
 * Real Firebase Authentication + Cloud Firestore adapter wired to the project configured in
 * `app/google-services.json` (`veyra-browser-kuro`).
 *
 * Uses Google Sign-In exclusively via Jetpack Credential Manager (no anonymous or email/password
 * auth). [UnconfiguredCloudSyncGateway] remains preserved as a safe fallback until OAuth and full
 * sync flows are verified end-to-end.
 */
class FirebaseCloudSyncGateway(
  context: Context,
  firebaseApp: FirebaseApp,
  syncLocalStorage: SyncLocalStorage,
  private val defaultWebClientId: String = "",
  private val connectivityMonitor: ConnectivityMonitor = AlwaysOnlineConnectivityMonitor,
  databaseId: String = DEFAULT_DATABASE_ID,
) : AuthSessionProvider, CloudSyncGateway {

  private val appContext: Context = context.applicationContext
  private val auth: FirebaseAuth = FirebaseAuth.getInstance(firebaseApp)
  private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(firebaseApp, databaseId)
  private val syncEngine =
    VeyraSyncEngine(
      localStorage = syncLocalStorage,
      remoteStore = FirestoreRemoteSyncStore(firestore),
    )
  private val gatewayScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  private val _sessionState = MutableStateFlow(auth.currentUser.toSessionState())
  override val sessionState: StateFlow<AuthSessionState> = _sessionState.asStateFlow()

  private val _status =
    MutableStateFlow<SyncStatus>(
      if (auth.currentUser != null && !connectivityMonitor.isOnline.value) {
        SyncStatus.Offline
      } else {
        SyncStatus.Idle
      }
    )
  override val status: StateFlow<SyncStatus> = _status.asStateFlow()

  private val authStateListener =
    FirebaseAuth.AuthStateListener { firebaseAuth ->
      val next = firebaseAuth.currentUser.toSessionState()
      val previousUid = _sessionState.value.activeOwnerUid
      _sessionState.value = next
      if (next is AuthSessionState.SignedOut) {
        _status.value = SyncStatus.Idle
      } else if (next is AuthSessionState.SignedIn && next.uid != previousUid) {
        _status.value =
          if (connectivityMonitor.isOnline.value) SyncStatus.Idle else SyncStatus.Offline
      }
    }

  init {
    auth.addAuthStateListener(authStateListener)
    gatewayScope.launch {
      connectivityMonitor.isOnline.collect { online ->
        if (!online) {
          if (auth.currentUser != null) {
            _status.value = SyncStatus.Offline
          }
        } else if (_status.value is SyncStatus.Offline) {
          _status.value = SyncStatus.Idle
        }
      }
    }
    Log.i(
      TAG,
      "Firebase conectado al proyecto=${firebaseApp.options.projectId}, databaseId=$databaseId",
    )
  }

  /**
   * Executes real bidirectional synchronization for the signed-in user's bookmarks and history
   * under `users/{uid}` without ever touching other accounts or unowned local records.
   */
  override suspend fun requestSync(): Result<Unit> {
    val currentUser = auth.currentUser
    val uid = currentUser?.uid
    if (uid.isNullOrBlank()) {
      val message = "Debes iniciar sesión con Google antes de sincronizar."
      _status.value = SyncStatus.Error(message = message, code = "UNAUTHENTICATED")
      return Result.failure(IllegalStateException(message))
    }

    if (!connectivityMonitor.isOnline.value) {
      val message = "Sin conexión a internet. Tus cambios permanecen guardados localmente."
      _status.value = SyncStatus.Offline
      return Result.failure(IllegalStateException(message))
    }

    val userRootPath = "$USERS_COLLECTION/$uid"
    _status.value = SyncStatus.Syncing
    return try {
      val syncResult =
        coroutineScope {
          var syncJob: Job? = null
          val connectivityWatcher =
            launch {
              connectivityMonitor.isOnline.first { !it }
              syncJob?.cancel(CancellationException("Conexión perdida durante la sincronización."))
            }
          val authWatcher =
            launch {
              sessionState.first { it.activeOwnerUid != uid }
              syncJob?.cancel(CancellationException("Cuenta cambiada durante la sincronización."))
            }
          try {
            var captured: Result<SyncSummary>? = null
            syncJob =
              launch {
                captured = syncEngine.synchronize(uid) { auth.currentUser?.uid == uid }
              }
            syncJob.join()
            captured
              ?: Result.failure(
                IllegalStateException("La sincronización se interrumpió antes de completarse.")
              )
          } finally {
            connectivityWatcher.cancel()
            authWatcher.cancel()
          }
        }

      syncResult.fold(
        onSuccess = { summary ->
          if (auth.currentUser?.uid == uid) {
            _status.value =
              SyncStatus.Synced(
                lastSyncedAtMillis = summary.completedAtMillis,
                uploadedCount = summary.uploadedCount,
                downloadedCount = summary.downloadedCount,
              )
          }
          Result.success(Unit)
        },
        onFailure = { error ->
          val firestoreError = unwrapFirestoreException(error)
          val resolvedError = firestoreError ?: error
          logFirestoreError(resolvedError, operationType = "sync", path = userRootPath)
          _status.value =
            if (!connectivityMonitor.isOnline.value && auth.currentUser?.uid == uid) {
              SyncStatus.Offline
            } else {
              toSyncErrorStatus(resolvedError)
            }
          Result.failure(resolvedError)
        },
      )
    } catch (e: CancellationException) {
      val firestoreError = unwrapFirestoreException(e)
      if (firestoreError != null) {
        logFirestoreError(firestoreError, operationType = "sync", path = userRootPath)
        _status.value =
          if (!connectivityMonitor.isOnline.value && auth.currentUser?.uid == uid) {
            SyncStatus.Offline
          } else {
            toSyncErrorStatus(firestoreError)
          }
        return Result.failure(firestoreError)
      }
      if (!connectivityMonitor.isOnline.value && auth.currentUser?.uid == uid) {
        _status.value = SyncStatus.Offline
        return Result.failure(IllegalStateException("Conexión perdida durante la sincronización."))
      }
      if (auth.currentUser?.uid != uid) {
        _status.value =
          if (auth.currentUser != null && !connectivityMonitor.isOnline.value) {
            SyncStatus.Offline
          } else {
            SyncStatus.Idle
          }
        return Result.failure(IllegalStateException("La sesión activa cambió durante la sincronización."))
      }
      _status.value = SyncStatus.Idle
      throw e
    }
  }

  /**
   * Interactive Google Sign-In via Jetpack Credential Manager using the configured
   * `R.string.default_web_client_id`.
   */
  override suspend fun signInWithGoogle(uiContext: Context): Result<AuthSessionState.SignedIn> =
    signInWithGoogle(uiContext = uiContext, serverClientId = defaultWebClientId)

  /**
   * Interactive Google Sign-In via Jetpack Credential Manager. Uses `R.string.default_web_client_id`
   * injected via [defaultWebClientId] unless explicitly overridden.
   */
  suspend fun signInWithGoogle(
    uiContext: Context,
    serverClientId: String,
  ): Result<AuthSessionState.SignedIn> {
    if (serverClientId.isBlank()) {
      return Result.failure(
        IllegalStateException(
          "Falta default_web_client_id en google-services.json (configura SHA-1/SHA-256 y Google Sign-In en Firebase)."
        )
      )
    }

    val activity =
      uiContext.findActivity()
        ?: return Result.failure(
          IllegalStateException("No se encontró una Activity válida para Google Sign-In.")
        )

    return try {
      Log.i(TAG, "Iniciando flujo de Google Sign-In mediante Credential Manager.")
      val credentialManager = CredentialManager.create(activity)
      val option = GetSignInWithGoogleOption.Builder(serverClientId).build()
      val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
      val result = credentialManager.getCredential(activity, request)
      val credential = result.credential
      if (
        credential is CustomCredential &&
          credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
      ) {
        val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        if (googleIdToken.isBlank()) {
          Log.e(TAG, "GoogleIdTokenCredential devolvió un idToken vacío.")
          return Result.failure(
            IllegalStateException("Google no devolvió un token de identidad válido.")
          )
        }
        Log.i(TAG, "ID token obtenido desde Credential Manager; intercambiando con Firebase Auth.")
        val firebaseCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
        val authResult = auth.signInWithCredential(firebaseCredential).awaitTaskResult()
        val user =
          authResult.user
            ?: return Result.failure(
              IllegalStateException("Firebase Auth no devolvió un usuario tras iniciar sesión.")
            )
        val signedIn =
          AuthSessionState.SignedIn(
            uid = user.uid,
            displayName = user.displayName,
            email = user.email,
          )
        _sessionState.value = signedIn
        _status.value =
          if (connectivityMonitor.isOnline.value) SyncStatus.Idle else SyncStatus.Offline
        Log.i(TAG, "Sesión iniciada correctamente en Firebase Auth.")
        Result.success(signedIn)
      } else {
        Log.w(TAG, "Tipo de credencial inesperado recibido: ${credential.type}")
        Result.failure(
          IllegalStateException("Credencial recibida incompatible con Google Sign-In.")
        )
      }
    } catch (e: GetCredentialCancellationException) {
      Result.failure(classifyCredentialCancellation(e))
    } catch (e: NoCredentialException) {
      Log.w(
        TAG,
        "NoCredentialException en Credential Manager (type=${e.type}, detail=${e.errorMessage ?: e.message}).",
        e,
      )
      Result.failure(
        IllegalStateException(
          "No hay una cuenta de Google disponible en este dispositivo para iniciar sesión.",
          e,
        )
      )
    } catch (e: GetCredentialProviderConfigurationException) {
      Log.e(
        TAG,
        "GetCredentialProviderConfigurationException (type=${e.type}, detail=${e.errorMessage ?: e.message}).",
        e,
      )
      Result.failure(
        IllegalStateException(
          "Google Sign-In requiere Servicios de Google Play actualizados en este dispositivo.",
          e,
        )
      )
    } catch (e: GetCredentialUnsupportedException) {
      Log.e(
        TAG,
        "GetCredentialUnsupportedException (type=${e.type}, detail=${e.errorMessage ?: e.message}).",
        e,
      )
      Result.failure(
        IllegalStateException(
          "Este dispositivo no es compatible con Credential Manager para Google Sign-In.",
          e,
        )
      )
    } catch (e: GetCredentialException) {
      val detail = e.errorMessage?.toString()?.takeIf { it.isNotBlank() }
        ?: e.message?.takeIf { it.isNotBlank() }
      Log.e(TAG, "Error de Credential Manager (type=${e.type}, detail=$detail).", e)
      Result.failure(
        IllegalStateException(
          detail ?: "No se pudo obtener la credencial de Google.",
          e,
        )
      )
    } catch (e: FirebaseAuthException) {
      Log.e(TAG, "Error de FirebaseAuth durante Google Sign-In (${e.errorCode}).", e)
      Result.failure(
        IllegalStateException(
          "Error de autenticación en Firebase (${e.errorCode}): ${e.localizedMessage ?: "inténtalo de nuevo."}",
          e,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Error en Google Sign-In con Firebase Auth (${e.javaClass.simpleName}).", e)
      Result.failure(
        IllegalStateException(
          e.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "Error inesperado al iniciar sesión con Google.",
          e,
        )
      )
    }
  }

  /** Signs out cleanly from both Credential Manager and FirebaseAuth. */
  override suspend fun signOut() {
    withContext(NonCancellable) {
      try {
        CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
      } catch (e: Exception) {
        Log.w(TAG, "No se pudo limpiar el estado de Credential Manager al cerrar sesión", e)
      } finally {
        auth.signOut()
        _sessionState.value = AuthSessionState.SignedOut
        _status.value = SyncStatus.Idle
      }
    }
  }

  /** Releases listeners and internal gateway coroutines. */
  fun release() {
    auth.removeAuthStateListener(authStateListener)
    gatewayScope.cancel()
  }

  private fun logFirestoreError(
    exception: Throwable,
    operationType: String,
    path: String,
  ) {
    val rootError =
      generateSequence(exception) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull() ?: exception
    val currentUser = auth.currentUser
    val providerInfoList =
      currentUser?.providerData?.map { provider ->
        JSONObject().apply {
          put("providerId", provider.providerId)
          put("email", provider.email)
        }
      } ?: emptyList()

    val authInfoJson =
      JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
      }

    val errorInfoJson =
      JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        if (rootError is FirebaseFirestoreException) {
          put("code", rootError.code.name)
        }
        put("operationType", operationType)
        put("path", path)
        put("authInfo", authInfoJson)
      }

    Log.e(TAG, "Firestore Error: $errorInfoJson", rootError)
  }

  companion object {
    /**
     * Resolves an initialized [FirebaseApp] from `google-services.json`, returning `null` if no
     * valid Firebase configuration is present in the APK.
     */
    fun resolveFirebaseAppOrNull(context: Context): FirebaseApp? {
      val appContext = context.applicationContext
      return FirebaseApp.getApps(appContext).firstOrNull()
        ?: runCatching { FirebaseApp.initializeApp(appContext) }.getOrNull()
    }

    /**
     * Classifies [GetCredentialCancellationException] without treating every Play Services status
     * code 16 as a signing mismatch, preserving genuine user cancellations and exposing sanitized
     * technical diagnostics (no tokens, emails, or account IDs).
     */
    fun classifyCredentialCancellation(e: GetCredentialCancellationException): IllegalStateException {
      val rawDetail =
        e.errorMessage?.toString()?.trim()?.takeIf { it.isNotBlank() }
          ?: e.message?.trim()?.takeIf { it.isNotBlank() }
      val safeDetail = sanitizeCredentialDetail(rawDetail)
      val normalized = safeDetail?.lowercase().orEmpty()

      val looksLikeOAuthConfigError =
        normalized.contains("28444") ||
          normalized.contains("developer console") ||
          normalized.contains("not whitelisted") ||
          normalized.contains("caller not") ||
          normalized.contains("12500") ||
          normalized.contains("sign_in_failed") ||
          normalized.contains("not authorized") ||
          SHA_TOKEN_REGEX.containsMatchIn(normalized) ||
          PLAY_DEVELOPER_ERROR_REGEX.containsMatchIn(normalized)

      if (looksLikeOAuthConfigError) {
        Log.e(
          TAG,
          "Google Sign-In rechazado por configuración OAuth/Play Services (type=${e.type}, detail=$safeDetail).",
          e,
        )
        return IllegalStateException(
          "Error de configuración de Google Sign-In: verifica la firma del APK (SHA-1/SHA-256) y el cliente OAuth en Firebase. ($safeDetail)",
          e,
        )
      }

      val looksLikeTemporaryCooldown =
        normalized.contains("temporarily blocked") ||
          normalized.contains("too many canceled") ||
          normalized.contains("too many cancelled") ||
          normalized.contains("cooldown")

      if (looksLikeTemporaryCooldown) {
        Log.w(
          TAG,
          "Google Sign-In bloqueado temporalmente por Play Services (type=${e.type}, detail=$safeDetail).",
          e,
        )
        return IllegalStateException(
          "Google Play Services bloqueó temporalmente el selector tras intentos cancelados recientes. Espera unos minutos e inténtalo de nuevo. ($safeDetail)",
          e,
        )
      }

      val looksLikeAccountReauth =
        normalized.contains("reauth failed") || normalized.contains("account reauth")

      if (looksLikeAccountReauth) {
        Log.w(
          TAG,
          "La cuenta de Google requiere reautenticación en el dispositivo (type=${e.type}, detail=$safeDetail).",
          e,
        )
        return IllegalStateException(
          "La cuenta de Google seleccionada requiere volver a autenticarse en este dispositivo antes de continuar. ($safeDetail)",
          e,
        )
      }

      val looksLikeUserCancellation =
        safeDetail == null ||
          normalized.contains("cancelled by the user") ||
          normalized.contains("canceled by the user") ||
          normalized.contains("user canceled") ||
          normalized.contains("user cancelled") ||
          normalized == "cancelled" ||
          normalized == "canceled" ||
          normalized == "16:" ||
          normalized == "16: cancelled" ||
          normalized == "16: canceled"

      if (looksLikeUserCancellation) {
        Log.w(
          TAG,
          "Inicio de sesión con Google cancelado por el usuario (type=${e.type}, detail=${safeDetail ?: "sin detalle"}).",
          e,
        )
        return IllegalStateException("Se canceló el inicio de sesión con Google.", e)
      }

      Log.w(
        TAG,
        "Credential Manager detuvo el inicio de sesión (type=${e.type}, detail=$safeDetail).",
        e,
      )
      return IllegalStateException(
        "Google Play Services detuvo el inicio de sesión ($safeDetail).",
        e,
      )
    }

    fun sanitizeCredentialDetail(detail: String?): String? {
      if (detail.isNullOrBlank()) return null
      val redacted =
        detail
          .replace(JWT_TOKEN_REGEX, "[token]")
          .replace(EMAIL_REGEX, "[correo]")
          .replace(LONG_OPAQUE_ID_REGEX, "[id]")
          .replace(WHITESPACE_REGEX, " ")
          .trim()
      if (redacted.isBlank()) return null
      return if (redacted.length > 160) "${redacted.take(157)}..." else redacted
    }

    private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val JWT_TOKEN_REGEX = Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9._-]+")
    private val LONG_OPAQUE_ID_REGEX = Regex("\\b[A-Za-z0-9_-]{28,}\\b")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val SHA_TOKEN_REGEX = Regex("\\bsha(?:-?(?:1|256))?\\b")
    private val PLAY_DEVELOPER_ERROR_REGEX = Regex("(^|\\s|\\[)10(\\]|:)")
  }
}

private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
  generateSequence<Throwable>(error) { it.cause }
    .filterIsInstance<FirebaseFirestoreException>()
    .firstOrNull()

private fun toSyncErrorStatus(error: Throwable): SyncStatus.Error {
  val firestoreError = unwrapFirestoreException(error)
  if (firestoreError != null) {
    val message =
      when (firestoreError.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
          "Sin permisos en Cloud Firestore para esta cuenta. Revisa las reglas de seguridad."
        FirebaseFirestoreException.Code.UNAUTHENTICATED ->
          "Tu sesión expiró. Vuelve a iniciar sesión con Google para sincronizar."
        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
          "Sin conexión con Cloud Firestore. Tus datos siguen guardados localmente."
        FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
          "Se alcanzó el límite temporal de sincronización. Inténtalo más tarde."
        else ->
          firestoreError.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "Error al sincronizar con Cloud Firestore."
      }
    return SyncStatus.Error(message = message, code = firestoreError.code.name)
  }

  return SyncStatus.Error(
    message =
      error.localizedMessage?.takeIf { it.isNotBlank() }
        ?: "No se pudo completar la sincronización con Cloud Firestore."
  )
}

private fun FirebaseUser?.toSessionState(): AuthSessionState =
  if (this == null) {
    AuthSessionState.SignedOut
  } else {
    AuthSessionState.SignedIn(uid = uid, displayName = displayName, email = email)
  }

private tailrec fun Context?.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }
