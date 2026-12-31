package com.sebasdiamont.veyra.feature.home

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.data.preferences.BrowserShortcutId
import com.sebasdiamont.veyra.core.data.preferences.ReaderThemeMode
import com.sebasdiamont.veyra.core.data.preferences.ToolbarZone
import com.sebasdiamont.veyra.core.designsystem.component.VeyraAmbientBackground
import com.sebasdiamont.veyra.core.designsystem.component.VeyraBrandMark
import com.sebasdiamont.veyra.core.designsystem.component.VeyraDomainBadge
import com.sebasdiamont.veyra.core.designsystem.component.VeyraIconSquircle
import com.sebasdiamont.veyra.core.designsystem.component.veyraMinimalSurface
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme
import com.sebasdiamont.veyra.core.engine.BrowserLoadError
import com.sebasdiamont.veyra.core.engine.BrowserSecurityStatus
import com.sebasdiamont.veyra.core.engine.BrowserTabId
import com.sebasdiamont.veyra.core.engine.BrowsingDataSelection
import com.sebasdiamont.veyra.core.engine.PendingWebPrompt
import com.sebasdiamont.veyra.core.engine.SearchEngineConfig
import com.sebasdiamont.veyra.core.engine.TabGroupColor
import com.sebasdiamont.veyra.core.engine.TabGroupId
import com.sebasdiamont.veyra.core.engine.UrlInputParser
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

@Composable
fun BrowserScreen(
  uiState: BrowserUiState,
  resolveGeckoSession: (BrowserTabId?) -> GeckoSession?,
  animationsEnabled: Boolean = true,
  thumbnailProvider: (BrowserTabId) -> Bitmap? = { null },
  onStoreThumbnail: (BrowserTabId, Bitmap) -> Unit = { _, _ -> },
  onEnsureActiveTab: () -> Unit,
  onOmniboxQueryChange: (String) -> Unit = {},
  onSubmitInput: (String) -> Boolean,
  canGoBackNow: (() -> Boolean)? = null,
  onGoBack: () -> Unit,
  onGoForward: () -> Unit,
  onReloadOrStop: () -> Unit,
  onRetryCurrentTab: () -> Unit,
  onNewTab: (isPrivate: Boolean, groupId: TabGroupId?) -> Unit = { _, _ -> },
  onOpenUrlInNewTab: (String, Boolean) -> Unit = { uri, priv -> onNewTab(priv, null).also { onSubmitInput(uri) } },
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
  onSaveToReadingList: (String, String) -> Unit = { _, _ -> },
  onSaveCurrentPageToReadingList: () -> Unit = {},
  onToggleDesktopMode: () -> Unit = {},
  onFindInPage: (String, Boolean) -> Unit = { _, _ -> },
  onClearFindInPage: () -> Unit = {},
  onRefreshTranslationLanguages: () -> Unit = {},
  onTranslatePage: (String) -> Unit = {},
  onTranslatePageWithSource: (String?, String) -> Unit = { _, target -> onTranslatePage(target) },
  onRestoreOriginalLanguage: () -> Unit = {},
  onToggleReaderMode: () -> Unit = {},
  onCloseReaderMode: () -> Unit = {},
  onUpdateReaderPrefs: (fontSizeSp: Int?, widthDp: Int?, theme: ReaderThemeMode?) -> Unit = { _, _, _ -> },
  onToggleThemeLightDark: () -> Unit = {},
  onClearSiteData: (BrowsingDataSelection, ClearDataRange) -> Unit = { _, _ -> },
  onConfirmDuplicateDownload: () -> Unit = {},
  onDismissDuplicateDownload: () -> Unit = {},
  onDismissContextMenu: () -> Unit = {},
  onDismissTextSelection: () -> Unit = {},
  onAnswerPermissionPrompt: (Boolean, Boolean) -> Unit = { _, _ -> },
  onDismissWebPrompt: () -> Unit = {},
  onClearResolvedWebPrompt: () -> Unit = {},
  onLaunchFilePicker: (PendingWebPrompt.FilePicker) -> Unit = {},
  onExitFullScreen: () -> Unit = {},
  onCopyText: (String) -> Unit = {},
  onShareText: (String) -> Unit = {},
  onOpenExternalApp: (String) -> Unit = {},
  onOpenExtensions: () -> Unit = {},
  onTriggerExtensionAction: (String) -> Unit = {},
  onOpenExtensionOptions: (String) -> Unit = {},
  onAnswerExtensionInstallPrompt: (Boolean, Boolean) -> Unit = { _, _ -> },
  onDismissExtensionPopup: () -> Unit = {},
  onMoveShortcut: (BrowserShortcutId, ToolbarZone, ToolbarZone, Int?) -> Unit = { _, _, _, _ -> },
  onAddShortcut: (BrowserShortcutId, ToolbarZone, Int?) -> Unit = { _, _, _ -> },
  onRemoveShortcut: (BrowserShortcutId, ToolbarZone) -> Unit = { _, _ -> },
  onReorderMenuShortcuts: (Int, Int) -> Unit = { _, _ -> },
  onResetToolbarToFactory: () -> Unit = {},
  onMarkToolbarTutorialSeen: () -> Unit = {},
  onUpdateTabSwitcherPrefs: (columns: Int?, showSearch: Boolean?, controlsBottom: Boolean?) -> Unit = { _, _, _ -> },
  onOpenLibrary: () -> Unit = {},
  onOpenHistory: () -> Unit = {},
  onOpenDownloads: () -> Unit = {},
  onOpenPrivacy: () -> Unit = {},
  onOpenSettings: () -> Unit = {},
  onNavigateHome: () -> Unit,
  onDismissInputError: () -> Unit,
  onDismissNotice: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val focusManager = LocalFocusManager.current
  val haptics = LocalHapticFeedback.current
  val coroutineScope = rememberCoroutineScope()
  val prefs = uiState.preferences
  val activeTab = uiState.activeTab
  val activeUrl = activeTab?.url.orEmpty()
  val isPrivate = activeTab?.isPrivate == true
  val scopedTabs = remember(uiState.tabs, isPrivate) { uiState.tabs.filter { it.isPrivate == isPrivate } }
  val activeScopedIndex =
    remember(scopedTabs, activeTab?.id) { scopedTabs.indexOfFirst { it.id == activeTab?.id } }
  val searchEngineName =
    remember(prefs.searchEngineKey, prefs.customSearchTemplate) {
      SearchEngineConfig.fromKey(prefs.searchEngineKey, prefs.customSearchTemplate).name
    }
  val displayDomain =
    remember(activeUrl) {
      formatOmniboxDisplayUrl(activeUrl)
    }

  var isOmniboxFocused by remember { mutableStateOf(false) }
  var showTabsSheet by remember { mutableStateOf(false) }
  var showBookmarksSheet by remember { mutableStateOf(false) }
  var showExtensionsSheet by remember { mutableStateOf(false) }
  var showOverflowMenu by remember { mutableStateOf(false) }
  var showSecurityDialog by remember { mutableStateOf(false) }
  var showFindBar by remember { mutableStateOf(false) }
  var showTranslationBar by remember { mutableStateOf(false) }
  var isBottomBarCollapsed by remember { mutableStateOf(false) }
  var addressField by remember { mutableStateOf(TextFieldValue(activeUrl)) }
  var geckoViewRef by remember { mutableStateOf<GeckoView?>(null) }

  val editState = remember { BrowserEditModeState() }

  val enabledExtensionCount = remember(uiState.extensions) { uiState.extensions.count { it.enabled } }
  val compactPad = if (prefs.compactMode) 4.dp else 7.dp
  val omniboxMinHeight = if (prefs.compactMode) 44.dp else 48.dp
  val privateBg = Color(0xFF14101E)
  val privateContainer = Color(0xFF261E38)
  val screenBg = if (isPrivate) privateBg else MaterialTheme.colorScheme.background

  val captureCurrentThumbnail: () -> Unit = {
    val tab = activeTab
    if (
      !prefs.ultraOptimizationEnabled &&
        tab != null && tab.error == null &&
        tab.url.isNotBlank() && tab.url != UrlInputParser.ABOUT_BLANK
    ) {
      captureScaledThumbnail(geckoViewRef, tab.id, coroutineScope, onStoreThumbnail)
    }
  }

  val switchToPreviousTab = {
    if (activeScopedIndex > 0) {
      captureCurrentThumbnail()
      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
      onSelectTab(scopedTabs[activeScopedIndex - 1].id)
    }
  }
  val switchToNextTab = {
    if (activeScopedIndex in 0 until scopedTabs.lastIndex) {
      captureCurrentThumbnail()
      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
      onSelectTab(scopedTabs[activeScopedIndex + 1].id)
    }
  }
  val openTabsFromGesture = {
    captureCurrentThumbnail()
    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    showTabsSheet = true
  }

  val executeShortcut: (BrowserShortcutId) -> Unit = { shortcut ->
    when (shortcut) {
      BrowserShortcutId.OMNIBOX -> Unit
      BrowserShortcutId.OVERFLOW_MENU -> showOverflowMenu = true
      BrowserShortcutId.BACK -> {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onGoBack()
      }
      BrowserShortcutId.FORWARD -> {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onGoForward()
      }
      BrowserShortcutId.RELOAD_STOP -> onReloadOrStop()
      BrowserShortcutId.HOME -> onNavigateHome()
      BrowserShortcutId.TABS -> openTabsFromGesture()
      BrowserShortcutId.BOOKMARKS -> showBookmarksSheet = true
      BrowserShortcutId.ADD_BOOKMARK -> {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onToggleBookmarkCurrentPage()
      }
      BrowserShortcutId.EXTENSIONS -> showExtensionsSheet = true
      BrowserShortcutId.NEW_TAB -> onNewTab(false, null)
      BrowserShortcutId.NEW_PRIVATE_TAB -> onNewTab(true, null)
      BrowserShortcutId.CLOSE_TAB -> onCloseCurrentTab()
      BrowserShortcutId.REOPEN_TAB -> onRestoreClosedTab()
      BrowserShortcutId.DUPLICATE_TAB -> onDuplicateCurrentTab()
      BrowserShortcutId.SHARE -> onShareText(activeUrl.ifBlank { "https://www.google.com" })
      BrowserShortcutId.COPY_URL -> onCopyText(activeUrl)
      BrowserShortcutId.FIND_IN_PAGE -> showFindBar = true
      BrowserShortcutId.DESKTOP_MODE -> onToggleDesktopMode()
      BrowserShortcutId.READER_MODE -> onToggleReaderMode()
      BrowserShortcutId.TRANSLATE -> {
        onRefreshTranslationLanguages()
        showTranslationBar = true
        val target = activeTab?.translation?.targetLang?.takeIf { it.isNotBlank() }
          ?: prefs.translationTargetLang.ifBlank { "es" }
        val source = activeTab?.translation?.selectedSourceLang?.takeIf { it.isNotBlank() } ?: "auto"
        if (activeTab?.translation?.isTranslated != true && activeTab?.translation?.isTranslating != true) {
          onTranslatePageWithSource(source, target)
        }
      }
      BrowserShortcutId.SAVE_READING_LIST -> onSaveCurrentPageToReadingList()
      BrowserShortcutId.HISTORY -> onOpenHistory()
      BrowserShortcutId.LIBRARY -> onOpenLibrary()
      BrowserShortcutId.DOWNLOADS -> onOpenDownloads()
      BrowserShortcutId.PRIVACY -> onOpenPrivacy()
      BrowserShortcutId.SITE_INFO -> showSecurityDialog = true
      BrowserShortcutId.CLEAR_SITE_DATA ->
        onClearSiteData(
          BrowsingDataSelection(history = false, cookies = true, cache = true, siteData = true),
          ClearDataRange.ALL_TIME,
        )
      BrowserShortcutId.TOGGLE_THEME -> onToggleThemeLightDark()
      BrowserShortcutId.SETTINGS -> onOpenSettings()
    }
  }

  val topItems = prefs.topBarItems
  val bottomItems = prefs.bottomBarItems
  val omniboxInBottom = BrowserShortcutId.OMNIBOX in bottomItems
  val overflowInBottom = BrowserShortcutId.OVERFLOW_MENU in bottomItems

  val latestCanGoBack by rememberUpdatedState(uiState.canGoBackActiveTab)
  val latestCanGoBackNow by rememberUpdatedState(canGoBackNow)
  val latestIsEditMode by rememberUpdatedState(editState.isEditMode)
  val latestShowTutorial by rememberUpdatedState(editState.showTutorial)
  val latestContextMenu by rememberUpdatedState(uiState.contextMenuState)
  val latestTextSelection by rememberUpdatedState(uiState.textSelectionState)
  val latestPermissionPrompt by rememberUpdatedState(uiState.pendingPermissionPrompt)
  val latestWebPrompt by rememberUpdatedState(uiState.pendingWebPrompt)
  val latestDupDownload by rememberUpdatedState(uiState.duplicateDownloadPrompt)
  val latestExtPrompt by rememberUpdatedState(uiState.pendingExtensionInstallPrompt)
  val latestExtPopup by rememberUpdatedState(uiState.activeExtensionPopup)
  val latestShowOverflowMenu by rememberUpdatedState(showOverflowMenu)
  val latestShowTabsSheet by rememberUpdatedState(showTabsSheet)
  val latestShowBookmarksSheet by rememberUpdatedState(showBookmarksSheet)
  val latestShowExtensionsSheet by rememberUpdatedState(showExtensionsSheet)
  val latestShowSecurityDialog by rememberUpdatedState(showSecurityDialog)
  val latestIsFullScreen by rememberUpdatedState(uiState.isPageFullScreen)
  val latestShowTranslationBar by rememberUpdatedState(showTranslationBar)
  val latestReaderOpen by rememberUpdatedState(uiState.readerState.isOpen)
  val latestShowFindBar by rememberUpdatedState(showFindBar)
  val latestOmniboxFocused by rememberUpdatedState(isOmniboxFocused)
  val latestOnMarkTutorialSeen by rememberUpdatedState(onMarkToolbarTutorialSeen)
  val latestOnDismissContextMenu by rememberUpdatedState(onDismissContextMenu)
  val latestOnDismissTextSelection by rememberUpdatedState(onDismissTextSelection)
  val latestOnAnswerPermission by rememberUpdatedState(onAnswerPermissionPrompt)
  val latestOnDismissWebPrompt by rememberUpdatedState(onDismissWebPrompt)
  val latestOnExitFullScreen by rememberUpdatedState(onExitFullScreen)
  val latestOnDismissDupDownload by rememberUpdatedState(onDismissDuplicateDownload)
  val latestOnAnswerExtPrompt by rememberUpdatedState(onAnswerExtensionInstallPrompt)
  val latestOnDismissExtPopup by rememberUpdatedState(onDismissExtensionPopup)
  val latestOnCloseReaderMode by rememberUpdatedState(onCloseReaderMode)
  val latestOnClearFindInPage by rememberUpdatedState(onClearFindInPage)
  val latestOnOmniboxQueryChange by rememberUpdatedState(onOmniboxQueryChange)
  val latestOnGoBack by rememberUpdatedState(onGoBack)
  val latestOnNavigateHome by rememberUpdatedState(onNavigateHome)

  BackHandler(enabled = true) {
    val action =
      resolveBrowserBackAction(
        BrowserBackSnapshot(
          showTutorial = latestShowTutorial,
          isEditMode = latestIsEditMode,
          hasWebPrompt = latestWebPrompt != null,
          hasContextMenu = latestContextMenu != null,
          hasTextSelection = latestTextSelection != null,
          hasPermissionPrompt = latestPermissionPrompt != null,
          hasDuplicateDownloadPrompt = latestDupDownload != null,
          hasExtensionInstallPrompt = latestExtPrompt != null,
          hasExtensionPopup = latestExtPopup != null,
          showOverflowMenu = latestShowOverflowMenu,
          showTabsSheet = latestShowTabsSheet,
          showBookmarksSheet = latestShowBookmarksSheet,
          showExtensionsSheet = latestShowExtensionsSheet,
          showSecurityDialog = latestShowSecurityDialog,
          isFullScreen = latestIsFullScreen,
          showTranslationBar = latestShowTranslationBar,
          isReaderOpen = latestReaderOpen,
          showFindBar = latestShowFindBar,
          isOmniboxFocused = latestOmniboxFocused,
          canGoBackInTabOrStack = latestCanGoBackNow?.invoke() ?: latestCanGoBack,
        )
      )
    when (action) {
      BrowserBackAction.DISMISS_TUTORIAL -> {
        editState.showTutorial = false
        latestOnMarkTutorialSeen()
      }
      BrowserBackAction.EXIT_EDIT_MODE -> editState.exitEditMode()
      BrowserBackAction.DISMISS_WEB_PROMPT -> latestOnDismissWebPrompt()
      BrowserBackAction.DISMISS_CONTEXT_MENU -> latestOnDismissContextMenu()
      BrowserBackAction.DISMISS_TEXT_SELECTION -> latestOnDismissTextSelection()
      BrowserBackAction.DISMISS_PERMISSION_PROMPT -> latestOnAnswerPermission(false, false)
      BrowserBackAction.DISMISS_DUPLICATE_DOWNLOAD -> latestOnDismissDupDownload()
      BrowserBackAction.DISMISS_EXTENSION_PROMPT -> latestOnAnswerExtPrompt(false, false)
      BrowserBackAction.DISMISS_EXTENSION_POPUP -> latestOnDismissExtPopup()
      BrowserBackAction.DISMISS_OVERFLOW_MENU -> showOverflowMenu = false
      BrowserBackAction.DISMISS_TABS_SHEET -> showTabsSheet = false
      BrowserBackAction.DISMISS_BOOKMARKS_SHEET -> showBookmarksSheet = false
      BrowserBackAction.DISMISS_EXTENSIONS_SHEET -> showExtensionsSheet = false
      BrowserBackAction.DISMISS_SECURITY_DIALOG -> showSecurityDialog = false
      BrowserBackAction.EXIT_FULLSCREEN -> latestOnExitFullScreen()
      BrowserBackAction.DISMISS_TRANSLATION_BAR -> showTranslationBar = false
      BrowserBackAction.CLOSE_READER -> latestOnCloseReaderMode()
      BrowserBackAction.CLOSE_FIND_BAR -> {
        showFindBar = false
        latestOnClearFindInPage()
      }
      BrowserBackAction.UNFOCUS_OMNIBOX -> {
        isOmniboxFocused = false
        latestOnOmniboxQueryChange("")
        focusManager.clearFocus()
      }
      BrowserBackAction.GO_BACK_IN_TAB_OR_STACK -> latestOnGoBack()
      BrowserBackAction.NAVIGATE_HOME -> latestOnNavigateHome()
    }
  }

  LaunchedEffect(Unit) { onEnsureActiveTab() }

  LaunchedEffect(activeTab?.id, activeUrl, isOmniboxFocused) {
    if (!isOmniboxFocused) {
      val display = if (activeUrl == UrlInputParser.ABOUT_BLANK) "" else activeUrl
      addressField = TextFieldValue(text = display, selection = TextRange(0, display.length))
    }
  }

  LaunchedEffect(
    activeTab?.id,
    activeTab?.isLoading,
    activeTab?.progress,
    activeTab?.url,
    prefs.ultraOptimizationEnabled,
  ) {
    if (prefs.ultraOptimizationEnabled) return@LaunchedEffect
    val tab = activeTab ?: return@LaunchedEffect
    if (!tab.isLoading && tab.progress >= 100 && tab.error == null &&
      tab.url.isNotBlank() && tab.url != UrlInputParser.ABOUT_BLANK
    ) {
      delay(300L)
      captureScaledThumbnail(geckoViewRef, tab.id, coroutineScope, onStoreThumbnail)
    }
  }

  // Auto-collapse whichever secondary bar does NOT hold the omnibox when enabled
  LaunchedEffect(
    prefs.autoHideToolbar,
    topItems,
    bottomItems,
    editState.isEditMode,
    activeTab?.id,
    activeTab?.isLoading,
    isOmniboxFocused,
  ) {
    if (editState.isEditMode || !prefs.autoHideToolbar || topItems.isEmpty() || bottomItems.isEmpty() || omniboxInBottom) {
      isBottomBarCollapsed = false
      return@LaunchedEffect
    }
    if (isOmniboxFocused || activeTab?.isLoading == true || activeUrl.isBlank() || activeUrl == UrlInputParser.ABOUT_BLANK) {
      isBottomBarCollapsed = false
    } else {
      delay(2200L)
      isBottomBarCollapsed = true
    }
  }

  val omniboxComposable: @Composable (Modifier, Boolean) -> Unit = { boxModifier, interactive ->
    BrowserOmnibox(
      value = addressField,
      displayDomain = displayDomain,
      searchEngineName = searchEngineName,
      interactive = interactive,
      onValueChange = {
        addressField = it
        onOmniboxQueryChange(it.text)
      },
      securityStatus = activeTab?.security?.status ?: BrowserSecurityStatus.UNKNOWN,
      blockedTrackersCount = activeTab?.blockedTrackersCount ?: 0,
      isPrivate = isPrivate,
      privateContainer = privateContainer,
      isDesktopMode = activeTab?.isDesktopMode == true,
      isLoading = activeTab?.isLoading == true,
      isFocused = isOmniboxFocused && interactive,
      canBookmark = uiState.canBookmarkCurrentPage && !isPrivate,
      isBookmarked = uiState.isCurrentPageBookmarked,
      minHeightDp = omniboxMinHeight,
      canSwipeSwitchTabs = prefs.omniboxSwipeSwitchTabs && scopedTabs.size > 1,
      canSwipeDownTabs = prefs.omniboxSwipeDownOpensTabs,
      onSwipePreviousTab = switchToPreviousTab,
      onSwipeNextTab = switchToNextTab,
      onSwipeDownOpenTabs = openTabsFromGesture,
      onSecurityClick = { showSecurityDialog = true },
      onStartEditing = {
        isBottomBarCollapsed = false
        val editValue = if (activeUrl == UrlInputParser.ABOUT_BLANK) "" else activeUrl
        addressField = TextFieldValue(text = editValue, selection = TextRange(0, editValue.length))
        isOmniboxFocused = true
        onOmniboxQueryChange(editValue)
      },
      onEndEditing = {
        isOmniboxFocused = false
        onOmniboxQueryChange("")
      },
      onSubmit = {
        if (onSubmitInput(addressField.text)) {
          isOmniboxFocused = false
          onOmniboxQueryChange("")
          focusManager.clearFocus()
        }
      },
      onClear = {
        addressField = TextFieldValue("")
        onOmniboxQueryChange("")
      },
      onToggleBookmark = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onToggleBookmarkCurrentPage()
      },
      modifier = boxModifier,
    )
  }

  val renderSlotItem: @Composable (BrowserShortcutId, ToolbarZone, Modifier) -> Unit =
    { item, zone, itemMod ->
      val interactive = !editState.isEditMode
      val content: @Composable () -> Unit = {
        when (item) {
          BrowserShortcutId.OMNIBOX ->
            omniboxComposable(
              Modifier.fillMaxWidth().testTag("browser_address_bar"),
              interactive,
            )
          BrowserShortcutId.TABS ->
            BarShortcutSlotButton(
              enabled = true,
              interactive = interactive,
              onClick = { executeShortcut(item) },
              modifier = Modifier.testTag(item.testTagName()),
            ) {
              TabsCountBadge(tabCount = uiState.tabCount, isPrivate = isPrivate)
            }
          BrowserShortcutId.EXTENSIONS ->
            BarShortcutSlotButton(
              enabled = true,
              interactive = interactive,
              onClick = { executeShortcut(item) },
              modifier = Modifier.testTag(item.testTagName()),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Outlined.Extension,
                  contentDescription = item.label,
                  tint = if (isPrivate) Color.White else MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.size(20.dp),
                )
                if (enabledExtensionCount > 0) {
                  Box(
                    modifier =
                      Modifier.align(Alignment.TopEnd)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                  )
                }
              }
            }
          else -> {
            val isActionEnabled =
              when (item) {
                BrowserShortcutId.BACK -> uiState.canGoBackActiveTab
                BrowserShortcutId.FORWARD -> activeTab?.canGoForward == true
                else -> true
              }
            val fg = if (isPrivate) Color.White else MaterialTheme.colorScheme.onSurface
            val tint =
              when {
                item == BrowserShortcutId.RELOAD_STOP && activeTab?.isLoading == true ->
                  MaterialTheme.colorScheme.primary
                item == BrowserShortcutId.ADD_BOOKMARK && uiState.isCurrentPageBookmarked ->
                  MaterialTheme.colorScheme.primary
                item == BrowserShortcutId.DESKTOP_MODE && activeTab?.isDesktopMode == true ->
                  MaterialTheme.colorScheme.primary
                else -> fg
              }
            BarShortcutSlotButton(
              enabled = isActionEnabled,
              interactive = interactive,
              onClick = { executeShortcut(item) },
              modifier = Modifier.testTag(item.testTagName()),
            ) {
              Icon(
                imageVector =
                  item.iconVector(
                    isLoading = activeTab?.isLoading == true,
                    isBookmarked = uiState.isCurrentPageBookmarked,
                  ),
                contentDescription = item.label,
                tint = tint.copy(alpha = if (!interactive || isActionEnabled) 1f else 0.34f),
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }

      if (editState.isEditMode) {
        EditableToolbarSlot(
          item = item,
          zone = zone,
          editState = editState,
          onMoveDrop = onMoveShortcut,
          onRemoveItem = onRemoveShortcut,
          topItems = topItems,
          bottomItems = bottomItems,
          modifier = itemMod,
        ) {
          content()
        }
      } else {
        Box(modifier = itemMod) { content() }
      }
    }

  val hideBrowserChrome = uiState.isPageFullScreen && !editState.isEditMode

  Box(modifier = modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize().background(screenBg)) {
      // TOP BAR (Shown whenever topItems is non-empty OR during Edit Mode as a drop target)
      if (!hideBrowserChrome) {
        if (topItems.isNotEmpty() || editState.isEditMode) {
          Column(
            modifier =
              Modifier.fillMaxWidth()
                .background(screenBg)
                .statusBarsPadding()
                .onGloballyPositioned { coords ->
                  editState.topBarBounds = coords.boundsInRoot()
                },
          ) {
            DynamicToolbarRow(
              items = topItems,
              zone = ToolbarZone.TOP,
              editState = editState,
              compactPad = compactPad,
              emptyHint = "Suelta aquí para Barra superior",
              renderItem = renderSlotItem,
            )
            if (!omniboxInBottom && !editState.isEditMode) {
              BrowserProgressDivider(
                isLoading = activeTab?.isLoading == true,
                progress = activeTab?.progress ?: 0,
                isPrivate = isPrivate,
              )
            }
          }
        } else {
          Box(modifier = Modifier.fillMaxWidth().background(screenBg).statusBarsPadding())
        }

        // Suggestions panel (when omnibox is in top bar)
        if (!omniboxInBottom && !editState.isEditMode) {
          OmniboxSuggestionsPanel(
            visible = isOmniboxFocused && uiState.suggestions.isNotEmpty(),
            suggestions = uiState.suggestions,
            isPrivate = isPrivate,
            privateContainer = privateContainer,
            onSelect = { targetInput ->
              addressField = TextFieldValue(text = targetInput, selection = TextRange(targetInput.length))
              if (onSubmitInput(targetInput)) {
                isOmniboxFocused = false
                onOmniboxQueryChange("")
                focusManager.clearFocus()
              }
            },
            onInsert = { targetInput ->
              addressField = TextFieldValue(text = targetInput, selection = TextRange(targetInput.length))
              onOmniboxQueryChange(targetInput)
            },
          )
        }

        // Find in Page bar
        AnimatedVisibility(visible = showFindBar && !editState.isEditMode) {
          FindInPageBar(
            findState = activeTab?.findState ?: com.sebasdiamont.veyra.core.engine.FindInPageState(),
            onQueryChange = { q -> if (q.isNotBlank()) onFindInPage(q, false) else onClearFindInPage() },
            onFindNext = { q -> onFindInPage(q, false) },
            onFindPrev = { q -> onFindInPage(q, true) },
            onClose = {
              showFindBar = false
              onClearFindInPage()
            },
          )
        }

        // Chrome-style inline translation bar (no translate.goog redirects)
        val activeTranslation = activeTab?.translation
        val shouldShowTranslationBar =
          !editState.isEditMode &&
            (showTranslationBar || activeTranslation?.isTranslated == true || activeTranslation?.isTranslating == true)
        AnimatedVisibility(visible = shouldShowTranslationBar && activeTab != null) {
          if (activeTab != null) {
            ChromeTranslationBar(
              translationState = activeTab.translation,
              availableLanguages = uiState.translationLanguages,
              defaultTargetLang = prefs.translationTargetLang,
              onTranslate = { source, target -> onTranslatePageWithSource(source, target) },
              onRestoreOriginal = onRestoreOriginalLanguage,
              onClose = { showTranslationBar = false },
            )
          }
        }
      }

      // Inline error / notice banners
      AnimatedVisibility(visible = uiState.inputErrorMessage != null, enter = fadeIn(), exit = fadeOut()) {
        uiState.inputErrorMessage?.let { message ->
          BrowserBanner(
            text = message,
            isError = true,
            onDismiss = onDismissInputError,
            modifier = Modifier.testTag("browser_input_error_banner"),
          )
        }
      }
      AnimatedVisibility(visible = uiState.noticeMessage != null, enter = fadeIn(), exit = fadeOut()) {
        uiState.noticeMessage?.let { notice ->
          BrowserBanner(
            text = notice,
            isError = false,
            onDismiss = onDismissNotice,
            modifier = Modifier.testTag("browser_notice_banner"),
          )
        }
      }

      // Main viewport: real GeckoView surface + empty/error states + Edit Mode Workspace lock
      val activeSession =
        remember(activeTab?.id, activeTab?.isSessionOpen) {
          if (activeTab?.isSessionOpen == true) resolveGeckoSession(activeTab.id) else null
        }
      val showEmptyState =
        activeTab == null || activeTab.url.isBlank() || activeTab.url == UrlInputParser.ABOUT_BLANK
      val loadError = activeTab?.error
      val surfaceBgArgb = screenBg.toArgb()

      Box(
        modifier =
          Modifier.weight(1f)
            .fillMaxWidth()
            .background(screenBg),
      ) {
        if (activeSession != null) {
          GeckoViewSurface(
            session = activeSession,
            surfaceBackgroundColor = surfaceBgArgb,
            onViewChanged = { geckoViewRef = it },
            modifier =
              Modifier.fillMaxSize()
                .graphicsLayer {
                  alpha = if (showEmptyState || loadError != null || editState.isEditMode) 0f else 1f
                }
                .testTag("browser_geckoview"),
          )
        }

        if (showEmptyState && loadError == null && !editState.isEditMode) {
          Box(
            modifier =
              Modifier.fillMaxSize()
                .clickable(
                  interactionSource = remember { MutableInteractionSource() },
                  indication = null,
                  onClick = {},
                ),
          ) {
            BrowserStartPlaceholder(
              isPrivate = isPrivate,
              bookmarks = if (isPrivate) emptyList() else uiState.bookmarks.take(4),
              onOpenBookmark = onOpenBookmark,
            )
          }
        }

        if (loadError != null && !editState.isEditMode) {
          Box(
            modifier =
              Modifier.fillMaxSize()
                .clickable(
                  interactionSource = remember { MutableInteractionSource() },
                  indication = null,
                  onClick = {},
                ),
          ) {
            BrowserErrorView(
              error = loadError,
              onRetry = onRetryCurrentTab,
              onNavigateHome = onNavigateHome,
            )
          }
        }

        // Center WYSIWYG Edit Mode Workspace (locks browser interaction while open)
        if (editState.isEditMode) {
          BrowserEditModeCenterWorkspace(
            preferences = prefs,
            editState = editState,
            onAddShortcut = onAddShortcut,
            onMoveItem = onMoveShortcut,
            onRemoveItem = onRemoveShortcut,
            onReorderMenu = onReorderMenuShortcuts,
            onResetToFactory = onResetToolbarToFactory,
            onShowTutorial = { editState.showTutorial = true },
            onDone = { editState.exitEditMode() },
          )
        }
      }

      if (!hideBrowserChrome) {
        // Suggestions panel (when omnibox is in bottom bar)
        if (omniboxInBottom && !editState.isEditMode) {
          OmniboxSuggestionsPanel(
            visible = isOmniboxFocused && uiState.suggestions.isNotEmpty(),
            suggestions = uiState.suggestions,
            isPrivate = isPrivate,
            privateContainer = privateContainer,
            onSelect = { targetInput ->
              addressField = TextFieldValue(text = targetInput, selection = TextRange(targetInput.length))
              if (onSubmitInput(targetInput)) {
                isOmniboxFocused = false
                onOmniboxQueryChange("")
                focusManager.clearFocus()
              }
            },
            onInsert = { targetInput ->
              addressField = TextFieldValue(text = targetInput, selection = TextRange(targetInput.length))
              onOmniboxQueryChange(targetInput)
            },
          )
        }

        // BOTTOM BAR (Shown whenever bottomItems is non-empty OR during Edit Mode as a drop target)
        if (bottomItems.isNotEmpty() || editState.isEditMode) {
          if (!editState.isEditMode && isBottomBarCollapsed && !omniboxInBottom) {
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .background(screenBg)
                  .navigationBarsPadding(),
              contentAlignment = Alignment.Center,
            ) {
              Surface(
                onClick = { isBottomBarCollapsed = false },
                shape = CircleShape,
                color = Color.Transparent,
                modifier =
                  Modifier.padding(bottom = 4.dp)
                    .heightIn(min = 48.dp)
                    .veyraMinimalSurface(cornerRadius = 24.dp),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Mostrar barra inferior",
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = "${uiState.tabCount}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }
            }
          } else {
            Column(
              modifier =
                Modifier.fillMaxWidth()
                  .background(screenBg)
                  .navigationBarsPadding()
                  .onGloballyPositioned { coords ->
                    editState.bottomBarBounds = coords.boundsInRoot()
                  },
            ) {
              if (omniboxInBottom && !editState.isEditMode) {
                BrowserProgressDivider(
                  isLoading = activeTab?.isLoading == true,
                  progress = activeTab?.progress ?: 0,
                  isPrivate = isPrivate,
                )
              }
              SwipeTabContainer(
                canSwipeTabs =
                  !editState.isEditMode &&
                    !isOmniboxFocused &&
                    !omniboxInBottom &&
                    prefs.swipeBottomBarSwitchTabs &&
                    scopedTabs.size > 1,
                onSwipePreviousTab = switchToPreviousTab,
                onSwipeNextTab = switchToNextTab,
              ) {
                if (!omniboxInBottom && !editState.isEditMode) {
                  Box(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = if (prefs.compactMode) 4.dp else 7.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Surface(
                      modifier =
                        Modifier.fillMaxWidth()
                          .widthIn(max = 520.dp)
                          .veyraMinimalSurface(
                            cornerRadius = VeyraTheme.uiStyle.pillRadius(),
                            containerColor = if (isPrivate) privateContainer else Color.Unspecified,
                          ),
                      shape = RoundedCornerShape(VeyraTheme.uiStyle.pillRadius()),
                      color = Color.Transparent,
                    ) {
                      DynamicToolbarRow(
                        items = bottomItems,
                        zone = ToolbarZone.BOTTOM,
                        editState = editState,
                        compactPad = if (prefs.compactMode) 2.dp else 4.dp,
                        emptyHint = "Suelta aquí para Barra inferior",
                        renderItem = renderSlotItem,
                      )
                    }
                  }
                } else {
                  DynamicToolbarRow(
                    items = bottomItems,
                    zone = ToolbarZone.BOTTOM,
                    editState = editState,
                    compactPad = compactPad,
                    emptyHint = "Suelta aquí para Barra inferior",
                    renderItem = renderSlotItem,
                  )
                }
              }
            }
          }
        } else {
          Box(modifier = Modifier.fillMaxWidth().background(screenBg).navigationBarsPadding())
        }
      }
    }

    // Native Compose Reader Mode overlay
    if (uiState.readerState.isOpen && !editState.isEditMode) {
      ReaderModeOverlay(
        readerState = uiState.readerState,
        fontSizeSp = prefs.readerFontSizeSp,
        columnWidthDp = prefs.readerWidthDp,
        themeMode = prefs.readerTheme,
        onFontSizeChange = { onUpdateReaderPrefs(it, null, null) },
        onWidthChange = { onUpdateReaderPrefs(null, it, null) },
        onThemeChange = { onUpdateReaderPrefs(null, null, it) },
        onClose = onCloseReaderMode,
      )
    }

    // Chrome-style anchored 3-dots menu overlay
    ChromeStyleOverflowOverlay(
      visible = showOverflowMenu && !editState.isEditMode,
      anchorAtBottom = overflowInBottom,
      isPrivate = isPrivate,
      privateContainer = privateContainer,
      isLoading = activeTab?.isLoading == true,
      canGoForward = activeTab?.canGoForward == true,
      canBookmark = uiState.canBookmarkCurrentPage && !isPrivate,
      isBookmarked = uiState.isCurrentPageBookmarked,
      activeUrl = activeUrl,
      isTranslated = activeTab?.translation?.isTranslated == true,
      isDesktopMode = activeTab?.isDesktopMode == true,
      activeDownloadsCount = uiState.activeDownloadsCount,
      enabledExtensionCount = enabledExtensionCount,
      menuItems = prefs.menuItems,
      onDismiss = { showOverflowMenu = false },
      onEnterEditMode = {
        isOmniboxFocused = false
        focusManager.clearFocus()
        editState.clearSelection()
        editState.isEditMode = true
        if (!prefs.hasSeenToolbarEditTutorial) {
          editState.showTutorial = true
        }
      },
      onExecuteShortcut = executeShortcut,
    )

    // Floating drag preview ghost while rearranging bars/shortcuts in Edit Mode
    if (editState.isEditMode) {
      FloatingDragGhost(editState = editState)
    }

    // First-time visual mini-tutorial for Edit Mode
    ToolbarEditVisualTutorialOverlay(
      visible = editState.isEditMode && editState.showTutorial,
      onDismiss = {
        editState.showTutorial = false
        onMarkToolbarTutorialSeen()
      },
    )

    // Full-screen Chrome-style tab switcher overlay
    AnimatedVisibility(
      visible = showTabsSheet && !editState.isEditMode,
      enter =
        if (animationsEnabled) fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.94f)
        else EnterTransition.None,
      exit =
        if (animationsEnabled) fadeOut(tween(140)) + scaleOut(tween(160), targetScale = 0.96f)
        else ExitTransition.None,
      modifier = Modifier.fillMaxSize(),
    ) {
      BrowserTabsOverviewSheet(
        tabs = uiState.tabs,
        activeTabId = uiState.activeTabId,
        groups = uiState.groups,
        canRestoreClosedTab = uiState.recentlyClosedTabs.isNotEmpty(),
        thumbnailsVersion = uiState.thumbnailsVersion,
        gridColumns = prefs.tabGridColumns,
        showSearchBar = prefs.showTabSearchBar,
        controlsAtBottom = prefs.tabSwitcherControlsBottom,
        ultraOptimizationEnabled = prefs.ultraOptimizationEnabled,
        onUpdateTabViewPrefs = onUpdateTabSwitcherPrefs,
        thumbnailProvider = thumbnailProvider,
        onSelectTab = { tabId ->
          if (tabId != activeTab?.id) {
            captureCurrentThumbnail()
          }
          onSelectTab(tabId)
          showTabsSheet = false
        },
        onCloseTab = onCloseTab,
        onCloseOtherTabs = onCloseOtherTabs,
        onCloseAllTabs = {
          onCloseAllTabs()
          showTabsSheet = false
        },
        onCloseAllPrivateTabs = onCloseAllPrivateTabs,
        onRestoreClosedTab = {
          onRestoreClosedTab()
          showTabsSheet = false
        },
        onNewTab = { priv, gid ->
          captureCurrentThumbnail()
          onNewTab(priv, gid)
          showTabsSheet = false
        },
        onCreateGroup = onCreateGroup,
        onDeleteGroup = onDeleteGroup,
        onMoveTabToGroup = onMoveTabToGroup,
        onDismiss = { showTabsSheet = false },
        backHandlerEnabled = showTabsSheet && !editState.isEditMode,
      )
    }
  }

  // Sheets & Dialogs

  if (showExtensionsSheet) {
    ExtensionsQuickSheet(
      extensions = uiState.extensions,
      onTriggerExtension = onTriggerExtensionAction,
      onOpenOptions = onOpenExtensionOptions,
      onOpenManager = onOpenExtensions,
      onDismiss = { showExtensionsSheet = false },
    )
  }

  if (showBookmarksSheet) {
    BookmarksModalSheet(
      bookmarks = uiState.bookmarks,
      isAccountScoped = uiState.activeOwnerUid != null,
      canBookmarkCurrentPage = uiState.canBookmarkCurrentPage && !isPrivate,
      isCurrentPageBookmarked = uiState.isCurrentPageBookmarked,
      onToggleBookmarkCurrentPage = onToggleBookmarkCurrentPage,
      onOpenBookmark = { bookmark ->
        onOpenBookmark(bookmark)
        showBookmarksSheet = false
      },
      onDeleteBookmark = onDeleteBookmark,
      onDismiss = { showBookmarksSheet = false },
    )
  }

  if (showSecurityDialog && activeTab != null) {
    SecurityDetailsDialog(
      url = activeTab.url,
      security = activeTab.security,
      blockedTrackersCount = activeTab.blockedTrackersCount,
      isPrivate = isPrivate,
      onClearSiteData = {
        onClearSiteData(
          BrowsingDataSelection(history = false, cookies = true, cache = true, siteData = true),
          ClearDataRange.ALL_TIME,
        )
      },
      onDismiss = { showSecurityDialog = false },
    )
  }

  // Translation now uses the inline ChromeTranslationBar directly beneath the top bar.

  uiState.contextMenuState?.let { ctx ->
    PageContextMenuSheet(
      target = ctx.target,
      onOpenInNewTab = { uri -> onOpenUrlInNewTab(uri, isPrivate) },
      onOpenInBackgroundTab = onOpenBackgroundTab,
      onOpenExternalApp = onOpenExternalApp,
      onCopyText = onCopyText,
      onShareText = onShareText,
      onSearchTerm = { term -> onSubmitInput(term) },
      onSaveToReadingList = onSaveToReadingList,
      onDismiss = onDismissContextMenu,
    )
  }

  uiState.textSelectionState?.let { sel ->
    TextSelectionSheet(
      target = sel.target,
      onCopy = onCopyText,
      onShare = onShareText,
      onSearch = { term -> onSubmitInput(term) },
      onDismiss = onDismissTextSelection,
    )
  }

  uiState.pendingPermissionPrompt?.let { prompt ->
    PermissionPromptDialog(
      prompt = prompt,
      onDecision = onAnswerPermissionPrompt,
    )
  }

  uiState.duplicateDownloadPrompt?.let { prompt ->
    DuplicateDownloadDialog(
      prompt = prompt,
      onConfirm = onConfirmDuplicateDownload,
      onDismiss = onDismissDuplicateDownload,
    )
  }

  uiState.pendingExtensionInstallPrompt?.let { prompt ->
    ExtensionInstallPromptDialog(
      prompt = prompt,
      onDecision = onAnswerExtensionInstallPrompt,
    )
  }

  uiState.activeExtensionPopup?.let { popup ->
    ExtensionPopupDialog(
      popup = popup,
      onDismiss = onDismissExtensionPopup,
    )
  }

  uiState.pendingWebPrompt?.let { prompt ->
    if (prompt is PendingWebPrompt.FilePicker) {
      LaunchedEffect(prompt) { onLaunchFilePicker(prompt) }
    } else {
      WebPromptDialog(
        prompt = prompt,
        onResolved = onClearResolvedWebPrompt,
      )
    }
  }
}

@Composable
private fun DynamicToolbarRow(
  items: List<BrowserShortcutId>,
  zone: ToolbarZone,
  editState: BrowserEditModeState,
  compactPad: androidx.compose.ui.unit.Dp,
  emptyHint: String,
  renderItem: @Composable (BrowserShortcutId, ToolbarZone, Modifier) -> Unit,
) {
  val hasOmnibox = BrowserShortcutId.OMNIBOX in items
  val hovered = editState.isEditMode && editState.hoveredZone == zone
  val insertIdx = if (hovered) editState.hoveredInsertIndex else null

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = compactPad)
        .then(
          if (editState.isEditMode) {
            Modifier.heightIn(min = 56.dp)
              .clip(RoundedCornerShape(18.dp))
              .border(
                width = if (hovered) 2.dp else 1.dp,
                color =
                  if (hovered) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(18.dp),
              )
              .background(
                if (hovered) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                else Color.Transparent,
              )
              .padding(horizontal = 4.dp, vertical = 2.dp)
          } else {
            Modifier
          }
        ),
    contentAlignment = Alignment.Center,
  ) {
    if (items.isEmpty()) {
      Text(
        text = emptyHint,
        style = MaterialTheme.typography.labelMedium,
        color =
          if (hovered) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (hasOmnibox) Arrangement.spacedBy(4.dp) else Arrangement.SpaceEvenly,
      ) {
        items.forEachIndexed { idx, item ->
          if (insertIdx == idx) {
            Box(
              modifier =
                Modifier.width(4.dp)
                  .height(34.dp)
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.primary),
            )
          }
          val itemModifier =
            if (item == BrowserShortcutId.OMNIBOX) {
              Modifier.weight(1f).widthIn(min = 112.dp)
            } else {
              Modifier
            }
          renderItem(item, zone, itemModifier)
        }
        if (insertIdx == items.size) {
          Box(
            modifier =
              Modifier.width(4.dp)
                .height(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
          )
        }
      }
    }
  }
}

@Composable
private fun BarShortcutSlotButton(
  enabled: Boolean,
  interactive: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  if (interactive) {
    IconButton(
      onClick = onClick,
      enabled = enabled,
      modifier = modifier,
    ) {
      content()
    }
  } else {
    Box(
      modifier = modifier.size(44.dp),
      contentAlignment = Alignment.Center,
    ) {
      content()
    }
  }
}

@Composable
private fun BrowserProgressDivider(
  isLoading: Boolean,
  progress: Int,
  isPrivate: Boolean,
) {
  if (isLoading) {
    val progressFraction = (progress.coerceIn(0, 100) / 100f).coerceAtLeast(0.06f)
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(2.5.dp)
          .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f))
          .testTag("browser_progress_bar"),
    ) {
      Box(
        modifier =
          Modifier.fillMaxWidth(progressFraction)
            .height(2.5.dp)
            .background(
              if (isPrivate) Color(0xFFB395FF) else MaterialTheme.colorScheme.primary,
            ),
      )
    }
  } else {
    HorizontalDivider(
      thickness = 0.5.dp,
      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    )
  }
}

@Composable
private fun OmniboxSuggestionsPanel(
  visible: Boolean,
  suggestions: List<OmniboxSuggestion>,
  isPrivate: Boolean,
  privateContainer: Color,
  onSelect: (String) -> Unit,
  onInsert: (String) -> Unit,
) {
  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(tween(140)),
    exit = fadeOut(tween(110)),
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 6.dp)
          .testTag("omnibox_suggestions_list"),
    ) {
      val radius = VeyraTheme.uiStyle.cardRadius()
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .veyraMinimalSurface(
              cornerRadius = radius,
              containerColor = if (isPrivate) privateContainer else Color.Unspecified,
            )
            .padding(vertical = 6.dp),
      ) {
        suggestions.forEachIndexed { idx, sug ->
          val (icon, tint) =
            when (sug.kind) {
              OmniboxSuggestionKind.BOOKMARK -> Icons.Rounded.Bookmark to MaterialTheme.colorScheme.primary
              OmniboxSuggestionKind.HISTORY -> Icons.Outlined.History to MaterialTheme.colorScheme.secondary
              OmniboxSuggestionKind.URL -> Icons.Outlined.Public to MaterialTheme.colorScheme.tertiary
              OmniboxSuggestionKind.SEARCH -> Icons.Rounded.Search to MaterialTheme.colorScheme.primary
            }
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable { onSelect(sug.targetInput) }
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            VeyraIconSquircle(
              icon = icon,
              tint = tint,
              size = 34.dp,
              iconSize = 17.dp,
              cornerRadius = 10.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
              Text(
                sug.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                sug.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            IconButton(onClick = { onInsert(sug.targetInput) }) {
              Icon(
                imageVector = Icons.Rounded.NorthWest,
                contentDescription = "Insertar sugerencia",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
              )
            }
          }
          if (idx < suggestions.lastIndex) {
            HorizontalDivider(
              thickness = 0.5.dp,
              color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
              modifier = Modifier.padding(start = 58.dp, end = 16.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun TabsCountBadge(
  tabCount: Int,
  isPrivate: Boolean,
) {
  Surface(
    modifier = Modifier.size(24.dp),
    shape = RoundedCornerShape(7.dp),
    color = if (isPrivate) Color(0xFF3E2F63) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
    border = BorderStroke(1.5.dp, if (isPrivate) Color(0xFFCBB6FF) else MaterialTheme.colorScheme.primary),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = tabCount.coerceAtMost(99).toString(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = if (isPrivate) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
      )
    }
  }
}

@Composable
private fun SwipeTabContainer(
  canSwipeTabs: Boolean,
  onSwipePreviousTab: () -> Unit,
  onSwipeNextTab: () -> Unit,
  content: @Composable () -> Unit,
) {
  val scope = rememberCoroutineScope()
  val dragOffset = remember { Animatable(0f) }
  var totalDrag by remember { mutableFloatStateOf(0f) }

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .graphicsLayer { translationX = dragOffset.value }
        .pointerInput(canSwipeTabs) {
          if (!canSwipeTabs) return@pointerInput
          detectHorizontalDragGestures(
            onDragStart = { totalDrag = 0f },
            onHorizontalDrag = { _, dragAmount ->
              totalDrag += dragAmount
              val clamped = (totalDrag * 0.22f).coerceIn(-36f, 36f)
              scope.launch { dragOffset.snapTo(clamped) }
            },
            onDragEnd = {
              val threshold = 95f
              when {
                totalDrag <= -threshold -> onSwipeNextTab()
                totalDrag >= threshold -> onSwipePreviousTab()
              }
              totalDrag = 0f
              scope.launch {
                dragOffset.animateTo(
                  targetValue = 0f,
                  animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                )
              }
            },
            onDragCancel = {
              totalDrag = 0f
              scope.launch { dragOffset.animateTo(0f, spring(stiffness = Spring.StiffnessMedium)) }
            },
          )
        },
  ) {
    content()
  }
}

private fun captureScaledThumbnail(
  view: GeckoView?,
  tabId: BrowserTabId,
  scope: CoroutineScope,
  onStoreThumbnail: (BrowserTabId, Bitmap) -> Unit,
) {
  if (view == null || view.width <= 0 || view.height <= 0) return
  runCatching {
    view.capturePixels().accept(
      { bitmap ->
        if (bitmap != null && !bitmap.isRecycled && bitmap.width > 0 && bitmap.height > 0) {
          scope.launch(Dispatchers.Default) {
            val maxW = 360
            val scaled =
              if (bitmap.width > maxW) {
                val ratio = maxW.toFloat() / bitmap.width.toFloat()
                val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(bitmap, maxW, targetH, true).also {
                  if (it !== bitmap) bitmap.recycle()
                }
              } else {
                bitmap
              }
            val compact =
              if (scaled.config != Bitmap.Config.RGB_565) {
                scaled.copy(Bitmap.Config.RGB_565, false)?.also {
                  if (it !== scaled) scaled.recycle()
                } ?: scaled
              } else {
                scaled
              }
            withContext(Dispatchers.Main.immediate) {
              if (!compact.isRecycled) onStoreThumbnail(tabId, compact)
            }
          }
        }
      },
      {},
    )
  }
}

@Composable
private fun GeckoViewSurface(
  session: GeckoSession,
  surfaceBackgroundColor: Int,
  onViewChanged: (GeckoView?) -> Unit,
  modifier: Modifier = Modifier,
) {
  var viewRef by remember { mutableStateOf<GeckoView?>(null) }

  DisposableEffect(Unit) {
    onDispose {
      viewRef?.releaseSession()
      viewRef = null
      onViewChanged(null)
    }
  }

  AndroidView(
    factory = { context ->
      GeckoView(context).also { view ->
        view.setBackgroundColor(surfaceBackgroundColor)
        viewRef = view
        onViewChanged(view)
        view.setSession(session)
      }
    },
    update = { view ->
      if (viewRef !== view) {
        viewRef = view
        onViewChanged(view)
      }
      view.setBackgroundColor(surfaceBackgroundColor)
      if (view.session !== session) {
        if (view.session != null) view.releaseSession()
        view.setSession(session)
      }
    },
    modifier = modifier,
  )
}

private fun formatOmniboxDisplayUrl(rawUrl: String): String =
  UrlInputParser.formatOmniboxDisplayText(rawUrl)

@Composable
private fun BrowserOmnibox(
  value: TextFieldValue,
  displayDomain: String,
  searchEngineName: String,
  interactive: Boolean,
  onValueChange: (TextFieldValue) -> Unit,
  securityStatus: BrowserSecurityStatus,
  blockedTrackersCount: Int,
  isPrivate: Boolean,
  privateContainer: Color,
  isDesktopMode: Boolean,
  isLoading: Boolean,
  isFocused: Boolean,
  canBookmark: Boolean,
  isBookmarked: Boolean,
  minHeightDp: androidx.compose.ui.unit.Dp,
  canSwipeSwitchTabs: Boolean,
  canSwipeDownTabs: Boolean,
  onSwipePreviousTab: () -> Unit,
  onSwipeNextTab: () -> Unit,
  onSwipeDownOpenTabs: () -> Unit,
  onSecurityClick: () -> Unit,
  onStartEditing: () -> Unit,
  onEndEditing: () -> Unit,
  onSubmit: () -> Unit,
  onClear: () -> Unit,
  onToggleBookmark: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val contentTint = if (isPrivate) Color.White else MaterialTheme.colorScheme.onSurface
  val mutedTint = if (isPrivate) Color(0xFFC5B4E8) else MaterialTheme.colorScheme.onSurfaceVariant
  val focusRequester = remember { FocusRequester() }
  var fieldGainedFocus by remember { mutableStateOf(false) }
  val radius = VeyraTheme.uiStyle.pillRadius()

  val scope = rememberCoroutineScope()
  val swipeX = remember { Animatable(0f) }
  val swipeY = remember { Animatable(0f) }

  LaunchedEffect(isFocused) {
    if (isFocused) {
      fieldGainedFocus = false
      focusRequester.requestFocus()
    }
  }

  val gestureModifier =
    if (interactive && !isFocused && (canSwipeSwitchTabs || canSwipeDownTabs)) {
      Modifier.pointerInput(canSwipeSwitchTabs, canSwipeDownTabs) {
        var totalX = 0f
        var totalY = 0f
        var lockedAxis = 0 // 0 = undecided, 1 = horizontal, 2 = vertical
        detectDragGestures(
          onDragStart = {
            totalX = 0f
            totalY = 0f
            lockedAxis = 0
          },
          onDrag = { change, dragAmount ->
            totalX += dragAmount.x
            totalY += dragAmount.y
            if (lockedAxis == 0) {
              lockedAxis =
                when {
                  canSwipeSwitchTabs && abs(totalX) > abs(totalY) && abs(totalX) > 10f -> 1
                  canSwipeDownTabs && totalY > abs(totalX) && totalY > 10f -> 2
                  else -> 0
                }
            }
            if (lockedAxis == 1) {
              change.consume()
              scope.launch { swipeX.snapTo((totalX * 0.24f).coerceIn(-40f, 40f)) }
            } else if (lockedAxis == 2) {
              change.consume()
              scope.launch { swipeY.snapTo((totalY * 0.28f).coerceIn(0f, 46f)) }
            }
          },
          onDragEnd = {
            when (lockedAxis) {
              1 -> {
                val threshold = 80f
                if (totalX <= -threshold) onSwipeNextTab()
                else if (totalX >= threshold) onSwipePreviousTab()
              }
              2 -> {
                if (totalY >= 78f) onSwipeDownOpenTabs()
              }
            }
            scope.launch {
              swipeX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
            }
            scope.launch {
              swipeY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
            }
          },
          onDragCancel = {
            scope.launch { swipeX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium)) }
            scope.launch { swipeY.animateTo(0f, spring(stiffness = Spring.StiffnessMedium)) }
          },
        )
      }
    } else {
      Modifier
    }

  Surface(
    modifier =
      modifier
        .heightIn(min = minHeightDp)
        .graphicsLayer {
          translationX = swipeX.value
          translationY = swipeY.value
        }
        .then(gestureModifier)
        .veyraMinimalSurface(
          cornerRadius = radius,
          containerColor = if (isPrivate) privateContainer else Color.Unspecified,
          focusedAccent = if (isPrivate) Color(0xFFCBB6FF) else MaterialTheme.colorScheme.primary,
          isFocused = isFocused,
        ),
    shape = RoundedCornerShape(radius),
    color = Color.Transparent,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      val leadingIconContent: @Composable () -> Unit = {
        if (isLoading) {
          CircularProgressIndicator(
            strokeWidth = 2.dp,
            color = if (isPrivate) Color(0xFFCBB6FF) else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp).testTag("browser_loading_indicator"),
          )
        } else {
          val (icon, tint, description) =
            when {
              isPrivate ->
                Triple(Icons.Outlined.VisibilityOff, Color(0xFFCBB6FF), "Navegación privada")
              securityStatus == BrowserSecurityStatus.SECURE ->
                Triple(Icons.Rounded.Lock, MaterialTheme.colorScheme.tertiary, "Conexión segura")
              securityStatus == BrowserSecurityStatus.MIXED_CONTENT ||
                securityStatus == BrowserSecurityStatus.SECURITY_EXCEPTION ->
                Triple(Icons.Outlined.WarningAmber, MaterialTheme.colorScheme.error, "Advertencia de seguridad")
              else ->
                Triple(Icons.Outlined.Public, mutedTint, "Información del sitio")
            }
          Icon(imageVector = icon, contentDescription = description, tint = tint, modifier = Modifier.size(17.dp))
        }
      }

      if (interactive) {
        IconButton(onClick = onSecurityClick, modifier = Modifier.testTag("browser_security_icon")) {
          leadingIconContent()
        }
      } else {
        Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
          leadingIconContent()
        }
      }

      if (isFocused && interactive) {
        Box(modifier = Modifier.weight(1f).padding(vertical = 11.dp), contentAlignment = Alignment.CenterStart) {
          if (value.text.isEmpty()) {
            Text(
              text = if (isPrivate) "Búsqueda privada" else "Buscar en $searchEngineName o URL",
              style = MaterialTheme.typography.bodyMedium,
              color = mutedTint,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = contentTint),
            cursorBrush = SolidColor(if (isPrivate) Color(0xFFCBB6FF) else MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { onSubmit() }),
            modifier =
              Modifier.fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged { state ->
                  if (state.isFocused) {
                    fieldGainedFocus = true
                  } else if (fieldGainedFocus) {
                    onEndEditing()
                  }
                }
                .testTag("browser_address_input"),
          )
        }
      } else {
        Box(
          modifier =
            Modifier.weight(1f)
              .heightIn(min = minHeightDp)
              .then(if (interactive) Modifier.clickable(onClick = onStartEditing) else Modifier)
              .padding(horizontal = 2.dp)
              .testTag("browser_address_input"),
          contentAlignment = Alignment.CenterStart,
        ) {
          Text(
            text =
              displayDomain.ifBlank {
                if (isPrivate) "Búsqueda privada" else "Buscar en $searchEngineName o URL"
              },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (displayDomain.isNotBlank()) FontWeight.SemiBold else FontWeight.Normal,
            color = if (displayDomain.isNotBlank()) contentTint else mutedTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      if (!isFocused && blockedTrackersCount > 0 && interactive) {
        Surface(
          onClick = onSecurityClick,
          shape = CircleShape,
          color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
          border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
          modifier = Modifier.padding(end = 2.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Shield,
              contentDescription = "$blockedTrackersCount rastreadores bloqueados",
              tint = MaterialTheme.colorScheme.tertiary,
              modifier = Modifier.size(12.dp),
            )
            Text(
              text = blockedTrackersCount.coerceAtMost(99).toString(),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.tertiary,
            )
          }
        }
      } else if (isDesktopMode && !isFocused) {
        Icon(
          Icons.Outlined.DesktopWindows,
          contentDescription = "Modo escritorio activo",
          tint = mutedTint,
          modifier = Modifier.size(16.dp).padding(end = 2.dp),
        )
      }

      if (interactive) {
        when {
          isFocused && value.text.isNotEmpty() -> {
            IconButton(onClick = onClear, modifier = Modifier.testTag("browser_clear_input_button")) {
              Icon(Icons.Rounded.Close, contentDescription = "Limpiar dirección", tint = mutedTint, modifier = Modifier.size(18.dp))
            }
          }
          canBookmark -> {
            IconButton(onClick = onToggleBookmark, modifier = Modifier.testTag("browser_bookmark_toggle_button")) {
              AnimatedContent(
                targetState = isBookmarked,
                transitionSpec = { scaleIn(spring(stiffness = Spring.StiffnessMediumLow)) togetherWith fadeOut(tween(90)) },
                label = "bookmark_toggle_anim",
              ) { saved ->
                Icon(
                  imageVector = if (saved) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                  contentDescription = if (saved) "Quitar de marcadores" else "Guardar en marcadores",
                  tint = if (saved) MaterialTheme.colorScheme.primary else mutedTint,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
          else -> Spacer(modifier = Modifier.size(8.dp))
        }
      } else {
        Spacer(modifier = Modifier.size(6.dp))
      }
    }
  }
}

@Composable
private fun BrowserBanner(
  text: String,
  isError: Boolean,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    shape = RoundedCornerShape(16.dp),
    color = if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.14f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
    border = BorderStroke(0.75.dp, if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.45f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
      IconButton(onClick = onDismiss) {
        Icon(Icons.Rounded.Close, contentDescription = "Cerrar aviso", modifier = Modifier.size(18.dp))
      }
    }
  }
}

@Composable
private fun BrowserStartPlaceholder(
  isPrivate: Boolean,
  bookmarks: List<BookmarkEntity>,
  onOpenBookmark: (BookmarkEntity) -> Unit,
) {
  val content = @Composable {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
      Column(
        modifier = Modifier.widthIn(max = 420.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        if (isPrivate) {
          VeyraIconSquircle(
            icon = Icons.Outlined.VisibilityOff,
            contentDescription = "Modo privado",
            tint = Color(0xFFCBB6FF),
            containerColor = Color(0xFF342652),
            size = 60.dp,
            iconSize = 28.dp,
          )
          Text("Navegación privada", style = MaterialTheme.typography.headlineSmall, color = Color.White)
          Text(
            "Veyra no guardará tu historial, cookies ni estado de sesión al cerrar estas pestañas.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFC5B4E8),
            textAlign = TextAlign.Center,
          )
        } else {
          VeyraBrandMark(contentDescription = "Veyra", size = 56.dp)
          Text("Nueva pestaña", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
          if (bookmarks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                "ACCESO RÁPIDO",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Start).padding(start = 6.dp),
              )
              bookmarks.forEach { bookmark ->
                val domain = remember(bookmark.url) { UrlInputParser.extractDomain(bookmark.url).ifBlank { bookmark.url } }
                val accent = remember(domain) { placeholderAccent(domain) }
                Surface(
                  onClick = { onOpenBookmark(bookmark) },
                  modifier =
                    Modifier.fillMaxWidth()
                      .heightIn(min = 52.dp)
                      .veyraMinimalSurface(),
                  shape = RoundedCornerShape(VeyraTheme.uiStyle.cardRadius()),
                  color = Color.Transparent,
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    VeyraDomainBadge(label = domain.ifBlank { bookmark.title }, accentColor = accent, size = 34.dp, cornerRadius = 10.dp)
                    Column(modifier = Modifier.weight(1f)) {
                      Text(bookmark.title.ifBlank { domain }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text(domain, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (isPrivate) {
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF14101E))) { content() }
  } else {
    VeyraAmbientBackground { content() }
  }
}

private fun placeholderAccent(domain: String): Color {
  val palette = listOf(Color(0xFF9C7CFF), Color(0xFF6B85FF), Color(0xFF33B8AC), Color(0xFFEB6B96), Color(0xFFF0A948))
  if (domain.isBlank()) return palette.first()
  return palette[abs(domain.hashCode()) % palette.size]
}

@Composable
private fun BrowserErrorView(
  error: BrowserLoadError,
  onRetry: () -> Unit,
  onNavigateHome: () -> Unit,
) {
  VeyraAmbientBackground {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 420.dp)
            .veyraMinimalSurface()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        VeyraIconSquircle(
          icon = Icons.Outlined.ErrorOutline,
          tint = MaterialTheme.colorScheme.error,
          size = 54.dp,
          iconSize = 26.dp,
        )
        Text("No se pudo cargar la página", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(error.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        error.uri?.takeIf { it.isNotBlank() }?.let { uri ->
          Text(uri, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedButton(onClick = onNavigateHome, modifier = Modifier.heightIn(min = 48.dp)) { Text("Inicio") }
          Button(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp).testTag("browser_retry_button")) { Text("Reintentar") }
        }
      }
    }
  }
}
