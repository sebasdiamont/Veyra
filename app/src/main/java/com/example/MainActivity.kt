package com.example

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.di.BrowserEngineEvent
import com.example.navigation.VeyraNavHost
import com.sebasdiamont.veyra.core.data.local.DownloadRecordEntity
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraAccentPalette
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraCornerStyle
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraSurfaceStyle
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraThemeMode
import com.sebasdiamont.veyra.core.engine.PendingWebPrompt
import com.sebasdiamont.veyra.feature.home.BrowserViewModel
import com.sebasdiamont.veyra.feature.home.HomeViewModel
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {
  private val pendingExternalUrl = MutableStateFlow<String?>(null)
  private var activeBrowserViewModel: BrowserViewModel? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      window.isStatusBarContrastEnforced = false
      window.isNavigationBarContrastEnforced = false
    }
    captureIncomingViewIntent(intent)

    val container = (application as VeyraApplication).container

    setContent {
      val homeViewModel: HomeViewModel =
        viewModel(
          factory =
            HomeViewModel.Factory(
              geckoRuntimeProvider = container.geckoRuntimeProvider,
              localBrowserRepository = container.localBrowserRepository,
              authSessionProvider = container.authSessionProvider,
              cloudSyncGateway = container.cloudSyncGateway,
              appVersionName = BuildConfig.VERSION_NAME,
              applicationId = BuildConfig.APPLICATION_ID,
              connectivityMonitor = container.connectivityMonitor,
            )
        )
      val browserViewModel: BrowserViewModel =
        viewModel(
          factory =
            BrowserViewModel.Factory(
              sessionManager = container.browserSessionManager,
              localBrowserRepository = container.localBrowserRepository,
              authSessionProvider = container.authSessionProvider,
              runtimeProvider = container.geckoRuntimeProvider,
              preferencesStore = container.preferencesStore,
              libraryRepository = container.libraryRepository,
              downloadsRepository = container.downloadsRepository,
              tabPersistenceRepository = container.tabPersistenceRepository,
              sitePermissionsRepository = container.sitePermissionsRepository,
              downloadManager = container.downloadManager,
              articleExtractor = container.articleExtractor,
              extensionManager = container.webExtensionManager,
            )
        )
      activeBrowserViewModel = browserViewModel

      val uiState by homeViewModel.uiState.collectAsStateWithLifecycle()
      val prefs by browserViewModel.preferencesState.collectAsStateWithLifecycle()
      val isPageFullScreen by
        remember(browserViewModel) {
          browserViewModel.overlayState.map { it.isPageFullScreen }.distinctUntilChanged()
        }.collectAsStateWithLifecycle(initialValue = false)
      val externalUrl by pendingExternalUrl.collectAsStateWithLifecycle()
      val shouldAutoOpenRestored by
        browserViewModel.shouldAutoOpenRestoredBrowser.collectAsStateWithLifecycle()

      var pendingAndroidPermissionCallback by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
      val androidPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
          val callback = pendingAndroidPermissionCallback
          pendingAndroidPermissionCallback = null
          callback?.invoke(grants.values.all { it })
        }

      var pendingFilePickerPrompt by remember { mutableStateOf<PendingWebPrompt.FilePicker?>(null) }
      val singleDocumentLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
          val prompt = pendingFilePickerPrompt
          pendingFilePickerPrompt = null
          browserViewModel.clearResolvedWebPrompt()
          if (uri != null) {
            prompt?.onSelectUris?.invoke(this@MainActivity, listOf(uri))
          } else {
            prompt?.onDismiss?.invoke()
          }
        }
      val multipleDocumentsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
          val prompt = pendingFilePickerPrompt
          pendingFilePickerPrompt = null
          browserViewModel.clearResolvedWebPrompt()
          if (uris.isNotEmpty()) {
            prompt?.onSelectUris?.invoke(this@MainActivity, uris)
          } else {
            prompt?.onDismiss?.invoke()
          }
        }

      LaunchedEffect(container) {
        container.browserEvents.collect { event ->
          when (event) {
            is BrowserEngineEvent.DownloadRequested ->
              browserViewModel.handleIncomingDownload(event.download)
            is BrowserEngineEvent.ContextMenuRequested ->
              browserViewModel.showContextMenu(event.tabId, event.target)
            is BrowserEngineEvent.TextSelectionRequested ->
              browserViewModel.showTextSelection(event.tabId, event.target)
            is BrowserEngineEvent.ExternalAppUriRequested ->
              openExternalUriSafely(event.uri, browserViewModel)
            is BrowserEngineEvent.PermissionPromptRequested ->
              browserViewModel.showPermissionPrompt(event.prompt)
            is BrowserEngineEvent.WebPromptRequested ->
              browserViewModel.showWebPrompt(event.prompt)
            is BrowserEngineEvent.FullScreenChanged ->
              browserViewModel.setFullScreen(event.tabId, event.isFullScreen)
            is BrowserEngineEvent.AndroidPermissionsRequested -> {
              val missing =
                event.permissions.filter { perm ->
                  ContextCompat.checkSelfPermission(this@MainActivity, perm) !=
                    PackageManager.PERMISSION_GRANTED
                }
              if (missing.isEmpty()) {
                event.onResult(true)
              } else {
                pendingAndroidPermissionCallback?.invoke(false)
                pendingAndroidPermissionCallback = event.onResult
                androidPermissionLauncher.launch(missing.toTypedArray())
              }
            }
            is BrowserEngineEvent.XpiExtensionRequested ->
              browserViewModel.installExtensionFromUri(event.uri)
          }
        }
      }

      LaunchedEffect(isPageFullScreen) {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
          WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (isPageFullScreen) {
          controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
          controller.show(WindowInsetsCompat.Type.systemBars())
        }
      }

      LaunchedEffect(externalUrl, prefs.openExternalLinksInVeyra) {
        val url = externalUrl ?: return@LaunchedEffect
        pendingExternalUrl.value = null
        browserViewModel.consumeAutoOpenRestoredBrowser()
        if (prefs.openExternalLinksInVeyra) {
          browserViewModel.openExternalLink(url)
        } else {
          openExternalUriSafely(url, browserViewModel)
        }
      }

      val themeMode =
        VeyraThemeMode.entries.firstOrNull { it.name == prefs.themeModeKey }
          ?: VeyraThemeMode.SYSTEM
      val accentPalette =
        VeyraAccentPalette.entries.firstOrNull { it.name == prefs.accentColorKey }
          ?: VeyraAccentPalette.PURPLE
      val surfaceStyle =
        VeyraSurfaceStyle.entries.firstOrNull { it.name == prefs.surfaceStyleKey }
          ?: VeyraSurfaceStyle.HAIRLINE
      val cornerStyle =
        VeyraCornerStyle.entries.firstOrNull { it.name == prefs.cornerStyleKey }
          ?: VeyraCornerStyle.BALANCED
      val isDarkTheme =
        when (themeMode) {
          VeyraThemeMode.LIGHT -> false
          VeyraThemeMode.DARK -> true
          VeyraThemeMode.SYSTEM -> isSystemInDarkTheme()
        }

      LaunchedEffect(isDarkTheme) {
        enableEdgeToEdge(
          statusBarStyle =
            if (isDarkTheme) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
          navigationBarStyle =
            if (isDarkTheme) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          window.isStatusBarContrastEnforced = false
          window.isNavigationBarContrastEnforced = false
        }
      }

      LaunchedEffect(Unit) {
        withFrameNanos { }
        if (!Build.FINGERPRINT.contains("robolectric", ignoreCase = true)) {
          runCatching { container.geckoRuntimeProvider.getOrCreateRuntime() }
        }
      }

      VeyraTheme(
        themeMode = themeMode,
        accentPalette = accentPalette,
        amoledBlack = prefs.amoledBlack,
        surfaceStyle = surfaceStyle,
        cornerStyle = cornerStyle,
        compactMode = prefs.compactMode,
        uiFontScale = prefs.uiFontScale,
        animationsEnabled = prefs.animationsEnabled,
      ) {
        Scaffold(
          modifier = Modifier.fillMaxSize(),
          containerColor = MaterialTheme.colorScheme.background,
        ) { innerPadding ->
          VeyraNavHost(
            uiState = uiState,
            preferencesFlow = browserViewModel.preferencesState,
            tabsFlow = browserViewModel.tabsState,
            libraryFlow = browserViewModel.libraryState,
            downloadsFlow = browserViewModel.downloadsState,
            sitePermissionsFlow = browserViewModel.sitePermissionsState,
            translationLanguagesFlow = browserViewModel.translationLanguagesState,
            extensionsFlow = browserViewModel.extensionsState,
            browserUiStateFlow = browserViewModel.uiState,
            themeMode = themeMode,
            animationsEnabled = prefs.animationsEnabled,
            onPrewarmSession = browserViewModel::prewarmBrowserSession,
            onToggleUltraOptimization = browserViewModel::setUltraOptimizationEnabled,
            onCycleThemeMode = {
              val next =
                when (themeMode) {
                  VeyraThemeMode.SYSTEM -> VeyraThemeMode.DARK
                  VeyraThemeMode.DARK -> VeyraThemeMode.LIGHT
                  VeyraThemeMode.LIGHT -> VeyraThemeMode.SYSTEM
                }
              browserViewModel.updatePreferences { it.copy(themeModeKey = next.name) }
            },
            resolveGeckoSession = browserViewModel::getGeckoSessionOrNull,
            thumbnailProvider = browserViewModel::getTabThumbnail,
            onStoreThumbnail = browserViewModel::storeTabThumbnail,
            onEnsureActiveTab = browserViewModel::ensureActiveTab,
            onOmniboxQueryChange = browserViewModel::updateOmniboxQuery,
            onSubmitBrowserInput = browserViewModel::submitInput,
            canBrowserGoBackNow = browserViewModel::canGoBackNow,
            onBrowserGoBack = browserViewModel::goBack,
            onBrowserGoForward = browserViewModel::goForward,
            onBrowserReloadOrStop = browserViewModel::reloadOrStop,
            onBrowserRetryCurrentTab = browserViewModel::reload,
            onNewTab = { priv, gid -> browserViewModel.openNewTab(isPrivate = priv, groupId = gid) },
            onOpenUrlInNewTab = browserViewModel::openUrlInNewTab,
            onOpenBackgroundTab = { url -> browserViewModel.openNewTab(initialUrl = url, select = false) },
            onSelectTab = browserViewModel::selectTab,
            onCloseTab = browserViewModel::closeTab,
            onCloseCurrentTab = browserViewModel::closeCurrentTab,
            onDuplicateCurrentTab = browserViewModel::duplicateCurrentTab,
            onCloseOtherTabs = { id -> browserViewModel.closeOtherTabs(id) },
            onCloseAllTabs = browserViewModel::closeAllTabs,
            onCloseAllPrivateTabs = browserViewModel::closeAllPrivateTabs,
            onRestoreClosedTab = browserViewModel::restoreLastClosedTab,
            onCreateGroup = browserViewModel::createTabGroup,
            onDeleteGroup = browserViewModel::deleteTabGroup,
            onMoveTabToGroup = browserViewModel::moveTabToGroup,
            onToggleBookmarkCurrentPage = browserViewModel::toggleBookmarkForCurrentPage,
            onOpenBookmark = browserViewModel::openBookmark,
            onDeleteBookmark = browserViewModel::deleteBookmark,
            onUpdateBookmark = browserViewModel::updateBookmark,
            onToggleBookmarkFavorite = browserViewModel::setBookmarkFavorite,
            onCreateBookmarkFolder = browserViewModel::createBookmarkFolder,
            onDeleteBookmarkFolder = browserViewModel::deleteBookmarkFolder,
            onSaveToReadingList = browserViewModel::saveToReadingList,
            onSaveCurrentPageToReadingList = browserViewModel::saveCurrentPageToReadingList,
            onToggleReadingListRead = browserViewModel::toggleReadingListItemRead,
            onDeleteReadingListItem = browserViewModel::deleteReadingListItem,
            onDeleteHistoryEntry = browserViewModel::deleteHistoryEntry,
            onClearHistory = browserViewModel::clearHistory,
            onToggleDesktopMode = browserViewModel::toggleDesktopMode,
            onFindInPage = browserViewModel::findInPage,
            onClearFindInPage = browserViewModel::clearFindInPage,
            onRefreshTranslationLanguages = browserViewModel::refreshTranslationLanguages,
            onTranslatePage = browserViewModel::translateCurrentPage,
            onTranslatePageWithSource = browserViewModel::translateCurrentPage,
            onRestoreOriginalLanguage = browserViewModel::restoreOriginalLanguage,
            onToggleReaderMode = browserViewModel::toggleReaderMode,
            onCloseReaderMode = browserViewModel::closeReaderMode,
            onUpdateReaderPrefs = { fontSize, width, theme ->
              browserViewModel.updatePreferences { current ->
                current.copy(
                  readerFontSizeSp = fontSize ?: current.readerFontSizeSp,
                  readerWidthDp = width ?: current.readerWidthDp,
                  readerTheme = theme ?: current.readerTheme,
                )
              }
            },
            onToggleThemeLightDark = browserViewModel::toggleThemeLightDark,
            onMoveShortcut = browserViewModel::moveShortcutInLayout,
            onAddShortcut = browserViewModel::addShortcutToLayout,
            onRemoveShortcut = browserViewModel::removeShortcutFromLayout,
            onReorderMenuShortcuts = browserViewModel::reorderMenuShortcuts,
            onResetToolbarToFactory = browserViewModel::resetToolbarLayoutToFactory,
            onMarkToolbarTutorialSeen = browserViewModel::markToolbarEditTutorialSeen,
            onUpdateTabSwitcherPrefs = { cols, showSearch, controlsBottom ->
              browserViewModel.updatePreferences { current ->
                current.copy(
                  tabGridColumns = cols ?: current.tabGridColumns,
                  showTabSearchBar = showSearch ?: current.showTabSearchBar,
                  tabSwitcherControlsBottom = controlsBottom ?: current.tabSwitcherControlsBottom,
                )
              }
            },
            onSetTrackingProtection = browserViewModel::setTrackingProtectionMode,
            onUpdatePreferences = browserViewModel::updatePreferences,
            onSaveHomeShortcuts = browserViewModel::saveHomeShortcuts,
            onPickWallpaper = { uri -> browserViewModel.setHomeWallpaperFromUri(this, uri) },
            onClearWallpaper = { browserViewModel.clearHomeWallpaper(this) },
            onRefreshExtensions = browserViewModel::refreshExtensions,
            onInstallExtensionFromDocument = { uri ->
              browserViewModel.installExtensionFromDocument(this, uri)
            },
            onInstallExtensionFromUrl = browserViewModel::installExtensionFromUri,
            onSetExtensionEnabled = browserViewModel::setExtensionEnabled,
            onSetExtensionPrivateAllowed = browserViewModel::setExtensionPrivateAllowed,
            onUninstallExtension = browserViewModel::uninstallExtension,
            onUpdateAllExtensions = browserViewModel::updateAllExtensions,
            onTriggerExtensionAction = browserViewModel::triggerExtensionAction,
            onOpenExtensionOptions = browserViewModel::openExtensionOptions,
            onAnswerExtensionInstallPrompt = browserViewModel::answerExtensionInstallPrompt,
            onDismissExtensionPopup = browserViewModel::dismissExtensionPopup,
            onRevokePermission = browserViewModel::revokeSitePermission,
            onClearBrowsingData = browserViewModel::clearBrowsingData,
            onConfirmDuplicateDownload = browserViewModel::confirmDuplicateDownload,
            onDismissDuplicateDownload = browserViewModel::dismissDuplicateDownload,
            onDismissContextMenu = browserViewModel::dismissContextMenu,
            onDismissTextSelection = browserViewModel::dismissTextSelection,
            onAnswerPermissionPrompt = browserViewModel::answerPermissionPrompt,
            onDismissWebPrompt = browserViewModel::dismissPendingWebPrompt,
            onClearResolvedWebPrompt = browserViewModel::clearResolvedWebPrompt,
            onLaunchFilePicker = { prompt ->
              pendingFilePickerPrompt?.let { prev -> if (prev !== prompt) prev.onDismiss() }
              pendingFilePickerPrompt = prompt
              val types = prompt.mimeTypes.toTypedArray()
              val launched =
                runCatching {
                  if (prompt.allowMultiple) multipleDocumentsLauncher.launch(types)
                  else singleDocumentLauncher.launch(types)
                }.isSuccess
              if (!launched) {
                pendingFilePickerPrompt = null
                browserViewModel.clearResolvedWebPrompt()
                prompt.onDismiss()
              }
            },
            onExitFullScreen = browserViewModel::exitFullScreen,
            onCancelDownload = { id -> browserViewModel.cancelDownload(id) },
            onRetryDownload = { id -> browserViewModel.retryDownload(id) },
            onDeleteDownload = { id -> browserViewModel.deleteDownload(id) },
            onClearDownloadHistory = browserViewModel::clearDownloadHistory,
            onOpenDownloadedFile = { rec -> openDownloadedFile(rec, browserViewModel) },
            onShareDownloadedFile = { rec -> shareDownloadedFile(rec, browserViewModel) },
            onOpenDownloadsFolder = { openDownloadsFolder(browserViewModel) },
            onCopyText = { text -> copyToClipboard(text, browserViewModel) },
            onShareText = { text -> shareText(text) },
            onOpenExternalApp = { uri -> openExternalUriSafely(uri, browserViewModel) },
            onDismissBrowserInputError = browserViewModel::dismissInputError,
            onDismissBrowserNotice = browserViewModel::dismissNotice,
            onSignInWithGoogle = homeViewModel::signInWithGoogle,
            onSignOut = homeViewModel::signOut,
            onRequestSync = homeViewModel::requestSync,
            onConfirmClaimUnownedData = homeViewModel::confirmClaimUnownedData,
            onDeclineClaimUnownedData = homeViewModel::declineClaimUnownedData,
            onReopenClaimPrompt = homeViewModel::reopenClaimPrompt,
            onDismissAuthError = homeViewModel::dismissAuthError,
            onDismissAuthNotice = homeViewModel::dismissAuthNotice,
            shouldAutoOpenRestoredBrowser = shouldAutoOpenRestored,
            onAutoOpenRestoredBrowserConsumed = browserViewModel::consumeAutoOpenRestoredBrowser,
            contentPadding = innerPadding,
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    captureIncomingViewIntent(intent)
  }

  override fun onStop() {
    activeBrowserViewModel?.persistSessionNow()
    super.onStop()
  }

  private fun captureIncomingViewIntent(intent: Intent?) {
    if (intent?.action != Intent.ACTION_VIEW) return
    val uri = intent.dataString?.trim().orEmpty()
    if (uri.startsWith("http://", ignoreCase = true) || uri.startsWith("https://", ignoreCase = true)) {
      pendingExternalUrl.value = uri
    }
  }

  private fun copyToClipboard(text: String, vm: BrowserViewModel) {
    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Veyra", text))
    vm.showNotice("Copiado al portapapeles.")
  }

  private fun shareText(text: String) {
    val shareIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
      }
    runCatching { startActivity(Intent.createChooser(shareIntent, "Compartir")) }
  }

  private fun openExternalUriSafely(uriString: String, vm: BrowserViewModel) {
    val parsed = runCatching { Uri.parse(uriString) }.getOrNull() ?: return
    val viewIntent = Intent(Intent.ACTION_VIEW, parsed).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val launched = runCatching { startActivity(viewIntent) }.isSuccess
    if (!launched) {
      vm.showNotice("No hay una aplicación instalada para abrir este enlace.")
    }
  }

  private fun resolveDownloadUri(record: DownloadRecordEntity): Uri? {
    record.contentUri?.takeIf { it.isNotBlank() }?.let { return Uri.parse(it) }
    val path = record.localPath?.takeIf { it.isNotBlank() } ?: return null
    val file = File(path)
    if (!file.exists()) return null
    return runCatching {
      FileProvider.getUriForFile(this, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
    }.getOrNull()
  }

  private fun openDownloadedFile(record: DownloadRecordEntity, vm: BrowserViewModel) {
    val uri = resolveDownloadUri(record)
    if (uri == null) {
      vm.showNotice("El archivo ya no está disponible en el dispositivo.")
      return
    }
    val intent =
      Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, record.mimeType?.takeIf { it.isNotBlank() } ?: "*/*")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    val launched = runCatching { startActivity(Intent.createChooser(intent, "Abrir archivo")) }.isSuccess
    if (!launched) vm.showNotice("No se encontró una aplicación para abrir este tipo de archivo.")
  }

  private fun shareDownloadedFile(record: DownloadRecordEntity, vm: BrowserViewModel) {
    val uri = resolveDownloadUri(record)
    if (uri == null) {
      vm.showNotice("El archivo ya no está disponible para compartir.")
      return
    }
    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = record.mimeType?.takeIf { it.isNotBlank() } ?: "*/*"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    runCatching { startActivity(Intent.createChooser(intent, "Compartir archivo")) }
  }

  private fun openDownloadsFolder(vm: BrowserViewModel) {
    val intent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)
    val launched = runCatching { startActivity(intent) }.isSuccess
    if (!launched) vm.showNotice("No se pudo abrir la carpeta de descargas del sistema.")
  }
}
