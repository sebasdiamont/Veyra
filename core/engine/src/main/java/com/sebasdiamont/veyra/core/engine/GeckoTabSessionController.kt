package com.sebasdiamont.veyra.core.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.ContentDelegate
import org.mozilla.geckoview.GeckoSession.NavigationDelegate
import org.mozilla.geckoview.GeckoSession.NavigationDelegate.LoadRequest
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoSession.ProgressDelegate
import org.mozilla.geckoview.GeckoSession.ProgressDelegate.SecurityInformation
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.WebRequestError

/**
 * Manages a single real Mozilla [GeckoSession] bound to the shared [GeckoRuntimeProvider].
 *
 * Compatible with `org.mozilla.geckoview:geckoview:162.0.20261214154921`. Never uses Android
 * WebView. Delegates are cleared on close/termination to avoid retaining references.
 */
class GeckoTabSessionController(
  override val id: BrowserTabId,
  private val runtimeProvider: GeckoRuntimeProvider,
  initialUrl: String = "",
  createdAtMillis: Long = System.currentTimeMillis(),
  private val sessionSettings: GeckoSessionSettings = GeckoSessionSettings(),
  private val onStateChanged: (BrowserTabState) -> Unit = {},
  private val onNewTabRequested: ((String) -> GeckoSession?)? = null,
  private val onCloseRequested: ((BrowserTabId) -> Unit)? = null,
) : TabSessionHandle {

  private val _state =
    MutableStateFlow(
      BrowserTabState(
        id = id,
        url = initialUrl.trim(),
        createdAtMillis = createdAtMillis,
        lastActiveAtMillis = createdAtMillis,
      )
    )
  override val state: StateFlow<BrowserTabState> = _state.asStateFlow()

  private var session: GeckoSession? = null
  private var closed: Boolean = false

  private val navigationDelegate =
    object : NavigationDelegate {
      override fun onLocationChange(
        session: GeckoSession,
        url: String?,
        perms: MutableList<ContentPermission>,
        hasUserGesture: Boolean,
      ) {
        if (closed) return
        val nextUrl = url?.trim().orEmpty()
        updateState { current ->
          val shouldClearError =
            current.error != null &&
              nextUrl.isNotEmpty() &&
              nextUrl != current.error.uri &&
              nextUrl != UrlInputParser.ABOUT_BLANK
          current.copy(
            url = nextUrl.ifEmpty { current.url },
            error = if (shouldClearError) null else current.error,
          )
        }
      }

      override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
        if (closed) return
        updateState { it.copy(canGoBack = canGoBack) }
      }

      override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
        if (closed) return
        updateState { it.copy(canGoForward = canGoForward) }
      }

      override fun onLoadRequest(
        session: GeckoSession,
        request: LoadRequest,
      ): GeckoResult<AllowOrDeny> {
        if (closed) return GeckoResult.deny()
        return if (UrlInputParser.isAllowedNavigationUri(request.uri)) {
          GeckoResult.allow()
        } else {
          updateState {
            it.copy(
              isLoading = false,
              error =
                BrowserLoadError(
                  category = BrowserErrorCategory.URI,
                  uri = request.uri,
                  message = "Navegación bloqueada: esquema no admitido por seguridad.",
                ),
            )
          }
          GeckoResult.deny()
        }
      }

      override fun onNewSession(
        session: GeckoSession,
        uri: String,
      ): GeckoResult<GeckoSession>? {
        if (closed || !UrlInputParser.isAllowedNavigationUri(uri)) return null
        val created = onNewTabRequested?.invoke(uri) ?: return null
        return GeckoResult.fromValue(created)
      }

      override fun onLoadError(
        session: GeckoSession,
        uri: String?,
        error: WebRequestError,
      ): GeckoResult<String>? {
        if (closed) return null
        val mapped = error.toBrowserLoadError(uri)
        updateState {
          it.copy(
            isLoading = false,
            error = mapped,
          )
        }
        // Return null so the UI layer can display a native Veyra error screen.
        return null
      }
    }

  private val progressDelegate =
    object : ProgressDelegate {
      override fun onPageStart(session: GeckoSession, url: String) {
        if (closed) return
        updateState { current ->
          current.copy(
            url = url.trim().ifEmpty { current.url },
            isLoading = true,
            progress = current.progress.coerceAtLeast(5).coerceAtMost(95),
            error = null,
          )
        }
      }

      override fun onProgressChange(session: GeckoSession, progress: Int) {
        if (closed) return
        updateState { it.copy(progress = progress.coerceIn(0, 100)) }
      }

      override fun onPageStop(session: GeckoSession, success: Boolean) {
        if (closed) return
        updateState { current ->
          current.copy(
            isLoading = false,
            progress = if (success) 100 else current.progress,
          )
        }
      }

      override fun onSecurityChange(
        session: GeckoSession,
        securityInfo: SecurityInformation,
      ) {
        if (closed) return
        updateState { it.copy(security = securityInfo.toBrowserSecurityState()) }
      }
    }

  private val contentDelegate =
    object : ContentDelegate {
      override fun onTitleChange(session: GeckoSession, title: String?) {
        if (closed) return
        updateState { it.copy(title = title?.trim().orEmpty()) }
      }

      override fun onCloseRequest(session: GeckoSession) {
        if (closed) return
        onCloseRequested?.invoke(id)
      }

      override fun onCrash(session: GeckoSession) {
        handleSessionTerminated(
          message = "El proceso de esta pestaña dejó de responder.",
        )
      }

      override fun onKill(session: GeckoSession) {
        handleSessionTerminated(
          message = "El sistema cerró esta pestaña para liberar memoria.",
        )
      }
    }

  override fun open() {
    if (closed) return
    val currentSession = session ?: createGeckoSession().also { session = it }
    if (currentSession.isOpen) {
      updateState { it.copy(isSessionOpen = true) }
      return
    }
    try {
      val runtime = runtimeProvider.getOrCreateRuntime()
      currentSession.open(runtime)
      updateState { it.copy(isSessionOpen = true, error = null) }
    } catch (t: Throwable) {
      updateState {
        it.copy(
          isSessionOpen = false,
          isLoading = false,
          error =
            BrowserLoadError(
              category = BrowserErrorCategory.SESSION_TERMINATED,
              uri = it.url.ifBlank { null },
              message = t.message?.takeIf { msg -> msg.isNotBlank() }
                ?: "No se pudo iniciar la sesión de GeckoView.",
              isSessionTerminated = true,
            ),
        )
      }
    }
  }

  override fun loadUri(uri: String) {
    if (closed) return
    val trimmed = uri.trim()
    if (!UrlInputParser.isAllowedNavigationUri(trimmed)) {
      updateState {
        it.copy(
          isLoading = false,
          error =
            BrowserLoadError(
              category = BrowserErrorCategory.URI,
              uri = trimmed,
              message = "La dirección solicitada utiliza un esquema no admitido.",
            ),
        )
      }
      return
    }

    open()
    val activeSession = session ?: return
    if (!activeSession.isOpen) return

    updateState {
      it.copy(
        url = trimmed,
        isLoading = true,
        progress = 5,
        error = null,
      )
    }
    activeSession.loadUri(trimmed)
  }

  override fun goBack() {
    if (closed) return
    val activeSession = session ?: return
    if (activeSession.isOpen && _state.value.canGoBack) {
      activeSession.goBack()
    }
  }

  override fun goForward() {
    if (closed) return
    val activeSession = session ?: return
    if (activeSession.isOpen && _state.value.canGoForward) {
      activeSession.goForward()
    }
  }

  override fun reload() {
    if (closed) return
    val activeSession = session
    if (activeSession == null || !activeSession.isOpen) {
      val lastUrl = _state.value.url
      if (lastUrl.isNotBlank()) {
        loadUri(lastUrl)
      }
      return
    }
    updateState { it.copy(error = null, isLoading = true, progress = 5) }
    activeSession.reload()
  }

  override fun stop() {
    if (closed) return
    val activeSession = session ?: return
    if (activeSession.isOpen) {
      activeSession.stop()
    }
    updateState { it.copy(isLoading = false) }
  }

  override fun close() {
    if (closed) return
    closed = true
    disposeCurrentSession()
    updateState {
      it.copy(
        isSessionOpen = false,
        isLoading = false,
        canGoBack = false,
        canGoForward = false,
      )
    }
  }

  override fun markActive(timestampMillis: Long) {
    if (closed) return
    updateState { it.copy(lastActiveAtMillis = timestampMillis) }
  }

  override fun asGeckoSessionOrNull(): GeckoSession? = if (closed) null else session

  private fun createGeckoSession(): GeckoSession =
    GeckoSession(sessionSettings).apply {
      setNavigationDelegate(navigationDelegate)
      setProgressDelegate(progressDelegate)
      setContentDelegate(contentDelegate)
    }

  private fun handleSessionTerminated(message: String) {
    if (closed) return
    disposeCurrentSession()
    updateState { current ->
      current.copy(
        isSessionOpen = false,
        isLoading = false,
        progress = 0,
        error =
          BrowserLoadError(
            category = BrowserErrorCategory.SESSION_TERMINATED,
            uri = current.url.ifBlank { null },
            message = message,
            isSessionTerminated = true,
          ),
      )
    }
  }

  private fun disposeCurrentSession() {
    val activeSession = session ?: return
    session = null
    activeSession.navigationDelegate = null
    activeSession.progressDelegate = null
    activeSession.contentDelegate = null
    if (activeSession.isOpen) {
      activeSession.close()
    }
  }

  private inline fun updateState(transform: (BrowserTabState) -> BrowserTabState) {
    var updated: BrowserTabState? = null
    _state.update { current ->
      transform(current).also { updated = it }
    }
    updated?.let(onStateChanged)
  }
}

private fun SecurityInformation.toBrowserSecurityState(): BrowserSecurityState {
  val status =
    when {
      isException -> BrowserSecurityStatus.SECURITY_EXCEPTION
      mixedModeActive == SecurityInformation.CONTENT_LOADED ||
        mixedModePassive == SecurityInformation.CONTENT_LOADED -> BrowserSecurityStatus.MIXED_CONTENT
      isSecure &&
        (securityMode == SecurityInformation.SECURITY_MODE_IDENTIFIED ||
          securityMode == SecurityInformation.SECURITY_MODE_VERIFIED) -> BrowserSecurityStatus.SECURE
      !isSecure && securityMode != SecurityInformation.SECURITY_MODE_UNKNOWN ->
        BrowserSecurityStatus.INSECURE
      else -> BrowserSecurityStatus.UNKNOWN
    }
  return BrowserSecurityState(
    status = status,
    host = host.takeIf { it.isNotBlank() },
    origin = origin?.takeIf { it.isNotBlank() },
    isException = isException,
  )
}

private fun WebRequestError.toBrowserLoadError(uri: String?): BrowserLoadError {
  val mappedCategory =
    when (category) {
      WebRequestError.ERROR_CATEGORY_NETWORK -> BrowserErrorCategory.NETWORK
      WebRequestError.ERROR_CATEGORY_SECURITY -> BrowserErrorCategory.SECURITY
      WebRequestError.ERROR_CATEGORY_CONTENT -> BrowserErrorCategory.CONTENT
      WebRequestError.ERROR_CATEGORY_URI -> BrowserErrorCategory.URI
      WebRequestError.ERROR_CATEGORY_PROXY -> BrowserErrorCategory.PROXY
      WebRequestError.ERROR_CATEGORY_SAFEBROWSING -> BrowserErrorCategory.SAFE_BROWSING
      else -> BrowserErrorCategory.UNKNOWN
    }

  val message =
    when (code) {
      WebRequestError.ERROR_OFFLINE -> "No hay conexión a internet."
      WebRequestError.ERROR_UNKNOWN_HOST -> "No se encontró el servidor indicado."
      WebRequestError.ERROR_NET_TIMEOUT -> "La conexión tardó demasiado en responder."
      WebRequestError.ERROR_CONNECTION_REFUSED -> "El servidor rechazó la conexión."
      WebRequestError.ERROR_NET_INTERRUPT,
      WebRequestError.ERROR_NET_RESET -> "Se interrumpió la conexión mientras cargaba la página."
      WebRequestError.ERROR_REDIRECT_LOOP -> "La página generó demasiadas redirecciones."
      WebRequestError.ERROR_SECURITY_SSL,
      WebRequestError.ERROR_SECURITY_BAD_CERT,
      WebRequestError.ERROR_BAD_HSTS_CERT -> "No se pudo verificar una conexión segura (SSL/TLS)."
      WebRequestError.ERROR_HTTPS_ONLY -> "Esta página no está disponible mediante HTTPS seguro."
      WebRequestError.ERROR_MALFORMED_URI -> "La dirección web no tiene un formato válido."
      WebRequestError.ERROR_UNKNOWN_PROTOCOL -> "El protocolo de la dirección no es compatible."
      WebRequestError.ERROR_CONTENT_CRASHED -> "El contenido de la pestaña dejó de responder."
      WebRequestError.ERROR_SAFEBROWSING_PHISHING_URI,
      WebRequestError.ERROR_SAFEBROWSING_MALWARE_URI,
      WebRequestError.ERROR_SAFEBROWSING_UNWANTED_URI,
      WebRequestError.ERROR_SAFEBROWSING_HARMFUL_URI ->
        "La página fue bloqueada por motivos de seguridad."
      else -> "No se pudo cargar la página."
    }

  return BrowserLoadError(
    category = mappedCategory,
    code = code,
    uri = uri?.takeIf { it.isNotBlank() },
    message = message,
  )
}
