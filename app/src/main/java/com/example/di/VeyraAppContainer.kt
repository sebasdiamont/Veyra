package com.example.di

import android.content.Context
import com.sebasdiamont.veyra.core.data.downloads.AndroidDownloadSinkFactory
import com.sebasdiamont.veyra.core.data.downloads.BrowserDownloadManager
import com.sebasdiamont.veyra.core.data.local.VeyraDatabase
import com.sebasdiamont.veyra.core.data.preferences.BrowserPreferences
import com.sebasdiamont.veyra.core.data.preferences.BrowserPreferencesStore
import com.sebasdiamont.veyra.core.data.preferences.DataStoreBrowserPreferencesStore
import com.sebasdiamont.veyra.core.data.preferences.DefaultPermissionPolicy
import com.sebasdiamont.veyra.core.data.repository.BrowserDownloadsRepository
import com.sebasdiamont.veyra.core.data.repository.BrowserLibraryRepository
import com.sebasdiamont.veyra.core.data.repository.BrowserSitePermissionsRepository
import com.sebasdiamont.veyra.core.data.repository.BrowserTabPersistenceRepository
import com.sebasdiamont.veyra.core.data.repository.LocalBrowserRepository
import com.sebasdiamont.veyra.core.data.repository.RoomLocalBrowserRepository
import com.sebasdiamont.veyra.core.data.repository.RoomSyncLocalStorage
import com.sebasdiamont.veyra.core.data.repository.SyncLocalStorage
import com.sebasdiamont.veyra.core.engine.ArticleExtractor
import com.sebasdiamont.veyra.core.engine.BrowserEngineConfig
import com.sebasdiamont.veyra.core.engine.BrowserPermissionKind
import com.sebasdiamont.veyra.core.engine.BrowserSessionCallbacks
import com.sebasdiamont.veyra.core.engine.BrowserSessionManager
import com.sebasdiamont.veyra.core.engine.BrowserTabId
import com.sebasdiamont.veyra.core.engine.GeckoRuntimeProvider
import com.sebasdiamont.veyra.core.engine.GeckoWebExtensionManager
import com.sebasdiamont.veyra.core.engine.IncomingDownload
import com.sebasdiamont.veyra.core.engine.PageContextMenuTarget
import com.sebasdiamont.veyra.core.engine.PendingPermissionPrompt
import com.sebasdiamont.veyra.core.engine.PermissionDecision
import com.sebasdiamont.veyra.core.engine.SearchEngineConfig
import com.sebasdiamont.veyra.core.engine.TextSelectionTarget
import com.sebasdiamont.veyra.core.engine.TrackingProtectionMode
import com.sebasdiamont.veyra.core.sync.AndroidConnectivityMonitor
import com.sebasdiamont.veyra.core.sync.AuthSessionProvider
import com.sebasdiamont.veyra.core.sync.AutoSyncCoordinator
import com.sebasdiamont.veyra.core.sync.CloudSyncGateway
import com.sebasdiamont.veyra.core.sync.ConnectivityMonitor
import com.sebasdiamont.veyra.core.sync.FirebaseCloudSyncGateway
import com.sebasdiamont.veyra.core.sync.UnconfiguredCloudSyncGateway
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/** Events emitted synchronously by GeckoView delegates and consumed by the UI layer. */
sealed interface BrowserEngineEvent {
  data class DownloadRequested(val download: IncomingDownload) : BrowserEngineEvent

  data class ContextMenuRequested(
    val tabId: BrowserTabId,
    val target: PageContextMenuTarget,
  ) : BrowserEngineEvent

  data class TextSelectionRequested(
    val tabId: BrowserTabId,
    val target: TextSelectionTarget,
  ) : BrowserEngineEvent

  data class ExternalAppUriRequested(val uri: String) : BrowserEngineEvent

  data class PermissionPromptRequested(val prompt: PendingPermissionPrompt) : BrowserEngineEvent

  data class XpiExtensionRequested(val uri: String) : BrowserEngineEvent
}

/** Manual constructor DI container keeping module wiring transparent and annotation-free. */
class VeyraAppContainer(context: Context) {
  private val appContext = context.applicationContext
  private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val isForegroundFlow = MutableStateFlow(false)

  private val _browserEvents = MutableSharedFlow<BrowserEngineEvent>(extraBufferCapacity = 32)
  val browserEvents: SharedFlow<BrowserEngineEvent> = _browserEvents.asSharedFlow()

  @Volatile private var latestPreferences: BrowserPreferences = BrowserPreferences()
  private val storedPermissionsCache = ConcurrentHashMap<String, PermissionDecision>()

  val geckoRuntimeProvider: GeckoRuntimeProvider by lazy {
    GeckoRuntimeProvider(
      context = appContext,
      config = BrowserEngineConfig(javaScriptEnabled = true, consoleOutputEnabled = false),
    )
  }

  val preferencesStore: BrowserPreferencesStore by lazy {
    DataStoreBrowserPreferencesStore(appContext)
  }

  private val sessionCallbacks: BrowserSessionCallbacks =
    object : BrowserSessionCallbacks {
      override fun onDownloadRequested(download: IncomingDownload) {
        _browserEvents.tryEmit(BrowserEngineEvent.DownloadRequested(download))
      }

      override fun onContextMenuRequested(tabId: BrowserTabId, target: PageContextMenuTarget) {
        _browserEvents.tryEmit(BrowserEngineEvent.ContextMenuRequested(tabId, target))
      }

      override fun onTextSelectionRequested(tabId: BrowserTabId, target: TextSelectionTarget) {
        _browserEvents.tryEmit(BrowserEngineEvent.TextSelectionRequested(tabId, target))
      }

      override fun onExternalAppUriRequested(uri: String) {
        _browserEvents.tryEmit(BrowserEngineEvent.ExternalAppUriRequested(uri))
      }

      override fun onPermissionPromptRequested(prompt: PendingPermissionPrompt) {
        _browserEvents.tryEmit(BrowserEngineEvent.PermissionPromptRequested(prompt))
      }

      override fun onXpiExtensionRequested(uri: String) {
        _browserEvents.tryEmit(BrowserEngineEvent.XpiExtensionRequested(uri))
      }

      override fun resolveStoredPermission(
        origin: String,
        kind: BrowserPermissionKind,
      ): PermissionDecision {
        val cacheKey = "${origin.trim().lowercase()}|${kind.key}"
        storedPermissionsCache[cacheKey]?.let { return it }
        val prefs = latestPreferences
        val defaultPolicy =
          when (kind) {
            BrowserPermissionKind.CAMERA -> prefs.defaultCameraPolicy
            BrowserPermissionKind.MICROPHONE -> prefs.defaultMicPolicy
            BrowserPermissionKind.LOCATION -> prefs.defaultLocationPolicy
            BrowserPermissionKind.NOTIFICATIONS -> prefs.defaultNotificationPolicy
            BrowserPermissionKind.POPUPS ->
              if (prefs.blockPopups) DefaultPermissionPolicy.BLOCK else DefaultPermissionPolicy.ASK
          }
        return when (defaultPolicy) {
          DefaultPermissionPolicy.BLOCK -> PermissionDecision.BLOCK
          DefaultPermissionPolicy.ASK -> PermissionDecision.ASK
        }
      }

      override fun hasExplicitPermissionOverride(
        origin: String,
        kind: BrowserPermissionKind,
      ): Boolean {
        val cacheKey = "${origin.trim().lowercase()}|${kind.key}"
        return storedPermissionsCache.containsKey(cacheKey)
      }

      override fun isPopupBlockingEnabled(): Boolean = latestPreferences.blockPopups

      override fun isTrackingProtectionEnabled(): Boolean =
        TrackingProtectionMode.entries
          .firstOrNull { it.name == latestPreferences.trackingProtectionMode }
          ?.let { it != TrackingProtectionMode.OFF }
          ?: true
    }

  val browserSessionManager: BrowserSessionManager by lazy {
    BrowserSessionManager(
      runtimeProvider = geckoRuntimeProvider,
      sessionCallbacks = sessionCallbacks,
    )
  }

  val webExtensionManager: GeckoWebExtensionManager by lazy {
    GeckoWebExtensionManager(
      runtimeProvider = geckoRuntimeProvider,
      onOpenExtensionTab = { url, makeActive ->
        browserSessionManager.createTab(initialUrl = url, select = makeActive)
      },
    )
  }

  private val database: VeyraDatabase by lazy { VeyraDatabase.getInstance(appContext) }

  val localBrowserRepository: LocalBrowserRepository by lazy {
    RoomLocalBrowserRepository(
      bookmarkDao = database.bookmarkDao(),
      historyDao = database.historyDao(),
    )
  }

  val libraryRepository: BrowserLibraryRepository by lazy {
    BrowserLibraryRepository(
      bookmarkDao = database.bookmarkDao(),
      historyDao = database.historyDao(),
      folderDao = database.bookmarkFolderDao(),
      readingListDao = database.readingListDao(),
    )
  }

  val downloadsRepository: BrowserDownloadsRepository by lazy {
    BrowserDownloadsRepository(downloadDao = database.downloadDao())
  }

  val tabPersistenceRepository: BrowserTabPersistenceRepository by lazy {
    BrowserTabPersistenceRepository(savedTabDao = database.savedTabDao())
  }

  val sitePermissionsRepository: BrowserSitePermissionsRepository by lazy {
    BrowserSitePermissionsRepository(dao = database.sitePermissionDao())
  }

  val downloadManager: BrowserDownloadManager by lazy {
    BrowserDownloadManager(
      repository = downloadsRepository,
      sinkFactory = AndroidDownloadSinkFactory(appContext),
      scope = applicationScope,
    )
  }

  val articleExtractor: ArticleExtractor by lazy { ArticleExtractor() }

  private val androidConnectivityMonitor: AndroidConnectivityMonitor by lazy {
    AndroidConnectivityMonitor(appContext)
  }

  val connectivityMonitor: ConnectivityMonitor
    get() = androidConnectivityMonitor

  // Fallback kept intact until full cloud sync and OAuth flows are implemented & tested.
  private val unconfiguredSyncGateway: UnconfiguredCloudSyncGateway by lazy {
    UnconfiguredCloudSyncGateway()
  }

  val googleWebClientId: String
    get() =
      runCatching {
        val resId =
          appContext.resources.getIdentifier("default_web_client_id", "string", appContext.packageName)
        if (resId != 0) appContext.getString(resId) else ""
      }.getOrDefault("")

  val syncLocalStorage: SyncLocalStorage by lazy {
    RoomSyncLocalStorage(database = database)
  }

  val firebaseCloudSyncGateway: FirebaseCloudSyncGateway? by lazy {
    val app = FirebaseCloudSyncGateway.resolveFirebaseAppOrNull(appContext)
    app?.let {
      FirebaseCloudSyncGateway(
        context = appContext,
        firebaseApp = it,
        syncLocalStorage = syncLocalStorage,
        defaultWebClientId = googleWebClientId,
        connectivityMonitor = connectivityMonitor,
      )
    }
  }

  val authSessionProvider: AuthSessionProvider
    get() = firebaseCloudSyncGateway ?: unconfiguredSyncGateway

  val cloudSyncGateway: CloudSyncGateway
    get() = firebaseCloudSyncGateway ?: unconfiguredSyncGateway

  val autoSyncCoordinator: AutoSyncCoordinator by lazy {
    AutoSyncCoordinator(
      scope = applicationScope,
      isForeground = isForegroundFlow,
      connectivityMonitor = connectivityMonitor,
      authSessionProvider = authSessionProvider,
      cloudSyncGateway = cloudSyncGateway,
      observePendingCount = { uid -> localBrowserRepository.observePendingSyncCountForOwner(uid) },
    )
  }

  init {
    applicationScope.launch(Dispatchers.IO) {
      var lastUltraEnabled: Boolean? = null
      var lastEngineKey: String? = null
      var lastCustomTemplate: String? = null
      var lastTrackingMode: String? = null
      var lastThemeMode: String? = null
      preferencesStore.preferences.collect { prefs ->
        latestPreferences = prefs
        if (prefs.searchEngineKey != lastEngineKey || prefs.customSearchTemplate != lastCustomTemplate) {
          lastEngineKey = prefs.searchEngineKey
          lastCustomTemplate = prefs.customSearchTemplate
          val engine = SearchEngineConfig.fromKey(prefs.searchEngineKey, prefs.customSearchTemplate)
          browserSessionManager.updateSearchEngine(engine)
        }
        if (prefs.ultraOptimizationEnabled != lastUltraEnabled) {
          val wasEnabled = lastUltraEnabled == true
          lastUltraEnabled = prefs.ultraOptimizationEnabled
          geckoRuntimeProvider.applyUltraOptimization(prefs.ultraOptimizationEnabled)
          if (prefs.ultraOptimizationEnabled && !wasEnabled) {
            browserSessionManager.hibernateBackgroundTabs()
          }
        }
        if (prefs.trackingProtectionMode != lastTrackingMode) {
          lastTrackingMode = prefs.trackingProtectionMode
          val mode =
            TrackingProtectionMode.entries.firstOrNull { it.name == prefs.trackingProtectionMode }
              ?: TrackingProtectionMode.STANDARD
          geckoRuntimeProvider.applyTrackingProtection(mode)
        }
        if (prefs.themeModeKey != lastThemeMode) {
          lastThemeMode = prefs.themeModeKey
          geckoRuntimeProvider.applyPreferredColorScheme(prefs.themeModeKey)
        }
      }
    }
    applicationScope.launch(Dispatchers.IO) {
      sitePermissionsRepository.permissions.collect { records ->
        storedPermissionsCache.clear()
        records.forEach { rec ->
          val decision =
            PermissionDecision.entries.firstOrNull { it.name == rec.decision }
              ?: PermissionDecision.ASK
          storedPermissionsCache["${rec.origin.trim().lowercase()}|${rec.permissionKey}"] =
            decision
        }
      }
    }
  }

  fun onAppForegroundChanged(inForeground: Boolean) {
    if (inForeground) {
      androidConnectivityMonitor.start()
    } else {
      androidConnectivityMonitor.stop()
    }
    isForegroundFlow.value = inForeground
    browserSessionManager.setAppInForeground(inForeground)
  }
}
