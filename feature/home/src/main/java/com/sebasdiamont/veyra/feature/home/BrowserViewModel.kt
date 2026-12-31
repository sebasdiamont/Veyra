package com.sebasdiamont.veyra.feature.home

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sebasdiamont.veyra.core.data.downloads.BrowserDownloadManager
import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.data.local.BookmarkFolderEntity
import com.sebasdiamont.veyra.core.data.local.DownloadRecordEntity
import com.sebasdiamont.veyra.core.data.local.HistoryEntryEntity
import com.sebasdiamont.veyra.core.data.local.ReadingListItemEntity
import com.sebasdiamont.veyra.core.data.local.SavedTabEntity
import com.sebasdiamont.veyra.core.data.local.SitePermissionRecordEntity
import com.sebasdiamont.veyra.core.data.local.TabGroupEntity
import com.sebasdiamont.veyra.core.data.preferences.BrowserPreferences
import com.sebasdiamont.veyra.core.data.preferences.BrowserPreferencesStore
import com.sebasdiamont.veyra.core.data.preferences.BrowserShortcutId
import com.sebasdiamont.veyra.core.data.preferences.HomeShortcutItem
import com.sebasdiamont.veyra.core.data.preferences.LinkOpenBehavior
import com.sebasdiamont.veyra.core.data.preferences.StartupBehavior
import com.sebasdiamont.veyra.core.data.preferences.ToolbarLayoutEditor
import com.sebasdiamont.veyra.core.data.preferences.ToolbarZone
import com.sebasdiamont.veyra.core.data.repository.BrowserDownloadsRepository
import com.sebasdiamont.veyra.core.data.repository.BrowserLibraryRepository
import com.sebasdiamont.veyra.core.data.repository.BrowserSitePermissionsRepository
import com.sebasdiamont.veyra.core.data.repository.BrowserTabPersistenceRepository
import com.sebasdiamont.veyra.core.data.repository.LocalBrowserRepository
import com.sebasdiamont.veyra.core.engine.ActiveExtensionPopup
import com.sebasdiamont.veyra.core.engine.ArticleExtractor
import com.sebasdiamont.veyra.core.engine.BrowserExtensionInfo
import com.sebasdiamont.veyra.core.engine.BrowserPermissionKind
import com.sebasdiamont.veyra.core.engine.BrowserSessionManager
import com.sebasdiamont.veyra.core.engine.BrowserSessionSnapshot
import com.sebasdiamont.veyra.core.engine.BrowserTabId
import com.sebasdiamont.veyra.core.engine.BrowsingDataSelection
import com.sebasdiamont.veyra.core.engine.GeckoRuntimeProvider
import com.sebasdiamont.veyra.core.engine.GeckoWebExtensionManager
import com.sebasdiamont.veyra.core.engine.IncomingDownload
import com.sebasdiamont.veyra.core.engine.PageContextMenuTarget
import com.sebasdiamont.veyra.core.engine.PendingExtensionInstallPrompt
import com.sebasdiamont.veyra.core.engine.PendingPermissionPrompt
import com.sebasdiamont.veyra.core.engine.PendingWebPrompt
import com.sebasdiamont.veyra.core.engine.PermissionDecision
import com.sebasdiamont.veyra.core.engine.PersistedTabSnapshot
import com.sebasdiamont.veyra.core.engine.SearchEngineConfig
import com.sebasdiamont.veyra.core.engine.TabGroup
import com.sebasdiamont.veyra.core.engine.TabGroupColor
import com.sebasdiamont.veyra.core.engine.TabGroupId
import com.sebasdiamont.veyra.core.engine.TextSelectionTarget
import com.sebasdiamont.veyra.core.engine.TrackingProtectionMode
import com.sebasdiamont.veyra.core.engine.TranslationLanguageOption
import com.sebasdiamont.veyra.core.engine.UrlInputParser
import com.sebasdiamont.veyra.core.engine.UrlParseResult
import com.sebasdiamont.veyra.core.sync.AuthSessionProvider
import com.sebasdiamont.veyra.core.sync.activeOwnerUid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.GeckoSession

private data class BrowserFeedbackState(
  val inputErrorMessage: String? = null,
  val noticeMessage: String? = null,
)

private data class BrowserOverlayState(
  val readerState: ReaderUiState = ReaderUiState(),
  val duplicateDownloadPrompt: DuplicateDownloadPrompt? = null,
  val contextMenuState: BrowserContextMenuState? = null,
  val textSelectionState: BrowserTextSelectionState? = null,
  val pendingPermissionPrompt: PendingPermissionPrompt? = null,
  val pendingWebPrompt: PendingWebPrompt? = null,
  val isPageFullScreen: Boolean = false,
)

private data class BrowserLibrarySlice(
  val ownerUid: String? = null,
  val bookmarks: List<BookmarkEntity> = emptyList(),
  val folders: List<BookmarkFolderEntity> = emptyList(),
  val readingList: List<ReadingListItemEntity> = emptyList(),
  val history: List<HistoryEntryEntity> = emptyList(),
)

private data class BrowserSystemSlice(
  val downloads: List<DownloadRecordEntity> = emptyList(),
  val sitePermissions: List<SitePermissionRecordEntity> = emptyList(),
  val preferences: BrowserPreferences = BrowserPreferences(),
  val translationLanguages: List<TranslationLanguageOption> =
    GeckoRuntimeProvider.defaultTranslationLanguages(),
)

private data class BrowserExtensionSlice(
  val extensions: List<BrowserExtensionInfo> = emptyList(),
  val pendingPrompt: PendingExtensionInstallPrompt? = null,
  val activePopup: ActiveExtensionPopup? = null,
  val isBusy: Boolean = false,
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
  private val runtimeProvider: GeckoRuntimeProvider? = null,
  private val preferencesStore: BrowserPreferencesStore? = null,
  private val libraryRepository: BrowserLibraryRepository? = null,
  private val downloadsRepository: BrowserDownloadsRepository? = null,
  private val tabPersistenceRepository: BrowserTabPersistenceRepository? = null,
  private val sitePermissionsRepository: BrowserSitePermissionsRepository? = null,
  private val downloadManager: BrowserDownloadManager? = null,
  private val articleExtractor: ArticleExtractor? = null,
  private val extensionManager: GeckoWebExtensionManager? = null,
) : ViewModel() {

  private val inputErrorMessageFlow = MutableStateFlow<String?>(null)
  private val noticeMessageFlow = MutableStateFlow<String?>(null)
  private val omniboxQueryFlow = MutableStateFlow("")
  private val overlayStateFlow = MutableStateFlow(BrowserOverlayState())
  private val translationLanguagesFlow =
    MutableStateFlow(GeckoRuntimeProvider.defaultTranslationLanguages())
  private val latestPrefsFlow = MutableStateFlow(BrowserPreferences())
  private val _shouldAutoOpenRestoredBrowser = MutableStateFlow(false)
  val shouldAutoOpenRestoredBrowser: StateFlow<Boolean> = _shouldAutoOpenRestoredBrowser.asStateFlow()

  private val lastRecordedVisitByTab = mutableMapOf<BrowserTabId, RecordedVisitMemo>()
  private val wasTabLoading = mutableMapOf<BrowserTabId, Boolean>()
  private var sessionRestoreAttempted = false
  private var persistJob: Job? = null
  private val persistMutex = Mutex()
  private var lastPersistedGroups: List<TabGroupEntity>? = null
  private var lastPersistedTabsById: Map<String, SavedTabEntity> = emptyMap()
  private var fullScreenTabId: BrowserTabId? = null

  private val ownerUidFlow =
    authSessionProvider.sessionState
      .map { it.activeOwnerUid }
      .distinctUntilChanged()

  @OptIn(ExperimentalCoroutinesApi::class)
  private val ownerBookmarksFlow =
    ownerUidFlow.flatMapLatest { ownerUid -> localBrowserRepository.observeBookmarksForOwner(ownerUid) }

  @OptIn(ExperimentalCoroutinesApi::class)
  private val ownerFoldersFlow =
    ownerUidFlow.flatMapLatest { ownerUid ->
      libraryRepository?.observeFoldersForOwner(ownerUid) ?: flowOf(emptyList())
    }

  @OptIn(ExperimentalCoroutinesApi::class)
  private val ownerReadingListFlow =
    ownerUidFlow.flatMapLatest { ownerUid ->
      libraryRepository?.observeReadingListForOwner(ownerUid) ?: flowOf(emptyList())
    }

  @OptIn(ExperimentalCoroutinesApi::class)
  private val ownerHistoryFlow =
    ownerUidFlow.flatMapLatest { ownerUid -> localBrowserRepository.observeHistoryForOwner(ownerUid) }

  private val librarySliceFlow =
    combine(
      ownerUidFlow,
      ownerBookmarksFlow,
      ownerFoldersFlow,
      ownerReadingListFlow,
      ownerHistoryFlow,
    ) { ownerUid, bookmarks, folders, readingList, history ->
      BrowserLibrarySlice(
        ownerUid = ownerUid,
        bookmarks = bookmarks,
        folders = folders,
        readingList = readingList,
        history = history,
      )
    }

  private val preferencesFlow = preferencesStore?.preferences ?: flowOf(BrowserPreferences())
  private val downloadsFlow = downloadsRepository?.downloads ?: flowOf(emptyList())
  private val permissionsFlow = sitePermissionsRepository?.permissions ?: flowOf(emptyList())

  private val systemSliceFlow =
    combine(
      downloadsFlow,
      permissionsFlow,
      preferencesFlow,
      translationLanguagesFlow,
    ) { downloads, perms, prefs, langs ->
      BrowserSystemSlice(
        downloads = downloads,
        sitePermissions = perms,
        preferences = prefs,
        translationLanguages = langs,
      )
    }

  private val feedbackFlow =
    combine(inputErrorMessageFlow, noticeMessageFlow) { error, notice ->
      BrowserFeedbackState(inputErrorMessage = error, noticeMessage = notice)
    }

  @OptIn(FlowPreview::class)
  private val debouncedOmniboxQueryFlow =
    omniboxQueryFlow
      .debounce { query -> if (query.isBlank()) 0L else 90L }
      .distinctUntilChanged()

  private val suggestionsFlow =
    combine(
      debouncedOmniboxQueryFlow,
      ownerBookmarksFlow,
      ownerHistoryFlow,
      preferencesFlow,
    ) { query, bookmarks, history, prefs ->
      if (query.isBlank() || prefs.ultraOptimizationEnabled ||
        (!prefs.searchSuggestionsEnabled && !prefs.historySuggestionsEnabled)
      ) {
        emptyList()
      } else {
        buildSuggestions(query = query, bookmarks = bookmarks, history = history, prefs = prefs)
      }
    }.flowOn(ioDispatcher)

  private val extensionSliceFlow =
    if (extensionManager != null) {
      combine(
        extensionManager.extensions,
        extensionManager.pendingInstallPrompt,
        extensionManager.activePopup,
        extensionManager.isBusy,
      ) { list, prompt, popup, busy ->
        BrowserExtensionSlice(
          extensions = list,
          pendingPrompt = prompt,
          activePopup = popup,
          isBusy = busy,
        )
      }
    } else {
      flowOf(BrowserExtensionSlice())
    }

  val preferencesState: StateFlow<BrowserPreferences> =
    preferencesFlow
      .distinctUntilChanged()
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BrowserPreferences(),
      )

  val tabsState: StateFlow<BrowserTabsUiSlice> =
    combine(sessionManager.snapshot, sessionManager.thumbnailsVersion) { snapshot, tv ->
      BrowserTabsUiSlice(
        tabs = snapshot.tabs,
        activeTabId = snapshot.activeTabId,
        groups = snapshot.groups,
        recentlyClosedTabs = snapshot.recentlyClosedTabs,
        hasPreviousTabInStack = snapshot.hasPreviousTabInStack,
        thumbnailsVersion = tv,
      )
    }
      .distinctUntilChanged()
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue =
          BrowserTabsUiSlice(
            tabs = sessionManager.snapshot.value.tabs,
            activeTabId = sessionManager.snapshot.value.activeTabId,
            groups = sessionManager.snapshot.value.groups,
            recentlyClosedTabs = sessionManager.snapshot.value.recentlyClosedTabs,
            hasPreviousTabInStack = sessionManager.snapshot.value.hasPreviousTabInStack,
          ),
      )

  val activeTabState: StateFlow<com.sebasdiamont.veyra.core.engine.BrowserTabState?> =
    sessionManager.snapshot
      .map { it.activeTab }
      .distinctUntilChanged()
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = sessionManager.snapshot.value.activeTab,
      )

  val libraryState: StateFlow<BrowserLibraryUiSlice> =
    librarySliceFlow
      .map { lib ->
        BrowserLibraryUiSlice(
          activeOwnerUid = lib.ownerUid,
          bookmarks = lib.bookmarks,
          bookmarkFolders = lib.folders,
          readingList = lib.readingList,
          history = lib.history,
        )
      }
      .distinctUntilChanged()
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue =
          BrowserLibraryUiSlice(
            activeOwnerUid = authSessionProvider.sessionState.value.activeOwnerUid,
          ),
      )

  val downloadsState: StateFlow<List<DownloadRecordEntity>> =
    downloadsFlow
      .distinctUntilChanged()
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
      )

  val sitePermissionsState: StateFlow<List<SitePermissionRecordEntity>> =
    permissionsFlow
      .distinctUntilChanged()
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
      )

  val translationLanguagesState: StateFlow<List<TranslationLanguageOption>> =
    translationLanguagesFlow.asStateFlow()

  val extensionsState: StateFlow<BrowserExtensionsUiSlice> =
    extensionSliceFlow
      .map { ext ->
        BrowserExtensionsUiSlice(
          extensions = ext.extensions,
          pendingExtensionInstallPrompt = ext.pendingPrompt,
          activeExtensionPopup = ext.activePopup,
          extensionsBusy = ext.isBusy,
        )
      }
      .distinctUntilChanged()
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BrowserExtensionsUiSlice(),
      )

  val overlayState: StateFlow<BrowserOverlaysUiSlice> =
    combine(suggestionsFlow, overlayStateFlow, feedbackFlow) { sug, overlays, feedback ->
      BrowserOverlaysUiSlice(
        suggestions = sug,
        readerState = overlays.readerState,
        duplicateDownloadPrompt = overlays.duplicateDownloadPrompt,
        contextMenuState = overlays.contextMenuState,
        textSelectionState = overlays.textSelectionState,
        pendingPermissionPrompt = overlays.pendingPermissionPrompt,
        pendingWebPrompt = overlays.pendingWebPrompt,
        isPageFullScreen = overlays.isPageFullScreen,
        inputErrorMessage = feedback.inputErrorMessage,
        noticeMessage = feedback.noticeMessage,
      )
    }
      .distinctUntilChanged()
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BrowserOverlaysUiSlice(),
      )

  val uiState: StateFlow<BrowserUiState> =
    combine(
      combine(sessionManager.snapshot, sessionManager.thumbnailsVersion) { snap, tv -> snap to tv },
      librarySliceFlow,
      systemSliceFlow,
      combine(feedbackFlow, overlayStateFlow, suggestionsFlow) { fb, ov, sug ->
        Triple(fb, ov, sug)
      },
      extensionSliceFlow,
    ) { (snapshot, thumbnailsVersion), library, system, (feedback, overlays, suggestions), extSlice ->
      BrowserUiState(
        tabs = snapshot.tabs,
        activeTabId = snapshot.activeTabId,
        groups = snapshot.groups,
        recentlyClosedTabs = snapshot.recentlyClosedTabs,
        hasPreviousTabInStack = snapshot.hasPreviousTabInStack,
        thumbnailsVersion = thumbnailsVersion,
        activeOwnerUid = library.ownerUid,
        bookmarks = library.bookmarks,
        bookmarkFolders = library.folders,
        readingList = library.readingList,
        history = library.history,
        downloads = system.downloads,
        sitePermissions = system.sitePermissions,
        preferences = system.preferences,
        suggestions = suggestions,
        translationLanguages = system.translationLanguages,
        extensions = extSlice.extensions,
        pendingExtensionInstallPrompt = extSlice.pendingPrompt,
        activeExtensionPopup = extSlice.activePopup,
        extensionsBusy = extSlice.isBusy,
        readerState = overlays.readerState,
        duplicateDownloadPrompt = overlays.duplicateDownloadPrompt,
        contextMenuState = overlays.contextMenuState,
        textSelectionState = overlays.textSelectionState,
        pendingPermissionPrompt = overlays.pendingPermissionPrompt,
        pendingWebPrompt = overlays.pendingWebPrompt,
        isPageFullScreen = overlays.isPageFullScreen,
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
            hasPreviousTabInStack = sessionManager.snapshot.value.hasPreviousTabInStack,
            activeOwnerUid = authSessionProvider.sessionState.value.activeOwnerUid,
          ),
      )

  init {
    viewModelScope.launch {
      preferencesFlow.collect { prefs ->
        latestPrefsFlow.value = prefs
        val engine = SearchEngineConfig.fromKey(prefs.searchEngineKey, prefs.customSearchTemplate)
        sessionManager.updateSearchEngine(engine)
      }
    }

    viewModelScope.launch {
      var previousOwnerUid: String? = authSessionProvider.sessionState.value.activeOwnerUid
      ownerUidFlow.collect { nextOwnerUid ->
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

    extensionManager?.let { mgr ->
      viewModelScope.launch {
        mgr.statusMessage.collect { msg ->
          if (!msg.isNullOrBlank()) {
            noticeMessageFlow.value = msg
            mgr.dismissStatusMessage()
          }
        }
      }
    }

    restorePersistedSessionIfEnabled()
  }

  private fun currentParser(): UrlInputParser {
    val prefs = latestPrefsFlow.value
    return UrlInputParser(
      SearchEngineConfig.fromKey(prefs.searchEngineKey, prefs.customSearchTemplate)
    )
  }

  fun getGeckoSessionOrNull(tabId: BrowserTabId? = null): GeckoSession? =
    sessionManager.getGeckoSessionOrNull(tabId)

  fun getTabThumbnail(tabId: BrowserTabId): Bitmap? = sessionManager.getThumbnail(tabId)

  fun storeTabThumbnail(tabId: BrowserTabId, bitmap: Bitmap) {
    sessionManager.storeThumbnail(tabId, bitmap)
  }

  fun ensureActiveTab() {
    viewModelScope.launch(Dispatchers.Main.immediate) {
      val homePage = latestPrefsFlow.value.homePageUrl.trim()
      if (sessionManager.snapshot.value.tabs.isEmpty() && homePage.isNotBlank()) {
        sessionManager.createTab(initialUrl = homePage, select = true, openImmediately = false)
      } else {
        sessionManager.ensureActiveTab(openImmediately = false)
      }
    }
  }

  fun prewarmBrowserSession() {
    if (Build.FINGERPRINT.contains("robolectric", ignoreCase = true)) return
    viewModelScope.launch(Dispatchers.Main.immediate) {
      sessionManager.ensureActiveTab(openImmediately = true)
    }
  }

  fun updateOmniboxQuery(query: String) {
    omniboxQueryFlow.value = query
  }

  fun submitInput(rawInput: String, openInNewTab: Boolean = false): Boolean {
    val parsed = currentParser().parse(rawInput)
    if (parsed is UrlParseResult.Rejected) {
      inputErrorMessageFlow.value = parsed.reason
      return false
    }
    inputErrorMessageFlow.value = null
    noticeMessageFlow.value = null
    omniboxQueryFlow.value = ""
    viewModelScope.launch(Dispatchers.Main.immediate) {
      val activeTab = sessionManager.activeTab
      val targetTabId =
        if (openInNewTab) {
          sessionManager.createTab(
            select = true,
            openImmediately = false,
            isPrivate = activeTab?.isPrivate == true,
          )
        } else {
          sessionManager.ensureActiveTab(openImmediately = true)
        }
      val isTargetPrivate =
        if (openInNewTab) {
          activeTab?.isPrivate == true
        } else {
          sessionManager.snapshot.value.tabs.firstOrNull { it.id == targetTabId }?.isPrivate == true ||
            activeTab?.isPrivate == true
        }
      val result = sessionManager.loadInput(rawInput = rawInput, tabId = targetTabId)
      if (result is UrlParseResult.Rejected) {
        inputErrorMessageFlow.value = result.reason
      } else if (parsed is UrlParseResult.Search && !isTargetPrivate) {
        val ownerUid = authSessionProvider.sessionState.value.activeOwnerUid
        val now = clockMillis()
        lastRecordedVisitByTab[targetTabId] = RecordedVisitMemo(url = parsed.url, recordedAtMillis = now)
        launch(ioDispatcher) {
          runCatching {
            localBrowserRepository.recordVisitForOwner(
              ownerUid = ownerUid,
              title = "Búsqueda: ${parsed.query}",
              url = parsed.url,
            )
          }
        }
      }
      persistSessionSnapshotAsync()
    }
    return true
  }

  fun openExternalLink(url: String) {
    val useNewTab = latestPrefsFlow.value.linkOpenBehavior == LinkOpenBehavior.NEW_TAB
    submitInput(rawInput = url, openInNewTab = useNewTab)
  }

  fun openNewTab(
    initialUrl: String? = null,
    isPrivate: Boolean = false,
    select: Boolean = true,
    groupId: TabGroupId? = null,
    openerTabId: BrowserTabId? = null,
  ) {
    inputErrorMessageFlow.value = null
    viewModelScope.launch(Dispatchers.Main.immediate) {
      val resolvedUrl =
        initialUrl?.takeIf { it.isNotBlank() }
          ?: if (!isPrivate) latestPrefsFlow.value.homePageUrl.trim().takeIf { it.isNotBlank() } else null
      sessionManager.createTab(
        initialUrl = resolvedUrl,
        select = select,
        openImmediately = false,
        isPrivate = isPrivate,
        groupId = groupId,
        openerTabId = openerTabId,
      )
      if (!select) {
        noticeMessageFlow.value =
          if (isPrivate) "Pestaña privada abierta en segundo plano." else "Pestaña abierta en segundo plano."
      }
      persistSessionSnapshotAsync()
    }
  }

  fun openUrlInNewTab(url: String, isPrivate: Boolean) {
    openNewTab(
      initialUrl = url,
      isPrivate = isPrivate,
      select = true,
      openerTabId = sessionManager.activeTab?.id,
    )
  }

  fun selectTab(tabId: BrowserTabId) {
    inputErrorMessageFlow.value = null
    closeReaderMode()
    viewModelScope.launch(Dispatchers.Main.immediate) {
      sessionManager.selectTab(tabId)
      persistSessionSnapshotAsync()
    }
  }

  fun closeTab(tabId: BrowserTabId) {
    lastRecordedVisitByTab.remove(tabId)
    wasTabLoading.remove(tabId)
    viewModelScope.launch(Dispatchers.Main.immediate) {
      sessionManager.closeTab(tabId)
      if (sessionManager.snapshot.value.privateTabs.isEmpty()) {
        runtimeProvider?.clearPrivateSessionContext("private")
      }
      persistSessionSnapshotAsync()
    }
  }

  fun closeOtherTabs(keepTabId: BrowserTabId, samePrivateScopeOnly: Boolean = false) {
    viewModelScope.launch(Dispatchers.Main.immediate) {
      sessionManager.closeOtherTabs(keepTabId, samePrivateScopeOnly)
      persistSessionSnapshotAsync()
    }
  }

  fun closeAllTabs() {
    lastRecordedVisitByTab.clear()
    wasTabLoading.clear()
    viewModelScope.launch(Dispatchers.Main.immediate) {
      sessionManager.closeAllTabs()
      runtimeProvider?.clearPrivateSessionContext("private")
      persistSessionSnapshotAsync()
    }
  }

  fun closeAllPrivateTabs() {
    viewModelScope.launch(Dispatchers.Main.immediate) {
      sessionManager.closeAllPrivateTabs()
      runtimeProvider?.clearPrivateSessionContext("private")
      noticeMessageFlow.value = "Pestañas privadas cerradas y sesión temporal limpia."
    }
  }

  fun restoreLastClosedTab() {
    viewModelScope.launch(Dispatchers.Main.immediate) {
      val restored = sessionManager.restoreLastClosedTab()
      noticeMessageFlow.value =
        if (restored != null) "Pestaña cerrada restaurada." else "No hay pestañas recientes para restaurar."
      persistSessionSnapshotAsync()
    }
  }

  // --- Tab groups ---

  fun createTabGroup(name: String, color: TabGroupColor = TabGroupColor.PURPLE) {
    sessionManager.createGroup(name, color)
    persistSessionSnapshotAsync()
  }

  fun renameTabGroup(groupId: TabGroupId, name: String, color: TabGroupColor? = null) {
    sessionManager.renameGroup(groupId, name, color)
    persistSessionSnapshotAsync()
  }

  fun moveTabToGroup(tabId: BrowserTabId, groupId: TabGroupId?) {
    sessionManager.moveTabToGroup(tabId, groupId)
    persistSessionSnapshotAsync()
  }

  fun deleteTabGroup(groupId: TabGroupId) {
    sessionManager.deleteGroup(groupId)
    persistSessionSnapshotAsync()
  }

  // --- Navigation controls ---

  fun canGoBackNow(): Boolean =
    overlayStateFlow.value.readerState.isOpen || sessionManager.canGoBackOrReturnToOpener()

  fun goBack() {
    inputErrorMessageFlow.value = null
    if (overlayStateFlow.value.readerState.isOpen) {
      closeReaderMode()
      return
    }
    viewModelScope.launch(Dispatchers.Main.immediate) { sessionManager.goBack() }
  }

  fun goForward() {
    inputErrorMessageFlow.value = null
    viewModelScope.launch(Dispatchers.Main.immediate) { sessionManager.goForward() }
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
    viewModelScope.launch(Dispatchers.Main.immediate) { sessionManager.reload() }
  }

  fun toggleDesktopMode() {
    val active = sessionManager.activeTab ?: return
    val next = !active.isDesktopMode
    viewModelScope.launch(Dispatchers.Main.immediate) {
      sessionManager.setDesktopMode(next, active.id)
      noticeMessageFlow.value = if (next) "Vista de escritorio activada." else "Vista móvil activada."
      persistSessionSnapshotAsync()
    }
  }

  fun closeCurrentTab() {
    val active = sessionManager.activeTab ?: return
    closeTab(active.id)
  }

  fun duplicateCurrentTab() {
    val active = sessionManager.activeTab ?: return
    val targetUrl = active.url.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
    openNewTab(initialUrl = targetUrl, select = true, isPrivate = active.isPrivate, groupId = active.groupId)
  }

  fun toggleThemeLightDark() {
    val store = preferencesStore ?: return
    viewModelScope.launch(ioDispatcher) {
      store.update { prefs ->
        val nextTheme =
          when (prefs.themeModeKey) {
            "DARK" -> "LIGHT"
            "LIGHT" -> "DARK"
            else -> "DARK"
          }
        prefs.copy(themeModeKey = nextTheme)
      }
    }
  }

  fun clearCurrentSiteData() {
    clearBrowsingData(
      BrowsingDataSelection(history = false, cookies = true, cache = true, siteData = true),
      ClearDataRange.ALL_TIME,
    )
  }

  // --- Find in Page ---

  fun findInPage(query: String, backwards: Boolean = false) {
    viewModelScope.launch(Dispatchers.Main.immediate) {
      sessionManager.findInPage(query = query, backwards = backwards)
    }
  }

  fun clearFindInPage() {
    viewModelScope.launch(Dispatchers.Main.immediate) { sessionManager.clearFindInPage() }
  }

  // --- Inline on-device translation (no translate.goog redirects or CAPTCHAs) ---

  fun refreshTranslationLanguages() {
    val provider = runtimeProvider
    if (provider == null) {
      translationLanguagesFlow.value = GeckoRuntimeProvider.defaultTranslationLanguages()
      return
    }
    provider.listSupportedTranslationLanguages { langs ->
      translationLanguagesFlow.value = langs
    }
  }

  fun translateCurrentPage(targetLang: String) {
    val active = sessionManager.activeTab ?: return
    translateCurrentPage(sourceLang = active.translation.selectedSourceLang, targetLang = targetLang)
  }

  fun translateCurrentPage(sourceLang: String?, targetLang: String) {
    val active = sessionManager.activeTab ?: return
    val currentUrl = active.url.trim()
    if (!isBookmarkableUrl(currentUrl)) {
      noticeMessageFlow.value = "Solo puedes traducir páginas web http o https."
      return
    }
    viewModelScope.launch(Dispatchers.Main.immediate) {
      sessionManager.translatePage(sourceLang = sourceLang, targetLang = targetLang, tabId = active.id)
    }
  }

  fun restoreOriginalLanguage() {
    val active = sessionManager.activeTab ?: return
    viewModelScope.launch(Dispatchers.Main.immediate) {
      sessionManager.restoreOriginalLanguage(tabId = active.id)
    }
  }

  // --- Reader Mode ---

  fun toggleReaderMode() {
    if (overlayStateFlow.value.readerState.isOpen) {
      closeReaderMode()
      return
    }
    val tab = sessionManager.activeTab ?: return
    val extractor = articleExtractor
    if (extractor == null) {
      noticeMessageFlow.value = "El modo lector no está disponible en esta sesión."
      return
    }
    overlayStateFlow.value =
      overlayStateFlow.value.copy(
        readerState = ReaderUiState(isOpen = true, isLoading = true)
      )
    sessionManager.setReaderModeActive(true, tab.id)
    viewModelScope.launch {
      val result = extractor.fetchAndExtract(tab.url)
      result
        .onSuccess { article ->
          overlayStateFlow.value =
            overlayStateFlow.value.copy(
              readerState = ReaderUiState(isOpen = true, isLoading = false, article = article)
            )
        }
        .onFailure { error ->
          overlayStateFlow.value =
            overlayStateFlow.value.copy(
              readerState =
                ReaderUiState(
                  isOpen = true,
                  isLoading = false,
                  errorMessage = error.message ?: "No se pudo extraer el contenido del artículo.",
                )
            )
        }
    }
  }

  fun closeReaderMode() {
    sessionManager.activeTab?.id?.let { sessionManager.setReaderModeActive(false, it) }
    overlayStateFlow.value = overlayStateFlow.value.copy(readerState = ReaderUiState())
  }

  // --- Engine events (downloads, context menu, text selection, permissions) ---

  fun handleIncomingDownload(download: IncomingDownload) {
    val manager = downloadManager ?: return
    if (latestPrefsFlow.value.warnDuplicateDownloads) {
      viewModelScope.launch(ioDispatcher) {
        val duplicate = manager.findDuplicateByUrl(download.uri)
        if (duplicate != null) {
          overlayStateFlow.value =
            overlayStateFlow.value.copy(
              duplicateDownloadPrompt =
                DuplicateDownloadPrompt(
                  incoming = download,
                  existingFileName = duplicate.fileName,
                )
            )
        } else {
          enqueueDownload(download)
        }
      }
    } else {
      enqueueDownload(download)
    }
  }

  fun confirmDuplicateDownload() {
    val prompt = overlayStateFlow.value.duplicateDownloadPrompt ?: return
    overlayStateFlow.value = overlayStateFlow.value.copy(duplicateDownloadPrompt = null)
    enqueueDownload(prompt.incoming)
  }

  fun dismissDuplicateDownload() {
    val prompt = overlayStateFlow.value.duplicateDownloadPrompt
    runCatching { prompt?.incoming?.inputStream?.close() }
    overlayStateFlow.value = overlayStateFlow.value.copy(duplicateDownloadPrompt = null)
  }

  private fun enqueueDownload(download: IncomingDownload) {
    val manager = downloadManager ?: return
    manager.enqueue(
      sourceUrl = download.uri,
      fileName = download.suggestedFileName,
      mimeType = download.mimeType,
      totalBytes = download.contentLengthBytes,
      inputStream = download.inputStream,
      requestHeaders = download.requestHeaders,
      isPrivate = download.isPrivate,
    )
    noticeMessageFlow.value = "Descargando ${download.suggestedFileName}…"
  }

  fun cancelDownload(id: Long) = downloadManager?.cancel(id)

  fun retryDownload(id: Long) = downloadManager?.retry(id)

  fun deleteDownload(id: Long) = downloadManager?.delete(id)

  fun clearDownloadHistory() = downloadManager?.clearHistory()

  fun showContextMenu(tabId: BrowserTabId, target: PageContextMenuTarget) {
    overlayStateFlow.value =
      overlayStateFlow.value.copy(contextMenuState = BrowserContextMenuState(tabId, target))
  }

  fun dismissContextMenu() {
    overlayStateFlow.value = overlayStateFlow.value.copy(contextMenuState = null)
  }

  fun showTextSelection(tabId: BrowserTabId, target: TextSelectionTarget) {
    overlayStateFlow.value =
      overlayStateFlow.value.copy(textSelectionState = BrowserTextSelectionState(tabId, target))
  }

  fun dismissTextSelection() {
    overlayStateFlow.value = overlayStateFlow.value.copy(textSelectionState = null)
  }

  fun showPermissionPrompt(prompt: PendingPermissionPrompt) {
    overlayStateFlow.value = overlayStateFlow.value.copy(pendingPermissionPrompt = prompt)
  }

  fun showWebPrompt(prompt: PendingWebPrompt) {
    val previous = overlayStateFlow.value.pendingWebPrompt
    if (previous != null && previous !== prompt) {
      cancelWebPrompt(previous)
    }
    overlayStateFlow.value = overlayStateFlow.value.copy(pendingWebPrompt = prompt)
  }

  fun dismissPendingWebPrompt() {
    val prompt = overlayStateFlow.value.pendingWebPrompt ?: return
    overlayStateFlow.value = overlayStateFlow.value.copy(pendingWebPrompt = null)
    cancelWebPrompt(prompt)
  }

  fun clearResolvedWebPrompt() {
    overlayStateFlow.value = overlayStateFlow.value.copy(pendingWebPrompt = null)
  }

  private fun cancelWebPrompt(prompt: PendingWebPrompt) {
    when (prompt) {
      is PendingWebPrompt.Alert -> prompt.onDismiss()
      is PendingWebPrompt.Confirm -> prompt.onDecision(false)
      is PendingWebPrompt.TextInput -> prompt.onDismiss()
      is PendingWebPrompt.Choice -> prompt.onDismiss()
      is PendingWebPrompt.Auth -> prompt.onDismiss()
      is PendingWebPrompt.FilePicker -> prompt.onDismiss()
    }
  }

  fun setFullScreen(tabId: BrowserTabId, fullScreen: Boolean) {
    if (fullScreen) {
      fullScreenTabId = tabId
      overlayStateFlow.value = overlayStateFlow.value.copy(isPageFullScreen = true)
    } else if (fullScreenTabId == null || fullScreenTabId == tabId) {
      fullScreenTabId = null
      overlayStateFlow.value = overlayStateFlow.value.copy(isPageFullScreen = false)
    }
  }

  fun exitFullScreen() {
    val targetTabId = fullScreenTabId ?: sessionManager.activeTab?.id
    fullScreenTabId = null
    overlayStateFlow.value = overlayStateFlow.value.copy(isPageFullScreen = false)
    targetTabId?.let { id ->
      sessionManager.getGeckoSessionOrNull(id)?.exitFullScreen()
    }
  }

  fun answerPermissionPrompt(allow: Boolean, remember: Boolean) {
    val prompt = overlayStateFlow.value.pendingPermissionPrompt ?: return
    overlayStateFlow.value = overlayStateFlow.value.copy(pendingPermissionPrompt = null)
    prompt.onDecision(allow, remember)
    if (remember) {
      val decision = if (allow) PermissionDecision.ALLOW else PermissionDecision.BLOCK
      viewModelScope.launch(ioDispatcher) {
        sitePermissionsRepository?.set(
          origin = prompt.origin,
          permissionKey = prompt.kind.key,
          decision = decision.name,
        )
      }
    }
  }

  fun setSitePermission(origin: String, kind: BrowserPermissionKind, decision: PermissionDecision) {
    viewModelScope.launch(ioDispatcher) {
      if (decision == PermissionDecision.ASK) {
        sitePermissionsRepository?.revoke(origin, kind.key)
      } else {
        sitePermissionsRepository?.set(origin, kind.key, decision.name)
      }
    }
  }

  fun revokeSitePermission(origin: String, permissionKey: String) {
    viewModelScope.launch(ioDispatcher) {
      sitePermissionsRepository?.revoke(origin, permissionKey)
    }
  }

  // --- Privacy & Clear Browsing Data ---

  fun setTrackingProtectionMode(mode: TrackingProtectionMode) {
    updatePreferences { it.copy(trackingProtectionMode = mode.name) }
    runtimeProvider?.applyTrackingProtection(mode)
    noticeMessageFlow.value = "Protección contra rastreadores: ${mode.label}."
  }

  fun clearBrowsingData(selection: BrowsingDataSelection, range: ClearDataRange) {
    val ownerUid = authSessionProvider.sessionState.value.activeOwnerUid
    val sinceMillis = range.durationMillis?.let { (clockMillis() - it).coerceAtLeast(0L) }
    viewModelScope.launch {
      try {
        if (selection.history) {
          withContext(ioDispatcher) {
            if (libraryRepository != null) {
              libraryRepository.clearHistorySince(ownerUid, sinceMillis)
            } else {
              localBrowserRepository.clearHistory(ownerUid)
            }
          }
          lastRecordedVisitByTab.clear()
        }
        if (selection.permissions) {
          withContext(ioDispatcher) { sitePermissionsRepository?.clearAll() }
        }
        runtimeProvider?.clearBrowsingData(selection)
        noticeMessageFlow.value = "Datos de navegación eliminados."
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        inputErrorMessageFlow.value =
          e.message?.takeIf { it.isNotBlank() } ?: "No se pudieron limpiar los datos."
      }
    }
  }

  // --- Bookmarks, Folders, Reading List, History ---

  fun toggleBookmarkForCurrentPage() {
    val activeTab = sessionManager.activeTab
    if (activeTab?.isPrivate == true) {
      noticeMessageFlow.value = "En navegación privada no se guardan marcadores automáticamente."
      return
    }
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
          currentBookmarks.firstOrNull { it.ownerUid == ownerUid && it.url == url }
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
    viewModelScope.launch(ioDispatcher) {
      runCatching { libraryRepository?.recordBookmarkUsage(bookmark.id) }
    }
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

  fun updateBookmark(id: Long, title: String, url: String, folder: String) {
    viewModelScope.launch(ioDispatcher) {
      libraryRepository?.updateBookmarkDetails(id = id, title = title, url = url, folder = folder)
    }
  }

  fun moveBookmarkToFolder(id: Long, folder: String) {
    viewModelScope.launch(ioDispatcher) {
      libraryRepository?.moveBookmarkToFolder(id = id, folder = folder)
    }
  }

  fun setBookmarkFavorite(id: Long, isFavorite: Boolean) {
    viewModelScope.launch(ioDispatcher) {
      libraryRepository?.setBookmarkFavorite(id = id, isFavorite = isFavorite)
    }
  }

  fun createBookmarkFolder(name: String, parentFolderName: String? = null) {
    val ownerUid = authSessionProvider.sessionState.value.activeOwnerUid
    viewModelScope.launch(ioDispatcher) {
      libraryRepository?.createFolder(ownerUid = ownerUid, name = name, parentFolderName = parentFolderName)
    }
  }

  fun deleteBookmarkFolder(id: Long) {
    viewModelScope.launch(ioDispatcher) { libraryRepository?.deleteFolder(id) }
  }

  fun saveCurrentPageToReadingList() {
    val activeTab = sessionManager.activeTab ?: return
    if (activeTab.isPrivate) {
      noticeMessageFlow.value = "No se añade a la lista de lectura desde navegación privada."
      return
    }
    saveToReadingList(title = activeTab.displayTitle, url = activeTab.url)
  }

  fun saveToReadingList(title: String, url: String) {
    if (!isBookmarkableUrl(url)) {
      noticeMessageFlow.value = "Solo puedes guardar direcciones http o https."
      return
    }
    val ownerUid = authSessionProvider.sessionState.value.activeOwnerUid
    viewModelScope.launch(ioDispatcher) {
      libraryRepository?.saveToReadingList(ownerUid = ownerUid, title = title, url = url)
      noticeMessageFlow.value = "Guardado en tu lista de lectura."
    }
  }

  fun toggleReadingListItemRead(item: ReadingListItemEntity) {
    viewModelScope.launch(ioDispatcher) {
      libraryRepository?.setReadingListReadStatus(id = item.id, isRead = !item.isRead)
    }
  }

  fun deleteReadingListItem(id: Long) {
    viewModelScope.launch(ioDispatcher) { libraryRepository?.deleteReadingListItem(id) }
  }

  fun deleteHistoryEntry(id: Long) {
    viewModelScope.launch(ioDispatcher) { localBrowserRepository.deleteHistoryEntry(id) }
  }

  fun clearHistory(range: ClearDataRange) {
    val ownerUid = authSessionProvider.sessionState.value.activeOwnerUid
    val sinceMillis = range.durationMillis?.let { (clockMillis() - it).coerceAtLeast(0L) }
    viewModelScope.launch(ioDispatcher) {
      if (libraryRepository != null) {
        libraryRepository.clearHistorySince(ownerUid, sinceMillis)
      } else {
        localBrowserRepository.clearHistory(ownerUid)
      }
      noticeMessageFlow.value = "Historial eliminado."
    }
  }

  // --- Preferences, Layout Editor & Wallpaper ---

  fun updatePreferences(transform: (BrowserPreferences) -> BrowserPreferences) {
    val store = preferencesStore ?: return
    viewModelScope.launch(ioDispatcher) { store.update(transform) }
  }

  fun saveHomeShortcuts(items: List<HomeShortcutItem>) {
    val store = preferencesStore ?: return
    viewModelScope.launch(ioDispatcher) {
      store.update { current -> current.copy(homeShortcuts = items) }
    }
  }

  fun setUltraOptimizationEnabled(enabled: Boolean) {
    val store = preferencesStore ?: return
    viewModelScope.launch(ioDispatcher) {
      var targetMode = TrackingProtectionMode.STANDARD
      store.update { current ->
        val updated = current.withUltraOptimization(enabled)
        targetMode =
          TrackingProtectionMode.entries.firstOrNull { it.name == updated.trackingProtectionMode }
            ?: TrackingProtectionMode.STANDARD
        updated
      }
      runtimeProvider?.applyUltraOptimization(enabled)
      runtimeProvider?.applyTrackingProtection(targetMode)
      noticeMessageFlow.value =
        if (enabled) "Ultra optimización activada. Se aplican ajustes completos del motor al reiniciar."
        else "Ultra optimización desactivada. Configuración anterior restaurada."
      if (enabled) {
        launch(Dispatchers.Main.immediate) {
          sessionManager.hibernateBackgroundTabs()
        }
      }
    }
  }

  fun moveShortcutInLayout(
    item: BrowserShortcutId,
    fromZone: ToolbarZone,
    toZone: ToolbarZone,
    targetIndex: Int? = null,
  ) {
    val store = preferencesStore ?: return
    viewModelScope.launch(ioDispatcher) {
      var error: String? = null
      store.update { current ->
        val res = ToolbarLayoutEditor.moveOrReorder(current, item, fromZone, toZone, targetIndex)
        error = res.errorMessage
        res.preferences
      }
      error?.let { noticeMessageFlow.value = it }
    }
  }

  fun addShortcutToLayout(
    item: BrowserShortcutId,
    toZone: ToolbarZone,
    targetIndex: Int? = null,
  ) {
    val store = preferencesStore ?: return
    viewModelScope.launch(ioDispatcher) {
      var error: String? = null
      store.update { current ->
        val res = ToolbarLayoutEditor.addShortcut(current, item, toZone, targetIndex)
        error = res.errorMessage
        res.preferences
      }
      error?.let { noticeMessageFlow.value = it }
    }
  }

  fun removeShortcutFromLayout(
    item: BrowserShortcutId,
    fromZone: ToolbarZone,
  ) {
    val store = preferencesStore ?: return
    viewModelScope.launch(ioDispatcher) {
      var error: String? = null
      store.update { current ->
        val res = ToolbarLayoutEditor.removeShortcut(current, item, fromZone)
        error = res.errorMessage
        res.preferences
      }
      error?.let { noticeMessageFlow.value = it }
    }
  }

  fun reorderMenuShortcuts(fromIndex: Int, toIndex: Int) {
    val store = preferencesStore ?: return
    viewModelScope.launch(ioDispatcher) {
      store.update { current -> ToolbarLayoutEditor.reorderMenu(current, fromIndex, toIndex) }
    }
  }

  fun resetToolbarLayoutToFactory() {
    val store = preferencesStore ?: return
    viewModelScope.launch(ioDispatcher) {
      store.update { current -> ToolbarLayoutEditor.resetToFactory(current) }
      noticeMessageFlow.value = "Diseño restablecido de fábrica."
    }
  }

  fun markToolbarEditTutorialSeen() {
    val store = preferencesStore ?: return
    viewModelScope.launch(ioDispatcher) {
      store.update { current -> current.copy(hasSeenToolbarEditTutorial = true) }
    }
  }

  fun setHomeWallpaperFromUri(context: Context, uri: Uri) {
    val appContext = context.applicationContext
    val store = preferencesStore ?: return
    viewModelScope.launch(ioDispatcher) {
      val result =
        runCatching {
          val dir = File(appContext.filesDir, "wallpapers").apply { mkdirs() }
          dir.listFiles()?.forEach { it.delete() }
          val destFile = File(dir, "home_wallpaper_${System.currentTimeMillis()}.jpg")
          appContext.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output -> input.copyTo(output) }
          } ?: error("No se pudo leer la imagen seleccionada.")
          destFile.absolutePath
        }
      result
        .onSuccess { path ->
          store.update { it.copy(homeWallpaperPath = path) }
          noticeMessageFlow.value = "Fondo de pantalla actualizado."
        }
        .onFailure { err ->
          noticeMessageFlow.value = err.message ?: "No se pudo guardar el fondo."
        }
    }
  }

  fun clearHomeWallpaper(context: Context) {
    val appContext = context.applicationContext
    val store = preferencesStore ?: return
    viewModelScope.launch(ioDispatcher) {
      runCatching {
        File(appContext.filesDir, "wallpapers").listFiles()?.forEach { it.delete() }
      }
      store.update { it.copy(homeWallpaperPath = "") }
      noticeMessageFlow.value = "Fondo eliminado."
    }
  }

  // --- GeckoView WebExtensions (Kiwi-style manager & runtime) ---

  fun refreshExtensions() {
    extensionManager?.ensureRuntimeAndRefresh()
  }

  fun installExtensionFromUri(uri: String) {
    extensionManager?.installFromUri(uri)
  }

  fun installExtensionFromDocument(context: Context, uri: Uri) {
    extensionManager?.installFromLocalDocument(context, uri)
  }

  fun setExtensionEnabled(extensionId: String, enabled: Boolean) {
    extensionManager?.setEnabled(extensionId, enabled)
  }

  fun setExtensionPrivateAllowed(extensionId: String, allowed: Boolean) {
    extensionManager?.setAllowedInPrivate(extensionId, allowed)
  }

  fun uninstallExtension(extensionId: String) {
    extensionManager?.uninstall(extensionId)
  }

  fun updateAllExtensions() {
    extensionManager?.updateAll()
  }

  fun triggerExtensionAction(extensionId: String) {
    extensionManager?.triggerAction(extensionId)
  }

  fun openExtensionOptions(extensionId: String) {
    extensionManager?.openOptionsPage(extensionId)
  }

  fun answerExtensionInstallPrompt(allow: Boolean, allowInPrivate: Boolean) {
    extensionManager?.answerInstallPrompt(allow, allowInPrivate)
  }

  fun dismissExtensionPopup() {
    extensionManager?.dismissPopup()
  }

  // --- Session Persistence ---

  fun persistSessionNow() {
    persistJob?.cancel()
    persistSessionSnapshotInternal(immediate = true)
  }

  private fun persistSessionSnapshotAsync() {
    persistJob?.cancel()
    persistJob = persistSessionSnapshotInternal(immediate = false)
  }

  private fun persistSessionSnapshotInternal(immediate: Boolean): Job? {
    val repo = tabPersistenceRepository ?: return null
    return viewModelScope.launch(ioDispatcher) {
      if (!immediate) delay(600L)
      persistMutex.withLock {
        val (groups, tabs) =
          withContext(Dispatchers.Main.immediate) {
            sessionManager.exportGroups() to sessionManager.exportPersistableTabs()
          }
        val groupEntities =
          groups.mapIndexed { idx, group ->
            TabGroupEntity(
              groupId = group.id.value,
              name = group.name,
              colorKey = group.color.name,
              sortOrder = idx,
              createdAtMillis = group.createdAtMillis,
            )
          }
        val tabEntities =
          tabs.map { tab ->
            SavedTabEntity(
              tabId = tab.tabId,
              url = tab.url,
              title = tab.title,
              groupId = tab.groupId,
              sortOrder = tab.sortOrder,
              isDesktopMode = tab.isDesktopMode,
              isActive = tab.isActive,
              sessionState = tab.sessionState,
            )
          }
        val groupsChanged = lastPersistedGroups != groupEntities
        val currentTabIds = tabEntities.map { it.tabId }
        val tabsRemoved = lastPersistedTabsById.keys.any { it !in currentTabIds }
        val dirtyTabs =
          tabEntities.filter { entity ->
            val prev = lastPersistedTabsById[entity.tabId]
            prev == null || !prev.matchesWithoutTimestamp(entity)
          }
        if (!groupsChanged && !tabsRemoved && dirtyTabs.isEmpty()) {
          return@withLock
        }
        runCatching {
          repo.syncSession(
            groupsChanged = groupsChanged,
            groups = groupEntities,
            dirtyTabs = dirtyTabs,
            activeTabIds = currentTabIds,
          )
        }.onSuccess {
          lastPersistedGroups = groupEntities
          lastPersistedTabsById = tabEntities.associateBy { it.tabId }
        }
      }
    }
  }

  private fun SavedTabEntity.matchesWithoutTimestamp(other: SavedTabEntity): Boolean =
    tabId == other.tabId &&
      url == other.url &&
      title == other.title &&
      groupId == other.groupId &&
      sortOrder == other.sortOrder &&
      isDesktopMode == other.isDesktopMode &&
      isActive == other.isActive &&
      sessionState == other.sessionState

  fun consumeAutoOpenRestoredBrowser() {
    _shouldAutoOpenRestoredBrowser.value = false
  }

  private fun restorePersistedSessionIfEnabled() {
    if (sessionRestoreAttempted || tabPersistenceRepository == null) return
    sessionRestoreAttempted = true
    viewModelScope.launch {
      val prefs = preferencesFlow.first()
      if (prefs.startupBehavior != StartupBehavior.RESTORE_SESSION || !prefs.restoreTabsOnStart) {
        return@launch
      }
      val (savedGroups, savedTabs) =
        withContext(ioDispatcher) {
          tabPersistenceRepository.loadGroups() to tabPersistenceRepository.loadTabs()
        }
      if (savedTabs.isEmpty()) return@launch
      val activeSaved = savedTabs.firstOrNull { it.isActive } ?: savedTabs.maxByOrNull { it.sortOrder }
      val hasRestorableUrl = activeSaved != null && isBookmarkableUrl(activeSaved.url.trim())
      withContext(Dispatchers.Main.immediate) {
        sessionManager.restorePersistedSession(
          savedGroups =
            savedGroups.map { g ->
              TabGroup(
                id = TabGroupId(g.groupId),
                name = g.name,
                color =
                  TabGroupColor.entries.firstOrNull { it.name == g.colorKey }
                    ?: TabGroupColor.PURPLE,
                createdAtMillis = g.createdAtMillis,
              )
            },
          savedTabs =
            savedTabs.map { t ->
              PersistedTabSnapshot(
                tabId = t.tabId,
                url = t.url,
                title = t.title,
                groupId = t.groupId,
                sortOrder = t.sortOrder,
                isDesktopMode = t.isDesktopMode,
                isActive = t.isActive,
                sessionState = t.sessionState,
              )
            },
          openActiveImmediately = hasRestorableUrl && !Build.FINGERPRINT.contains("robolectric", ignoreCase = true),
        )
        if (hasRestorableUrl) {
          _shouldAutoOpenRestoredBrowser.value = true
        }
      }
    }
  }

  fun dismissInputError() {
    inputErrorMessageFlow.value = null
  }

  fun dismissNotice() {
    noticeMessageFlow.value = null
  }

  fun showNotice(message: String) {
    noticeMessageFlow.value = message
  }

  private fun buildSuggestions(
    query: String,
    bookmarks: List<BookmarkEntity>,
    history: List<HistoryEntryEntity>,
    prefs: BrowserPreferences,
  ): List<OmniboxSuggestion> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return emptyList()
    val results = mutableListOf<OmniboxSuggestion>()
    val seenUrls = mutableSetOf<String>()

    val searchEngine = SearchEngineConfig.fromKey(prefs.searchEngineKey, prefs.customSearchTemplate)
    val parser = UrlInputParser(searchEngine)
    when (val parsed = parser.parse(trimmed)) {
      is UrlParseResult.LoadUrl -> {
        results.add(
          OmniboxSuggestion(
            id = "direct_${parsed.url}",
            title = parsed.url,
            subtitle = "Ir a esta dirección web",
            targetInput = parsed.url,
            kind = OmniboxSuggestionKind.URL,
          )
        )
        seenUrls.add(parsed.url.lowercase())
      }
      is UrlParseResult.Search -> {
        if (prefs.searchSuggestionsEnabled) {
          results.add(
            OmniboxSuggestion(
              id = "search_${parsed.query}",
              title = parsed.query,
              subtitle = "Buscar en ${searchEngine.name}",
              targetInput = parsed.query,
              kind = OmniboxSuggestionKind.SEARCH,
            )
          )
        }
      }
      is UrlParseResult.Rejected -> Unit
    }

    val needle = trimmed.lowercase()
    bookmarks
      .filter { it.title.lowercase().contains(needle) || it.url.lowercase().contains(needle) }
      .take(4)
      .forEach { bm ->
        if (seenUrls.add(bm.url.lowercase())) {
          results.add(
            OmniboxSuggestion(
              id = "bm_${bm.id}",
              title = bm.title.ifBlank { bm.url },
              subtitle = bm.url,
              targetInput = bm.url,
              kind = OmniboxSuggestionKind.BOOKMARK,
            )
          )
        }
      }

    if (prefs.historySuggestionsEnabled) {
      history
        .filter { it.title.lowercase().contains(needle) || it.url.lowercase().contains(needle) }
        .take(5)
        .forEach { entry ->
          if (seenUrls.add(entry.url.lowercase())) {
            results.add(
              OmniboxSuggestion(
                id = "hist_${entry.id}",
                title = entry.title.ifBlank { entry.url },
                subtitle = entry.url,
                targetInput = entry.url,
                kind = OmniboxSuggestionKind.HISTORY,
              )
            )
          }
        }
    }

    return results.take(8)
  }

  /**
   * Records a local history visit only once a navigation has settled (finished loading without an
   * error), strictly skipping private tabs, using the active owner UID, and suppressing redirect duplicates.
   */
  private suspend fun observeSettledVisits(snapshot: BrowserSessionSnapshot) {
    val activeIds = snapshot.tabs.map { it.id }.toSet()
    lastRecordedVisitByTab.keys.retainAll(activeIds)
    wasTabLoading.keys.retainAll(activeIds)

    val ownerUid = authSessionProvider.sessionState.value.activeOwnerUid
    val now = clockMillis()

    val pendingVisits = mutableListOf<Pair<String, String>>()
    var shouldPersistSession = false

    snapshot.tabs.forEach { tab ->
      if (tab.isPrivate) return@forEach

      val hadBeenLoading = wasTabLoading[tab.id] == true
      wasTabLoading[tab.id] = tab.isLoading

      if (tab.isLoading || tab.error != null) return@forEach
      val url = tab.url.trim()
      if (!isBookmarkableUrl(url)) return@forEach

      val previousMemo = lastRecordedVisitByTab[tab.id]
      val isSameUrl = previousMemo != null && previousMemo.url == url
      if (isSameUrl && !hadBeenLoading) return@forEach
      shouldPersistSession = true
      val isImmediateDuplicate =
        isSameUrl && (now - previousMemo.recordedAtMillis) < redirectDedupWindowMillis

      if (isImmediateDuplicate) return@forEach

      lastRecordedVisitByTab[tab.id] = RecordedVisitMemo(url = url, recordedAtMillis = now)
      pendingVisits.add(tab.displayTitle.ifBlank { url } to url)
    }

    if (shouldPersistSession) {
      persistSessionSnapshotAsync()
    }

    if (pendingVisits.isEmpty()) return

    withContext(ioDispatcher) {
      pendingVisits.forEach { (title, url) ->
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
    private val runtimeProvider: GeckoRuntimeProvider? = null,
    private val preferencesStore: BrowserPreferencesStore? = null,
    private val libraryRepository: BrowserLibraryRepository? = null,
    private val downloadsRepository: BrowserDownloadsRepository? = null,
    private val tabPersistenceRepository: BrowserTabPersistenceRepository? = null,
    private val sitePermissionsRepository: BrowserSitePermissionsRepository? = null,
    private val downloadManager: BrowserDownloadManager? = null,
    private val articleExtractor: ArticleExtractor? = null,
    private val extensionManager: GeckoWebExtensionManager? = null,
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
        runtimeProvider = runtimeProvider,
        preferencesStore = preferencesStore,
        libraryRepository = libraryRepository,
        downloadsRepository = downloadsRepository,
        tabPersistenceRepository = tabPersistenceRepository,
        sitePermissionsRepository = sitePermissionsRepository,
        downloadManager = downloadManager,
        articleExtractor = articleExtractor,
        extensionManager = extensionManager,
      ) as T
    }
  }

  companion object {
    const val DEFAULT_REDIRECT_DEDUP_WINDOW_MS: Long = 4_000L
  }
}
