package com.example.di

import android.content.Context
import com.sebasdiamont.veyra.core.data.local.VeyraDatabase
import com.sebasdiamont.veyra.core.data.repository.LocalBrowserRepository
import com.sebasdiamont.veyra.core.data.repository.RoomLocalBrowserRepository
import com.sebasdiamont.veyra.core.data.repository.RoomSyncLocalStorage
import com.sebasdiamont.veyra.core.data.repository.SyncLocalStorage
import com.sebasdiamont.veyra.core.engine.BrowserEngineConfig
import com.sebasdiamont.veyra.core.engine.BrowserSessionManager
import com.sebasdiamont.veyra.core.engine.GeckoRuntimeProvider
import com.sebasdiamont.veyra.core.sync.AndroidConnectivityMonitor
import com.sebasdiamont.veyra.core.sync.AuthSessionProvider
import com.sebasdiamont.veyra.core.sync.AutoSyncCoordinator
import com.sebasdiamont.veyra.core.sync.CloudSyncGateway
import com.sebasdiamont.veyra.core.sync.ConnectivityMonitor
import com.sebasdiamont.veyra.core.sync.FirebaseCloudSyncGateway
import com.sebasdiamont.veyra.core.sync.UnconfiguredCloudSyncGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

/** Manual constructor DI container keeping module wiring transparent and annotation-free. */
class VeyraAppContainer(context: Context) {
  private val appContext = context.applicationContext
  private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val isForegroundFlow = MutableStateFlow(false)

  val geckoRuntimeProvider: GeckoRuntimeProvider by lazy {
    GeckoRuntimeProvider(
      context = appContext,
      config = BrowserEngineConfig(javaScriptEnabled = true, consoleOutputEnabled = false),
    )
  }

  val browserSessionManager: BrowserSessionManager by lazy {
    BrowserSessionManager(runtimeProvider = geckoRuntimeProvider)
  }

  private val database: VeyraDatabase by lazy { VeyraDatabase.getInstance(appContext) }

  val localBrowserRepository: LocalBrowserRepository by lazy {
    RoomLocalBrowserRepository(
      bookmarkDao = database.bookmarkDao(),
      historyDao = database.historyDao(),
    )
  }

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
    get() = runCatching { appContext.getString(com.example.R.string.default_web_client_id) }.getOrDefault("")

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

  fun onAppForegroundChanged(inForeground: Boolean) {
    if (inForeground) {
      androidConnectivityMonitor.start()
    } else {
      androidConnectivityMonitor.stop()
    }
    isForegroundFlow.value = inForeground
  }
}
