package com.sebasdiamont.veyra.feature.home

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFocusManager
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
import com.sebasdiamont.veyra.core.data.preferences.ReaderThemeMode
import com.sebasdiamont.veyra.core.designsystem.component.VeyraAmbientBackground
import com.sebasdiamont.veyra.core.designsystem.component.VeyraBrandMark
import com.sebasdiamont.veyra.core.engine.BrowserLoadError
import com.sebasdiamont.veyra.core.engine.BrowserSecurityStatus
import com.sebasdiamont.veyra.core.engine.BrowserTabId
import com.sebasdiamont.veyra.core.engine.BrowsingDataSelection
import com.sebasdiamont.veyra.core.engine.SearchEngineConfig
import com.sebasdiamont.veyra.core.engine.TabGroupColor
import com.sebasdiamont.veyra.core.engine.TabGroupId
import com.sebasdiamont.veyra.core.engine.UrlInputParser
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
  onGoBack: () -> Unit,
  onGoForward: () -> Unit,
  onReloadOrStop: () -> Unit,
  onRetryCurrentTab: () -> Unit,
  onNewTab: (isPrivate: Boolean, groupId: TabGroupId?) -> Unit = { _, _ -> },
  onOpenUrlInNewTab: (String, Boolean) -> Unit = { uri, priv -> onNewTab(priv, null).also { onSubmitInput(uri) } },
  onOpenBackgroundTab: (String) -> Unit = {},
  onSelectTab: (BrowserTabId) -> Unit,
  onCloseTab: (BrowserTabId) -> Unit,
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
  onRestoreOriginalLanguage: () -> Unit = {},
  onToggleReaderMode: () -> Unit = {},
  onCloseReaderMode: () -> Unit = {},
  onUpdateReaderPrefs: (fontSizeSp: Int?, widthDp: Int?, theme: ReaderThemeMode?) -> Unit = { _, _, _ -> },
  onClearSiteData: (BrowsingDataSelection, ClearDataRange) -> Unit = { _, _ -> },
  onConfirmDuplicateDownload: () -> Unit = {},
  onDismissDuplicateDownload: () -> Unit = {},
  onDismissContextMenu: () -> Unit = {},
  onDismissTextSelection: () -> Unit = {},
  onAnswerPermissionPrompt: (Boolean, Boolean) -> Unit = { _, _ -> },
  onCopyText: (String) -> Unit = {},
  onShareText: (String) -> Unit = {},
  onOpenExternalApp: (String) -> Unit = {},
  onOpenLibrary: () -> Unit = {},
  onOpenDownloads: () -> Unit = {},
  onOpenPrivacy: () -> Unit = {},
  onOpenSettings: () -> Unit = {},
  onNavigateHome: () -> Unit,
  onDismissInputError: () -> Unit,
  onDismissNotice: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val focusManager = LocalFocusManager.current
  val coroutineScope = rememberCoroutineScope()
  val activeTab = uiState.activeTab
  val activeUrl = activeTab?.url.orEmpty()
  val isPrivate = activeTab?.isPrivate == true
  val searchEngineName =
    remember(uiState.preferences.searchEngineKey, uiState.preferences.customSearchTemplate) {
      SearchEngineConfig.fromKey(
          uiState.preferences.searchEngineKey,
          uiState.preferences.customSearchTemplate,
        )
        .name
    }
  val displayDomain =
    remember(activeUrl) {
      if (activeUrl.isBlank() || activeUrl == UrlInputParser.ABOUT_BLANK) {
        ""
      } else {
        UrlInputParser.extractDomain(activeUrl).ifBlank { activeUrl }
      }
    }

  var isOmniboxFocused by remember { mutableStateOf(false) }
  var showTabsSheet by remember { mutableStateOf(false) }
  var showBookmarksSheet by remember { mutableStateOf(false) }
  var showOverflowMenu by remember { mutableStateOf(false) }
  var showSecurityDialog by remember { mutableStateOf(false) }
  var showFindBar by remember { mutableStateOf(false) }
  var showTranslationSheet by remember { mutableStateOf(false) }
  var addressField by remember { mutableStateOf(TextFieldValue(activeUrl)) }
  var geckoViewRef by remember { mutableStateOf<GeckoView?>(null) }

  val captureCurrentThumbnail: () -> Unit = {
    val tab = activeTab
    if (
      tab != null && tab.error == null &&
        tab.url.isNotBlank() && tab.url != UrlInputParser.ABOUT_BLANK
    ) {
      captureScaledThumbnail(geckoViewRef, tab.id, coroutineScope, onStoreThumbnail)
    }
  }

  // Handle system Back in exact user-expected order before exiting BrowserRoute.
  BackHandler(
    enabled =
      showTabsSheet ||
        showBookmarksSheet ||
        showTranslationSheet ||
        showSecurityDialog ||
        uiState.readerState.isOpen ||
        showFindBar ||
        isOmniboxFocused ||
        uiState.canGoBackActiveTab,
  ) {
    when {
      showTabsSheet -> showTabsSheet = false
      showBookmarksSheet -> showBookmarksSheet = false
      showTranslationSheet -> showTranslationSheet = false
      showSecurityDialog -> showSecurityDialog = false
      uiState.readerState.isOpen -> onCloseReaderMode()
      showFindBar -> {
        showFindBar = false
        onClearFindInPage()
      }
      isOmniboxFocused -> {
        isOmniboxFocused = false
        onOmniboxQueryChange("")
        focusManager.clearFocus()
      }
      uiState.canGoBackActiveTab -> onGoBack()
    }
  }

  LaunchedEffect(Unit) { onEnsureActiveTab() }

  // Keep omnibox edit text synced with active tab URL when not editing.
  LaunchedEffect(activeTab?.id, activeUrl, isOmniboxFocused) {
    if (!isOmniboxFocused) {
      val display = if (activeUrl == UrlInputParser.ABOUT_BLANK) "" else activeUrl
      addressField = TextFieldValue(text = display, selection = TextRange(0, display.length))
    }
  }

  // Capture a real thumbnail after GeckoView finishes compositing the settled frame.
  LaunchedEffect(activeTab?.id, activeTab?.isLoading, activeTab?.progress, activeTab?.url) {
    val tab = activeTab ?: return@LaunchedEffect
    if (!tab.isLoading && tab.progress >= 100 && tab.error == null &&
      tab.url.isNotBlank() && tab.url != UrlInputParser.ABOUT_BLANK
    ) {
      delay(300L)
      captureScaledThumbnail(geckoViewRef, tab.id, coroutineScope, onStoreThumbnail)
    }
  }

  val topBarColor =
    if (isPrivate) Color(0xFF1E172B) else MaterialTheme.colorScheme.surfaceContainerLow

  Box(modifier = modifier.fillMaxSize()) {
    Column(
      modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
      // Top bar (Home + Omnibox + Overflow Menu)
      Surface(modifier = Modifier.fillMaxWidth(), color = topBarColor, tonalElevation = 2.dp) {
        Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            IconButton(
              onClick = onNavigateHome,
              modifier = Modifier.testTag("browser_home_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Home,
                contentDescription = "Volver a inicio",
                tint = if (isPrivate) Color.White else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
              )
            }

            BrowserOmnibox(
              value = addressField,
              displayDomain = displayDomain,
              searchEngineName = searchEngineName,
              onValueChange = {
                addressField = it
                onOmniboxQueryChange(it.text)
              },
              securityStatus = activeTab?.security?.status ?: BrowserSecurityStatus.UNKNOWN,
              isPrivate = isPrivate,
              isDesktopMode = activeTab?.isDesktopMode == true,
              isLoading = activeTab?.isLoading == true,
              isFocused = isOmniboxFocused,
              canBookmark = uiState.canBookmarkCurrentPage && !isPrivate,
              isBookmarked = uiState.isCurrentPageBookmarked,
              onSecurityClick = { showSecurityDialog = true },
              onStartEditing = {
                val editValue = if (activeUrl == UrlInputParser.ABOUT_BLANK) "" else activeUrl
                addressField =
                  TextFieldValue(text = editValue, selection = TextRange(0, editValue.length))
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
              onToggleBookmark = onToggleBookmarkCurrentPage,
              modifier = Modifier.weight(1f).testTag("browser_address_bar"),
            )

            Box {
              IconButton(
                onClick = { showOverflowMenu = true },
                modifier = Modifier.testTag("browser_overflow_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.MoreVert,
                  contentDescription = "Más herramientas",
                  tint = if (isPrivate) Color.White else MaterialTheme.colorScheme.onSurface,
                )
              }
              DropdownMenu(
                expanded = showOverflowMenu,
                onDismissRequest = { showOverflowMenu = false },
              ) {
                DropdownMenuItem(
                  text = { Text("Nueva pestaña") },
                  leadingIcon = { Icon(Icons.Outlined.Public, contentDescription = null) },
                  onClick = {
                    showOverflowMenu = false
                    onNewTab(false, null)
                  },
                )
                DropdownMenuItem(
                  text = { Text("Nueva pestaña privada") },
                  leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null) },
                  onClick = {
                    showOverflowMenu = false
                    onNewTab(true, null)
                  },
                )
                if (activeUrl.startsWith("http")) {
                  DropdownMenuItem(
                    text = { Text("Copiar dirección") },
                    leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                    onClick = {
                      showOverflowMenu = false
                      onCopyText(activeUrl)
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("Compartir página") },
                    leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                    onClick = {
                      showOverflowMenu = false
                      onShareText(activeUrl)
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("Guardar en lista de lectura") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null) },
                    onClick = {
                      showOverflowMenu = false
                      onSaveCurrentPageToReadingList()
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("Modo lector") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null) },
                    onClick = {
                      showOverflowMenu = false
                      onToggleReaderMode()
                    },
                  )
                  DropdownMenuItem(
                    text = {
                      Text(
                        if (activeTab?.translation?.isTranslated == true) "Idioma / Restaurar"
                        else "Traducir página"
                      )
                    },
                    leadingIcon = { Icon(Icons.Outlined.Translate, contentDescription = null) },
                    onClick = {
                      showOverflowMenu = false
                      onRefreshTranslationLanguages()
                      showTranslationSheet = true
                    },
                  )
                }
                DropdownMenuItem(
                  text = { Text("Buscar en la página") },
                  leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                  onClick = {
                    showOverflowMenu = false
                    showFindBar = true
                  },
                )
                DropdownMenuItem(
                  text = {
                    Text(
                      if (activeTab?.isDesktopMode == true) "Vista móvil" else "Vista de escritorio"
                    )
                  },
                  leadingIcon = { Icon(Icons.Outlined.DesktopWindows, contentDescription = null) },
                  onClick = {
                    showOverflowMenu = false
                    onToggleDesktopMode()
                  },
                )
                HorizontalDivider()
                DropdownMenuItem(
                  text = { Text("Biblioteca e historial") },
                  leadingIcon = { Icon(Icons.Outlined.History, contentDescription = null) },
                  onClick = {
                    showOverflowMenu = false
                    onOpenLibrary()
                  },
                )
                DropdownMenuItem(
                  text = {
                    val count = uiState.activeDownloadsCount
                    Text(if (count > 0) "Descargas ($count activas)" else "Descargas")
                  },
                  leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null) },
                  onClick = {
                    showOverflowMenu = false
                    onOpenDownloads()
                  },
                )
                DropdownMenuItem(
                  text = { Text("Privacidad y seguridad") },
                  leadingIcon = { Icon(Icons.Outlined.Shield, contentDescription = null) },
                  onClick = {
                    showOverflowMenu = false
                    onOpenPrivacy()
                  },
                )
                DropdownMenuItem(
                  text = { Text("Ajustes") },
                  leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                  onClick = {
                    showOverflowMenu = false
                    onOpenSettings()
                  },
                )
              }
            }
          }

          if (activeTab?.isLoading == true) {
            val progress = (activeTab.progress.coerceIn(0, 100)) / 100f
            LinearProgressIndicator(
              progress = { progress.coerceAtLeast(0.05f) },
              modifier = Modifier.fillMaxWidth().height(2.5.dp).testTag("browser_progress_bar"),
              color = if (isPrivate) Color(0xFFB395FF) else MaterialTheme.colorScheme.primary,
              trackColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
            )
          } else {
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
          }
        }
      }

      // Live omnibox autocomplete suggestions dropdown
      AnimatedVisibility(visible = isOmniboxFocused && uiState.suggestions.isNotEmpty()) {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("omnibox_suggestions_list"),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          tonalElevation = 4.dp,
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            uiState.suggestions.forEach { sug ->
              val icon =
                when (sug.kind) {
                  OmniboxSuggestionKind.BOOKMARK -> Icons.Rounded.Bookmark
                  OmniboxSuggestionKind.HISTORY -> Icons.Outlined.History
                  OmniboxSuggestionKind.URL -> Icons.Outlined.Public
                  OmniboxSuggestionKind.SEARCH -> Icons.Rounded.Search
                }
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable {
                      addressField =
                        TextFieldValue(
                          text = sug.targetInput,
                          selection = TextRange(sug.targetInput.length),
                        )
                      if (onSubmitInput(sug.targetInput)) {
                        isOmniboxFocused = false
                        onOmniboxQueryChange("")
                        focusManager.clearFocus()
                      }
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(
                  icon,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    sug.title,
                    style = MaterialTheme.typography.bodyMedium,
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
              }
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
          }
        }
      }

      // Find in Page bar
      AnimatedVisibility(visible = showFindBar) {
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

      // Translated status strip
      AnimatedVisibility(visible = activeTab?.translation?.isTranslated == true) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Página traducida a ${activeTab?.translation?.targetLang?.uppercase().orEmpty()}",
              style = MaterialTheme.typography.labelMedium,
            )
            Text(
              text = "Original",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
              modifier =
                Modifier.heightIn(min = 48.dp)
                  .clickable { onRestoreOriginalLanguage() }
                  .padding(horizontal = 10.dp, vertical = 12.dp),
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

      // Main viewport: real GeckoView surface + empty/error states
      val activeSession =
        remember(activeTab?.id, activeTab?.isSessionOpen) {
          if (activeTab?.isSessionOpen == true) resolveGeckoSession(activeTab.id) else null
        }
      val showEmptyState =
        activeTab == null || activeTab.url.isBlank() || activeTab.url == UrlInputParser.ABOUT_BLANK
      val loadError = activeTab?.error
      val surfaceBgArgb =
        (if (isPrivate) Color(0xFF14101E) else MaterialTheme.colorScheme.background).toArgb()

      Box(
        modifier =
          Modifier.weight(1f)
            .fillMaxWidth()
            .background(if (isPrivate) Color(0xFF14101E) else MaterialTheme.colorScheme.background),
      ) {
        if (activeSession != null) {
          GeckoViewSurface(
            session = activeSession,
            surfaceBackgroundColor = surfaceBgArgb,
            onViewChanged = { geckoViewRef = it },
            modifier =
              Modifier.fillMaxSize()
                .graphicsLayer { alpha = if (showEmptyState || loadError != null) 0f else 1f }
                .testTag("browser_geckoview"),
          )
        }

        if (showEmptyState && loadError == null) {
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

        if (loadError != null) {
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
      }

      // Bottom navigation toolbar
      BrowserBottomToolbar(
        isPrivate = isPrivate,
        canGoBack = uiState.canGoBackActiveTab,
        canGoForward = activeTab?.canGoForward == true,
        isLoading = activeTab?.isLoading == true,
        tabCount = uiState.tabCount,
        onGoBack = onGoBack,
        onGoForward = onGoForward,
        onReloadOrStop = onReloadOrStop,
        onOpenBookmarks = { showBookmarksSheet = true },
        onOpenTabs = {
          captureCurrentThumbnail()
          showTabsSheet = true
        },
      )
    }

    // Native Compose Reader Mode overlay
    if (uiState.readerState.isOpen) {
      ReaderModeOverlay(
        readerState = uiState.readerState,
        fontSizeSp = uiState.preferences.readerFontSizeSp,
        columnWidthDp = uiState.preferences.readerWidthDp,
        themeMode = uiState.preferences.readerTheme,
        onFontSizeChange = { onUpdateReaderPrefs(it, null, null) },
        onWidthChange = { onUpdateReaderPrefs(null, it, null) },
        onThemeChange = { onUpdateReaderPrefs(null, null, it) },
        onClose = onCloseReaderMode,
      )
    }

    // Full-screen Chrome-style tab switcher overlay
    AnimatedVisibility(
      visible = showTabsSheet,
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
      )
    }
  }

  // Sheets & Dialogs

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

  if (showTranslationSheet && activeTab != null) {
    TranslationSheet(
      translationState = activeTab.translation,
      availableLanguages = uiState.translationLanguages,
      defaultTargetLang = uiState.preferences.translationTargetLang,
      onTranslate = onTranslatePage,
      onRestoreOriginal = onRestoreOriginalLanguage,
      onDismiss = { showTranslationSheet = false },
    )
  }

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
}

/**
 * Captures a real screenshot from [GeckoView] and scales it down off the main thread so tab
 * switcher cards stay crisp without blocking rendering or spiking memory.
 */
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

/**
 * Hosts Mozilla's real [GeckoView] inside Jetpack Compose via [AndroidView].
 * Calls [GeckoView.releaseSession] on dispose without closing the underlying [GeckoSession].
 */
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
        view.coverUntilFirstPaint(surfaceBackgroundColor)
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
        view.coverUntilFirstPaint(surfaceBackgroundColor)
        if (view.session != null) view.releaseSession()
        view.setSession(session)
      }
    },
    modifier = modifier,
  )
}

@Composable
private fun BrowserOmnibox(
  value: TextFieldValue,
  displayDomain: String,
  searchEngineName: String,
  onValueChange: (TextFieldValue) -> Unit,
  securityStatus: BrowserSecurityStatus,
  isPrivate: Boolean,
  isDesktopMode: Boolean,
  isLoading: Boolean,
  isFocused: Boolean,
  canBookmark: Boolean,
  isBookmarked: Boolean,
  onSecurityClick: () -> Unit,
  onStartEditing: () -> Unit,
  onEndEditing: () -> Unit,
  onSubmit: () -> Unit,
  onClear: () -> Unit,
  onToggleBookmark: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val containerColor =
    if (isPrivate) Color(0xFF2B213E) else MaterialTheme.colorScheme.surfaceContainerHigh
  val contentTint = if (isPrivate) Color.White else MaterialTheme.colorScheme.onSurface
  val mutedTint = if (isPrivate) Color(0xFFC5B4E8) else MaterialTheme.colorScheme.onSurfaceVariant
  val focusRequester = remember { FocusRequester() }
  var fieldGainedFocus by remember { mutableStateOf(false) }

  LaunchedEffect(isFocused) {
    if (isFocused) {
      fieldGainedFocus = false
      focusRequester.requestFocus()
    }
  }

  Surface(
    modifier = modifier.heightIn(min = 48.dp),
    shape = CircleShape,
    color = containerColor,
    border =
      BorderStroke(
        width = if (isFocused) 1.5.dp else 0.75.dp,
        color =
          when {
            isFocused && isPrivate -> Color(0xFFB395FF)
            isFocused -> MaterialTheme.colorScheme.primary
            isPrivate -> Color(0xFF5D4B82)
            else -> MaterialTheme.colorScheme.outlineVariant
          },
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      IconButton(onClick = onSecurityClick, modifier = Modifier.testTag("browser_security_icon")) {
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
          Icon(imageVector = icon, contentDescription = description, tint = tint, modifier = Modifier.size(18.dp))
        }
      }

      if (isFocused) {
        Box(modifier = Modifier.weight(1f).padding(vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
          if (value.text.isEmpty()) {
            Text(
              text = if (isPrivate) "Búsqueda privada" else "Buscar en $searchEngineName o escribir URL",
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
              .heightIn(min = 48.dp)
              .clickable(onClick = onStartEditing)
              .padding(horizontal = 2.dp)
              .testTag("browser_address_input"),
          contentAlignment = Alignment.CenterStart,
        ) {
          Text(
            text =
              displayDomain.ifBlank {
                if (isPrivate) "Búsqueda privada" else "Buscar en $searchEngineName o escribir URL"
              },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (displayDomain.isNotBlank()) FontWeight.Medium else FontWeight.Normal,
            color = if (displayDomain.isNotBlank()) contentTint else mutedTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      if (isDesktopMode && !isFocused) {
        Icon(
          Icons.Outlined.DesktopWindows,
          contentDescription = "Modo escritorio activo",
          tint = mutedTint,
          modifier = Modifier.size(16.dp).padding(end = 2.dp),
        )
      }

      when {
        isFocused && value.text.isNotEmpty() -> {
          IconButton(onClick = onClear, modifier = Modifier.testTag("browser_clear_input_button")) {
            Icon(Icons.Rounded.Close, contentDescription = "Limpiar dirección", tint = mutedTint, modifier = Modifier.size(18.dp))
          }
        }
        canBookmark -> {
          IconButton(onClick = onToggleBookmark, modifier = Modifier.testTag("browser_bookmark_toggle_button")) {
            Icon(
              imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
              contentDescription = if (isBookmarked) "Quitar de marcadores" else "Guardar en marcadores",
              tint = if (isBookmarked) MaterialTheme.colorScheme.primary else mutedTint,
              modifier = Modifier.size(20.dp),
            )
          }
        }
        else -> Spacer(modifier = Modifier.size(8.dp))
      }
    }
  }
}

@Composable
private fun BrowserBottomToolbar(
  isPrivate: Boolean,
  canGoBack: Boolean,
  canGoForward: Boolean,
  isLoading: Boolean,
  tabCount: Int,
  onGoBack: () -> Unit,
  onGoForward: () -> Unit,
  onReloadOrStop: () -> Unit,
  onOpenBookmarks: () -> Unit,
  onOpenTabs: () -> Unit,
) {
  val bg = if (isPrivate) Color(0xFF1E172B) else MaterialTheme.colorScheme.surfaceContainerLow
  val fg = if (isPrivate) Color.White else MaterialTheme.colorScheme.onSurface
  Surface(modifier = Modifier.fillMaxWidth(), color = bg, tonalElevation = 2.dp) {
    Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
      HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onGoBack, enabled = canGoBack, modifier = Modifier.testTag("browser_back_button")) {
          Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Atrás", tint = fg.copy(alpha = if (canGoBack) 1f else 0.38f), modifier = Modifier.size(22.dp))
        }
        IconButton(onClick = onGoForward, enabled = canGoForward, modifier = Modifier.testTag("browser_forward_button")) {
          Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Adelante", tint = fg.copy(alpha = if (canGoForward) 1f else 0.38f), modifier = Modifier.size(22.dp))
        }
        IconButton(onClick = onReloadOrStop, modifier = Modifier.testTag("browser_reload_stop_button")) {
          Icon(
            imageVector = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
            contentDescription = if (isLoading) "Detener carga" else "Recargar página",
            tint = fg,
            modifier = Modifier.size(22.dp),
          )
        }
        IconButton(onClick = onOpenBookmarks, modifier = Modifier.testTag("browser_bookmarks_button")) {
          Icon(Icons.Outlined.Bookmarks, contentDescription = "Marcadores", tint = fg, modifier = Modifier.size(22.dp))
        }
        IconButton(onClick = onOpenTabs, modifier = Modifier.testTag("browser_tabs_button")) {
          Surface(
            modifier = Modifier.size(24.dp),
            shape = RoundedCornerShape(7.dp),
            color = if (isPrivate) Color(0xFF3E2F63) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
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
    shape = RoundedCornerShape(12.dp),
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
          Icon(Icons.Outlined.VisibilityOff, contentDescription = "Modo privado", tint = Color(0xFFCBB6FF), modifier = Modifier.size(56.dp))
          Text("Navegación privada", style = MaterialTheme.typography.headlineSmall, color = Color.White)
          Text(
            "Veyra no guardará tu historial, cookies ni estado de sesión al cerrar estas pestañas.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFC5B4E8),
            textAlign = TextAlign.Center,
          )
        } else {
          VeyraBrandMark(contentDescription = "Veyra", size = 56.dp)
          Text("Lista para navegar", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
          Text(
            "Escribe una dirección web o una búsqueda en la barra superior.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
          if (bookmarks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                "MARCADORES RECIENTES",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Start).padding(start = 4.dp),
              )
              bookmarks.forEach { bookmark ->
                Surface(
                  onClick = { onOpenBookmark(bookmark) },
                  modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                  shape = RoundedCornerShape(14.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(bookmark.title.ifBlank { bookmark.url }, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

@Composable
private fun BrowserErrorView(
  error: BrowserLoadError,
  onRetry: () -> Unit,
  onNavigateHome: () -> Unit,
) {
  VeyraAmbientBackground {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
      Column(
        modifier = Modifier.widthIn(max = 420.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(44.dp))
        Text("No se pudo cargar la página", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(error.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        error.uri?.takeIf { it.isNotBlank() }?.let { uri ->
          Text(uri, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedButton(onClick = onNavigateHome, modifier = Modifier.heightIn(min = 48.dp)) { Text("Inicio") }
          Button(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp).testTag("browser_retry_button")) { Text("Reintentar") }
        }
      }
    }
  }
}
