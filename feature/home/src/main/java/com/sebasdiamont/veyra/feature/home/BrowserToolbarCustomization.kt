package com.sebasdiamont.veyra.feature.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FilterNone
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sebasdiamont.veyra.core.data.preferences.BrowserPreferences
import com.sebasdiamont.veyra.core.data.preferences.BrowserShortcutId
import com.sebasdiamont.veyra.core.data.preferences.ToolbarZone
import com.sebasdiamont.veyra.core.designsystem.component.VeyraIconSquircle
import com.sebasdiamont.veyra.core.designsystem.component.veyraMinimalSurface
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme
import kotlin.math.roundToInt

/** Visual & semantic metadata for any customizable bar or menu shortcut. */
fun BrowserShortcutId.iconVector(isLoading: Boolean = false, isBookmarked: Boolean = false): ImageVector =
  when (this) {
    BrowserShortcutId.OMNIBOX -> Icons.Rounded.Search
    BrowserShortcutId.OVERFLOW_MENU -> Icons.Rounded.MoreVert
    BrowserShortcutId.BACK -> Icons.AutoMirrored.Rounded.ArrowBack
    BrowserShortcutId.FORWARD -> Icons.AutoMirrored.Rounded.ArrowForward
    BrowserShortcutId.RELOAD_STOP -> if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh
    BrowserShortcutId.HOME -> Icons.Outlined.Home
    BrowserShortcutId.TABS -> Icons.Outlined.Tab
    BrowserShortcutId.BOOKMARKS -> Icons.Outlined.Bookmarks
    BrowserShortcutId.ADD_BOOKMARK -> if (isBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkAdd
    BrowserShortcutId.EXTENSIONS -> Icons.Outlined.Extension
    BrowserShortcutId.NEW_TAB -> Icons.Outlined.AddBox
    BrowserShortcutId.NEW_PRIVATE_TAB -> Icons.Outlined.VisibilityOff
    BrowserShortcutId.CLOSE_TAB -> Icons.Rounded.Close
    BrowserShortcutId.REOPEN_TAB -> Icons.Outlined.Restore
    BrowserShortcutId.DUPLICATE_TAB -> Icons.Outlined.FilterNone
    BrowserShortcutId.SHARE -> Icons.Outlined.Share
    BrowserShortcutId.COPY_URL -> Icons.Outlined.ContentCopy
    BrowserShortcutId.FIND_IN_PAGE -> Icons.Rounded.Search
    BrowserShortcutId.DESKTOP_MODE -> Icons.Outlined.DesktopWindows
    BrowserShortcutId.READER_MODE -> Icons.AutoMirrored.Outlined.MenuBook
    BrowserShortcutId.TRANSLATE -> Icons.Outlined.Translate
    BrowserShortcutId.SAVE_READING_LIST -> Icons.AutoMirrored.Outlined.MenuBook
    BrowserShortcutId.HISTORY -> Icons.Outlined.History
    BrowserShortcutId.LIBRARY -> Icons.Outlined.Bookmarks
    BrowserShortcutId.DOWNLOADS -> Icons.Outlined.Download
    BrowserShortcutId.PRIVACY -> Icons.Outlined.Shield
    BrowserShortcutId.SITE_INFO -> Icons.Outlined.Lock
    BrowserShortcutId.CLEAR_SITE_DATA -> Icons.Outlined.CleaningServices
    BrowserShortcutId.TOGGLE_THEME -> Icons.Outlined.Contrast
    BrowserShortcutId.SETTINGS -> Icons.Outlined.Settings
  }

fun BrowserShortcutId.testTagName(): String =
  when (this) {
    BrowserShortcutId.OMNIBOX -> "browser_address_bar"
    BrowserShortcutId.OVERFLOW_MENU -> "browser_overflow_button"
    BrowserShortcutId.BACK -> "browser_back_button"
    BrowserShortcutId.FORWARD -> "browser_forward_button"
    BrowserShortcutId.RELOAD_STOP -> "browser_reload_stop_button"
    BrowserShortcutId.HOME -> "browser_home_button"
    BrowserShortcutId.TABS -> "browser_tabs_button"
    BrowserShortcutId.BOOKMARKS -> "browser_bookmarks_button"
    BrowserShortcutId.EXTENSIONS -> "browser_extensions_button"
    else -> "shortcut_${name.lowercase()}"
  }

data class ActiveToolbarDrag(
  val item: BrowserShortcutId,
  val sourceZone: ToolbarZone?, // null when dragged from the center palette
  val pointerRootPosition: Offset,
)

/** Plain non-snapshot holder so `onGloballyPositioned` never triggers recompositions on scroll. */
private class OffsetRef(var value: Offset = Offset.Zero)

/**
 * Shared state controller for WYSIWYG drag-and-drop and the two-tap -> X deletion rule across
 * Top Bar, Bottom Bar, Shortcuts Palette, and Three-Dots Menu.
 */
@Stable
class BrowserEditModeState {
  var isEditMode by mutableStateOf(false)
  var showTutorial by mutableStateOf(false)
  var selectedKey by mutableStateOf<String?>(null)
  var armedDeleteKey by mutableStateOf<String?>(null)
  var activeDrag by mutableStateOf<ActiveToolbarDrag?>(null)
  var hoveredZone by mutableStateOf<ToolbarZone?>(null)
    private set
  var hoveredInsertIndex by mutableStateOf<Int?>(null)
    private set
  var editHint by mutableStateOf(
    "Arrastra elementos o el buscador arriba/abajo. Toca 2 veces un icono para quitarlo."
  )

  // Hit-test rectangles stored outside Compose snapshot state so scroll/layout passes never
  // invalidate or recompose toolbar or palette trees.
  var topBarBounds: Rect? = null
  var bottomBarBounds: Rect? = null
  var menuDropBounds: Rect? = null
  val topItemBounds = HashMap<BrowserShortcutId, Rect>()
  val bottomItemBounds = HashMap<BrowserShortcutId, Rect>()

  fun keyFor(zone: ToolbarZone, item: BrowserShortcutId): String = "${zone.name}:${item.name}"

  fun clearSelection() {
    selectedKey = null
    armedDeleteKey = null
  }

  fun onItemTapped(zone: ToolbarZone, item: BrowserShortcutId) {
    val key = keyFor(zone, item)
    if (zone != ToolbarZone.MENU && item.isRequired) {
      selectedKey = key
      armedDeleteKey = null
      editHint = "${item.shortLabel} es obligatorio, pero puedes arrastrarlo entre arriba y abajo."
      return
    }
    if (zone == ToolbarZone.MENU && item.isEssentialInMenu) {
      selectedKey = key
      armedDeleteKey = null
      editHint = "${item.shortLabel} es esencial en el menú y no se puede eliminar."
      return
    }
    when {
      armedDeleteKey == key -> {
        editHint = "Toca la ✕ sobre ${item.shortLabel} para eliminarlo."
      }
      selectedKey == key -> {
        armedDeleteKey = key
        editHint = "Toca la ✕ sobre ${item.shortLabel} para quitarlo."
      }
      else -> {
        selectedKey = key
        armedDeleteKey = null
        editHint = "Toca otra vez ${item.shortLabel} para mostrar la ✕ y eliminarlo."
      }
    }
  }

  fun startDrag(
    item: BrowserShortcutId,
    sourceZone: ToolbarZone?,
    startRootPosition: Offset,
    topItems: List<BrowserShortcutId>,
    bottomItems: List<BrowserShortcutId>,
  ) {
    activeDrag = ActiveToolbarDrag(item, sourceZone, startRootPosition)
    syncHoverState(startRootPosition, topItems, bottomItems)
  }

  fun updateDragBy(
    dragAmount: Offset,
    topItems: List<BrowserShortcutId>,
    bottomItems: List<BrowserShortcutId>,
  ) {
    val prev = activeDrag ?: return
    val nextPos = prev.pointerRootPosition + dragAmount
    activeDrag = prev.copy(pointerRootPosition = nextPos)
    syncHoverState(nextPos, topItems, bottomItems)
  }

  fun clearDrag() {
    activeDrag = null
    if (hoveredZone != null) hoveredZone = null
    if (hoveredInsertIndex != null) hoveredInsertIndex = null
  }

  private fun syncHoverState(
    pos: Offset,
    topItems: List<BrowserShortcutId>,
    bottomItems: List<BrowserShortcutId>,
  ) {
    val nextZone =
      when {
        topBarBounds?.contains(pos) == true -> ToolbarZone.TOP
        bottomBarBounds?.contains(pos) == true -> ToolbarZone.BOTTOM
        menuDropBounds?.contains(pos) == true -> ToolbarZone.MENU
        else -> null
      }
    val nextIdx =
      when (nextZone) {
        ToolbarZone.TOP -> computeInsertionIndexFor(pos, ToolbarZone.TOP, topItems)
        ToolbarZone.BOTTOM -> computeInsertionIndexFor(pos, ToolbarZone.BOTTOM, bottomItems)
        ToolbarZone.MENU -> null
        null -> null
      }
    if (hoveredZone != nextZone) hoveredZone = nextZone
    if (hoveredInsertIndex != nextIdx) hoveredInsertIndex = nextIdx
  }

  fun currentHoveredZone(): ToolbarZone? {
    val pos = activeDrag?.pointerRootPosition ?: return null
    return when {
      topBarBounds?.contains(pos) == true -> ToolbarZone.TOP
      bottomBarBounds?.contains(pos) == true -> ToolbarZone.BOTTOM
      menuDropBounds?.contains(pos) == true -> ToolbarZone.MENU
      else -> null
    }
  }

  fun computeInsertionIndex(zone: ToolbarZone, items: List<BrowserShortcutId>): Int? {
    val pos = activeDrag?.pointerRootPosition ?: return null
    if (currentHoveredZone() != zone) return null
    return computeInsertionIndexFor(pos, zone, items)
  }

  private fun computeInsertionIndexFor(
    pos: Offset,
    zone: ToolbarZone,
    items: List<BrowserShortcutId>,
  ): Int {
    if (zone == ToolbarZone.MENU) return items.size
    val boundsMap = if (zone == ToolbarZone.TOP) topItemBounds else bottomItemBounds
    for (idx in items.indices) {
      val rect = boundsMap[items[idx]] ?: continue
      if (pos.x < rect.center.x) return idx
    }
    return items.size
  }

  fun exitEditMode() {
    isEditMode = false
    clearDrag()
    clearSelection()
  }
}

/**
 * Chrome Android-inspired anchored overflow menu featuring:
 * - Top quick-action strip (Forward, Bookmark, Download, Site Info, Reload/Stop) + Edit Pencil button
 * - Scrollable customizable action list ordered by [BrowserPreferences.menuItems]
 */
@Composable
fun ChromeStyleOverflowOverlay(
  visible: Boolean,
  anchorAtBottom: Boolean,
  isPrivate: Boolean,
  privateContainer: Color,
  isLoading: Boolean,
  canGoForward: Boolean,
  canBookmark: Boolean,
  isBookmarked: Boolean,
  activeUrl: String,
  isTranslated: Boolean,
  isDesktopMode: Boolean,
  activeDownloadsCount: Int,
  enabledExtensionCount: Int,
  menuItems: List<BrowserShortcutId>,
  onDismiss: () -> Unit,
  onEnterEditMode: () -> Unit,
  onExecuteShortcut: (BrowserShortcutId) -> Unit,
) {
  if (!visible) return

  val panelAlignment = if (anchorAtBottom) Alignment.BottomEnd else Alignment.TopEnd
  val origin = if (anchorAtBottom) TransformOrigin(1f, 1f) else TransformOrigin(1f, 0f)
  val containerBg =
    if (isPrivate) Color(0xFF231B33) else MaterialTheme.colorScheme.surfaceContainerHigh
  val contentColor = if (isPrivate) Color(0xFFF3EDFF) else MaterialTheme.colorScheme.onSurface
  val mutedColor = if (isPrivate) Color(0xFFB9ABD4) else MaterialTheme.colorScheme.onSurfaceVariant

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(Color.Black.copy(alpha = 0.24f))
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = onDismiss,
        )
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(horizontal = 10.dp, vertical = 10.dp),
    contentAlignment = panelAlignment,
  ) {
    Surface(
      modifier =
        Modifier.widthIn(min = 276.dp, max = 312.dp)
          .heightIn(max = 560.dp)
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = {},
          )
          .graphicsLayer { transformOrigin = origin }
          .veyraMinimalSurface(
            cornerRadius = 22.dp,
            containerColor = containerBg,
          )
          .testTag("chrome_overflow_menu"),
      shape = RoundedCornerShape(22.dp),
      color = containerBg,
      shadowElevation = 10.dp,
      contentColor = contentColor,
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        // Header strip with Chrome quick-action strip + Edit Mode Pencil button
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .background(
                if (isPrivate) privateContainer.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f)
              )
              .padding(horizontal = 6.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ChromeStripIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowForward,
            description = "Adelante",
            enabled = canGoForward,
            tint = contentColor,
            onClick = {
              onDismiss()
              onExecuteShortcut(BrowserShortcutId.FORWARD)
            },
          )
          ChromeStripIconButton(
            icon = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
            description = if (isBookmarked) "Quitar marcador" else "Guardar marcador",
            enabled = canBookmark,
            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else contentColor,
            onClick = {
              onDismiss()
              onExecuteShortcut(BrowserShortcutId.ADD_BOOKMARK)
            },
          )
          ChromeStripIconButton(
            icon = Icons.Outlined.Download,
            description = "Descargas",
            enabled = true,
            tint = contentColor,
            onClick = {
              onDismiss()
              onExecuteShortcut(BrowserShortcutId.DOWNLOADS)
            },
          )
          ChromeStripIconButton(
            icon = Icons.Outlined.Info,
            description = "Seguridad del sitio",
            enabled = true,
            tint = contentColor,
            onClick = {
              onDismiss()
              onExecuteShortcut(BrowserShortcutId.SITE_INFO)
            },
          )
          ChromeStripIconButton(
            icon = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
            description = if (isLoading) "Detener" else "Recargar",
            enabled = true,
            tint = if (isLoading) MaterialTheme.colorScheme.primary else contentColor,
            onClick = {
              onDismiss()
              onExecuteShortcut(BrowserShortcutId.RELOAD_STOP)
            },
          )
        }

        // Dedicated Edit Mode Pencil bar inside the three-dots menu
        Surface(
          onClick = {
            onDismiss()
            onEnterEditMode()
          },
          color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
          modifier = Modifier.fillMaxWidth().testTag("menu_edit_layout_button"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Edit,
              contentDescription = "Personalizar barras y menú",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(19.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Personalizar interfaz",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = "Mover barras, buscador y accesos",
                style = MaterialTheme.typography.labelSmall,
                color = mutedColor,
              )
            }
          }
        }

        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

        // Scrollable list of user-ordered menu items
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(vertical = 4.dp),
        ) {
          val isHttp = activeUrl.startsWith("http", ignoreCase = true)
          menuItems.forEach { shortcut ->
            val requiresHttp =
              shortcut == BrowserShortcutId.COPY_URL ||
                shortcut == BrowserShortcutId.SHARE ||
                shortcut == BrowserShortcutId.SAVE_READING_LIST ||
                shortcut == BrowserShortcutId.READER_MODE ||
                shortcut == BrowserShortcutId.TRANSLATE ||
                shortcut == BrowserShortcutId.ADD_BOOKMARK
            val isVisible = !requiresHttp || isHttp || shortcut == BrowserShortcutId.SHARE
            if (isVisible) {
              val dynamicTitle =
                when (shortcut) {
                  BrowserShortcutId.RELOAD_STOP -> if (isLoading) "Detener carga" else "Recargar página"
                  BrowserShortcutId.DESKTOP_MODE -> if (isDesktopMode) "Vista móvil" else "Vista de escritorio"
                  BrowserShortcutId.TRANSLATE -> if (isTranslated) "Idioma / Restaurar" else "Traducir página"
                  BrowserShortcutId.DOWNLOADS ->
                    if (activeDownloadsCount > 0) "Descargas ($activeDownloadsCount)" else "Descargas"
                  BrowserShortcutId.EXTENSIONS ->
                    if (enabledExtensionCount > 0) "Extensiones ($enabledExtensionCount)" else "Extensiones"
                  else -> shortcut.label
                }
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable {
                      onDismiss()
                      onExecuteShortcut(shortcut)
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("chrome_menu_item_${shortcut.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                Icon(
                  imageVector = shortcut.iconVector(isLoading = isLoading, isBookmarked = isBookmarked),
                  contentDescription = null,
                  tint =
                    if (shortcut == BrowserShortcutId.DESKTOP_MODE && isDesktopMode)
                      MaterialTheme.colorScheme.primary
                    else mutedColor,
                  modifier = Modifier.size(20.dp),
                )
                Text(
                  text = dynamicTitle,
                  style = MaterialTheme.typography.bodyMedium,
                  color = contentColor,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                if (shortcut == BrowserShortcutId.DESKTOP_MODE) {
                  Surface(
                    shape = CircleShape,
                    color =
                      if (isDesktopMode) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                      else MaterialTheme.colorScheme.surfaceVariant,
                  ) {
                    Text(
                      text = if (isDesktopMode) "ON" else "OFF",
                      style = MaterialTheme.typography.labelSmall,
                      color = if (isDesktopMode) MaterialTheme.colorScheme.primary else mutedColor,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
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
}

@Composable
private fun ChromeStripIconButton(
  icon: ImageVector,
  description: String,
  enabled: Boolean,
  tint: Color,
  onClick: () -> Unit,
) {
  IconButton(onClick = onClick, enabled = enabled) {
    Icon(
      imageVector = icon,
      contentDescription = description,
      tint = tint.copy(alpha = if (enabled) 1f else 0.34f),
      modifier = Modifier.size(20.dp),
    )
  }
}

/**
 * Wraps any item in Top or Bottom Bar during [BrowserEditModeState.isEditMode] with:
 * - Immediate finger drag across bars & slots
 * - Two-tap deletion reveal (`Tap 1` select -> `Tap 2` show `X` -> Tap `X` remove)
 * - Optional insertion line indicator when another item hovers beside it
 */
@Composable
fun EditableToolbarSlot(
  item: BrowserShortcutId,
  zone: ToolbarZone,
  editState: BrowserEditModeState,
  onMoveDrop: (BrowserShortcutId, ToolbarZone, ToolbarZone, Int?) -> Unit,
  onRemoveItem: (BrowserShortcutId, ToolbarZone) -> Unit,
  topItems: List<BrowserShortcutId>,
  bottomItems: List<BrowserShortcutId>,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val haptics = LocalHapticFeedback.current
  val key = remember(zone, item) { editState.keyFor(zone, item) }
  val isSelected = editState.selectedKey == key
  val isArmedDelete = editState.armedDeleteKey == key
  val isBeingDragged = editState.activeDrag?.let { it.item == item && it.sourceZone == zone } == true
  val slotTopLeftRef = remember { OffsetRef() }
  val latestTopItems by rememberUpdatedState(topItems)
  val latestBottomItems by rememberUpdatedState(bottomItems)
  val latestOnMoveDrop by rememberUpdatedState(onMoveDrop)

  val scale by animateFloatAsState(
    targetValue = if (isBeingDragged) 0.85f else if (isSelected) 1.04f else 1f,
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "edit_slot_scale",
  )

  Box(
    modifier =
      modifier
        .graphicsLayer {
          scaleX = scale
          scaleY = scale
          alpha = if (isBeingDragged) 0.35f else 1f
        }
        .onGloballyPositioned { coords ->
          val rect = coords.boundsInRoot()
          slotTopLeftRef.value = rect.topLeft
          if (zone == ToolbarZone.TOP) editState.topItemBounds[item] = rect
          else if (zone == ToolbarZone.BOTTOM) editState.bottomItemBounds[item] = rect
        }
        .clip(RoundedCornerShape(14.dp))
        .border(
          width = if (isSelected || isArmedDelete) 1.6.dp else 1.dp,
          color =
            when {
              isArmedDelete -> MaterialTheme.colorScheme.error
              isSelected -> MaterialTheme.colorScheme.primary
              else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            },
          shape = RoundedCornerShape(14.dp),
        )
        .pointerInput(item, zone) {
          detectDragGestures(
            onDragStart = { localOffset ->
              haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              editState.clearSelection()
              editState.startDrag(
                item = item,
                sourceZone = zone,
                startRootPosition = slotTopLeftRef.value + localOffset,
                topItems = latestTopItems,
                bottomItems = latestBottomItems,
              )
            },
            onDrag = { change, dragAmount ->
              change.consume()
              editState.updateDragBy(
                dragAmount = dragAmount,
                topItems = latestTopItems,
                bottomItems = latestBottomItems,
              )
            },
            onDragEnd = {
              val currentDrag = editState.activeDrag
              val destZone = editState.currentHoveredZone()
              if (currentDrag != null && destZone != null) {
                val destList =
                  when (destZone) {
                    ToolbarZone.TOP -> latestTopItems
                    ToolbarZone.BOTTOM -> latestBottomItems
                    ToolbarZone.MENU -> emptyList()
                  }
                val insertIdx = editState.computeInsertionIndex(destZone, destList)
                latestOnMoveDrop(item, zone, destZone, insertIdx)
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              }
              editState.clearDrag()
            },
            onDragCancel = { editState.clearDrag() },
          )
        }
        .clickable {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          editState.onItemTapped(zone, item)
        }
        .testTag("editable_item_${zone.name.lowercase()}_${item.name.lowercase()}"),
    contentAlignment = Alignment.Center,
  ) {
    // Non-interactive preview of the underlying icon/omnibox while in edit mode
    Box(modifier = Modifier.padding(2.dp)) { content() }

    // Two-tap revealed X delete badge
    if (isArmedDelete && !item.isRequired) {
      Surface(
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
          editState.clearSelection()
          onRemoveItem(item, zone)
        },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.error,
        contentColor = Color.White,
        shadowElevation = 4.dp,
        modifier =
          Modifier.align(Alignment.TopEnd)
            .padding(2.dp)
            .size(22.dp)
            .testTag("delete_badge_${zone.name.lowercase()}_${item.name.lowercase()}"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Eliminar ${item.shortLabel}",
            modifier = Modifier.size(14.dp),
          )
        }
      }
    }
  }
}

/**
 * Center workspace shown when the browser is in Edit Mode (locks webpage interaction and provides
 * the full 25+ shortcuts library, 3-dots menu order editor, and factory reset).
 */
@Composable
fun BrowserEditModeCenterWorkspace(
  preferences: BrowserPreferences,
  editState: BrowserEditModeState,
  onAddShortcut: (BrowserShortcutId, ToolbarZone, Int?) -> Unit,
  onMoveItem: (BrowserShortcutId, ToolbarZone, ToolbarZone, Int?) -> Unit,
  onRemoveItem: (BrowserShortcutId, ToolbarZone) -> Unit,
  onReorderMenu: (Int, Int) -> Unit,
  onResetToFactory: () -> Unit,
  onShowTutorial: () -> Unit,
  onDone: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptics = LocalHapticFeedback.current
  var activePanelTab by remember { mutableIntStateOf(0) } // 0 = Accesos directos, 1 = Menú (⋮)
  var selectedShortcutToPlace by remember { mutableStateOf<BrowserShortcutId?>(null) }
  var showResetConfirm by remember { mutableStateOf(false) }

  val allShortcuts =
    remember {
      BrowserShortcutId.entries.filter { !it.isStructural }
    }
  val shortcutBadges =
    remember(preferences.topBarItems, preferences.bottomBarItems, preferences.menuItems) {
      val topSet = preferences.topBarItems.toHashSet()
      val bottomSet = preferences.bottomBarItems.toHashSet()
      val menuSet = preferences.menuItems.toHashSet()
      HashMap<BrowserShortcutId, String>(allShortcuts.size).apply {
        for (shortcut in allShortcuts) {
          val inTop = shortcut in topSet
          val inBottom = shortcut in bottomSet
          val inMenu = shortcut in menuSet
          put(
            shortcut,
            buildString {
              if (inTop) append("Arr")
              if (inBottom) {
                if (isNotEmpty()) append('·')
                append("Abj")
              }
              if (inMenu) {
                if (isNotEmpty()) append('·')
                append('⋮')
              }
            },
          )
        }
      }
    }
  val availableToAddInMenu =
    remember(preferences.menuItems) {
      val menuSet = preferences.menuItems.toHashSet()
      BrowserShortcutId.entries.filter { it.allowsMenu && it !in menuSet }
    }
  val latestTopItems by rememberUpdatedState(preferences.topBarItems)
  val latestBottomItems by rememberUpdatedState(preferences.bottomBarItems)
  val latestMenuItems by rememberUpdatedState(preferences.menuItems)
  val latestOnAddShortcut by rememberUpdatedState(onAddShortcut)
  val latestOnMoveItem by rememberUpdatedState(onMoveItem)

  Box(
    modifier =
      modifier
        .fillMaxSize()
        // Opaque background avoids alpha-compositing over the hidden GeckoView layer each frame.
        .background(MaterialTheme.colorScheme.background)
        .pointerInput(editState) {
          detectTapGestures { editState.clearSelection() }
        }
        .testTag("edit_mode_workspace"),
  ) {
    Column(
      modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      // Compact Edit Mode top action bar: [ Modo edición ] [ ? ] [ Fábrica ] [ Listo ]
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Edit,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = "Modo edición",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        IconButton(
          onClick = onShowTutorial,
          modifier = Modifier.testTag("edit_show_tutorial_button"),
        ) {
          Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = "Ver tutorial", modifier = Modifier.size(20.dp))
        }
        OutlinedButton(
          onClick = { showResetConfirm = true },
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("edit_reset_factory_button"),
        ) {
          Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
          Spacer(Modifier.width(4.dp))
          Text("Fábrica", style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
        Button(
          onClick = onDone,
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("edit_done_button"),
        ) {
          Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(15.dp))
          Spacer(Modifier.width(4.dp))
          Text("Listo", style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
      }

      // Workspace switcher: [ Accesos (N) ] | [ Menú ⋮ (N) ]
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = activePanelTab == 0,
          onClick = { activePanelTab = 0 },
          label = { Text("Accesos (${allShortcuts.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("edit_tab_shortcuts"),
        )
        MenuDropTargetTabChip(
          selected = activePanelTab == 1,
          menuCount = preferences.menuItems.size,
          editState = editState,
          onClick = { activePanelTab = 1 },
          modifier = Modifier.weight(1f),
        )
      }

      if (activePanelTab == 0) {
        LazyVerticalGrid(
          columns = GridCells.Fixed(3),
          modifier = Modifier.weight(1f).fillMaxWidth().testTag("edit_shortcuts_grid"),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(bottom = 12.dp),
        ) {
          item(
            span = { GridItemSpan(maxLineSpan) },
            key = "edit_hint_banner",
            contentType = "hint_banner",
          ) {
            EditHintBanner(editState = editState)
          }

          items(
            items = allShortcuts,
            key = { it.name },
            contentType = { "shortcut_tile" },
          ) { item ->
            ShortcutPaletteTile(
              item = item,
              badge = shortcutBadges[item].orEmpty(),
              isPicked = selectedShortcutToPlace == item,
              editState = editState,
              topItemsProvider = { latestTopItems },
              bottomItemsProvider = { latestBottomItems },
              menuItemsProvider = { latestMenuItems },
              onTap = { selectedShortcutToPlace = if (selectedShortcutToPlace == item) null else item },
              onDragStartClearPick = { selectedShortcutToPlace = null },
              onDropToZone = { destZone, idx -> latestOnAddShortcut(item, destZone, idx) },
              haptics = haptics,
            )
          }
        }

        selectedShortcutToPlace?.let { picked ->
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = picked.shortLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              FilledTonalButton(
                onClick = {
                  onAddShortcut(picked, ToolbarZone.TOP, null)
                  selectedShortcutToPlace = null
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("place_top_button"),
              ) { Text("Arriba", maxLines = 1) }
              FilledTonalButton(
                onClick = {
                  onAddShortcut(picked, ToolbarZone.BOTTOM, null)
                  selectedShortcutToPlace = null
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("place_bottom_button"),
              ) { Text("Abajo", maxLines = 1) }
              if (picked.allowsMenu) {
                FilledTonalButton(
                  onClick = {
                    onAddShortcut(picked, ToolbarZone.MENU, null)
                    selectedShortcutToPlace = null
                  },
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("place_menu_button"),
                ) { Text("⋮", maxLines = 1) }
              }
            }
          }
        }
      } else {
        // 3-Dots Menu Editor: Reorder with arrows/drag + 2-tap -> X remove + move to bars
        val menuCount = preferences.menuItems.size
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth().testTag("edit_menu_order_list"),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(bottom = 12.dp),
        ) {
          itemsIndexed(
            items = preferences.menuItems,
            key = { _, item -> item.name },
            contentType = { _, _ -> "menu_row" },
          ) { index, item ->
            MenuEditorRow(
              item = item,
              index = index,
              totalCount = menuCount,
              editState = editState,
              topItemsProvider = { latestTopItems },
              bottomItemsProvider = { latestBottomItems },
              onMoveToBar = { destZone, idx -> latestOnMoveItem(item, ToolbarZone.MENU, destZone, idx) },
              onRemoveItem = { onRemoveItem(item, ToolbarZone.MENU) },
              onMoveUp = { if (index > 0) onReorderMenu(index, index - 1) },
              onMoveDown = { if (index < menuCount - 1) onReorderMenu(index, index + 1) },
              haptics = haptics,
            )
          }

          if (availableToAddInMenu.isNotEmpty()) {
            item(key = "menu_add_section_header", contentType = "menu_add_header") {
              Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp)) {
                HorizontalDivider(modifier = Modifier.padding(bottom = 8.dp))
                Text(
                  text = "Agregar al menú (⋮)",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
            itemsIndexed(
              items = availableToAddInMenu,
              key = { _, shortcut -> "add_menu_${shortcut.name}" },
              contentType = { _, _ -> "menu_add_row" },
            ) { _, shortcut ->
              MenuAddShortcutRow(
                shortcut = shortcut,
                onAdd = {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onAddShortcut(shortcut, ToolbarZone.MENU, null)
                },
              )
            }
          }
        }
      }
    }
  }

  if (showResetConfirm) {
    androidx.compose.material3.AlertDialog(
      onDismissRequest = { showResetConfirm = false },
      title = { Text("¿Restablecer de fábrica?") },
      text = {
        Text("Todas las barras, el buscador y el orden del menú (⋮) volverán a su diseño original.")
      },
      confirmButton = {
        Button(
          onClick = {
            showResetConfirm = false
            editState.clearSelection()
            onResetToFactory()
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_factory_reset_button"),
        ) {
          Text("Restablecer")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showResetConfirm = false },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("Cancelar")
        }
      },
    )
  }
}

@Composable
private fun MenuDropTargetTabChip(
  selected: Boolean,
  menuCount: Int,
  editState: BrowserEditModeState,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isHovered = editState.hoveredZone == ToolbarZone.MENU
  FilterChip(
    selected = selected,
    onClick = onClick,
    label = { Text("Menú ⋮ ($menuCount)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .onGloballyPositioned { coords -> editState.menuDropBounds = coords.boundsInRoot() }
        .border(
          width = if (isHovered) 2.dp else 0.dp,
          color = if (isHovered) MaterialTheme.colorScheme.primary else Color.Transparent,
          shape = RoundedCornerShape(10.dp),
        )
        .testTag("edit_tab_menu_editor"),
  )
}

@Composable
private fun EditHintBanner(editState: BrowserEditModeState) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Text(
      text = editState.editHint,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
    )
  }
}

@Composable
private fun ShortcutPaletteTile(
  item: BrowserShortcutId,
  badge: String,
  isPicked: Boolean,
  editState: BrowserEditModeState,
  topItemsProvider: () -> List<BrowserShortcutId>,
  bottomItemsProvider: () -> List<BrowserShortcutId>,
  menuItemsProvider: () -> List<BrowserShortcutId>,
  onTap: () -> Unit,
  onDragStartClearPick: () -> Unit,
  onDropToZone: (ToolbarZone, Int?) -> Unit,
  haptics: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
  val tileTopLeftRef = remember { OffsetRef() }
  val icon = remember(item) { item.iconVector() }
  val tag = remember(item) { "palette_shortcut_${item.name.lowercase()}" }
  val latestOnDrop by rememberUpdatedState(onDropToZone)

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 86.dp)
        .onGloballyPositioned { tileTopLeftRef.value = it.boundsInRoot().topLeft }
        .veyraMinimalSurface(
          cornerRadius = 16.dp,
          focusedAccent = MaterialTheme.colorScheme.primary,
          isFocused = isPicked,
        )
        .pointerInput(item) {
          detectDragGesturesAfterLongPress(
            onDragStart = { localOffset ->
              haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              onDragStartClearPick()
              editState.startDrag(
                item = item,
                sourceZone = null,
                startRootPosition = tileTopLeftRef.value + localOffset,
                topItems = topItemsProvider(),
                bottomItems = bottomItemsProvider(),
              )
            },
            onDrag = { change, dragAmount ->
              change.consume()
              editState.updateDragBy(
                dragAmount = dragAmount,
                topItems = topItemsProvider(),
                bottomItems = bottomItemsProvider(),
              )
            },
            onDragEnd = {
              val destZone = editState.currentHoveredZone()
              if (destZone != null) {
                val destList =
                  when (destZone) {
                    ToolbarZone.TOP -> topItemsProvider()
                    ToolbarZone.BOTTOM -> bottomItemsProvider()
                    ToolbarZone.MENU -> menuItemsProvider()
                  }
                val idx = editState.computeInsertionIndex(destZone, destList)
                latestOnDrop(destZone, idx)
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              }
              editState.clearDrag()
            },
            onDragCancel = { editState.clearDrag() },
          )
        }
        .clickable(onClick = onTap)
        .testTag(tag),
    shape = RoundedCornerShape(16.dp),
    color = Color.Transparent,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      VeyraIconSquircle(
        icon = icon,
        tint = MaterialTheme.colorScheme.primary,
        size = 34.dp,
        iconSize = 18.dp,
        cornerRadius = 11.dp,
      )
      Text(
        text = item.shortLabel,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
      )
      Text(
        text = badge.ifBlank { "Disponible" },
        style = MaterialTheme.typography.labelSmall,
        color =
          if (badge.isNotBlank()) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun MenuEditorRow(
  item: BrowserShortcutId,
  index: Int,
  totalCount: Int,
  editState: BrowserEditModeState,
  topItemsProvider: () -> List<BrowserShortcutId>,
  bottomItemsProvider: () -> List<BrowserShortcutId>,
  onMoveToBar: (ToolbarZone, Int?) -> Unit,
  onRemoveItem: () -> Unit,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  haptics: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
  val key = remember(item) { editState.keyFor(ToolbarZone.MENU, item) }
  val isSelected = editState.selectedKey == key
  val isArmedDelete = editState.armedDeleteKey == key
  val rowTopLeftRef = remember { OffsetRef() }
  val icon = remember(item) { item.iconVector() }
  val lowerName = remember(item) { item.name.lowercase() }
  val latestOnMoveToBar by rememberUpdatedState(onMoveToBar)

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .onGloballyPositioned { rowTopLeftRef.value = it.boundsInRoot().topLeft },
  ) {
    Surface(
      modifier =
        Modifier.fillMaxWidth()
          .veyraMinimalSurface(
            cornerRadius = 16.dp,
            focusedAccent =
              if (isArmedDelete) MaterialTheme.colorScheme.error
              else MaterialTheme.colorScheme.primary,
            isFocused = isSelected || isArmedDelete,
          )
          .pointerInput(item) {
            detectDragGesturesAfterLongPress(
              onDragStart = { localOffset ->
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                editState.clearSelection()
                editState.startDrag(
                  item = item,
                  sourceZone = ToolbarZone.MENU,
                  startRootPosition = rowTopLeftRef.value + localOffset,
                  topItems = topItemsProvider(),
                  bottomItems = bottomItemsProvider(),
                )
              },
              onDrag = { change, dragAmount ->
                change.consume()
                editState.updateDragBy(
                  dragAmount = dragAmount,
                  topItems = topItemsProvider(),
                  bottomItems = bottomItemsProvider(),
                )
              },
              onDragEnd = {
                val destZone = editState.currentHoveredZone()
                if (destZone == ToolbarZone.TOP || destZone == ToolbarZone.BOTTOM) {
                  val destList =
                    if (destZone == ToolbarZone.TOP) topItemsProvider()
                    else bottomItemsProvider()
                  val idx = editState.computeInsertionIndex(destZone, destList)
                  latestOnMoveToBar(destZone, idx)
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                editState.clearDrag()
              },
              onDragCancel = { editState.clearDrag() },
            )
          }
          .clickable {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            editState.onItemTapped(ToolbarZone.MENU, item)
          }
          .testTag("editable_menu_item_$lowerName"),
      shape = RoundedCornerShape(16.dp),
      color = Color.Transparent,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.DragHandle,
          contentDescription = "Reordenar o arrastrar a una barra",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = item.label,
          style = MaterialTheme.typography.bodyMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        if (item.isEssentialInMenu) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
          ) {
            Text(
              text = "Esencial",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        }
        IconButton(
          onClick = onMoveUp,
          enabled = index > 0,
          modifier = Modifier.testTag("menu_move_up_$lowerName"),
        ) {
          Icon(
            imageVector = Icons.Rounded.ArrowUpward,
            contentDescription = "Subir en el menú",
            modifier = Modifier.size(18.dp),
          )
        }
        IconButton(
          onClick = onMoveDown,
          enabled = index < totalCount - 1,
          modifier = Modifier.testTag("menu_move_down_$lowerName"),
        ) {
          Icon(
            imageVector = Icons.Rounded.ArrowDownward,
            contentDescription = "Bajar en el menú",
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }

    if (isArmedDelete && !item.isEssentialInMenu) {
      Surface(
        onClick = {
          editState.clearSelection()
          onRemoveItem()
        },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.error,
        contentColor = Color.White,
        shadowElevation = 4.dp,
        modifier =
          Modifier.align(Alignment.TopEnd)
            .padding(2.dp)
            .size(24.dp)
            .testTag("delete_badge_menu_$lowerName"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(Icons.Rounded.Close, contentDescription = "Quitar del menú", modifier = Modifier.size(14.dp))
        }
      }
    }
  }
}

@Composable
private fun MenuAddShortcutRow(
  shortcut: BrowserShortcutId,
  onAdd: () -> Unit,
) {
  val icon = remember(shortcut) { shortcut.iconVector() }
  val tag = remember(shortcut) { "menu_add_item_${shortcut.name.lowercase()}" }
  Surface(
    onClick = onAdd,
    shape = RoundedCornerShape(16.dp),
    color = Color.Transparent,
    modifier =
      Modifier.fillMaxWidth()
        .veyraMinimalSurface(cornerRadius = 16.dp)
        .testTag(tag),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 48.dp)
          .padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text = shortcut.label,
        style = MaterialTheme.typography.bodyMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Icon(
        imageVector = Icons.Rounded.Add,
        contentDescription = "Agregar ${shortcut.label} al menú",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
    }
  }
}

/**
 * Isolated drag preview pill that reads [BrowserEditModeState.activeDrag] in its own narrow scope
 * and updates translation inside the layout phase so dragging never recomposes [BrowserScreen].
 */
@Composable
fun FloatingDragGhost(editState: BrowserEditModeState) {
  val drag = editState.activeDrag ?: return
  val icon = remember(drag.item) { drag.item.iconVector() }
  Box(modifier = Modifier.fillMaxSize()) {
    Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
      shadowElevation = 10.dp,
      modifier =
        Modifier.offset {
          val pos = editState.activeDrag?.pointerRootPosition ?: drag.pointerRootPosition
          IntOffset(
            x = (pos.x - 42f).roundToInt(),
            y = (pos.y - 42f).roundToInt(),
          )
        },
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = drag.item.shortLabel,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

/** Floating drag preview pill that tracks the user's finger during WYSIWYG editing. */
@Composable
fun FloatingDragGhost(drag: ActiveToolbarDrag?) {
  if (drag == null) return
  val icon = remember(drag.item) { drag.item.iconVector() }
  Box(modifier = Modifier.fillMaxSize()) {
    Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
      shadowElevation = 10.dp,
      modifier =
        Modifier.offset {
          IntOffset(
            x = (drag.pointerRootPosition.x - 42f).roundToInt(),
            y = (drag.pointerRootPosition.y - 42f).roundToInt(),
          )
        },
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = drag.item.shortLabel,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

/**
 * Interactive 3-step visual mini-tutorial shown automatically the very first time the user taps
 * the Edit Pencil inside the three-dots menu (or anytime via the ? button).
 */
@Composable
fun ToolbarEditVisualTutorialOverlay(
  visible: Boolean,
  onDismiss: () -> Unit,
) {
  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.94f),
    exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.96f),
  ) {
    var step by remember { mutableIntStateOf(0) }
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(Color.Black.copy(alpha = 0.56f))
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = {},
          )
          .padding(24.dp)
          .testTag("toolbar_edit_tutorial_overlay"),
      contentAlignment = Alignment.Center,
    ) {
      Surface(
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 380.dp)
            .veyraMinimalSurface(cornerRadius = 24.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 12.dp,
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(22.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Text(
            text = "Cómo personalizar Veyra",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )

          // Visual animated card diagram per step
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            AnimatedContent(
              targetState = step,
              transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
              label = "tutorial_step_visual",
            ) { currentStep ->
              Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                when (currentStep) {
                  0 -> {
                    Row(
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      VeyraIconSquircle(
                        icon = Icons.Outlined.Home,
                        tint = MaterialTheme.colorScheme.primary,
                        size = 40.dp,
                        iconSize = 20.dp,
                      )
                      Icon(
                        imageVector = Icons.Rounded.OpenWith,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                      )
                      Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                      ) {
                        Row(
                          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                          Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                          Text("Buscador", style = MaterialTheme.typography.labelMedium)
                        }
                      }
                    }
                    Text(
                      text = "1. Mueve todo libremente",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                      text = "Arrastra cualquier icono o la barra buscadora entre la barra superior y la inferior. El diseño se adapta automáticamente.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      textAlign = TextAlign.Center,
                    )
                  }
                  1 -> {
                    Box(contentAlignment = Alignment.TopEnd) {
                      Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error),
                        modifier = Modifier.padding(6.dp).size(48.dp),
                      ) {
                        Box(contentAlignment = Alignment.Center) {
                          Icon(Icons.Outlined.TouchApp, contentDescription = null, modifier = Modifier.size(22.dp))
                        }
                      }
                      Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.error,
                        contentColor = Color.White,
                        modifier = Modifier.size(20.dp),
                      ) {
                        Box(contentAlignment = Alignment.Center) {
                          Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(12.dp))
                        }
                      }
                    }
                    Text(
                      text = "2. Toca 2 veces para quitar (✕)",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                      text = "Presiona una vez para seleccionar un icono y presiona una segunda vez para mostrar la ✕ encima y eliminarlo. (El buscador y el menú ⋮ son obligatorios).",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      textAlign = TextAlign.Center,
                    )
                  }
                  else -> {
                    Row(
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      VeyraIconSquircle(icon = Icons.Rounded.Add, tint = MaterialTheme.colorScheme.primary, size = 38.dp, iconSize = 19.dp)
                      VeyraIconSquircle(icon = Icons.Rounded.Tune, tint = MaterialTheme.colorScheme.secondary, size = 38.dp, iconSize = 19.dp)
                      VeyraIconSquircle(icon = Icons.Rounded.RestartAlt, tint = MaterialTheme.colorScheme.tertiary, size = 38.dp, iconSize = 19.dp)
                    }
                    Text(
                      text = "3. Accesos extras y menú (⋮)",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                      text = "Elige entre decenas de accesos directos para tus barras o reordena los del menú (⋮). Usa 'Fábrica' cuando quieras volver al diseño original.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      textAlign = TextAlign.Center,
                    )
                  }
                }
              }
            }
          }

          // Step indicator dots
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { idx ->
              Box(
                modifier =
                  Modifier.size(width = if (idx == step) 20.dp else 7.dp, height = 7.dp)
                    .clip(CircleShape)
                    .background(
                      if (idx == step) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.outlineVariant,
                    ),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (step > 0) {
              OutlinedButton(
                onClick = { step -= 1 },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
              ) { Text("Anterior") }
            } else {
              TextButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("edit_tutorial_skip_button"),
              ) { Text("Saltar") }
            }
            Button(
              onClick = {
                if (step < 2) step += 1 else onDismiss()
              },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("edit_tutorial_next_button"),
            ) {
              Text(if (step < 2) "Siguiente" else "Empezar")
            }
          }
        }
      }
    }
  }
}
