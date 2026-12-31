package com.sebasdiamont.veyra.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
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
import com.sebasdiamont.veyra.core.designsystem.component.VeyraAmbientBackground
import com.sebasdiamont.veyra.core.designsystem.component.VeyraBrandMark
import com.sebasdiamont.veyra.core.engine.BrowserLoadError
import com.sebasdiamont.veyra.core.engine.BrowserSecurityStatus
import com.sebasdiamont.veyra.core.engine.BrowserTabId
import com.sebasdiamont.veyra.core.engine.BrowserTabState
import com.sebasdiamont.veyra.core.engine.UrlInputParser
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

@Composable
fun BrowserScreen(
  uiState: BrowserUiState,
  resolveGeckoSession: (BrowserTabId?) -> GeckoSession?,
  onEnsureActiveTab: () -> Unit,
  onSubmitInput: (String) -> Boolean,
  onGoBack: () -> Unit,
  onGoForward: () -> Unit,
  onReloadOrStop: () -> Unit,
  onRetryCurrentTab: () -> Unit,
  onNewTab: () -> Unit,
  onSelectTab: (BrowserTabId) -> Unit,
  onCloseTab: (BrowserTabId) -> Unit,
  onToggleBookmarkCurrentPage: () -> Unit,
  onOpenBookmark: (BookmarkEntity) -> Unit,
  onDeleteBookmark: (Long) -> Unit,
  onNavigateHome: () -> Unit,
  onDismissInputError: () -> Unit,
  onDismissNotice: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val focusManager = LocalFocusManager.current
  val activeTab = uiState.activeTab
  val activeUrl = activeTab?.url.orEmpty()

  var isOmniboxFocused by remember { mutableStateOf(false) }
  var showTabsSheet by remember { mutableStateOf(false) }
  var showBookmarksSheet by remember { mutableStateOf(false) }
  var addressField by remember { mutableStateOf(TextFieldValue(activeUrl)) }

  LaunchedEffect(Unit) { onEnsureActiveTab() }

  // Keep the omnibox synchronized with the active tab URL while the user is not editing.
  LaunchedEffect(activeTab?.id, activeUrl, isOmniboxFocused) {
    if (!isOmniboxFocused) {
      val display = if (activeUrl == UrlInputParser.ABOUT_BLANK) "" else activeUrl
      addressField = TextFieldValue(text = display, selection = TextRange(display.length))
    }
  }

  Column(
    modifier =
      modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
  ) {
    // Top browser bar (status bar safe area + Home + omnibox)
    Surface(
      modifier = Modifier.fillMaxWidth(),
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      tonalElevation = 2.dp,
    ) {
      Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          IconButton(
            onClick = onNavigateHome,
            modifier = Modifier.testTag("browser_home_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Home,
              contentDescription = "Volver a inicio",
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(22.dp),
            )
          }

          BrowserOmnibox(
            value = addressField,
            onValueChange = { addressField = it },
            securityStatus = activeTab?.security?.status ?: BrowserSecurityStatus.UNKNOWN,
            isLoading = activeTab?.isLoading == true,
            isFocused = isOmniboxFocused,
            canBookmark = uiState.canBookmarkCurrentPage,
            isBookmarked = uiState.isCurrentPageBookmarked,
            onFocusChanged = { focused ->
              isOmniboxFocused = focused
              if (focused) {
                addressField =
                  addressField.copy(selection = TextRange(0, addressField.text.length))
              }
            },
            onSubmit = {
              if (onSubmitInput(addressField.text)) {
                focusManager.clearFocus()
              }
            },
            onClear = { addressField = TextFieldValue("") },
            onToggleBookmark = onToggleBookmarkCurrentPage,
            modifier = Modifier.weight(1f).testTag("browser_address_bar"),
          )
        }

        if (activeTab?.isLoading == true) {
          val progress = (activeTab.progress.coerceIn(0, 100)) / 100f
          LinearProgressIndicator(
            progress = { progress.coerceAtLeast(0.05f) },
            modifier = Modifier.fillMaxWidth().height(2.5.dp).testTag("browser_progress_bar"),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
          )
        } else {
          HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
          )
        }
      }
    }

    // Inline error banner for rejected URLs/inputs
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

    // Subtle confirmation notice (e.g., bookmark saved/removed)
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

    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      if (!showEmptyState && loadError == null && activeSession != null) {
        GeckoViewSurface(
          session = activeSession,
          modifier = Modifier.fillMaxSize().testTag("browser_geckoview"),
        )
      }

      if (showEmptyState && loadError == null) {
        BrowserStartPlaceholder(
          bookmarks = uiState.bookmarks.take(4),
          onOpenBookmark = onOpenBookmark,
        )
      }

      if (loadError != null) {
        BrowserErrorView(
          error = loadError,
          onRetry = onRetryCurrentTab,
          onNavigateHome = onNavigateHome,
        )
      }
    }

    // Bottom navigation toolbar with safe area insets
    BrowserBottomToolbar(
      canGoBack = activeTab?.canGoBack == true,
      canGoForward = activeTab?.canGoForward == true,
      isLoading = activeTab?.isLoading == true,
      tabCount = uiState.tabCount,
      onGoBack = onGoBack,
      onGoForward = onGoForward,
      onReloadOrStop = onReloadOrStop,
      onOpenBookmarks = { showBookmarksSheet = true },
      onOpenTabs = { showTabsSheet = true },
    )
  }

  if (showTabsSheet) {
    TabsModalSheet(
      tabs = uiState.tabs,
      activeTabId = uiState.activeTabId,
      onSelectTab = { tabId ->
        onSelectTab(tabId)
        showTabsSheet = false
      },
      onCloseTab = onCloseTab,
      onNewTab = {
        onNewTab()
        showTabsSheet = false
      },
      onDismiss = { showTabsSheet = false },
    )
  }

  if (showBookmarksSheet) {
    BookmarksModalSheet(
      bookmarks = uiState.bookmarks,
      isAccountScoped = uiState.activeOwnerUid != null,
      canBookmarkCurrentPage = uiState.canBookmarkCurrentPage,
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
}

/**
 * Hosts Mozilla's real [GeckoView] inside Jetpack Compose via [AndroidView].
 *
 * Calls [GeckoView.releaseSession] when switching sessions or leaving composition, without closing
 * the [GeckoSession] itself so tabs stay alive across navigation and tab switches.
 */
@Composable
private fun GeckoViewSurface(
  session: GeckoSession,
  modifier: Modifier = Modifier,
) {
  var viewRef by remember { mutableStateOf<GeckoView?>(null) }

  DisposableEffect(Unit) {
    onDispose {
      viewRef?.releaseSession()
      viewRef = null
    }
  }

  AndroidView(
    factory = { context ->
      GeckoView(context).also { view ->
        viewRef = view
        view.setSession(session)
      }
    },
    update = { view ->
      viewRef = view
      if (view.session !== session) {
        if (view.session != null) {
          view.releaseSession()
        }
        view.setSession(session)
      }
    },
    modifier = modifier,
  )
}

@Composable
private fun BrowserOmnibox(
  value: TextFieldValue,
  onValueChange: (TextFieldValue) -> Unit,
  securityStatus: BrowserSecurityStatus,
  isLoading: Boolean,
  isFocused: Boolean,
  canBookmark: Boolean,
  isBookmarked: Boolean,
  onFocusChanged: (Boolean) -> Unit,
  onSubmit: () -> Unit,
  onClear: () -> Unit,
  onToggleBookmark: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.heightIn(min = 48.dp),
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    border =
      BorderStroke(
        width = if (isFocused) 1.5.dp else 0.75.dp,
        color =
          if (isFocused) {
            MaterialTheme.colorScheme.primary
          } else {
            MaterialTheme.colorScheme.outlineVariant
          },
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (isLoading) {
        CircularProgressIndicator(
          strokeWidth = 2.dp,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(16.dp).testTag("browser_loading_indicator"),
        )
      } else {
        val (icon, tint, description) =
          when (securityStatus) {
            BrowserSecurityStatus.SECURE ->
              Triple(Icons.Rounded.Lock, MaterialTheme.colorScheme.tertiary, "Conexión segura")
            BrowserSecurityStatus.MIXED_CONTENT,
            BrowserSecurityStatus.SECURITY_EXCEPTION ->
              Triple(
                Icons.Outlined.WarningAmber,
                MaterialTheme.colorScheme.error,
                "Advertencia de seguridad",
              )
            BrowserSecurityStatus.INSECURE,
            BrowserSecurityStatus.UNKNOWN ->
              Triple(
                Icons.Outlined.Public,
                MaterialTheme.colorScheme.onSurfaceVariant,
                "Dirección web",
              )
          }
        Icon(
          imageVector = icon,
          contentDescription = description,
          tint = tint,
          modifier = Modifier.size(18.dp).testTag("browser_security_icon"),
        )
      }

      Box(modifier = Modifier.weight(1f).padding(vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
        if (value.text.isEmpty()) {
          Text(
            text = "Buscar o escribir dirección",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        BasicTextField(
          value = value,
          onValueChange = onValueChange,
          singleLine = true,
          textStyle =
            MaterialTheme.typography.bodyMedium.copy(
              color = MaterialTheme.colorScheme.onSurface,
            ),
          cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.Uri,
              imeAction = ImeAction.Go,
            ),
          keyboardActions = KeyboardActions(onGo = { onSubmit() }),
          modifier =
            Modifier.fillMaxWidth()
              .onFocusChanged { onFocusChanged(it.isFocused) }
              .testTag("browser_address_input"),
        )
      }

      when {
        isFocused && value.text.isNotEmpty() -> {
          IconButton(
            onClick = onClear,
            modifier = Modifier.testTag("browser_clear_input_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Limpiar dirección",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
        }
        canBookmark -> {
          IconButton(
            onClick = onToggleBookmark,
            modifier = Modifier.testTag("browser_bookmark_toggle_button"),
          ) {
            Icon(
              imageVector =
                if (isBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
              contentDescription =
                if (isBookmarked) "Quitar de marcadores" else "Guardar en marcadores",
              tint =
                if (isBookmarked) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant
                },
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
  Surface(
    modifier = Modifier.fillMaxWidth(),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    tonalElevation = 2.dp,
  ) {
    Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
      HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
      )
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onGoBack,
          enabled = canGoBack,
          modifier = Modifier.testTag("browser_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Atrás",
            modifier = Modifier.size(22.dp),
          )
        }

        IconButton(
          onClick = onGoForward,
          enabled = canGoForward,
          modifier = Modifier.testTag("browser_forward_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = "Adelante",
            modifier = Modifier.size(22.dp),
          )
        }

        IconButton(
          onClick = onReloadOrStop,
          modifier = Modifier.testTag("browser_reload_stop_button"),
        ) {
          Icon(
            imageVector = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
            contentDescription = if (isLoading) "Detener carga" else "Recargar página",
            modifier = Modifier.size(22.dp),
          )
        }

        IconButton(
          onClick = onOpenBookmarks,
          modifier = Modifier.testTag("browser_bookmarks_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Bookmarks,
            contentDescription = "Marcadores",
            modifier = Modifier.size(22.dp),
          )
        }

        IconButton(
          onClick = onOpenTabs,
          modifier = Modifier.testTag("browser_tabs_button"),
        ) {
          Surface(
            modifier = Modifier.size(24.dp),
            shape = RoundedCornerShape(7.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = tabCount.coerceAtMost(99).toString(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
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
    color =
      if (isError) {
        MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
      } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
      },
    border =
      BorderStroke(
        width = 0.75.dp,
        color =
          if (isError) {
            MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
          } else {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
          },
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
      )
      IconButton(onClick = onDismiss) {
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = "Cerrar aviso",
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun BrowserStartPlaceholder(
  bookmarks: List<BookmarkEntity>,
  onOpenBookmark: (BookmarkEntity) -> Unit,
) {
  VeyraAmbientBackground {
    Box(
      modifier = Modifier.fillMaxSize().padding(24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 420.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        VeyraBrandMark(contentDescription = "Veyra", size = 56.dp)
        Text(
          text = "Lista para navegar",
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = "Escribe una dirección web o una búsqueda en la barra superior.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )

        if (bookmarks.isNotEmpty()) {
          Spacer(modifier = Modifier.height(6.dp))
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "MARCADORES RECIENTES",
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
                  Icon(
                    imageVector = Icons.Rounded.Bookmark,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = bookmark.title.ifBlank { bookmark.url },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun BrowserErrorView(
  error: BrowserLoadError,
  onRetry: () -> Unit,
  onNavigateHome: () -> Unit,
) {
  VeyraAmbientBackground {
    Box(
      modifier = Modifier.fillMaxSize().padding(24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 420.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.ErrorOutline,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(44.dp),
        )
        Text(
          text = "No se pudo cargar la página",
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onBackground,
          textAlign = TextAlign.Center,
        )
        Text(
          text = error.message,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        error.uri?.takeIf { it.isNotBlank() }?.let { uri ->
          Text(
            text = uri,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
          )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedButton(
            onClick = onNavigateHome,
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text(text = "Inicio")
          }
          Button(
            onClick = onRetry,
            modifier = Modifier.heightIn(min = 48.dp).testTag("browser_retry_button"),
          ) {
            Text(text = "Reintentar")
          }
        }
      }
    }
  }
}
