package com.sebasdiamont.veyra.feature.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.data.preferences.BrowserPreferences
import com.sebasdiamont.veyra.core.designsystem.component.VeyraAmbientBackground
import com.sebasdiamont.veyra.core.designsystem.component.VeyraBrandMark
import com.sebasdiamont.veyra.core.designsystem.component.VeyraDomainBadge
import com.sebasdiamont.veyra.core.designsystem.component.VeyraIconSquircle
import com.sebasdiamont.veyra.core.designsystem.component.VeyraStatusPill
import com.sebasdiamont.veyra.core.designsystem.component.veyraMinimalSurface
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraThemeMode
import com.sebasdiamont.veyra.core.engine.UrlInputParser
import com.sebasdiamont.veyra.core.sync.AuthSessionState
import com.sebasdiamont.veyra.core.sync.SyncStatus
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
  uiState: HomeUiState,
  themeMode: VeyraThemeMode,
  onCycleThemeMode: () -> Unit,
  onOpenArchitecture: () -> Unit = {},
  onSignInWithGoogle: (Context) -> Unit = {},
  onSignOut: () -> Unit = {},
  onRequestSync: () -> Unit = {},
  onConfirmClaimUnownedData: () -> Unit = {},
  onDeclineClaimUnownedData: () -> Unit = {},
  onReopenClaimPrompt: () -> Unit = {},
  onDismissAuthError: () -> Unit = {},
  onDismissAuthNotice: () -> Unit = {},
  openTabCount: Int = 0,
  searchEngineName: String = "Google",
  bookmarks: List<BookmarkEntity> = emptyList(),
  preferences: BrowserPreferences = BrowserPreferences(),
  extensionCount: Int = 0,
  onOpenBookmark: (BookmarkEntity) -> Unit = {},
  onSubmitBrowserInput: (String) -> Boolean = { false },
  onOpenBrowser: () -> Unit = {},
  onOpenPrivateTab: () -> Unit = {},
  onOpenExtensions: () -> Unit = {},
  onOpenLibrary: () -> Unit = {},
  onOpenDownloads: () -> Unit = {},
  onOpenPrivacy: () -> Unit = {},
  onOpenSettings: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val focusManager = LocalFocusManager.current
  val scrollState = rememberScrollState()
  val coroutineScope = rememberCoroutineScope()

  // Keep unused reference clean for source compatibility with tests
  @Suppress("UNUSED_EXPRESSION")
  onOpenArchitecture

  var omniboxText by remember { mutableStateOf("") }
  var isOmniboxFocused by remember { mutableStateOf(false) }
  var omniboxError by remember { mutableStateOf<String?>(null) }

  val wallpaperBitmap by
    produceState<Bitmap?>(initialValue = null, key1 = preferences.homeWallpaperPath) {
      value =
        withContext(Dispatchers.IO) {
          decodeSampledWallpaper(preferences.homeWallpaperPath)
        }
    }
  val hasWallpaper = wallpaperBitmap != null && wallpaperBitmap?.isRecycled == false

  val signedIn = uiState.authSessionState as? AuthSessionState.SignedIn
  val accountInitial =
    signedIn?.let {
      (it.displayName?.trim()?.firstOrNull() ?: it.email?.trim()?.firstOrNull())?.uppercaseChar()
    }
  val syncDotColor =
    when {
      uiState.syncStatus is SyncStatus.Syncing -> MaterialTheme.colorScheme.primary
      !uiState.isOnline || uiState.syncStatus is SyncStatus.Offline -> MaterialTheme.colorScheme.outline
      uiState.syncStatus is SyncStatus.Error -> MaterialTheme.colorScheme.error
      signedIn != null -> MaterialTheme.colorScheme.tertiary
      else -> null
    }

  val heroTextColor =
    if (hasWallpaper) Color.White else MaterialTheme.colorScheme.onBackground
  val heroMutedColor =
    if (hasWallpaper) Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant

  val submitOmnibox = {
    val query = omniboxText.trim()
    if (query.isEmpty()) {
      focusManager.clearFocus()
      onOpenBrowser()
    } else if (onSubmitBrowserInput(query)) {
      omniboxError = null
      omniboxText = ""
      focusManager.clearFocus()
    } else {
      omniboxError = "Dirección no válida o esquema no permitido."
    }
  }

  VeyraAmbientBackground(modifier = modifier) {
    Box(modifier = Modifier.fillMaxSize()) {
      wallpaperBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(Color.Black.copy(alpha = preferences.homeWallpaperDim.coerceIn(0f, 0.85f))),
        )
      }

      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
          modifier =
            Modifier.fillMaxSize()
              .widthIn(max = 580.dp)
              .verticalScroll(scrollState)
              .padding(horizontal = 20.dp, vertical = 12.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          // Minimalist top bar (theme cycle, extensions badge, settings, account avatar)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              onClick = onCycleThemeMode,
              shape = CircleShape,
              color = Color.Transparent,
              modifier =
                Modifier.size(48.dp)
                  .veyraMinimalSurface(cornerRadius = 24.dp)
                  .testTag("home_theme_toggle_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                AnimatedContent(
                  targetState = themeMode,
                  transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(140)) },
                  label = "theme_icon_transition",
                ) { mode ->
                  val (icon, desc) =
                    when (mode) {
                      VeyraThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto to "Tema automático"
                      VeyraThemeMode.LIGHT -> Icons.Outlined.LightMode to "Tema claro"
                      VeyraThemeMode.DARK -> Icons.Outlined.DarkMode to "Tema oscuro"
                    }
                  Icon(
                    imageVector = icon,
                    contentDescription = desc,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }

            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Surface(
                onClick = onOpenExtensions,
                shape = CircleShape,
                color = Color.Transparent,
                modifier =
                  Modifier.size(48.dp)
                    .veyraMinimalSurface(cornerRadius = 24.dp)
                    .testTag("home_top_extensions_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Outlined.Extension,
                    contentDescription = "Extensiones",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                  )
                  if (extensionCount > 0) {
                    Box(
                      modifier =
                        Modifier.align(Alignment.TopEnd)
                          .padding(9.dp)
                          .size(8.dp)
                          .clip(CircleShape)
                          .background(MaterialTheme.colorScheme.primary),
                    )
                  }
                }
              }

              Surface(
                onClick = onOpenSettings,
                shape = CircleShape,
                color = Color.Transparent,
                modifier =
                  Modifier.size(48.dp)
                    .veyraMinimalSurface(cornerRadius = 24.dp)
                    .testTag("home_top_settings_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Ajustes",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }

              IconButton(
                onClick = {
                  coroutineScope.launch { scrollState.animateScrollTo(scrollState.maxValue) }
                },
                modifier = Modifier.testTag("home_account_avatar_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Surface(
                    modifier = Modifier.size(32.dp),
                    shape = CircleShape,
                    color =
                      if (signedIn != null) MaterialTheme.colorScheme.primaryContainer
                      else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      if (accountInitial != null) {
                        Text(
                          text = accountInitial.toString(),
                          style = MaterialTheme.typography.labelLarge,
                          fontWeight = FontWeight.SemiBold,
                          color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                      } else {
                        Icon(
                          imageVector = Icons.Outlined.AccountCircle,
                          contentDescription = "Cuenta y sincronización",
                          tint = MaterialTheme.colorScheme.onSurfaceVariant,
                          modifier = Modifier.size(20.dp),
                        )
                      }
                    }
                  }
                  if (syncDotColor != null) {
                    Box(
                      modifier =
                        Modifier.align(Alignment.BottomEnd)
                          .size(9.dp)
                          .clip(CircleShape)
                          .background(MaterialTheme.colorScheme.background)
                          .padding(1.5.dp)
                          .clip(CircleShape)
                          .background(syncDotColor),
                    )
                  }
                }
              }
            }
          }

          Spacer(
            modifier =
              Modifier.height(
                if (preferences.showHomeBrandMark) 52.dp else 72.dp
              ),
          )

          // Optional minimalist brand wordmark (no version numbers, no technical jargon)
          if (preferences.showHomeBrandMark) {
            VeyraBrandMark(contentDescription = "Veyra", size = 56.dp)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "Veyra",
              style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.SemiBold),
              color = heroTextColor,
            )
            Spacer(modifier = Modifier.height(26.dp))
          }

          // Clean minimalist search & URL pill (Via / Safari / Chrome inspired)
          Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            val pillRadius = VeyraTheme.uiStyle.pillRadius()
            Surface(
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 56.dp)
                  .veyraMinimalSurface(
                    cornerRadius = pillRadius,
                    focusedAccent =
                      if (omniboxError != null) MaterialTheme.colorScheme.error
                      else MaterialTheme.colorScheme.primary,
                    isFocused = isOmniboxFocused || omniboxError != null,
                  )
                  .testTag("provisional_omnibox_preview"),
              shape = RoundedCornerShape(pillRadius),
              color = Color.Transparent,
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(
                  imageVector = if (omniboxText.isBlank()) Icons.Rounded.Search else Icons.Rounded.Lock,
                  contentDescription = "Buscar o escribir dirección web",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp),
                )
                Box(
                  modifier = Modifier.weight(1f).padding(vertical = 15.dp),
                  contentAlignment = Alignment.CenterStart,
                ) {
                  if (omniboxText.isEmpty()) {
                    Text(
                      text = "Buscar en $searchEngineName o escribir URL",
                      style = MaterialTheme.typography.bodyLarge,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  BasicTextField(
                    value = omniboxText,
                    onValueChange = { next ->
                      omniboxText = next
                      if (omniboxError != null) omniboxError = null
                    },
                    singleLine = true,
                    textStyle =
                      MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                      ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions =
                      KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go,
                      ),
                    keyboardActions = KeyboardActions(onGo = { submitOmnibox() }),
                    modifier =
                      Modifier.fillMaxWidth()
                        .onFocusChanged { isOmniboxFocused = it.isFocused }
                        .testTag("home_omnibox_input"),
                  )
                }
                if (omniboxText.isNotEmpty()) {
                  IconButton(onClick = { omniboxText = "" }) {
                    Icon(
                      imageVector = Icons.Rounded.Close,
                      contentDescription = "Limpiar búsqueda",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
                IconButton(
                  onClick = submitOmnibox,
                  modifier = Modifier.testTag("home_omnibox_submit_button"),
                ) {
                  Surface(
                    modifier = Modifier.size(34.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = if (omniboxText.isBlank()) "Abrir navegador" else "Navegar",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  }
                }
              }
            }

            if (omniboxError != null) {
              Text(
                text = omniboxError.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 18.dp).testTag("home_omnibox_error_text"),
              )
            } else if (openTabCount > 0) {
              Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Surface(
                  onClick = onOpenBrowser,
                  shape = CircleShape,
                  color = Color.Transparent,
                  modifier =
                    Modifier.heightIn(min = 48.dp)
                      .veyraMinimalSurface(
                        cornerRadius = 24.dp,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                      )
                      .testTag("home_open_browser_button"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.Public,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(16.dp),
                    )
                    Text(
                      text =
                        if (openTabCount == 1) "Continuar en 1 pestaña"
                        else "Continuar en $openTabCount pestañas",
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                  }
                }
              }
            }
          }

          // Optional quick actions row (Privado, Extensiones, Biblioteca, Descargas, Privacidad)
          if (preferences.showHomeQuickActions) {
            Spacer(modifier = Modifier.height(28.dp))
            Row(
              modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
              horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
              HomeShortcutTile(
                icon = Icons.Outlined.VisibilityOff,
                label = "Privado",
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                iconTint = MaterialTheme.colorScheme.primary,
                labelColor = heroMutedColor,
                onClick = onOpenPrivateTab,
                modifier = Modifier.weight(1f).testTag("home_quick_private"),
              )
              HomeShortcutTile(
                icon = Icons.Outlined.Extension,
                label = if (extensionCount > 0) "Ext. ($extensionCount)" else "Extensiones",
                labelColor = heroMutedColor,
                onClick = onOpenExtensions,
                modifier = Modifier.weight(1f).testTag("home_quick_extensions"),
              )
              HomeShortcutTile(
                icon = Icons.Outlined.Bookmarks,
                label = "Biblioteca",
                labelColor = heroMutedColor,
                onClick = onOpenLibrary,
                modifier = Modifier.weight(1f).testTag("home_quick_library"),
              )
              HomeShortcutTile(
                icon = Icons.Outlined.Download,
                label = "Descargas",
                labelColor = heroMutedColor,
                onClick = onOpenDownloads,
                modifier = Modifier.weight(1f).testTag("home_quick_downloads"),
              )
              HomeShortcutTile(
                icon = Icons.Outlined.Shield,
                label = "Privacidad",
                labelColor = heroMutedColor,
                onClick = onOpenPrivacy,
                modifier = Modifier.weight(1f).testTag("home_quick_privacy"),
              )
            }
          }

          // Optional Favorites grid (bookmarks marked as favorite prioritized)
          if (preferences.showHomeFavorites && bookmarks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(24.dp))
            val orderedFavorites =
              remember(bookmarks) {
                (bookmarks.filter { it.isFavorite } + bookmarks.filterNot { it.isFavorite }).take(8)
              }
            Column(
              modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "Favoritos",
                  style = MaterialTheme.typography.titleSmall,
                  color = heroMutedColor,
                )
                TextButton(
                  onClick = onOpenLibrary,
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text("Ver todos", style = MaterialTheme.typography.labelMedium)
                }
              }
              val bookmarkRows = remember(orderedFavorites) { orderedFavorites.chunked(4) }
              bookmarkRows.forEach { rowItems ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                  rowItems.forEach { bm ->
                    BookmarkFavoriteTile(
                      bookmark = bm,
                      labelColor = heroTextColor,
                      onClick = { onOpenBookmark(bm) },
                      modifier = Modifier.weight(1f),
                    )
                  }
                  repeat(4 - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
              }
            }
          }

          Spacer(
            modifier =
              Modifier.height(
                if (preferences.showHomeFavorites && bookmarks.isNotEmpty()) 48.dp else 110.dp,
              ),
          )

          // Clean minimalist Account & Sync section + Personalization shortcut
          Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "CUENTA Y SINCRONIZACIÓN",
              style = MaterialTheme.typography.labelSmall,
              color = heroMutedColor,
              modifier = Modifier.padding(start = 6.dp),
            )

            AccountSyncCard(
              uiState = uiState,
              onSignInWithGoogle = { onSignInWithGoogle(context) },
              onSignOut = onSignOut,
              onRequestSync = onRequestSync,
              onReopenClaimPrompt = onReopenClaimPrompt,
              onDismissAuthError = onDismissAuthError,
              onDismissAuthNotice = onDismissAuthNotice,
              modifier = Modifier.testTag("status_card_firebase"),
            )

            Surface(
              onClick = onOpenSettings,
              modifier =
                Modifier.fillMaxWidth()
                  .veyraMinimalSurface()
                  .testTag("home_quick_settings"),
              shape = RoundedCornerShape(VeyraTheme.uiStyle.cardRadius()),
              color = Color.Transparent,
            ) {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                VeyraIconSquircle(
                  icon = Icons.Outlined.Tune,
                  tint = MaterialTheme.colorScheme.primary,
                  size = 34.dp,
                  iconSize = 18.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Personalizar Veyra",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = "Barras, fondo, tema AMOLED, extensiones",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(20.dp),
                )
              }
            }

            Spacer(modifier = Modifier.height(16.dp))
          }
        }
      }

      uiState.pendingUnownedClaim?.let { claim ->
        ClaimUnownedDataDialog(
          claim = claim,
          isBusy = uiState.isClaimBusy,
          onConfirm = onConfirmClaimUnownedData,
          onDecline = onDeclineClaimUnownedData,
        )
      }
    }
  }
}

private fun decodeSampledWallpaper(path: String): Bitmap? {
  if (path.isBlank()) return null
  val file = File(path)
  if (!file.exists()) return null
  return runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sampleSize = 1
    val maxDim = 1440
    while ((bounds.outWidth / sampleSize) > maxDim || (bounds.outHeight / sampleSize) > maxDim) {
      sampleSize *= 2
    }
    val decodeOpts =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.RGB_565
      }
    BitmapFactory.decodeFile(path, decodeOpts)
  }.getOrNull()
}

@Composable
private fun HomeShortcutTile(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  containerColor: Color = Color.Unspecified,
  iconTint: Color = MaterialTheme.colorScheme.onSurface,
  labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
  val tileRadius = VeyraTheme.uiStyle.iconTileRadius() + 4.dp
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(tileRadius))
        .clickable(onClick = onClick)
        .padding(vertical = 6.dp, horizontal = 2.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(7.dp),
  ) {
    Surface(
      modifier =
        Modifier.size(52.dp)
          .veyraMinimalSurface(
            cornerRadius = tileRadius,
            containerColor = containerColor,
          ),
      shape = RoundedCornerShape(tileRadius),
      color = Color.Transparent,
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = iconTint,
          modifier = Modifier.size(21.dp),
        )
      }
    }
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = labelColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
    )
  }
}

@Composable
private fun BookmarkFavoriteTile(
  bookmark: BookmarkEntity,
  labelColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val domain = remember(bookmark.url) { UrlInputParser.extractDomain(bookmark.url) }
  val label = bookmark.title.trim().ifBlank { domain.ifBlank { bookmark.url } }
  val tileTint = remember(domain) { bookmarkAccentColor(domain) }
  val tileRadius = VeyraTheme.uiStyle.iconTileRadius() + 4.dp

  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(tileRadius))
        .clickable(onClick = onClick)
        .padding(vertical = 8.dp, horizontal = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    VeyraDomainBadge(
      label = domain.ifBlank { label },
      accentColor = tileTint,
      size = 54.dp,
      cornerRadius = tileRadius,
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = labelColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
    )
  }
}

@Composable
private fun AccountSyncCard(
  uiState: HomeUiState,
  onSignInWithGoogle: () -> Unit,
  onSignOut: () -> Unit,
  onRequestSync: () -> Unit,
  onReopenClaimPrompt: () -> Unit,
  onDismissAuthError: () -> Unit,
  onDismissAuthNotice: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val authState = uiState.authSessionState
  val signedIn = authState as? AuthSessionState.SignedIn
  val accountInitial =
    signedIn?.let {
      (it.displayName?.trim()?.firstOrNull() ?: it.email?.trim()?.firstOrNull())?.uppercaseChar()
    }
  val title =
    when (authState) {
      AuthSessionState.NotConfigured -> "Sincronización en la nube"
      AuthSessionState.SignedOut -> "Cuenta de Veyra"
      is AuthSessionState.SignedIn ->
        authState.displayName?.takeIf { it.isNotBlank() } ?: "Cuenta de Google"
    }
  val subtitle =
    when (authState) {
      AuthSessionState.NotConfigured -> "Disponible al configurar Firebase"
      AuthSessionState.SignedOut ->
        if (uiState.isOnline) "Guarda y sincroniza tus marcadores e historial"
        else "Sin conexión · navegación local activa"
      is AuthSessionState.SignedIn ->
        authState.email?.takeIf { it.isNotBlank() } ?: "ID: ${authState.uid.take(10)}…"
    }
  val isOffline = !uiState.isOnline || uiState.syncStatus is SyncStatus.Offline
  val (badge, badgeDotColor) =
    when (authState) {
      AuthSessionState.NotConfigured -> "Pendiente" to MaterialTheme.colorScheme.outline
      AuthSessionState.SignedOut ->
        if (uiState.isOnline) "Local" to MaterialTheme.colorScheme.primary
        else "Sin conexión" to MaterialTheme.colorScheme.outline
      is AuthSessionState.SignedIn ->
        when (uiState.syncStatus) {
          SyncStatus.Syncing -> "Sincronizando" to MaterialTheme.colorScheme.primary
          is SyncStatus.Error ->
            if (isOffline) "Sin conexión" to MaterialTheme.colorScheme.outline
            else "Error" to MaterialTheme.colorScheme.error
          SyncStatus.Offline -> "Sin conexión" to MaterialTheme.colorScheme.outline
          else ->
            when {
              isOffline -> "Sin conexión" to MaterialTheme.colorScheme.outline
              uiState.pendingSyncCount > 0 ->
                "Cambios pendientes" to MaterialTheme.colorScheme.secondary
              uiState.syncStatus is SyncStatus.Synced || uiState.lastSyncedAtMillis != null ->
                "Sincronizado" to MaterialTheme.colorScheme.tertiary
              else -> "Sesión activa" to MaterialTheme.colorScheme.tertiary
            }
        }
    }

  Surface(
    modifier = modifier.fillMaxWidth().veyraMinimalSurface(),
    shape = RoundedCornerShape(VeyraTheme.uiStyle.cardRadius()),
    color = Color.Transparent,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = CircleShape,
          color =
            if (signedIn != null) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
          modifier = Modifier.size(40.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            if (signedIn != null && accountInitial != null) {
              Text(
                text = accountInitial.toString(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            } else {
              Icon(
                imageVector =
                  if (authState == AuthSessionState.NotConfigured) Icons.Outlined.CloudOff
                  else Icons.Outlined.AccountCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        VeyraStatusPill(
          label = badge,
          dotColor = badgeDotColor,
          modifier = Modifier.testTag("sync_status_pill"),
        )
      }

      if (uiState.authErrorMessage != null) {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("auth_error_banner"),
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              Icons.Outlined.ErrorOutline,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = uiState.authErrorMessage,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = onDismissAuthError,
              modifier = Modifier.testTag("auth_error_dismiss_button"),
            ) {
              Icon(
                Icons.Rounded.Close,
                contentDescription = "Cerrar error",
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      } else if (uiState.authStatusNotice != null) {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("auth_notice_banner"),
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              Icons.Outlined.CheckCircle,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = uiState.authStatusNotice,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = onDismissAuthNotice,
              modifier = Modifier.testTag("auth_notice_dismiss_button"),
            ) {
              Icon(
                Icons.Rounded.Close,
                contentDescription = "Cerrar aviso",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }

      if (uiState.isUnownedClaimDeclinedForSession && signedIn != null) {
        val totalUnowned = uiState.unownedBookmarkCount + uiState.unownedHistoryCount
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "$totalUnowned datos locales sin vincular",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.weight(1f),
            )
            TextButton(
              onClick = onReopenClaimPrompt,
              modifier = Modifier.heightIn(min = 48.dp).testTag("claim_unowned_reopen_button"),
            ) {
              Text("Incorporar", style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      }

      when (authState) {
        AuthSessionState.SignedOut -> {
          Button(
            onClick = onSignInWithGoogle,
            enabled = !uiState.isAuthBusy && !uiState.isClaimBusy,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("google_sign_in_button"),
            shape = CircleShape,
          ) {
            if (uiState.isAuthBusy) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
              )
              Spacer(modifier = Modifier.size(10.dp))
              Text("Conectando con Google…")
            } else {
              Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.size(8.dp))
              Text("Iniciar sesión con Google")
            }
          }
        }

        is AuthSessionState.SignedIn -> {
          val isSyncing = uiState.syncStatus is SyncStatus.Syncing
          val isSyncError = uiState.syncStatus is SyncStatus.Error && !isOffline
          val lastSyncFormatted = uiState.lastSyncedAtMillis?.let { formatSyncTimestamp(it) }

          SyncStatusPanel(
            uiState = uiState,
            isOffline = isOffline,
            lastSyncFormatted = lastSyncFormatted,
            modifier = Modifier.testTag("sync_status_panel"),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilledTonalButton(
              onClick = onRequestSync,
              enabled = !uiState.isAuthBusy && !uiState.isClaimBusy && !isSyncing,
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("sync_now_button"),
              shape = CircleShape,
            ) {
              if (isSyncing) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.size(6.dp))
                Text("Sincronizando…", maxLines = 1, overflow = TextOverflow.Ellipsis)
              } else {
                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text(if (isSyncError || isOffline) "Reintentar" else "Sincronizar")
              }
            }

            OutlinedButton(
              onClick = onSignOut,
              enabled = !uiState.isAuthBusy && !uiState.isClaimBusy && !isSyncing,
              modifier = Modifier.heightIn(min = 48.dp).testTag("google_sign_out_button"),
              shape = CircleShape,
            ) {
              Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.size(6.dp))
              Text("Salir")
            }
          }
        }

        AuthSessionState.NotConfigured -> {
          Text(
            text = "Firebase no está inicializado en esta compilación.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun ClaimUnownedDataDialog(
  claim: PendingUnownedClaim,
  isBusy: Boolean,
  onConfirm: () -> Unit,
  onDecline: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = { if (!isBusy) onDecline() },
    modifier = Modifier.testTag("claim_unowned_dialog"),
    icon = { Icon(Icons.Outlined.CloudUpload, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
    title = { Text("¿Incorporar datos locales a tu cuenta?", style = MaterialTheme.typography.headlineSmall) },
    text = {
      Text(
        text =
          "Tienes ${claim.unownedBookmarkCount} marcadores y ${claim.unownedHistoryCount} entradas de historial guardados sin cuenta en este dispositivo.\n\n" +
            "Puedes incorporarlos a ${claim.accountLabel} o mantenerlos solo en este dispositivo sin eliminarlos. No se mezclarán datos de otras cuentas.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        enabled = !isBusy,
        modifier = Modifier.heightIn(min = 48.dp).testTag("claim_unowned_confirm_button"),
      ) {
        if (isBusy) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
          Spacer(modifier = Modifier.size(8.dp))
          Text("Incorporando…")
        } else {
          Text("Incorporar a mi cuenta")
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDecline,
        enabled = !isBusy,
        modifier = Modifier.heightIn(min = 48.dp).testTag("claim_unowned_decline_button"),
      ) {
        Text("Mantener solo locales")
      }
    },
  )
}

@Composable
private fun SyncStatusPanel(
  uiState: HomeUiState,
  isOffline: Boolean,
  lastSyncFormatted: String?,
  modifier: Modifier = Modifier,
) {
  val status = uiState.syncStatus
  val pendingCount = uiState.pendingSyncCount

  val (containerColor, contentColor, icon) =
    when {
      status is SyncStatus.Syncing ->
        Triple(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f), MaterialTheme.colorScheme.onPrimaryContainer, null)
      isOffline ->
        Triple(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant, Icons.Outlined.CloudOff)
      status is SyncStatus.Error ->
        Triple(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f), MaterialTheme.colorScheme.onErrorContainer, Icons.Outlined.ErrorOutline)
      pendingCount > 0 ->
        Triple(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f), MaterialTheme.colorScheme.onSecondaryContainer, Icons.Outlined.CloudUpload)
      else ->
        Triple(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant, Icons.Outlined.CloudDone)
    }

  val primaryText =
    when {
      status is SyncStatus.Syncing -> "Sincronizando marcadores e historial..."
      isOffline && pendingCount > 0 -> "Sin conexión · $pendingCount cambios locales pendientes"
      isOffline -> "Sin conexión · datos guardados en este dispositivo"
      status is SyncStatus.Error -> status.message
      pendingCount > 0 -> "$pendingCount cambios pendientes por sincronizar"
      status is SyncStatus.Synced -> "Sincronizado (${status.uploadedCount} subidos · ${status.downloadedCount} recibidos)"
      lastSyncFormatted != null -> "Sincronizado al día"
      else -> "Listo para sincronizar con tu cuenta"
    }

  val primaryTag =
    when {
      status is SyncStatus.Error && !isOffline -> "sync_error_text"
      status is SyncStatus.Synced || lastSyncFormatted != null -> "sync_summary_text"
      else -> "sync_detail_text"
    }

  Surface(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = containerColor) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = if (status is SyncStatus.Error && !isOffline) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
      } else {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = primaryText, style = MaterialTheme.typography.bodySmall, color = contentColor, modifier = Modifier.testTag(primaryTag))
        if (lastSyncFormatted != null && status !is SyncStatus.Syncing) {
          Text(
            text = "Última sincronización: $lastSyncFormatted",
            style = MaterialTheme.typography.labelSmall,
            color = contentColor.copy(alpha = 0.8f),
            modifier = Modifier.testTag("sync_last_time_text"),
          )
        }
      }
    }
  }
}

private fun bookmarkAccentColor(domain: String): Color {
  val palette =
    listOf(
      Color(0xFF9C7CFF),
      Color(0xFF6B85FF),
      Color(0xFF33B8AC),
      Color(0xFFEB6B96),
      Color(0xFFF0A948),
      Color(0xFF5FA8E8),
    )
  if (domain.isBlank()) return palette.first()
  return palette[abs(domain.hashCode()) % palette.size]
}

private val syncTimestampFormatter =
  object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
      SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault())
  }

private fun formatSyncTimestamp(timestampMillis: Long): String =
  syncTimestampFormatter.get()?.format(Date(timestampMillis))
    ?: SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()).format(Date(timestampMillis))
