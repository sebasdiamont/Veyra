package com.example.navigation

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.data.local.DownloadRecordEntity
import com.sebasdiamont.veyra.core.data.local.ReadingListItemEntity
import com.sebasdiamont.veyra.core.data.preferences.BrowserPreferences
import com.sebasdiamont.veyra.core.data.preferences.BrowserShortcutId
import com.sebasdiamont.veyra.core.data.preferences.ReaderThemeMode
import com.sebasdiamont.veyra.core.data.preferences.ToolbarZone
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraThemeMode
import com.sebasdiamont.veyra.core.engine.BrowserTabId
import com.sebasdiamont.veyra.core.engine.BrowsingDataSelection
import com.sebasdiamont.veyra.core.engine.TabGroupColor
import com.sebasdiamont.veyra.core.engine.TabGroupId
import com.sebasdiamont.veyra.core.engine.TrackingProtectionMode
import com.sebasdiamont.veyra.feature.home.BrowserScreen
import com.sebasdiamont.veyra.feature.home.BrowserUiState
import com.sebasdiamont.veyra.feature.home.ClearDataRange
import com.sebasdiamont.veyra.feature.home.DownloadsScreen
import com.sebasdiamont.veyra.feature.home.ExtensionsScreen
import com.sebasdiamont.veyra.feature.home.HomeScreen
import com.sebasdiamont.veyra.feature.home.HomeUiState
import com.sebasdiamont.veyra.feature.home.LibraryScreen
import com.sebasdiamont.veyra.feature.home.PrivacyScreen
import com.sebasdiamont.veyra.feature.home.SettingsScreen
import kotlinx.serialization.Serializable
import org.mozilla.geckoview.GeckoSession

@Serializable data object HomeRoute

@Serializable data object BrowserRoute

@Serializable data object LibraryRoute

@Serializable data object DownloadsRoute

@Serializable data object PrivacyRoute

@Serializable data object SettingsRoute

@Serializable data object ExtensionsRoute

@Composable
fun VeyraNavHost(
  uiState: HomeUiState,
  browserUiState: BrowserUiState,
  themeMode: VeyraThemeMode,
  animationsEnabled: Boolean = true,
  onCycleThemeMode: () -> Unit,
  resolveGeckoSession: (BrowserTabId?) -> GeckoSession?,
  thumbnailProvider: (BrowserTabId) -> Bitmap? = { null },
  onStoreThumbnail: (BrowserTabId, Bitmap) -> Unit = { _, _ -> },
  onEnsureActiveTab: () -> Unit,
  onOmniboxQueryChange: (String) -> Unit = {},
  onSubmitBrowserInput: (String) -> Boolean,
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
  contentPadding: PaddingValues = PaddingValues(0.dp),
  modifier: Modifier = Modifier,
  navController: NavHostController = rememberNavController(),
) {
  val navigateToBrowser = {
    navController.navigate(BrowserRoute) { launchSingleTop = true }
  }

  NavHost(
    navController = navController,
    startDestination = HomeRoute,
    modifier = modifier,
    enterTransition = {
      if (animationsEnabled) fadeIn(tween(220)) + slideInHorizontally(tween(240)) { it / 12 }
      else EnterTransition.None
    },
    exitTransition = {
      if (animationsEnabled) fadeOut(tween(180)) else ExitTransition.None
    },
    popEnterTransition = {
      if (animationsEnabled) fadeIn(tween(200)) else EnterTransition.None
    },
    popExitTransition = {
      if (animationsEnabled) fadeOut(tween(180)) + slideOutHorizontally(tween(220)) { it / 12 }
      else ExitTransition.None
    },
  ) {
    composable<HomeRoute> {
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
        openTabCount = browserUiState.tabCount,
        searchEngineName =
          com.sebasdiamont.veyra.core.engine.SearchEngineConfig.fromKey(
              browserUiState.preferences.searchEngineKey,
              browserUiState.preferences.customSearchTemplate,
            )
            .name,
        bookmarks = browserUiState.bookmarks,
        preferences = browserUiState.preferences,
        extensionCount = browserUiState.extensions.count { it.enabled },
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
        modifier = Modifier.fillMaxSize().padding(contentPadding),
      )
    }

    composable<BrowserRoute> {
      BackHandler(
        enabled =
          browserUiState.readerState.isOpen || browserUiState.canGoBackActiveTab
      ) {
        onBrowserGoBack()
      }

      BrowserScreen(
        uiState = browserUiState,
        animationsEnabled = animationsEnabled,
        resolveGeckoSession = resolveGeckoSession,
        thumbnailProvider = thumbnailProvider,
        onStoreThumbnail = onStoreThumbnail,
        onEnsureActiveTab = onEnsureActiveTab,
        onOmniboxQueryChange = onOmniboxQueryChange,
        onSubmitInput = onSubmitBrowserInput,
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
      LibraryScreen(
        uiState = browserUiState,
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
        modifier = Modifier.fillMaxSize().padding(contentPadding),
      )
    }

    composable<DownloadsRoute> {
      DownloadsScreen(
        downloads = browserUiState.downloads,
        onNavigateBack = { navController.popBackStack() },
        onOpenFile = onOpenDownloadedFile,
        onShareFile = onShareDownloadedFile,
        onOpenDownloadsFolder = onOpenDownloadsFolder,
        onCancel = onCancelDownload,
        onRetry = onRetryDownload,
        onDelete = onDeleteDownload,
        onClearHistory = onClearDownloadHistory,
        modifier = Modifier.fillMaxSize().padding(contentPadding),
      )
    }

    composable<PrivacyRoute> {
      PrivacyScreen(
        preferences = browserUiState.preferences,
        sitePermissions = browserUiState.sitePermissions,
        privateTabCount = browserUiState.privateTabCount,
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
        modifier = Modifier.fillMaxSize().padding(contentPadding),
      )
    }

    composable<SettingsRoute> {
      SettingsScreen(
        preferences = browserUiState.preferences,
        translationLanguages = browserUiState.translationLanguages,
        extensionCount = browserUiState.extensions.size,
        onUpdatePreferences = onUpdatePreferences,
        onPickWallpaper = onPickWallpaper,
        onClearWallpaper = onClearWallpaper,
        onOpenExtensions = { navController.navigate(ExtensionsRoute) },
        onOpenPrivacy = { navController.navigate(PrivacyRoute) },
        onNavigateBack = { navController.popBackStack() },
        modifier = Modifier.fillMaxSize().padding(contentPadding),
      )
    }

    composable<ExtensionsRoute> {
      ExtensionsScreen(
        extensions = browserUiState.extensions,
        developerMode = browserUiState.preferences.extensionsDeveloperMode,
        isBusy = browserUiState.extensionsBusy,
        pendingInstallPrompt = browserUiState.pendingExtensionInstallPrompt,
        activePopup = browserUiState.activeExtensionPopup,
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
        modifier = Modifier.fillMaxSize().padding(contentPadding),
      )
    }
  }
}
