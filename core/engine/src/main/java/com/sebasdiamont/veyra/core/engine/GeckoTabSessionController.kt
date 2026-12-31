package com.sebasdiamont.veyra.core.engine

import android.os.Handler
import android.os.Looper
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.ContentDelegate
import org.mozilla.geckoview.GeckoSession.ContentDelegate.ContextElement
import org.mozilla.geckoview.GeckoSession.HistoryDelegate
import org.mozilla.geckoview.GeckoSession.NavigationDelegate
import org.mozilla.geckoview.GeckoSession.NavigationDelegate.LoadRequest
import org.mozilla.geckoview.GeckoSession.PermissionDelegate
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.MediaCallback
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.MediaSource
import org.mozilla.geckoview.GeckoSession.ProgressDelegate
import org.mozilla.geckoview.GeckoSession.ProgressDelegate.SecurityInformation
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PopupPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse
import org.mozilla.geckoview.GeckoSession.SelectionActionDelegate
import org.mozilla.geckoview.GeckoSession.SessionState
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.TranslationsController
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse

/**
 * Manages a single real Mozilla [GeckoSession] bound to the shared [GeckoRuntimeProvider].
 *
 * Supports private browsing, desktop/mobile user agent + viewport switching, X.509 certificate
 * inspection, find-in-page (`SessionFinder`), on-device translations (`TranslationsController`),
 * tracking-block counters, popup blocking, site permissions, external downloads, context menus,
 * text selection actions, and serializable `SessionState` capture.
 */
class GeckoTabSessionController(
  override val id: BrowserTabId,
  private val runtimeProvider: GeckoRuntimeProvider,
  initialUrl: String = "",
  createdAtMillis: Long = System.currentTimeMillis(),
  private val isPrivate: Boolean = false,
  initialDesktopMode: Boolean = false,
  initialGroupId: TabGroupId? = null,
  private val sessionCallbacks: BrowserSessionCallbacks = object : BrowserSessionCallbacks {},
  private val onStateChanged: (BrowserTabState) -> Unit = {},
  private val onNewTabRequested: ((String, Boolean) -> GeckoSession?)? = null,
  private val onCloseRequested: ((BrowserTabId) -> Unit)? = null,
) : TabSessionHandle {

  private val sessionSettings: GeckoSessionSettings =
    GeckoSessionSettings.Builder()
      .usePrivateMode(isPrivate)
      .useTrackingProtection(sessionCallbacks.isTrackingProtectionEnabled())
      .userAgentMode(
        if (initialDesktopMode) {
          GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        } else {
          GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        }
      )
      .viewportMode(
        if (initialDesktopMode) {
          GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
        } else {
          GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        }
      )
      .build()

  private val _state =
    MutableStateFlow(
      BrowserTabState(
        id = id,
        url = initialUrl.trim(),
        isPrivate = isPrivate,
        isDesktopMode = initialDesktopMode,
        groupId = initialGroupId,
        createdAtMillis = createdAtMillis,
        lastActiveAtMillis = createdAtMillis,
      )
    )
  override val state: StateFlow<BrowserTabState> = _state.asStateFlow()

  private var session: GeckoSession? = null
  private var sessionTranslation: TranslationsController.SessionTranslation? = null
  private var closed: Boolean = false
  private var pendingSerializedState: String? = null
  private var latestSessionState: SessionState? = null
  private var lastSerializedStateObject: SessionState? = null
  private var lastSerializedStateString: String? = null
  private var pendingActive: Boolean = false
  private var pendingPriorityHigh: Boolean = false
  private var navigationIdCounter: Long = 1L
  private var activeTranslationNavId: Long = 0L
  private var isFullScreenActive: Boolean = false
  private var blockedTrackerCount: Int = 0
  private var lastEmittedBlockedCount: Int = 0
  private var lastBlockedEmitMillis: Long = 0L
  private var lastEmittedProgress: Int = -1
  private var hibernated: Boolean = false
  private var hasScheduledTimers: Boolean = false
  private var hasScheduledTranslationTimer: Boolean = false
  private var pendingLoadPreviousUrl: String? = null
  private var pendingRedirectTargetUrl: String? = null
  private var lastSecurityHost: String? = null
  private val historyTracker = TabHistoryTracker(maxEntries = MAX_INTERNAL_HISTORY)
  private val mainHandler: Handler by lazy(LazyThreadSafetyMode.NONE) {
    Handler(Looper.getMainLooper())
  }
  private val progressCompleteSettleRunnable = Runnable {
    hasScheduledTimers = false
    if (closed) return@Runnable
    if (_state.value.isLoading) {
      updateState { it.copy(isLoading = false, progress = 100, blockedTrackersCount = blockedTrackerCount) }
    }
  }
  private val loadingWatchdogRunnable = Runnable {
    hasScheduledTimers = false
    if (closed) return@Runnable
    if (_state.value.isLoading) {
      updateState { it.copy(isLoading = false, blockedTrackersCount = blockedTrackerCount) }
    }
  }
  private val translationWatchdogRunnable = Runnable {
    hasScheduledTranslationTimer = false
    if (closed || activeTranslationNavId != navigationIdCounter) return@Runnable
    if (_state.value.translation.isTranslating) {
      updateState {
        it.copy(
          translation =
            it.translation.copy(
              isTranslating = false,
              errorMessage = "La traducción tardó demasiado. Verifica tu conexión o pulsa Reintentar.",
            )
        )
      }
    }
  }

  private fun cancelLoadingTimers() {
    if (!hasScheduledTimers) return
    hasScheduledTimers = false
    mainHandler.removeCallbacks(progressCompleteSettleRunnable)
    mainHandler.removeCallbacks(loadingWatchdogRunnable)
  }

  private fun scheduleLoadingWatchdog() {
    cancelLoadingTimers()
    hasScheduledTimers = true
    mainHandler.postDelayed(loadingWatchdogRunnable, LOADING_WATCHDOG_TIMEOUT_MS)
  }

  private fun scheduleProgressCompleteSettle() {
    mainHandler.removeCallbacks(progressCompleteSettleRunnable)
    hasScheduledTimers = true
    mainHandler.postDelayed(progressCompleteSettleRunnable, PROGRESS_COMPLETE_SETTLE_DELAY_MS)
  }

  private fun cancelTranslationTimer() {
    if (!hasScheduledTranslationTimer) return
    hasScheduledTranslationTimer = false
    mainHandler.removeCallbacks(translationWatchdogRunnable)
  }

  private fun scheduleTranslationWatchdog() {
    cancelTranslationTimer()
    hasScheduledTranslationTimer = true
    mainHandler.postDelayed(translationWatchdogRunnable, TRANSLATION_WATCHDOG_TIMEOUT_MS)
  }

  private fun effectiveCanGoBack(): Boolean = historyTracker.effectiveCanGoBack()

  private fun effectiveCanGoForward(): Boolean = historyTracker.effectiveCanGoForward()

  private val historyDelegate =
    object : HistoryDelegate {
      override fun onHistoryStateChange(
        session: GeckoSession,
        historyList: HistoryDelegate.HistoryList,
      ) {
        if (closed) return
        val historyUrls =
          ArrayList<String>(historyList.size).apply {
            for (i in 0 until historyList.size) {
              add(historyList.getOrNull(i)?.uri?.trim().orEmpty())
            }
          }
        val historyCurrentUrl = historyUrls.getOrNull(historyList.currentIndex).orEmpty()
        val previousUrl = _state.value.url
        val isStaleLoadOrigin =
          (_state.value.isLoading || historyTracker.hasPendingNavigation()) &&
            pendingLoadPreviousUrl != null &&
            historyCurrentUrl == pendingLoadPreviousUrl
        val shouldSyncUrl =
          historyCurrentUrl.isNotEmpty() &&
            !historyCurrentUrl.equals(UrlInputParser.ABOUT_BLANK, ignoreCase = true) &&
            historyCurrentUrl != previousUrl &&
            !isStaleLoadOrigin
        if (shouldSyncUrl) {
          if (pendingRedirectTargetUrl != null && historyCurrentUrl == pendingRedirectTargetUrl) {
            pendingRedirectTargetUrl = null
            historyTracker.recordRedirect(previousUrl, historyCurrentUrl)
          } else {
            historyTracker.recordNavigation(previousUrl, historyCurrentUrl)
          }
          pendingLoadPreviousUrl = null
        }
        historyTracker.onGeckoHistoryChanged(
          currentIndex = historyList.currentIndex,
          size = historyList.size,
          entries = historyUrls,
        )
        val nextHost = if (shouldSyncUrl) UrlInputParser.extractDomain(historyCurrentUrl) else ""
        val resetSecurity =
          shouldSyncUrl &&
            nextHost.isNotBlank() &&
            lastSecurityHost != null &&
            lastSecurityHost != nextHost
        if (resetSecurity) {
          lastSecurityHost = null
        }
        updateState { current ->
          current.copy(
            url = if (shouldSyncUrl) historyCurrentUrl else current.url,
            security = if (resetSecurity) BrowserSecurityState() else current.security,
            canGoBack = effectiveCanGoBack(),
            canGoForward = effectiveCanGoForward(),
            isSessionOpen = session.isOpen || current.isSessionOpen,
          )
        }
      }
    }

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
        val isBlankTarget = nextUrl.equals(UrlInputParser.ABOUT_BLANK, ignoreCase = true)
        if (isBlankTarget) cancelLoadingTimers()
        val previousUrl = _state.value.url
        val urlChanged = nextUrl.isNotEmpty() && nextUrl != previousUrl
        if (urlChanged) {
          if (pendingRedirectTargetUrl != null && nextUrl == pendingRedirectTargetUrl) {
            pendingRedirectTargetUrl = null
            historyTracker.recordRedirect(previousUrl, nextUrl)
          } else {
            historyTracker.recordNavigation(previousUrl, nextUrl)
          }
          pendingLoadPreviousUrl = null
          blockedTrackerCount = 0
          lastEmittedBlockedCount = 0
          lastBlockedEmitMillis = 0L
          navigationIdCounter += 1L
          activeTranslationNavId = navigationIdCounter
          cancelTranslationTimer()
          exitFullScreenIfActive()
        } else if (nextUrl.isNotEmpty()) {
          historyTracker.onNavigationCommitted(nextUrl)
          if (nextUrl != pendingLoadPreviousUrl) {
            pendingLoadPreviousUrl = null
          }
        }
        val nextHost = if (urlChanged) UrlInputParser.extractDomain(nextUrl) else ""
        val hostChanged =
          urlChanged &&
            nextHost.isNotBlank() &&
            lastSecurityHost != null &&
            lastSecurityHost != nextHost
        if (hostChanged) {
          lastSecurityHost = null
        }
        updateState { current ->
          val changed = nextUrl.isNotEmpty() && nextUrl != current.url
          val shouldClearError =
            current.error != null &&
              nextUrl.isNotEmpty() &&
              nextUrl != current.error.uri &&
              !isBlankTarget
          val nextTranslation =
            if (changed) {
              PageTranslationState(
                selectedSourceLang = current.translation.selectedSourceLang,
                targetLang = current.translation.targetLang,
              )
            } else {
              current.translation
            }
          current.copy(
            url = nextUrl.ifEmpty { current.url },
            security = if (hostChanged) BrowserSecurityState() else current.security,
            canGoBack = effectiveCanGoBack(),
            canGoForward = effectiveCanGoForward(),
            isSessionOpen = session.isOpen || current.isSessionOpen,
            isLoading = if (isBlankTarget) false else current.isLoading,
            progress = if (isBlankTarget) 100 else current.progress,
            error = if (shouldClearError) null else current.error,
            blockedTrackersCount = if (changed) 0 else current.blockedTrackersCount,
            isReaderModeActive = if (changed) false else current.isReaderModeActive,
            translation = nextTranslation,
            navigationId = if (changed) navigationIdCounter else current.navigationId,
          )
        }
      }

      override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
        if (closed) return
        historyTracker.onGeckoCanGoBackChanged(canGoBack)
        updateState {
          it.copy(
            canGoBack = effectiveCanGoBack(),
            isSessionOpen = session.isOpen || it.isSessionOpen,
          )
        }
      }

      override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
        if (closed) return
        historyTracker.onGeckoCanGoForwardChanged(canGoForward)
        updateState {
          it.copy(
            canGoForward = effectiveCanGoForward(),
            isSessionOpen = session.isOpen || it.isSessionOpen,
          )
        }
      }

      override fun onLoadRequest(
        session: GeckoSession,
        request: LoadRequest,
      ): GeckoResult<AllowOrDeny> {
        if (closed) return GeckoResult.deny()
        val requestUri = request.uri
        val trimmedRequestUri = requestUri.trim()
        return when {
          UrlInputParser.isAllowedNavigationUri(requestUri) ||
            UrlInputParser.isSubframeSafeInternalUri(requestUri) -> {
            if (request.isRedirect && request.target != NavigationDelegate.TARGET_WINDOW_NEW) {
              pendingRedirectTargetUrl = trimmedRequestUri
            } else if (request.isDirectNavigation && !request.isRedirect) {
              pendingRedirectTargetUrl = null
            }
            GeckoResult.allow()
          }
          UrlInputParser.isExternalAppScheme(requestUri) -> {
            sessionCallbacks.onExternalAppUriRequested(requestUri)
            GeckoResult.deny()
          }
          requestUri.startsWith("intent:", ignoreCase = true) -> {
            val fallbackUrl = UrlInputParser.extractIntentFallbackUrl(requestUri)
            if (fallbackUrl != null && session.isOpen) {
              session.loadUri(fallbackUrl)
            }
            GeckoResult.deny()
          }
          request.isDirectNavigation -> {
            cancelLoadingTimers()
            updateState {
              it.copy(
                isLoading = false,
                error =
                  BrowserLoadError(
                    category = BrowserErrorCategory.URI,
                    uri = requestUri,
                    message = "Navegación bloqueada: esquema no admitido por seguridad.",
                  ),
              )
            }
            GeckoResult.deny()
          }
          else -> GeckoResult.deny()
        }
      }

      override fun onNewSession(
        session: GeckoSession,
        uri: String,
      ): GeckoResult<GeckoSession>? {
        if (closed) return null
        val trimmed = uri.trim()
        val allowed =
          trimmed.isEmpty() || UrlInputParser.isAllowedNavigationUri(trimmed)
        if (!allowed) return null
        val created = onNewTabRequested?.invoke(trimmed, isPrivate) ?: return null
        return GeckoResult.fromValue(created)
      }

      override fun onLoadError(
        session: GeckoSession,
        uri: String?,
        error: WebRequestError,
      ): GeckoResult<String>? {
        if (closed) return null
        cancelLoadingTimers()
        pendingLoadPreviousUrl = null
        pendingRedirectTargetUrl = null
        historyTracker.onPageLoadFinished()
        val mapped = error.toBrowserLoadError(uri)
        updateState {
          it.copy(
            isLoading = false,
            error = mapped,
            canGoBack = effectiveCanGoBack(),
            canGoForward = effectiveCanGoForward(),
          )
        }
        return null
      }
    }

  private val progressDelegate =
    object : ProgressDelegate {
      override fun onPageStart(session: GeckoSession, url: String) {
        if (closed) return
        val nextUrl = url.trim()
        if (nextUrl.equals(UrlInputParser.ABOUT_BLANK, ignoreCase = true)) {
          cancelLoadingTimers()
          return
        }
        val previousUrl = _state.value.url
        val urlChanged = nextUrl.isNotEmpty() && nextUrl != previousUrl
        if (urlChanged) {
          // Record history BEFORE updating _state.value.url so a subsequent onLocationChange
          // carrying the same URL does not see urlChanged == false and drop the previous page.
          if (pendingRedirectTargetUrl != null && nextUrl == pendingRedirectTargetUrl) {
            pendingRedirectTargetUrl = null
            historyTracker.recordRedirect(previousUrl, nextUrl)
          } else {
            historyTracker.recordNavigation(previousUrl, nextUrl)
          }
          pendingLoadPreviousUrl = null
        } else if (nextUrl.isNotEmpty() && pendingLoadPreviousUrl == null) {
          historyTracker.onNavigationCommitted(nextUrl)
        }
        val nextHost = if (urlChanged) UrlInputParser.extractDomain(nextUrl) else ""
        val hostChanged =
          urlChanged &&
            nextHost.isNotBlank() &&
            lastSecurityHost != null &&
            lastSecurityHost != nextHost
        if (hostChanged) {
          lastSecurityHost = null
        }
        if (urlChanged) {
          cancelTranslationTimer()
          exitFullScreenIfActive()
        }
        navigationIdCounter += 1L
        if (urlChanged) {
          activeTranslationNavId = navigationIdCounter
        }
        lastEmittedProgress = 5
        scheduleLoadingWatchdog()
        updateState { current ->
          current.copy(
            url = nextUrl.ifEmpty { current.url },
            security = if (hostChanged) BrowserSecurityState() else current.security,
            canGoBack = effectiveCanGoBack(),
            canGoForward = effectiveCanGoForward(),
            isSessionOpen = session.isOpen || current.isSessionOpen,
            isLoading = true,
            progress = 5,
            error = null,
            translation =
              if (urlChanged) {
                PageTranslationState(
                  selectedSourceLang = current.translation.selectedSourceLang,
                  targetLang = current.translation.targetLang,
                )
              } else {
                current.translation
              },
            navigationId = navigationIdCounter,
          )
        }
      }

      override fun onProgressChange(session: GeckoSession, progress: Int) {
        if (closed) return
        val clamped = progress.coerceIn(0, 100)
        // Throttle tiny progress deltas to prevent excessive Compose recompositions during load.
        val isBoundary = clamped == 0 || clamped == 100
        if (!isBoundary && kotlin.math.abs(clamped - lastEmittedProgress) < 4) return
        lastEmittedProgress = clamped
        if (clamped >= 100 && _state.value.isLoading) {
          scheduleProgressCompleteSettle()
        }
        updateState {
          it.copy(
            progress = clamped,
            isSessionOpen = session.isOpen || it.isSessionOpen,
          )
        }
      }

      override fun onPageStop(session: GeckoSession, success: Boolean) {
        if (closed) return
        cancelLoadingTimers()
        pendingLoadPreviousUrl = null
        pendingRedirectTargetUrl = null
        historyTracker.onPageLoadFinished()
        if (success) lastEmittedProgress = 100
        updateState { current ->
          current.copy(
            isSessionOpen = session.isOpen || current.isSessionOpen,
            isLoading = false,
            progress = if (success) 100 else current.progress,
            canGoBack = effectiveCanGoBack(),
            canGoForward = effectiveCanGoForward(),
            blockedTrackersCount = blockedTrackerCount,
          )
        }
      }

      override fun onSecurityChange(
        session: GeckoSession,
        securityInfo: SecurityInformation,
      ) {
        if (closed) return
        val mapped = securityInfo.toBrowserSecurityState()
        lastSecurityHost =
          mapped.host?.removePrefix("www.")?.lowercase()
            ?: UrlInputParser.extractDomain(_state.value.url).takeIf { it.isNotBlank() }
        updateState { it.copy(security = mapped) }
      }

      override fun onSessionStateChange(
        session: GeckoSession,
        sessionState: SessionState,
      ) {
        if (closed || isPrivate) return
        // Avoid expensive JSON serialization on every scroll/DOM tick; flush lazily when persisting.
        latestSessionState = sessionState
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

      override fun onContextMenu(
        session: GeckoSession,
        screenX: Int,
        screenY: Int,
        element: ContextElement,
      ) {
        if (closed) return
        val target =
          PageContextMenuTarget(
            linkUri = element.linkUri?.takeIf { it.isNotBlank() },
            linkText = element.linkText?.takeIf { it.isNotBlank() },
            srcUri = element.srcUri?.takeIf { it.isNotBlank() },
            altText = element.altText?.takeIf { it.isNotBlank() },
            isImage = element.type == ContextElement.TYPE_IMAGE,
            isVideo = element.type == ContextElement.TYPE_VIDEO,
            isAudio = element.type == ContextElement.TYPE_AUDIO,
          )
        if (target.linkUri != null || target.srcUri != null) {
          sessionCallbacks.onContextMenuRequested(id, target)
        }
      }

      override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
        if (closed) return
        if (isFullScreenActive != fullScreen) {
          isFullScreenActive = fullScreen
          sessionCallbacks.onFullScreenChanged(id, fullScreen)
        }
      }

      override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
        if (closed) return
        if (!UrlInputParser.isAllowedNavigationUri(response.uri)) {
          runCatching { response.body?.close() }
          return
        }
        val headers = response.headers.entries.associate { (k, v) -> k.lowercase() to v }
        val disposition = headers["content-disposition"]
        val mimeType = headers["content-type"]?.substringBefore(';')?.trim()
        val pathOnly = response.uri.substringBefore('?').substringBefore('#')
        val isXpiPackage =
          pathOnly.endsWith(".xpi", ignoreCase = true) ||
            mimeType.equals("application/x-xpinstall", ignoreCase = true)
        if (isXpiPackage) {
          runCatching { response.body?.close() }
          sessionCallbacks.onXpiExtensionRequested(response.uri)
          return
        }
        val contentLength = headers["content-length"]?.trim()?.toLongOrNull() ?: -1L
        val suggestedName = extractFileName(response.uri, disposition, mimeType)
        sessionCallbacks.onDownloadRequested(
          IncomingDownload(
            uri = response.uri,
            suggestedFileName = suggestedName,
            mimeType = mimeType,
            contentLengthBytes = contentLength,
            statusCode = response.statusCode,
            inputStream = response.body,
            isPrivate = isPrivate,
          )
        )
      }

      override fun onCrash(session: GeckoSession) {
        handleSessionTerminated(message = "El proceso de esta pestaña dejó de responder.")
      }

      override fun onKill(session: GeckoSession) {
        handleSessionTerminated(message = "El sistema cerró esta pestaña para liberar memoria.")
      }
    }

  private val contentBlockingDelegate =
    object : ContentBlocking.Delegate {
      override fun onContentBlocked(
        session: GeckoSession,
        event: ContentBlocking.BlockEvent,
      ) {
        if (closed) return
        blockedTrackerCount += 1
        val now = System.currentTimeMillis()
        val count = blockedTrackerCount
        if (count <= 5 || count - lastEmittedBlockedCount >= 3 || now - lastBlockedEmitMillis >= 120L) {
          lastEmittedBlockedCount = count
          lastBlockedEmitMillis = now
          updateState { it.copy(blockedTrackersCount = count) }
        }
      }
    }

  private val promptDelegate =
    object : PromptDelegate {
      override fun onPopupPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.PopupPrompt,
      ): GeckoResult<PromptResponse> {
        val targetUri = prompt.targetUri
        val currentUrl = _state.value.url
        val origin =
          UrlInputParser.extractDomain(targetUri ?: currentUrl)
            .ifBlank { UrlInputParser.extractDomain(currentUrl) }
            .ifBlank { "sitio actual" }

        if (sessionCallbacks.hasExplicitPermissionOverride(origin, BrowserPermissionKind.POPUPS)) {
          val stored = sessionCallbacks.resolveStoredPermission(origin, BrowserPermissionKind.POPUPS)
          return GeckoResult.fromValue(
            prompt.confirm(
              if (stored == PermissionDecision.ALLOW) AllowOrDeny.ALLOW else AllowOrDeny.DENY
            )
          )
        }

        if (
          !sessionCallbacks.isPopupBlockingEnabled() ||
            UrlInputParser.isTrustedAuthHost(targetUri) ||
            UrlInputParser.isTrustedAuthHost(currentUrl) && UrlInputParser.isSameSiteOrSubdomain(targetUri, currentUrl)
        ) {
          return GeckoResult.fromValue(prompt.confirm(AllowOrDeny.ALLOW))
        }

        val result = GeckoResult<PromptResponse>()
        sessionCallbacks.onPermissionPromptRequested(
          PendingPermissionPrompt(
            origin = origin,
            kind = BrowserPermissionKind.POPUPS,
            onDecision = { allow, _ ->
              result.complete(prompt.confirm(if (allow) AllowOrDeny.ALLOW else AllowOrDeny.DENY))
            },
          )
        )
        return result
      }

      override fun onAlertPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.AlertPrompt,
      ): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        sessionCallbacks.onWebPromptRequested(
          PendingWebPrompt.Alert(
            title = prompt.title?.takeIf { it.isNotBlank() } ?: pageHostOrDefault(),
            message = prompt.message.orEmpty(),
            onDismiss = { result.complete(prompt.dismiss()) },
          )
        )
        return result
      }

      override fun onButtonPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.ButtonPrompt,
      ): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        sessionCallbacks.onWebPromptRequested(
          PendingWebPrompt.Confirm(
            title = prompt.title?.takeIf { it.isNotBlank() } ?: pageHostOrDefault(),
            message = prompt.message.orEmpty(),
            onDecision = { accepted ->
              val choice =
                if (accepted) PromptDelegate.ButtonPrompt.Type.POSITIVE
                else PromptDelegate.ButtonPrompt.Type.NEGATIVE
              result.complete(prompt.confirm(choice))
            },
          )
        )
        return result
      }

      override fun onTextPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.TextPrompt,
      ): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        sessionCallbacks.onWebPromptRequested(
          PendingWebPrompt.TextInput(
            title = prompt.title?.takeIf { it.isNotBlank() } ?: pageHostOrDefault(),
            message = prompt.message.orEmpty(),
            defaultValue = prompt.defaultValue.orEmpty(),
            onConfirm = { value -> result.complete(prompt.confirm(value)) },
            onDismiss = { result.complete(prompt.dismiss()) },
          )
        )
        return result
      }

      override fun onChoicePrompt(
        session: GeckoSession,
        prompt: PromptDelegate.ChoicePrompt,
      ): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        val mode =
          when (prompt.type) {
            PromptDelegate.ChoicePrompt.Type.MULTIPLE -> ChoicePromptMode.MULTIPLE
            PromptDelegate.ChoicePrompt.Type.MENU -> ChoicePromptMode.MENU
            else -> ChoicePromptMode.SINGLE
          }
        val items = flattenChoices(prompt.choices, indentLevel = 0)
        sessionCallbacks.onWebPromptRequested(
          PendingWebPrompt.Choice(
            title = prompt.title?.takeIf { it.isNotBlank() } ?: "Seleccionar opción",
            message = prompt.message.orEmpty(),
            mode = mode,
            items = items,
            onConfirmIds = { selectedIds ->
              when (mode) {
                ChoicePromptMode.MULTIPLE -> result.complete(prompt.confirm(selectedIds.toTypedArray()))
                ChoicePromptMode.SINGLE,
                ChoicePromptMode.MENU -> {
                  val singleId = selectedIds.firstOrNull()
                  if (singleId != null) {
                    result.complete(prompt.confirm(singleId))
                  } else {
                    result.complete(prompt.dismiss())
                  }
                }
              }
            },
            onDismiss = { result.complete(prompt.dismiss()) },
          )
        )
        return result
      }

      override fun onAuthPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.AuthPrompt,
      ): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        val options = prompt.authOptions
        val flags = options.flags
        val isProxy = (flags and PromptDelegate.AuthPrompt.AuthOptions.Flags.PROXY) != 0
        val isOnlyPassword = (flags and PromptDelegate.AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD) != 0
        val previousFailed = (flags and PromptDelegate.AuthPrompt.AuthOptions.Flags.PREVIOUS_FAILED) != 0
        val hostOrRealm =
          UrlInputParser.extractDomain(options.uri)
            .ifBlank { options.uri?.takeIf { it.isNotBlank() } ?: pageHostOrDefault() }
        sessionCallbacks.onWebPromptRequested(
          PendingWebPrompt.Auth(
            title = prompt.title?.takeIf { it.isNotBlank() } ?: "Autenticación requerida",
            message = prompt.message.orEmpty(),
            hostOrRealm = hostOrRealm,
            isProxy = isProxy,
            isOnlyPassword = isOnlyPassword,
            previousFailed = previousFailed,
            initialUsername = options.username.orEmpty(),
            initialPassword = options.password.orEmpty(),
            onConfirm = { username, password ->
              val response =
                if (isOnlyPassword) {
                  prompt.confirm(password)
                } else {
                  prompt.confirm(username, password)
                }
              result.complete(response)
            },
            onDismiss = { result.complete(prompt.dismiss()) },
          )
        )
        return result
      }

      override fun onFilePrompt(
        session: GeckoSession,
        prompt: PromptDelegate.FilePrompt,
      ): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        val allowMultiple = prompt.type == PromptDelegate.FilePrompt.Type.MULTIPLE
        val mimeTypes =
          prompt.mimeTypes
            ?.mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
            .orEmpty()
            .ifEmpty { listOf("*/*") }
        sessionCallbacks.onWebPromptRequested(
          PendingWebPrompt.FilePicker(
            title = prompt.title?.takeIf { it.isNotBlank() } ?: "Seleccionar archivo",
            allowMultiple = allowMultiple,
            mimeTypes = mimeTypes,
            onSelectUris = { context, uris ->
              val response =
                when {
                  uris.isEmpty() -> prompt.dismiss()
                  allowMultiple -> prompt.confirm(context, uris.toTypedArray())
                  else -> prompt.confirm(context, uris.first())
                }
              result.complete(response)
            },
            onDismiss = { result.complete(prompt.dismiss()) },
          )
        )
        return result
      }

      override fun onRepostConfirmPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.RepostConfirmPrompt,
      ): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        sessionCallbacks.onWebPromptRequested(
          PendingWebPrompt.Confirm(
            title = "Reenviar formulario",
            message = "Para recargar esta página es necesario reenviar la información que enviaste antes.",
            positiveLabel = "Reenviar",
            negativeLabel = "Cancelar",
            onDecision = { accepted ->
              result.complete(prompt.confirm(if (accepted) AllowOrDeny.ALLOW else AllowOrDeny.DENY))
            },
          )
        )
        return result
      }

      override fun onBeforeUnloadPrompt(
        session: GeckoSession,
        prompt: PromptDelegate.BeforeUnloadPrompt,
      ): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        sessionCallbacks.onWebPromptRequested(
          PendingWebPrompt.Confirm(
            title = "¿Salir de esta página?",
            message = "Es posible que los cambios que realizaste no se guarden.",
            positiveLabel = "Salir",
            negativeLabel = "Quedarse",
            onDecision = { accepted ->
              result.complete(prompt.confirm(if (accepted) AllowOrDeny.ALLOW else AllowOrDeny.DENY))
            },
          )
        )
        return result
      }
    }

  private val permissionDelegate =
    object : PermissionDelegate {
      override fun onContentPermissionRequest(
        session: GeckoSession,
        perm: ContentPermission,
      ): GeckoResult<Int> {
        val kind = perm.permission.toBrowserPermissionKind()
        if (kind == null) {
          return GeckoResult.fromValue(ContentPermission.VALUE_ALLOW)
        }
        val origin = UrlInputParser.extractDomain(perm.uri).ifBlank { perm.uri }
        val policy = sessionCallbacks.resolveStoredPermission(origin, kind)
        return when (policy) {
          PermissionDecision.ALLOW -> GeckoResult.fromValue(ContentPermission.VALUE_ALLOW)
          PermissionDecision.BLOCK -> GeckoResult.fromValue(ContentPermission.VALUE_DENY)
          PermissionDecision.ASK -> {
            val result = GeckoResult<Int>()
            sessionCallbacks.onPermissionPromptRequested(
              PendingPermissionPrompt(
                origin = origin,
                kind = kind,
                onDecision = { allow, _ ->
                  result.complete(
                    if (allow) ContentPermission.VALUE_ALLOW else ContentPermission.VALUE_DENY
                  )
                },
              )
            )
            result
          }
        }
      }

      override fun onMediaPermissionRequest(
        session: GeckoSession,
        uri: String,
        video: Array<out MediaSource>?,
        audio: Array<out MediaSource>?,
        callback: MediaCallback,
      ) {
        val origin = UrlInputParser.extractDomain(uri).ifBlank { uri }
        val wantsCamera = !video.isNullOrEmpty()
        val wantsMic = !audio.isNullOrEmpty()
        val kind = if (wantsCamera) BrowserPermissionKind.CAMERA else BrowserPermissionKind.MICROPHONE
        val policy = sessionCallbacks.resolveStoredPermission(origin, kind)
        when (policy) {
          PermissionDecision.ALLOW -> callback.grant(video?.firstOrNull(), audio?.firstOrNull())
          PermissionDecision.BLOCK -> callback.reject()
          PermissionDecision.ASK ->
            sessionCallbacks.onPermissionPromptRequested(
              PendingPermissionPrompt(
                origin = origin,
                kind = kind,
                onDecision = { allow, _ ->
                  if (allow && (wantsCamera || wantsMic)) {
                    callback.grant(video?.firstOrNull(), audio?.firstOrNull())
                  } else {
                    callback.reject()
                  }
                },
              )
            )
        }
      }

      override fun onAndroidPermissionsRequest(
        session: GeckoSession,
        permissions: Array<out String>?,
        callback: PermissionDelegate.Callback,
      ) {
        val required = permissions?.mapNotNull { it.takeIf(String::isNotBlank) }.orEmpty()
        if (required.isEmpty()) {
          callback.grant()
          return
        }
        sessionCallbacks.onAndroidPermissionsRequested(required) { granted ->
          if (granted) callback.grant() else callback.reject()
        }
      }
    }

  private val selectionActionDelegate =
    object : SelectionActionDelegate {
      override fun onShowActionRequest(
        session: GeckoSession,
        selection: SelectionActionDelegate.Selection,
      ) {
        if (closed) return
        val selectedText = selection.text.orEmpty().trim()
        val isPassword = (selection.flags and SelectionActionDelegate.FLAG_IS_PASSWORD) != 0
        val isEditable = (selection.flags and SelectionActionDelegate.FLAG_IS_EDITABLE) != 0
        if (selectedText.isNotEmpty() && !isPassword) {
          sessionCallbacks.onTextSelectionRequested(
            id,
            TextSelectionTarget(text = selectedText, isEditable = isEditable, isPassword = false),
          )
        }
      }
    }

  private val translationDelegate =
    object : TranslationsController.SessionTranslation.Delegate {
      override fun onOfferTranslate(session: GeckoSession) {
        if (closed || session !== this@GeckoTabSessionController.session) return
        updateState {
          it.copy(translation = it.translation.copy(isOfferAvailable = true))
        }
      }

      override fun onTranslationStateChange(
        session: GeckoSession,
        translationState: TranslationsController.SessionTranslation.TranslationState?,
      ) {
        if (closed || session !== this@GeckoTabSessionController.session || translationState == null) return
        val detected = translationState.detectedLanguages?.docLangTag?.takeIf { it.isNotBlank() }
        val pair = translationState.requestedTranslationPair
        val err = translationState.error?.takeIf { it.isNotBlank() }
        val isTranslated = pair != null && translationState.hasVisibleChange == true
        if ((err != null || isTranslated) && activeTranslationNavId == navigationIdCounter) {
          cancelTranslationTimer()
        }
        updateState { current ->
          current.copy(
            translation =
              current.translation.copy(
                detectedSourceLang = detected ?: current.translation.detectedSourceLang,
                targetLang = pair?.toLanguage ?: current.translation.targetLang,
                isTranslated = isTranslated,
                isTranslating = if (err != null || isTranslated) false else current.translation.isTranslating,
                errorMessage = err,
              )
          )
        }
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
      val wasHibernated = hibernated
      hibernated = false
      val runtime = runtimeProvider.getOrCreateRuntime()
      currentSession.open(runtime)
      currentSession.setActive(pendingActive)
      if (pendingActive) {
        runCatching { runtime.webExtensionController.setTabActive(currentSession, true) }
      }
      currentSession.setPriorityHint(
        if (pendingPriorityHigh) GeckoSession.PRIORITY_HIGH else GeckoSession.PRIORITY_DEFAULT
      )
      val stateToRestore = pendingSerializedState
      pendingSerializedState = null
      val restored =
        if (stateToRestore != null) {
          SessionState.fromString(stateToRestore)?.let {
            currentSession.restoreState(it)
            true
          } ?: false
        } else {
          false
        }
      updateState { it.copy(isSessionOpen = true, error = null) }
      if (!restored && wasHibernated) {
        val urlToReload = _state.value.url.trim()
        if (UrlInputParser.isAllowedNavigationUri(urlToReload) &&
          !urlToReload.equals(UrlInputParser.ABOUT_BLANK, ignoreCase = true)
        ) {
          loadUri(urlToReload)
        }
      }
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
    loadUriInternal(uri, recordHistory = true)
  }

  private fun loadUriInternal(uri: String, recordHistory: Boolean) {
    if (closed) return
    val trimmed = uri.trim()
    if (UrlInputParser.isExternalAppScheme(trimmed)) {
      sessionCallbacks.onExternalAppUriRequested(trimmed)
      return
    }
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

    lastEmittedProgress = 5
    scheduleLoadingWatchdog()
    val previousUrl = _state.value.url
    pendingRedirectTargetUrl = null
    if (recordHistory && previousUrl != trimmed) {
      historyTracker.recordNavigation(previousUrl, trimmed)
      pendingLoadPreviousUrl = previousUrl.takeIf { it.isNotBlank() }
    } else if (!recordHistory) {
      pendingLoadPreviousUrl = previousUrl.takeIf { it.isNotBlank() && it != trimmed }
    }
    updateState {
      it.copy(
        url = trimmed,
        canGoBack = effectiveCanGoBack(),
        canGoForward = effectiveCanGoForward(),
        isLoading = true,
        progress = 5,
        error = null,
        isReaderModeActive = false,
      )
    }
    activeSession.loadUri(trimmed)
  }

  override fun canGoBack(): Boolean = historyTracker.effectiveCanGoBack()

  override fun goBack() {
    if (closed) return
    val activeSession = session
    when (val plan = historyTracker.planGoBack(_state.value.url)) {
      TabHistoryTracker.GoBackPlan.UseNative -> {
        if (activeSession != null && activeSession.isOpen) {
          updateState {
            it.copy(canGoBack = effectiveCanGoBack(), canGoForward = effectiveCanGoForward())
          }
          // Bypass userInteraction filtering so SPA/subpage history entries are never skipped.
          activeSession.goBack(false)
        }
      }
      is TabHistoryTracker.GoBackPlan.LoadFallback -> {
        loadUriInternal(plan.targetUrl, recordHistory = false)
      }
      TabHistoryTracker.GoBackPlan.None -> {
        updateState {
          it.copy(canGoBack = effectiveCanGoBack(), canGoForward = effectiveCanGoForward())
        }
      }
    }
  }

  override fun goForward() {
    if (closed) return
    val activeSession = session
    when (val plan = historyTracker.planGoForward(_state.value.url)) {
      TabHistoryTracker.GoForwardPlan.UseNative -> {
        if (activeSession != null && activeSession.isOpen) {
          updateState {
            it.copy(canGoBack = effectiveCanGoBack(), canGoForward = effectiveCanGoForward())
          }
          activeSession.goForward(false)
        }
      }
      is TabHistoryTracker.GoForwardPlan.LoadFallback -> {
        loadUriInternal(plan.targetUrl, recordHistory = false)
      }
      TabHistoryTracker.GoForwardPlan.None -> {
        updateState {
          it.copy(canGoBack = effectiveCanGoBack(), canGoForward = effectiveCanGoForward())
        }
      }
    }
  }

  override fun reload() {
    if (closed) return
    val activeSession = session
    if (activeSession == null || !activeSession.isOpen) {
      val lastUrl = _state.value.url
      if (lastUrl.isNotBlank()) loadUri(lastUrl)
      return
    }
    lastEmittedProgress = 5
    scheduleLoadingWatchdog()
    updateState { it.copy(error = null, isLoading = true, progress = 5) }
    activeSession.reload()
  }

  override fun reloadBypassCache() {
    if (closed) return
    val activeSession = session
    if (activeSession == null || !activeSession.isOpen) {
      reload()
      return
    }
    lastEmittedProgress = 5
    scheduleLoadingWatchdog()
    updateState { it.copy(error = null, isLoading = true, progress = 5) }
    activeSession.reload(GeckoSession.LOAD_FLAGS_BYPASS_CACHE)
  }

  override fun stop() {
    if (closed) return
    cancelLoadingTimers()
    val activeSession = session ?: return
    if (activeSession.isOpen) {
      activeSession.stop()
    }
    updateState { it.copy(isLoading = false) }
  }

  override fun setDesktopMode(enabled: Boolean) {
    if (closed) return
    sessionSettings.setUserAgentMode(
      if (enabled) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
    )
    sessionSettings.setViewportMode(
      if (enabled) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
    )
    updateState { it.copy(isDesktopMode = enabled) }
    if (session?.isOpen == true) {
      reloadBypassCache()
    }
  }

  override fun findInPage(query: String, backwards: Boolean) {
    if (closed) return
    val trimmed = query
    if (trimmed.isBlank()) {
      clearFindInPage()
      return
    }
    val activeSession = session ?: return
    if (!activeSession.isOpen) return
    val finder = activeSession.finder
    finder.displayFlags = GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL
    val direction =
      if (backwards) GeckoSession.FINDER_FIND_BACKWARDS else GeckoSession.FINDER_FIND_FORWARD
    updateState { it.copy(findState = it.findState.copy(isActive = true, query = trimmed)) }
    finder.find(trimmed, direction).accept(
      { result ->
        if (closed || result == null) return@accept
        updateState {
          it.copy(
            findState =
              FindInPageState(
                isActive = true,
                query = trimmed,
                currentMatch = result.current,
                totalMatches = result.total,
                found = result.found,
                wrapped = result.wrapped,
              )
          )
        }
      },
      {
        if (!closed) {
          updateState { it.copy(findState = it.findState.copy(found = false, totalMatches = 0)) }
        }
      },
    )
  }

  override fun clearFindInPage() {
    if (closed) return
    session?.takeIf { it.isOpen }?.finder?.clear()
    updateState { it.copy(findState = FindInPageState()) }
  }

  override fun translatePage(sourceLang: String?, targetLang: String) {
    if (closed) return
    val activeSession = session
    if (activeSession == null || !activeSession.isOpen) {
      updateState {
        it.copy(
          translation =
            it.translation.copy(
              isTranslating = false,
              errorMessage = "Abre una página web antes de traducir.",
            )
        )
      }
      return
    }
    val current = _state.value.translation
    val requestedSource = sourceLang?.trim()?.takeIf { it.isNotBlank() } ?: current.selectedSourceLang
    val resolvedSource =
      if (requestedSource.equals("auto", ignoreCase = true)) {
        current.detectedSourceLang?.takeIf { it.isNotBlank() }
      } else {
        requestedSource
      }
    if (resolvedSource == null) {
      cancelTranslationTimer()
      updateState {
        it.copy(
          translation =
            it.translation.copy(
              selectedSourceLang = requestedSource,
              targetLang = targetLang,
              isTranslating = false,
              errorMessage = "No se detectó el idioma automáticamente. Elige el idioma de origen manualmente.",
            )
        )
      }
      return
    }
    if (resolvedSource.equals(targetLang, ignoreCase = true)) {
      cancelTranslationTimer()
      updateState {
        it.copy(
          translation =
            it.translation.copy(
              selectedSourceLang = requestedSource,
              targetLang = targetLang,
              isTranslating = false,
              errorMessage = "El idioma de origen y destino son iguales.",
            )
        )
      }
      return
    }
    val requestNavId = navigationIdCounter
    activeTranslationNavId = requestNavId
    val translator =
      sessionTranslation ?: TranslationsController.SessionTranslation(activeSession).also {
        sessionTranslation = it
      }
    scheduleTranslationWatchdog()
    updateState {
      it.copy(
        translation =
          it.translation.copy(
            selectedSourceLang = requestedSource,
            targetLang = targetLang,
            isTranslating = true,
            errorMessage = null,
          )
      )
    }
    try {
      translator.translate(resolvedSource, targetLang, null).accept(
        {
          if (!closed && navigationIdCounter == requestNavId) {
            cancelTranslationTimer()
            updateState {
              it.copy(
                translation =
                  it.translation.copy(
                    detectedSourceLang = resolvedSource,
                    selectedSourceLang = requestedSource,
                    targetLang = targetLang,
                    isTranslated = true,
                    isTranslating = false,
                    errorMessage = null,
                  )
              )
            }
          }
        },
        { err ->
          if (!closed && navigationIdCounter == requestNavId) {
            cancelTranslationTimer()
            updateState {
              it.copy(
                translation =
                  it.translation.copy(
                    isTranslating = false,
                    errorMessage =
                      err?.message?.takeIf { m -> m.isNotBlank() }
                        ?: "No se pudo traducir este idioma en el dispositivo. Prueba otro par o pulsa Reintentar.",
                  )
              )
            }
          }
        },
      )
    } catch (t: Throwable) {
      if (navigationIdCounter == requestNavId) {
        cancelTranslationTimer()
        updateState {
          it.copy(
            translation =
              it.translation.copy(
                isTranslating = false,
                errorMessage =
                  t.message?.takeIf { m -> m.isNotBlank() }
                    ?: "El motor de traducción integrado no está disponible ahora mismo.",
              )
          )
        }
      }
    }
  }

  override fun restoreOriginalLanguage() {
    if (closed) return
    val requestNavId = navigationIdCounter
    activeTranslationNavId = requestNavId
    cancelTranslationTimer()
    val translator = sessionTranslation
    if (translator == null) {
      updateState {
        it.copy(
          translation = it.translation.copy(isTranslated = false, isTranslating = false, errorMessage = null)
        )
      }
      return
    }
    runCatching {
      translator.restoreOriginalPage().accept(
        {
          if (!closed && navigationIdCounter == requestNavId) {
            updateState {
              it.copy(
                translation = it.translation.copy(isTranslated = false, isTranslating = false, errorMessage = null)
              )
            }
          }
        },
        {
          if (!closed && navigationIdCounter == requestNavId) {
            updateState {
              it.copy(
                translation = it.translation.copy(isTranslated = false, isTranslating = false, errorMessage = null)
              )
            }
            reload()
          }
        },
      )
    }.onFailure {
      if (!closed && navigationIdCounter == requestNavId) {
        updateState {
          it.copy(
            translation = it.translation.copy(isTranslated = false, isTranslating = false, errorMessage = null)
          )
        }
        reload()
      }
    }
  }

  override fun restoreSessionState(serialized: String) {
    restoreSessionStateWithResult(serialized)
  }

  override fun restoreSessionStateWithResult(serialized: String): Boolean {
    if (closed || isPrivate || serialized.isBlank()) return false
    val parsed = runCatching { SessionState.fromString(serialized) }.getOrNull() ?: return false
    val activeSession = session
    lastSerializedStateObject = null
    lastSerializedStateString = null
    if (activeSession != null && activeSession.isOpen) {
      activeSession.restoreState(parsed)
    } else {
      pendingSerializedState = serialized
      latestSessionState = parsed
    }
    return true
  }

  override fun prepareNewWindowSession(): GeckoSession? {
    if (closed) return null
    val existing = session
    if (existing != null && !existing.isOpen) return existing
    return createGeckoSession().also { session = it }
  }

  override fun setReaderModeActive(active: Boolean) {
    if (closed) return
    updateState { it.copy(isReaderModeActive = active) }
  }

  override fun setGroupId(groupId: TabGroupId?) {
    if (closed) return
    updateState { it.copy(groupId = groupId) }
  }

  override fun setSessionActive(active: Boolean) {
    if (closed) return
    if (pendingActive == active && session?.isOpen != true) return
    pendingActive = active
    val activeSession = session?.takeIf { it.isOpen } ?: return
    activeSession.setActive(active)
    runCatching {
      runtimeProvider.currentRuntimeOrNull()?.webExtensionController?.setTabActive(activeSession, active)
    }
  }

  override fun setPriorityHigh(high: Boolean) {
    if (closed) return
    if (pendingPriorityHigh == high && session?.isOpen != true) return
    pendingPriorityHigh = high
    session?.takeIf { it.isOpen }?.setPriorityHint(
      if (high) GeckoSession.PRIORITY_HIGH else GeckoSession.PRIORITY_DEFAULT
    )
  }

  override fun flushSessionState(): String? {
    if (isPrivate) return null
    val raw = latestSessionState ?: return pendingSerializedState ?: _state.value.serializedSessionState
    if (raw === lastSerializedStateObject && lastSerializedStateString != null) {
      return lastSerializedStateString
    }
    val serialized = runCatching { raw.toString() }.getOrNull() ?: return _state.value.serializedSessionState
    lastSerializedStateObject = raw
    lastSerializedStateString = serialized
    if (serialized != _state.value.serializedSessionState) {
      updateState { it.copy(serializedSessionState = serialized) }
    }
    return serialized
  }

  override fun hibernate() {
    if (closed || isPrivate) return
    val activeSession = session ?: return
    if (!activeSession.isOpen) return
    flushSessionState()?.let { pendingSerializedState = it }
    cancelLoadingTimers()
    exitFullScreenIfActive()
    hibernated = true
    disposeCurrentSession()
    updateState { it.copy(isSessionOpen = false, isLoading = false) }
  }

  override fun close() {
    if (closed) return
    closed = true
    cancelLoadingTimers()
    cancelTranslationTimer()
    exitFullScreenIfActive()
    pendingLoadPreviousUrl = null
    pendingRedirectTargetUrl = null
    lastSecurityHost = null
    historyTracker.clear()
    latestSessionState = null
    lastSerializedStateObject = null
    lastSerializedStateString = null
    pendingSerializedState = null
    disposeCurrentSession()
    updateState {
      it.copy(isSessionOpen = false, isLoading = false, canGoBack = false, canGoForward = false)
    }
  }

  override fun markActive(timestampMillis: Long) {
    if (closed) return
    updateState { it.copy(lastActiveAtMillis = timestampMillis) }
  }

  override fun asGeckoSessionOrNull(): GeckoSession? = if (closed) null else session

  private fun createGeckoSession(): GeckoSession =
    GeckoSession(sessionSettings).apply {
      setHistoryDelegate(historyDelegate)
      setNavigationDelegate(navigationDelegate)
      setProgressDelegate(progressDelegate)
      setContentDelegate(contentDelegate)
      setContentBlockingDelegate(contentBlockingDelegate)
      setPromptDelegate(promptDelegate)
      setPermissionDelegate(permissionDelegate)
      setSelectionActionDelegate(selectionActionDelegate)
      setTranslationsSessionDelegate(translationDelegate)
    }

  private fun handleSessionTerminated(message: String) {
    if (closed) return
    cancelLoadingTimers()
    exitFullScreenIfActive()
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
    cancelLoadingTimers()
    cancelTranslationTimer()
    val activeSession = session ?: return
    session = null
    sessionTranslation = null
    activeSession.historyDelegate = null
    activeSession.navigationDelegate = null
    activeSession.progressDelegate = null
    activeSession.contentDelegate = null
    activeSession.contentBlockingDelegate = null
    activeSession.promptDelegate = null
    activeSession.permissionDelegate = null
    activeSession.selectionActionDelegate = null
    activeSession.translationsSessionDelegate = null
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

  private fun exitFullScreenIfActive() {
    if (isFullScreenActive) {
      isFullScreenActive = false
      sessionCallbacks.onFullScreenChanged(id, false)
    }
  }

  private fun pageHostOrDefault(): String =
    UrlInputParser.extractDomain(_state.value.url).ifBlank { "Sitio web" }

  private fun flattenChoices(
    choices: Array<out PromptDelegate.ChoicePrompt.Choice>?,
    indentLevel: Int,
  ): List<ChoicePromptItem> {
    if (choices.isNullOrEmpty()) return emptyList()
    val result = mutableListOf<ChoicePromptItem>()
    choices.forEach { choice ->
      val children = choice.items
      val hasChildren = !children.isNullOrEmpty()
      result +=
        ChoicePromptItem(
          id = choice.id.orEmpty(),
          label = choice.label.orEmpty(),
          selected = choice.selected,
          disabled = choice.disabled || hasChildren,
          isGroupHeader = hasChildren,
          isSeparator = choice.separator,
          indentLevel = indentLevel,
        )
      if (hasChildren) {
        result += flattenChoices(children, indentLevel = indentLevel + 1)
      }
    }
    return result
  }

  companion object {
    private const val PROGRESS_COMPLETE_SETTLE_DELAY_MS = 250L
    private const val LOADING_WATCHDOG_TIMEOUT_MS = 8_000L
    private const val TRANSLATION_WATCHDOG_TIMEOUT_MS = 60_000L
    private const val MAX_INTERNAL_HISTORY = 60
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
  val certInfo =
    certificate?.let { cert ->
      CertificateInfo(
        subject = cert.subjectX500Principal?.name?.takeIf { it.isNotBlank() },
        issuer = cert.issuerX500Principal?.name?.takeIf { it.isNotBlank() },
        validFromMillis = cert.notBefore?.time,
        validToMillis = cert.notAfter?.time,
      )
    }
  return BrowserSecurityState(
    status = status,
    host = host.takeIf { it.isNotBlank() },
    origin = origin?.takeIf { it.isNotBlank() },
    isException = isException,
    certificate = certInfo,
  )
}

private fun Int.toBrowserPermissionKind(): BrowserPermissionKind? =
  when (this) {
    PermissionDelegate.PERMISSION_GEOLOCATION -> BrowserPermissionKind.LOCATION
    PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> BrowserPermissionKind.NOTIFICATIONS
    else -> null
  }

private val UTF8_FILENAME_REGEX = Regex("filename\\*=UTF-8''([^;]+)", RegexOption.IGNORE_CASE)
private val PLAIN_FILENAME_REGEX = Regex("filename=\"?([^\";]+)\"?", RegexOption.IGNORE_CASE)
private val UNSAFE_FILENAME_CHARS_REGEX = Regex("[\\\\/:*?\"<>|]")

private fun extractFileName(
  uri: String,
  contentDisposition: String?,
  mimeType: String?,
): String {
  if (!contentDisposition.isNullOrBlank()) {
    val utf8Match = UTF8_FILENAME_REGEX.find(contentDisposition)
    if (utf8Match != null) {
      val decoded = runCatching {
        URLDecoder.decode(utf8Match.groupValues[1].trim(), StandardCharsets.UTF_8.name())
      }.getOrNull()
      if (!decoded.isNullOrBlank()) return sanitizeFileName(decoded)
    }
    val plainMatch = PLAIN_FILENAME_REGEX.find(contentDisposition)
    if (plainMatch != null) {
      val candidate = plainMatch.groupValues[1].trim()
      if (candidate.isNotBlank()) return sanitizeFileName(candidate)
    }
  }
  val pathPart = uri.substringBefore('?').substringBefore('#').substringAfterLast('/').trim()
  if (pathPart.isNotBlank() && pathPart.contains('.')) {
    val decoded = runCatching { URLDecoder.decode(pathPart, StandardCharsets.UTF_8.name()) }.getOrDefault(pathPart)
    return sanitizeFileName(decoded)
  }
  val ext =
    when {
      mimeType == null -> "bin"
      mimeType.contains("pdf") -> "pdf"
      mimeType.contains("png") -> "png"
      mimeType.contains("jpeg") || mimeType.contains("jpg") -> "jpg"
      mimeType.contains("zip") -> "zip"
      mimeType.contains("json") -> "json"
      mimeType.contains("plain") -> "txt"
      else -> "bin"
    }
  return "descarga_veyra.$ext"
}

private fun sanitizeFileName(raw: String): String =
  raw.replace(UNSAFE_FILENAME_CHARS_REGEX, "_").trim().ifBlank { "descarga_veyra.bin" }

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
