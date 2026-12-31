package com.example.navigation

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.data.local.DownloadRecordEntity
import com.sebasdiamont.veyra.core.data.local.ReadingListItemEntity
import com.sebasdiamont.veyra.core.data.local.SitePermissionRecordEntity
import com.sebasdiamont.veyra.core.data.preferences.BrowserPreferences
import com.sebasdiamont.veyra.core.data.preferences.BrowserShortcutId
import com.sebasdiamont.veyra.core.data.preferences.HomeShortcutItem
import com.sebasdiamont.veyra.core.data.preferences.ReaderThemeMode
import com.sebasdiamont.veyra.core.data.preferences.ToolbarZone
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraThemeMode
import com.sebasdiamont.veyra.core.engine.BrowserTabId
import com.sebasdiamont.veyra.core.engine.BrowsingDataSelection
import com.sebasdiamont.veyra.core.engine.PendingWebPrompt
import com.sebasdiamont.veyra.core.engine.SearchEngineConfig
import com.sebasdiamont.veyra.core.engine.TabGroupColor
import com.sebasdiamont.veyra.core.engine.TabGroupId
import com.sebasdiamont.veyra.core.engine.TrackingProtectionMode
import com.sebasdiamont.veyra.core.engine.TranslationLanguageOption
import com.sebasdiamont.veyra.feature.home.AccountScreen
import com.sebasdiamont.veyra.feature.home.BrowserExtensionsUiSlice
import com.sebasdiamont.veyra.feature.home.BrowserLibraryUiSlice
import com.sebasdiamont.veyra.feature.home.BrowserScreen
import com.sebasdiamont.veyra.feature.home.BrowserTabsOverviewSheet
import com.sebasdiamont.veyra.feature.home.BrowserTabsUiSlice
import com.sebasdiamont.veyra.feature.home.BrowserUiState
import com.sebasdiamont.veyra.feature.home.ClearDataRange
import com.sebasdiamont.veyra.feature.home.DownloadsScreen
import com.sebasdiamont.veyra.feature.home.ExtensionsScreen
import com.sebasdiamont.veyra.feature.home.HistoryScreen
import com.sebasdiamont.veyra.feature.home.HomeScreen
import com.sebasdiamont.veyra.feature.home.HomeUiState
import com.sebasdiamont.veyra.feature.home.LibraryScreen
import com.sebasdiamont.veyra.feature.home.PrivacyScreen
import com.sebasdiamont.veyra.feature.home.SettingsScreen
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import org.mozilla.geckoview.GeckoSession

@Serializable data object HomeRoute

@Serializable data object BrowserRoute

@Serializable data object LibraryRoute

@Serializable data object DownloadsRoute

@Serializable data object PrivacyRoute

@Serializable data object SettingsRoute

@Serializable data object ExtensionsRoute

@Serializable data object AccountRoute

@Serializable data object HistoryRoute

@Composable
fun VeyraNavHost(
  uiState: HomeUiState,
  preferencesFlow: StateFlow<BrowserPreferences>,
  tabsFlow: StateFlow<BrowserTabsUiSlice>,
  libraryFlow: StateFlow<BrowserLibraryUiSlice>,
  downloadsFlow: StateFlow<List<DownloadRecordEntity>>,
  sitePermissionsFlow: StateFlow<List<SitePermissionRecordEntity>>,
  translationLanguagesFlow: StateFlow<List<TranslationLanguageOption>>,
  extensionsFlow: StateFlow<BrowserExtensionsUiSlice>,
  browserUiStateFlow: StateFlow<BrowserUiState>,
  themeMode: VeyraThemeMode,
  animationsEnabled: Boolean = true,
  onPrewarmSession: () -> Unit = {},
  onToggleUltraOptimization: ((Boolean) -> Unit)? = null,
  onCycleThemeMode: () -> Unit,
  resolveGeckoSession: (BrowserTabId?) -> GeckoSession?,
  thumbnailProvider: (BrowserTabId) -> Bitmap? = { null },
  onStoreThumbnail: (BrowserTabId, Bitmap) -> Unit = { _, _ -> },
  onEnsureActiveTab: () -> Unit,
  onOmniboxQueryChange: (String) -> Unit = {},
  onSubmitBrowserInput: (String) -> Boolean,
  canBrowserGoBackNow: (() -> Boolean)? = null,
  onBrowserGoBack: () -> Unit,
  onBrowserGoForward: () -> Unit,
  onBrowserReloadOrStop: () -> Unit,
  onBrowserRetryCurrentTab: () -> Unit,
  onNewTab: (isPrivate: Boolean, groupId: TabGroupId?) -> Unit,
  onOpenUrlInNewTab: (String, Boolean) -> Unit = { _, priv -> onNewTab(priv, null) },
  onOpenBackgroundTab: (String) -> Unit = {},
  onSelectTab: (BrowserTabId) -> Unit,
  onCloseTab: (BrowserTabId) -> Unit,
  onCloseCurrentTab: () -> Unit = {},
  onDuplicateCurrentTab: () -> Unit = {},
  onCloseOtherTabs: (BrowserTabId) -> Unit = {},
  onCloseAllTabs: () -> Unit = {},
  onCloseAllPrivateTabs: () -> Unit = {},
  onRestoreClosedTab: () -> Unit = {},
  onCreateGroup: (String, TabGroupColor) -> Unit = { _, _ -> },
  onDeleteGroup: (TabGroupId) -> Unit = {},
  onMoveTabToGroup: (BrowserTabId, TabGroupId?) -> Unit = { _, _ -> },
  onToggleBookmarkCurrentPage: () -> Unit,
  onOpenBookmark: (BookmarkEntity) -> Unit,
  onDeleteBookmark: (Long) -> Unit,
  onUpdateBookmark: (Long, String, String, String) -> Unit = { _, _, _, _ -> },
  onToggleBookmarkFavorite: (Long, Boolean) -> Unit = { _, _ -> },
  onCreateBookmarkFolder: (String, String?) -> Unit = { _, _ -> },
  onDeleteBookmarkFolder: (Long) -> Unit = {},
  onSaveToReadingList: (String, String) -> Unit = { _, _ -> },
  onSaveCurrentPageToReadingList: () -> Unit = {},
  onToggleReadingListRead: (ReadingListItemEntity) -> Unit = {},
  onDeleteReadingListItem: (Long) -> Unit = {},
  onDeleteHistoryEntry: (Long) -> Unit = {},
  onClearHistory: (ClearDataRange) -> Unit = {},
  onToggleDesktopMode: () -> Unit = {},
  onFindInPage: (String, Boolean) -> Unit = { _, _ -> },
  onClearFindInPage: () -> Unit = {},
  onRefreshTranslationLanguages: () -> Unit = {},
  onTranslatePage: (String) -> Unit = {},
  onTranslatePageWithSource: (String?, String) -> Unit = { _, target -> onTranslatePage(target) },
  onRestoreOriginalLanguage: () -> Unit = {},
  onToggleReaderMode: () -> Unit = {},
  onCloseReaderMode: () -> Unit = {},
  onUpdateReaderPrefs: (Int?, Int?, ReaderThemeMode?) -> Unit = { _, _, _ -> },
  onToggleThemeLightDark: () -> Unit = {},
  onMoveShortcut: (BrowserShortcutId, ToolbarZone, ToolbarZone, Int?) -> Unit = { _, _, _, _ -> },
  onAddShortcut: (BrowserShortcutId, ToolbarZone, Int?) -> Unit = { _, _, _ -> },
  onRemoveShortcut: (BrowserShortcutId, ToolbarZone) -> Unit = { _, _ -> },
  onReorderMenuShortcuts: (Int, Int) -> Unit = { _, _ -> },
  onResetToolbarToFactory: () -> Unit = {},
  onMarkToolbarTutorialSeen: () -> Unit = {},
  onUpdateTabSwitcherPrefs: (Int?, Boolean?, Boolean?) -> Unit = { _, _, _ -> },
  onSetTrackingProtection: (TrackingProtectionMode) -> Unit = {},
  onUpdatePreferences: ((BrowserPreferences) -> BrowserPreferences) -> Unit = {},
  onSaveHomeShortcuts: (List<HomeShortcutItem>) -> Unit = {},
  onPickWallpaper: (Uri) -> Unit = {},
  onClearWallpaper: () -> Unit = {},
  onRefreshExtensions: () -> Unit = {},
  onInstallExtensionFromDocument: (Uri) -> Unit = {},
  onInstallExtensionFromUrl: (String) -> Unit = {},
  onSetExtensionEnabled: (String, Boolean) -> Unit = { _, _ -> },
  onSetExtensionPrivateAllowed: (String, Boolean) -> Unit = { _, _ -> },
  onUninstallExtension: (String) -> Unit = {},
  onUpdateAllExtensions: () -> Unit = {},
  onTriggerExtensionAction: (String) -> Unit = {},
  onOpenExtensionOptions: (String) -> Unit = {},
  onAnswerExtensionInstallPrompt: (Boolean, Boolean) -> Unit = { _, _ -> },
  onDismissExtensionPopup: () -> Unit = {},
  onRevokePermission: (String, String) -> Unit = { _, _ -> },
  onClearBrowsingData: (BrowsingDataSelection, ClearDataRange) -> Unit = { _, _ -> },
  onConfirmDuplicateDownload: () -> Unit = {},
  onDismissDuplicateDownload: () -> Unit = {},
  onDismissContextMenu: () -> Unit = {},
  onDismissTextSelection: () -> Unit = {},
  onAnswerPermissionPrompt: (Boolean, Boolean) -> Unit = { _, _ -> },
  onDismissWebPrompt: () -> Unit = {},
  onClearResolvedWebPrompt: () -> Unit = {},
  onLaunchFilePicker: (PendingWebPrompt.FilePicker) -> Unit = {},
  onExitFullScreen: () -> Unit = {},
  onCancelDownload: (Long) -> Unit = {},
  onRetryDownload: (Long) -> Unit = {},
  onDeleteDownload: (Long) -> Unit = {},
  onClearDownloadHistory: () -> Unit = {},
  onOpenDownloadedFile: (DownloadRecordEntity) -> Unit = {},
  onShareDownloadedFile: (DownloadRecordEntity) -> Unit = {},
  onOpenDownloadsFolder: () -> Unit = {},
  onCopyText: (String) -> Unit = {},
  onShareText: (String) -> Unit = {},
  onOpenExternalApp: (String) -> Unit = {},
  onDismissBrowserInputError: () -> Unit,
  onDismissBrowserNotice: () -> Unit,
  onSignInWithGoogle: (Context) -> Unit = {},
  onSignOut: () -> Unit = {},
  onRequestSync: () -> Unit = {},
  onConfirmClaimUnownedData: () -> Unit = {},
  onDeclineClaimUnownedData: () -> Unit = {},
  onReopenClaimPrompt: () -> Unit = {},
  onDismissAuthError: () -> Unit = {},
  onDismissAuthNotice: () -> Unit = {},
  shouldAutoOpenRestoredBrowser: Boolean = false,
  onAutoOpenRestoredBrowserConsumed: () -> Unit = {},
  contentPadding: PaddingValues = PaddingValues(0.dp),
  modifier: Modifier = Modifier,
  navController: NavHostController = rememberNavController(),
) {
  val prefs by preferencesFlow.collectAsStateWithLifecycle()

  val navigateToBrowser = {
    navController.navigate(BrowserRoute) { launchSingleTop = true }
  }
  LaunchedEffect(shouldAutoOpenRestoredBrowser) {
    if (shouldAutoOpenRestoredBrowser) {
      onAutoOpenRestoredBrowserConsumed()
      val isAtHome = navController.currentDestination?.hasRoute<HomeRoute>() != false
      if (isAtHome) {
        navigateToBrowser()
      }
    }
  }
  val useMotion = animationsEnabled && !prefs.ultraOptimizationEnabled

  NavHost(
    navController = navController,
    startDestination = HomeRoute,
    modifier = modifier,
    enterTransition = {
      if (useMotion) fadeIn(tween(150)) else EnterTransition.None
    },
    exitTransition = {
      if (useMotion) fadeOut(tween(120)) else ExitTransition.None
    },
    popEnterTransition = {
      if (useMotion) fadeIn(tween(140)) else EnterTransition.None
    },
    popExitTransition = {
      if (useMotion) fadeOut(tween(120)) else ExitTransition.None
    },
  ) {
    composable<HomeRoute> {
      val tabsSlice by tabsFlow.collectAsStateWithLifecycle()
      val librarySlice by libraryFlow.collectAsStateWithLifecycle()
      val extensionsSlice by extensionsFlow.collectAsStateWithLifecycle()
      var showHomeTabsSheet by remember { mutableStateOf(false) }

      Box(modifier = Modifier.fillMaxSize()) {
        HomeScreen(
          uiState = uiState,
          themeMode = themeMode,
          onCycleThemeMode = onCycleThemeMode,
          onSignInWithGoogle = onSignInWithGoogle,
          onSignOut = onSignOut,
          onRequestSync = onRequestSync,
          onConfirmClaimUnownedData = onConfirmClaimUnownedData,
          onDeclineClaimUnownedData = onDeclineClaimUnownedData,
          onReopenClaimPrompt = onReopenClaimPrompt,
          onDismissAuthError = onDismissAuthError,
          onDismissAuthNotice = onDismissAuthNotice,
          openTabCount = tabsSlice.tabCount,
          searchEngineName =
            remember(prefs.searchEngineKey, prefs.customSearchTemplate) {
              SearchEngineConfig.fromKey(prefs.searchEngineKey, prefs.customSearchTemplate).name
            },
          bookmarks = librarySlice.bookmarks,
          preferences = prefs,
          extensionCount =
            remember(extensionsSlice.extensions) { extensionsSlice.extensions.count { it.enabled } },
          onOpenBookmark = { bm ->
            onOpenBookmark(bm)
            navigateToBrowser()
          },
          onSubmitBrowserInput = { input ->
            val accepted = onSubmitBrowserInput(input)
            if (accepted) navigateToBrowser()
            accepted
          },
          onOpenBrowser = {
            onEnsureActiveTab()
            navigateToBrowser()
          },
          onOpenPrivateTab = {
            onNewTab(true, null)
            navigateToBrowser()
          },
          onOpenExtensions = { navController.navigate(ExtensionsRoute) },
          onOpenLibrary = { navController.navigate(LibraryRoute) },
          onOpenDownloads = { navController.navigate(DownloadsRoute) },
          onOpenPrivacy = { navController.navigate(PrivacyRoute) },
          onOpenSettings = { navController.navigate(SettingsRoute) },
          onOpenAccount = { navController.navigate(AccountRoute) },
          onOpenTabs = { showHomeTabsSheet = true },
          onSaveHomeShortcuts = onSaveHomeShortcuts,
          onPrewarmSession = onPrewarmSession,
          contentPadding = contentPadding,
          modifier = Modifier.fillMaxSize(),
        )

        if (showHomeTabsSheet) {
          BrowserTabsOverviewSheet(
            tabs = tabsSlice.tabs,
            activeTabId = tabsSlice.activeTabId,
            groups = tabsSlice.groups,
            canRestoreClosedTab = tabsSlice.recentlyClosedTabs.isNotEmpty(),
            thumbnailsVersion = tabsSlice.thumbnailsVersion,
            gridColumns = prefs.tabGridColumns,
            showSearchBar = prefs.showTabSearchBar,
            controlsAtBottom = prefs.tabSwitcherControlsBottom,
            ultraOptimizationEnabled = prefs.ultraOptimizationEnabled,
            onUpdateTabViewPrefs = onUpdateTabSwitcherPrefs,
            thumbnailProvider = thumbnailProvider,
            onSelectTab = { id ->
              showHomeTabsSheet = false
              onSelectTab(id)
              navigateToBrowser()
            },
            onCloseTab = onCloseTab,
            onCloseOtherTabs = onCloseOtherTabs,
            onCloseAllTabs = onCloseAllTabs,
            onCloseAllPrivateTabs = onCloseAllPrivateTabs,
            onRestoreClosedTab = onRestoreClosedTab,
            onNewTab = { priv, gid ->
              showHomeTabsSheet = false
              onNewTab(priv, gid)
              navigateToBrowser()
            },
            onCreateGroup = onCreateGroup,
            onDeleteGroup = onDeleteGroup,
            onMoveTabToGroup = onMoveTabToGroup,
            onDismiss = { showHomeTabsSheet = false },
          )
        }
      }
    }

    composable<BrowserRoute> {
      val browserUiState by browserUiStateFlow.collectAsStateWithLifecycle()
      BrowserScreen(
        uiState = browserUiState,
        animationsEnabled = useMotion,
        resolveGeckoSession = resolveGeckoSession,
        thumbnailProvider = thumbnailProvider,
        onStoreThumbnail = onStoreThumbnail,
        onEnsureActiveTab = onEnsureActiveTab,
        onOmniboxQueryChange = onOmniboxQueryChange,
        onSubmitInput = onSubmitBrowserInput,
        canGoBackNow = canBrowserGoBackNow,
        onGoBack = onBrowserGoBack,
        onGoForward = onBrowserGoForward,
        onReloadOrStop = onBrowserReloadOrStop,
        onRetryCurrentTab = onBrowserRetryCurrentTab,
        onNewTab = onNewTab,
        onOpenUrlInNewTab = onOpenUrlInNewTab,
        onOpenBackgroundTab = onOpenBackgroundTab,
        onSelectTab = onSelectTab,
        onCloseTab = onCloseTab,
        onCloseCurrentTab = onCloseCurrentTab,
        onDuplicateCurrentTab = onDuplicateCurrentTab,
        onCloseOtherTabs = onCloseOtherTabs,
        onCloseAllTabs = onCloseAllTabs,
        onCloseAllPrivateTabs = onCloseAllPrivateTabs,
        onRestoreClosedTab = onRestoreClosedTab,
        onCreateGroup = onCreateGroup,
        onDeleteGroup = onDeleteGroup,
        onMoveTabToGroup = onMoveTabToGroup,
        onToggleBookmarkCurrentPage = onToggleBookmarkCurrentPage,
        onOpenBookmark = onOpenBookmark,
        onDeleteBookmark = onDeleteBookmark,
        onSaveToReadingList = onSaveToReadingList,
        onSaveCurrentPageToReadingList = onSaveCurrentPageToReadingList,
        onToggleDesktopMode = onToggleDesktopMode,
        onFindInPage = onFindInPage,
        onClearFindInPage = onClearFindInPage,
        onRefreshTranslationLanguages = onRefreshTranslationLanguages,
        onTranslatePage = onTranslatePage,
        onTranslatePageWithSource = onTranslatePageWithSource,
        onRestoreOriginalLanguage = onRestoreOriginalLanguage,
        onToggleReaderMode = onToggleReaderMode,
        onCloseReaderMode = onCloseReaderMode,
        onUpdateReaderPrefs = onUpdateReaderPrefs,
        onToggleThemeLightDark = onToggleThemeLightDark,
        onClearSiteData = onClearBrowsingData,
        onConfirmDuplicateDownload = onConfirmDuplicateDownload,
        onDismissDuplicateDownload = onDismissDuplicateDownload,
        onDismissContextMenu = onDismissContextMenu,
        onDismissTextSelection = onDismissTextSelection,
        onAnswerPermissionPrompt = onAnswerPermissionPrompt,
        onDismissWebPrompt = onDismissWebPrompt,
        onClearResolvedWebPrompt = onClearResolvedWebPrompt,
        onLaunchFilePicker = onLaunchFilePicker,
        onExitFullScreen = onExitFullScreen,
        onCopyText = onCopyText,
        onShareText = onShareText,
        onOpenExternalApp = onOpenExternalApp,
        onOpenExtensions = { navController.navigate(ExtensionsRoute) },
        onTriggerExtensionAction = onTriggerExtensionAction,
        onOpenExtensionOptions = { id ->
          onOpenExtensionOptions(id)
          navigateToBrowser()
        },
        onAnswerExtensionInstallPrompt = onAnswerExtensionInstallPrompt,
        onDismissExtensionPopup = onDismissExtensionPopup,
        onMoveShortcut = onMoveShortcut,
        onAddShortcut = onAddShortcut,
        onRemoveShortcut = onRemoveShortcut,
        onReorderMenuShortcuts = onReorderMenuShortcuts,
        onResetToolbarToFactory = onResetToolbarToFactory,
        onMarkToolbarTutorialSeen = onMarkToolbarTutorialSeen,
        onUpdateTabSwitcherPrefs = onUpdateTabSwitcherPrefs,
        onOpenHistory = { navController.navigate(HistoryRoute) },
        onOpenLibrary = { navController.navigate(LibraryRoute) },
        onOpenDownloads = { navController.navigate(DownloadsRoute) },
        onOpenPrivacy = { navController.navigate(PrivacyRoute) },
        onOpenSettings = { navController.navigate(SettingsRoute) },
        onNavigateHome = { navController.popBackStack(HomeRoute, inclusive = false) },
        onDismissInputError = onDismissBrowserInputError,
        onDismissNotice = onDismissBrowserNotice,
        modifier = Modifier.fillMaxSize(),
      )
    }

    composable<LibraryRoute> {
      val librarySlice by libraryFlow.collectAsStateWithLifecycle()
      val libraryUiState =
        remember(librarySlice) {
          BrowserUiState(
            activeOwnerUid = librarySlice.activeOwnerUid,
            bookmarks = librarySlice.bookmarks,
            bookmarkFolders = librarySlice.bookmarkFolders,
            readingList = librarySlice.readingList,
            history = librarySlice.history,
          )
        }
      LibraryScreen(
        uiState = libraryUiState,
        onNavigateBack = { navController.popBackStack() },
        onOpenBookmark = { bm ->
          onOpenBookmark(bm)
          navigateToBrowser()
        },
        onDeleteBookmark = onDeleteBookmark,
        onUpdateBookmark = onUpdateBookmark,
        onToggleBookmarkFavorite = onToggleBookmarkFavorite,
        onCreateFolder = onCreateBookmarkFolder,
        onDeleteFolder = onDeleteBookmarkFolder,
        onOpenUrl = { url ->
          onSubmitBrowserInput(url)
          navigateToBrowser()
        },
        onToggleReadingListRead = onToggleReadingListRead,
        onDeleteReadingListItem = onDeleteReadingListItem,
        onDeleteHistoryEntry = onDeleteHistoryEntry,
        onClearHistory = onClearHistory,
        contentPadding = contentPadding,
        modifier = Modifier.fillMaxSize(),
      )
    }

    composable<DownloadsRoute> {
      val downloads by downloadsFlow.collectAsStateWithLifecycle()
      DownloadsScreen(
        downloads = downloads,
        onNavigateBack = { navController.popBackStack() },
        onOpenFile = onOpenDownloadedFile,
        onShareFile = onShareDownloadedFile,
        onOpenDownloadsFolder = onOpenDownloadsFolder,
        onCancel = onCancelDownload,
        onRetry = onRetryDownload,
        onDelete = onDeleteDownload,
        onClearHistory = onClearDownloadHistory,
        contentPadding = contentPadding,
        modifier = Modifier.fillMaxSize(),
      )
    }

    composable<PrivacyRoute> {
      val sitePermissions by sitePermissionsFlow.collectAsStateWithLifecycle()
      val tabsSlice by tabsFlow.collectAsStateWithLifecycle()
      PrivacyScreen(
        preferences = prefs,
        sitePermissions = sitePermissions,
        privateTabCount = tabsSlice.privateTabCount,
        onNavigateBack = { navController.popBackStack() },
        onOpenPrivateTab = {
          onNewTab(true, null)
          navigateToBrowser()
        },
        onCloseAllPrivateTabs = onCloseAllPrivateTabs,
        onSetTrackingProtection = onSetTrackingProtection,
        onUpdatePreferences = onUpdatePreferences,
        onRevokePermission = onRevokePermission,
        onClearBrowsingData = onClearBrowsingData,
        contentPadding = contentPadding,
        modifier = Modifier.fillMaxSize(),
      )
    }

    composable<SettingsRoute>(
      enterTransition = { if (useMotion) fadeIn(tween(90)) else EnterTransition.None },
      exitTransition = { if (useMotion) fadeOut(tween(80)) else ExitTransition.None },
      popEnterTransition = { if (useMotion) fadeIn(tween(80)) else EnterTransition.None },
      popExitTransition = { if (useMotion) fadeOut(tween(70)) else ExitTransition.None },
    ) {
      val translationLanguages by translationLanguagesFlow.collectAsStateWithLifecycle()
      val extensionsSlice by extensionsFlow.collectAsStateWithLifecycle()
      SettingsScreen(
        preferences = prefs,
        translationLanguages = translationLanguages,
        extensionCount = extensionsSlice.extensions.size,
        onUpdatePreferences = onUpdatePreferences,
        onToggleUltraOptimization = { enabled ->
          if (onToggleUltraOptimization != null) onToggleUltraOptimization(enabled)
          else onUpdatePreferences { it.withUltraOptimization(enabled) }
        },
        onPickWallpaper = onPickWallpaper,
        onClearWallpaper = onClearWallpaper,
        onOpenExtensions = { navController.navigate(ExtensionsRoute) },
        onOpenAccount = { navController.navigate(AccountRoute) },
        onOpenPrivacy = { navController.navigate(PrivacyRoute) },
        onNavigateBack = { navController.popBackStack() },
        contentPadding = contentPadding,
        modifier = Modifier.fillMaxSize(),
      )
    }

    composable<ExtensionsRoute> {
      val extensionsSlice by extensionsFlow.collectAsStateWithLifecycle()
      ExtensionsScreen(
        extensions = extensionsSlice.extensions,
        developerMode = prefs.extensionsDeveloperMode,
        isBusy = extensionsSlice.extensionsBusy,
        pendingInstallPrompt = extensionsSlice.pendingExtensionInstallPrompt,
        activePopup = extensionsSlice.activeExtensionPopup,
        onNavigateBack = { navController.popBackStack() },
        onRefresh = onRefreshExtensions,
        onToggleDeveloperMode = { enabled ->
          onUpdatePreferences { it.copy(extensionsDeveloperMode = enabled) }
        },
        onInstallFromDocument = onInstallExtensionFromDocument,
        onInstallFromUrl = onInstallExtensionFromUrl,
        onOpenStorefront = { storeUrl ->
          onSubmitBrowserInput(storeUrl)
          navigateToBrowser()
        },
        onSetEnabled = onSetExtensionEnabled,
        onSetPrivateAllowed = onSetExtensionPrivateAllowed,
        onUninstall = onUninstallExtension,
        onUpdateAll = onUpdateAllExtensions,
        onTriggerAction = onTriggerExtensionAction,
        onOpenOptions = { id ->
          onOpenExtensionOptions(id)
          navigateToBrowser()
        },
        onAnswerInstallPrompt = onAnswerExtensionInstallPrompt,
        onDismissPopup = onDismissExtensionPopup,
        contentPadding = contentPadding,
        modifier = Modifier.fillMaxSize(),
      )
    }

    composable<AccountRoute> {
      AccountScreen(
        uiState = uiState,
        onSignInWithGoogle = onSignInWithGoogle,
        onSignOut = onSignOut,
        onRequestSync = onRequestSync,
        onConfirmClaimUnownedData = onConfirmClaimUnownedData,
        onDeclineClaimUnownedData = onDeclineClaimUnownedData,
        onReopenClaimPrompt = onReopenClaimPrompt,
        onDismissAuthError = onDismissAuthError,
        onDismissAuthNotice = onDismissAuthNotice,
        onOpenLibrary = { navController.navigate(LibraryRoute) },
        onNavigateBack = { navController.popBackStack() },
        contentPadding = contentPadding,
        modifier = Modifier.fillMaxSize(),
      )
    }

    composable<HistoryRoute> {
      val librarySlice by libraryFlow.collectAsStateWithLifecycle()
      HistoryScreen(
        history = librarySlice.history,
        onNavigateBack = { navController.popBackStack() },
        onOpenUrl = { url ->
          onSubmitBrowserInput(url)
          navigateToBrowser()
        },
        onDeleteHistoryEntry = onDeleteHistoryEntry,
        onClearHistory = onClearHistory,
        contentPadding = contentPadding,
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}
