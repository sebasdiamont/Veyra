package com.sebasdiamont.veyra.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.data.repository.LocalBrowserRepository
import com.sebasdiamont.veyra.core.engine.BrowserSessionManager
import com.sebasdiamont.veyra.core.engine.BrowserSessionSnapshot
import com.sebasdiamont.veyra.core.engine.BrowserTabId
import com.sebasdiamont.veyra.core.engine.BrowserTabState
import com.sebasdiamont.veyra.core.engine.UrlInputParser
import com.sebasdiamont.veyra.core.engine.UrlParseResult
import com.sebasdiamont.veyra.core.sync.AuthSessionProvider
import com.sebasdiamont.veyra.core.sync.activeOwnerUid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.GeckoSession

data class BrowserUiState(
  val tabs: List<BrowserTabState> = emptyList(),
  val activeTabId: BrowserTabId? = null,
  val activeOwnerUid: String? = null,
  val bookmarks: List<BookmarkEntity> = emptyList(),
  val inputErrorMessage: String? = null,
  val noticeMessage: String? = null,
) {
  val activeTab: BrowserTabState?
    get() = activeTabId?.let { id -> tabs.firstOrNull { it.id == id } }

  val tabCount: Int
    get() = tabs.size

  val canBookmarkCurrentPage: Boolean
    get() {
      val url = activeTab?.url?.trim().orEmpty()
      return url.startsWith("http://", ignoreCase = true) ||
        url.startsWith("https://", ignoreCase = true)
    }

  val isCurrentPageBookmarked: Boolean
    get() {
      val url = activeTab?.url?.trim().orEmpty()
      if (url.isEmpty()) return false
      return bookmarks.any { it.url.equals(url, ignoreCase = false) }
    }
}

private data class BrowserFeedbackState(
  val inputErrorMessage: String? = null,
  val noticeMessage: String? = null,
)

private data class RecordedVisitMemo(
  val url: String,
  val recordedAtMillis: Long,
)

class BrowserViewModel(
  private val sessionManager: BrowserSessionManager,
  private val localBrowserRepository: LocalBrowserRepository,
  private val authSessionProvider: AuthSessionProvider,
  private val clockMillis: () -> Long = System::currentTimeMillis,
  private val redirectDedupWindowMillis: Long = DEFAULT_REDIRECT_DEDUP_WINDOW_MS,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

  private val inputErrorMessageFlow = MutableStateFlow<String?>(null)
  private val noticeMessageFlow = MutableStateFlow<String?>(null)

  private val lastRecordedVisitByTab = mutableMapOf<BrowserTabId, RecordedVisitMemo>()
  private val wasTabLoading = mutableMapOf<BrowserTabId, Boolean>()

  @OptIn(ExperimentalCoroutinesApi::class)
  private val ownerBookmarksFlow =
    authSessionProvider.sessionState
      .map { it.activeOwnerUid }
      .distinctUntilChanged()
      .flatMapLatest { ownerUid -> localBrowserRepository.observeBookmarksForOwner(ownerUid) }

  private val feedbackFlow =
    combine(inputErrorMessageFlow, noticeMessageFlow) { error, notice ->
      BrowserFeedbackState(inputErrorMessage = error, noticeMessage = notice)
    }

  val uiState: StateFlow<BrowserUiState> =
    combine(
        sessionManager.snapshot,
        authSessionProvider.sessionState.map { it.activeOwnerUid }.distinctUntilChanged(),
        ownerBookmarksFlow,
        feedbackFlow,
      ) { snapshot, ownerUid, bookmarks, feedback ->
        BrowserUiState(
          tabs = snapshot.tabs,
          activeTabId = snapshot.activeTabId,
          activeOwnerUid = ownerUid,
          bookmarks = bookmarks,
          inputErrorMessage = feedback.inputErrorMessage,
          noticeMessage = feedback.noticeMessage,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue =
          BrowserUiState(
            tabs = sessionManager.snapshot.value.tabs,
            activeTabId = sessionManager.snapshot.value.activeTabId,
            activeOwnerUid = authSessionProvider.sessionState.value.activeOwnerUid,
          ),
      )

  init {
    viewModelScope.launch {
      var previousOwnerUid: String? = authSessionProvider.sessionState.value.activeOwnerUid
      authSessionProvider.sessionState
        .map { it.activeOwnerUid }
        .distinctUntilChanged()
        .collect { nextOwnerUid ->
          if (nextOwnerUid != previousOwnerUid) {
            lastRecordedVisitByTab.clear()
            previousOwnerUid = nextOwnerUid
          }
        }
    }

    viewModelScope.launch {
      sessionManager.snapshot.collect { snapshot ->
        observeSettledVisits(snapshot)
      }
    }
  }

  /** Returns the underlying real [GeckoSession] for [tabId] without transferring ownership. */
  fun getGeckoSessionOrNull(tabId: BrowserTabId? = null): GeckoSession? =
    sessionManager.getGeckoSessionOrNull(tabId)

  /** Ensures at least one tab exists without loading a blank error or replacing existing tabs. */
  fun ensureActiveTab() {
    viewModelScope.launch(Dispatchers.Main.immediate) {
      sessionManager.ensureActiveTab(openImmediately = false)
    }
  }

  /**
   * Parses user input (URL vs. search) and navigates on the main thread so GeckoView runtime and
   * session initialization remain thread-safe. Returns `true` when navigation starts.
   */
  fun submitInput(rawInput: String, openInNewTab: Boolean = false): Boolean {
    val parsed = UrlInputParser().parse(rawInput)
    if (parsed is UrlParseResult.Rejected) {
      inputErrorMessageFlow.value = parsed.reason
      return false
    }
    inputErrorMessageFlow.value = null
    noticeMessageFlow.value = null
    viewModelScope.launch(Dispatchers.Main.immediate) {
      val targetTabId =
        if (openInNewTab) {
          sessionManager.createTab(select = true, openImmediately = false)
        } else {
          sessionManager.ensureActiveTab(openImmediately = false)
        }
      val result = sessionManager.loadInput(rawInput = rawInput, tabId = targetTabId)
      if (result is UrlParseResult.Rejected) {
        inputErrorMessageFlow.value = result.reason
      }
    }
    return true
  }

  fun openNewTab(initialUrl: String? = null) {
    inputErrorMessageFlow.value = null
    viewModelScope.launch(Dispatchers.Main.immediate) {
      sessionManager.createTab(
        initialUrl = initialUrl,
        select = true,
        openImmediately = false,
      )
    }
  }

  fun selectTab(tabId: BrowserTabId) {
    inputErrorMessageFlow.value = null
    viewModelScope.launch(Dispatchers.Main.immediate) {
      sessionManager.selectTab(tabId)
    }
  }

  fun closeTab(tabId: BrowserTabId) {
    lastRecordedVisitByTab.remove(tabId)
    wasTabLoading.remove(tabId)
    viewModelScope.launch(Dispatchers.Main.immediate) {
      sessionManager.closeTab(tabId)
    }
  }

  fun goBack() {
    inputErrorMessageFlow.value = null
    viewModelScope.launch(Dispatchers.Main.immediate) {
      sessionManager.goBack()
    }
  }

  fun goForward() {
    inputErrorMessageFlow.value = null
    viewModelScope.launch(Dispatchers.Main.immediate) {
      sessionManager.goForward()
    }
  }

  fun reloadOrStop() {
    inputErrorMessageFlow.value = null
    viewModelScope.launch(Dispatchers.Main.immediate) {
      if (sessionManager.activeTab?.isLoading == true) {
        sessionManager.stop()
      } else {
        sessionManager.reload()
      }
    }
  }

  fun reload() {
    inputErrorMessageFlow.value = null
    viewModelScope.launch(Dispatchers.Main.immediate) {
      sessionManager.reload()
    }
  }

  fun toggleBookmarkForCurrentPage() {
    val activeTab = sessionManager.activeTab
    val url = activeTab?.url?.trim().orEmpty()
    if (!isBookmarkableUrl(url)) {
      noticeMessageFlow.value = "Solo puedes guardar direcciones web http o https."
      return
    }
    val ownerUid = authSessionProvider.sessionState.value.activeOwnerUid
    viewModelScope.launch {
      try {
        val currentBookmarks =
          localBrowserRepository.observeBookmarksForOwner(ownerUid).first()
        val existing =
          currentBookmarks.firstOrNull {
            it.ownerUid == ownerUid && it.url == url
          }
        if (existing != null) {
          localBrowserRepository.deleteBookmark(existing.id)
          noticeMessageFlow.value = "Marcador eliminado."
        } else {
          localBrowserRepository.saveBookmarkForOwner(
            ownerUid = ownerUid,
            title = activeTab?.displayTitle.orEmpty().ifBlank { url },
            url = url,
          )
          noticeMessageFlow.value = "Página guardada en marcadores."
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        inputErrorMessageFlow.value =
          e.message?.takeIf { it.isNotBlank() } ?: "No se pudo actualizar el marcador."
      }
    }
  }

  fun openBookmark(bookmark: BookmarkEntity) {
    submitInput(bookmark.url, openInNewTab = false)
  }

  fun deleteBookmark(id: Long) {
    viewModelScope.launch {
      try {
        localBrowserRepository.deleteBookmark(id)
        noticeMessageFlow.value = "Marcador eliminado."
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        inputErrorMessageFlow.value =
          e.message?.takeIf { it.isNotBlank() } ?: "No se pudo eliminar el marcador."
      }
    }
  }

  fun dismissInputError() {
    inputErrorMessageFlow.value = null
  }

  fun dismissNotice() {
    noticeMessageFlow.value = null
  }

  /**
   * Records a local history visit only once a navigation has settled (finished loading without an
   * error), using the active owner UID and suppressing immediate redirect/reload duplicates.
   */
  private suspend fun observeSettledVisits(snapshot: BrowserSessionSnapshot) {
    val activeIds = snapshot.tabs.map { it.id }.toSet()
    lastRecordedVisitByTab.keys.retainAll(activeIds)
    wasTabLoading.keys.retainAll(activeIds)

    val ownerUid = authSessionProvider.sessionState.value.activeOwnerUid
    val now = clockMillis()

    snapshot.tabs.forEach { tab ->
      val previouslyLoading = wasTabLoading[tab.id] ?: false
      wasTabLoading[tab.id] = tab.isLoading

      if (tab.isLoading || tab.error != null) return@forEach
      val url = tab.url.trim()
      if (!isBookmarkableUrl(url)) return@forEach
      if (tab.progress < 100 && !previouslyLoading) return@forEach

      val previousMemo = lastRecordedVisitByTab[tab.id]
      val isImmediateDuplicate =
        previousMemo != null &&
          previousMemo.url == url &&
          (now - previousMemo.recordedAtMillis) < redirectDedupWindowMillis

      if (isImmediateDuplicate) return@forEach

      lastRecordedVisitByTab[tab.id] = RecordedVisitMemo(url = url, recordedAtMillis = now)
      val title = tab.displayTitle.ifBlank { url }
      withContext(ioDispatcher) {
        try {
          localBrowserRepository.recordVisitForOwner(
            ownerUid = ownerUid,
            title = title,
            url = url,
          )
        } catch (e: CancellationException) {
          throw e
        } catch (_: Exception) {
          // Keep browsing uninterrupted if local history write fails transiently.
        }
      }
    }
  }

  private fun isBookmarkableUrl(url: String): Boolean =
    url.startsWith("http://", ignoreCase = true) ||
      url.startsWith("https://", ignoreCase = true)

  class Factory(
    private val sessionManager: BrowserSessionManager,
    private val localBrowserRepository: LocalBrowserRepository,
    private val authSessionProvider: AuthSessionProvider,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      require(modelClass.isAssignableFrom(BrowserViewModel::class.java)) {
        "Unknown ViewModel class: ${modelClass.name}"
      }
      return BrowserViewModel(
        sessionManager = sessionManager,
        localBrowserRepository = localBrowserRepository,
        authSessionProvider = authSessionProvider,
      ) as T
    }
  }

  companion object {
    const val DEFAULT_REDIRECT_DEDUP_WINDOW_MS: Long = 4_000L
  }
}
