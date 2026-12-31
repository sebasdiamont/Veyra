package com.sebasdiamont.veyra.feature.home

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sebasdiamont.veyra.core.designsystem.component.VeyraDomainBadge
import com.sebasdiamont.veyra.core.designsystem.component.veyraMinimalSurface
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme
import com.sebasdiamont.veyra.core.engine.BrowserTabId
import com.sebasdiamont.veyra.core.engine.BrowserTabState
import com.sebasdiamont.veyra.core.engine.TabGroup
import com.sebasdiamont.veyra.core.engine.TabGroupColor
import com.sebasdiamont.veyra.core.engine.TabGroupId
import kotlin.math.abs

private enum class TabSwitcherSegment {
  NORMAL,
  GROUPS,
  PRIVATE,
}

/**
 * Full-screen Chrome-inspired tab switcher featuring a 2-column portrait card grid, real page
 * thumbnails keyed to [thumbnailsVersion], live tab search, normal/groups/private switcher, and
 * clean card headers.
 */
@Composable
fun BrowserTabsOverviewSheet(
  tabs: List<BrowserTabState>,
  activeTabId: BrowserTabId?,
  groups: List<TabGroup>,
  canRestoreClosedTab: Boolean,
  thumbnailsVersion: Long = 0L,
  gridColumns: Int = 2,
  showSearchBar: Boolean = true,
  controlsAtBottom: Boolean = false,
  ultraOptimizationEnabled: Boolean = false,
  onUpdateTabViewPrefs: (columns: Int?, showSearch: Boolean?, controlsBottom: Boolean?) -> Unit = { _, _, _ -> },
  thumbnailProvider: (BrowserTabId) -> Bitmap?,
  onSelectTab: (BrowserTabId) -> Unit,
  onCloseTab: (BrowserTabId) -> Unit,
  onCloseOtherTabs: (BrowserTabId) -> Unit,
  onCloseAllTabs: () -> Unit,
  onCloseAllPrivateTabs: () -> Unit,
  onRestoreClosedTab: () -> Unit,
  onNewTab: (isPrivate: Boolean, groupId: TabGroupId?) -> Unit,
  onCreateGroup: (String, TabGroupColor) -> Unit,
  onDeleteGroup: (TabGroupId) -> Unit,
  onMoveTabToGroup: (BrowserTabId, TabGroupId?) -> Unit,
  onDismiss: () -> Unit,
  backHandlerEnabled: Boolean = true,
) {
  BackHandler(enabled = backHandlerEnabled, onBack = onDismiss)

  val isDark = VeyraTheme.extendedColors.isDark
  val initialSegment =
    if (tabs.firstOrNull { it.id == activeTabId }?.isPrivate == true) TabSwitcherSegment.PRIVATE
    else TabSwitcherSegment.NORMAL

  var segment by remember { mutableStateOf(initialSegment) }
  var selectedGroupFilter by remember { mutableStateOf<TabGroupId?>(null) }
  var searchQuery by remember { mutableStateOf("") }
  var compactListMode by remember { mutableStateOf(false) }
  var showOverflowMenu by remember { mutableStateOf(false) }
  var showCreateGroupDialog by remember { mutableStateOf(false) }

  val normalCount = remember(tabs) { tabs.count { !it.isPrivate } }
  val privateCount = remember(tabs) { tabs.count { it.isPrivate } }
  val groupsById = remember(groups) { groups.associateBy { it.id } }
  val isPrivateView = segment == TabSwitcherSegment.PRIVATE

  val filteredTabs =
    remember(tabs, segment, selectedGroupFilter, searchQuery) {
      val needle = searchQuery.trim().lowercase()
      tabs.filter { tab ->
        val matchesSegment =
          when (segment) {
            TabSwitcherSegment.NORMAL -> !tab.isPrivate
            TabSwitcherSegment.GROUPS ->
              !tab.isPrivate &&
                (selectedGroupFilter == null || tab.groupId == selectedGroupFilter)
            TabSwitcherSegment.PRIVATE -> tab.isPrivate
          }
        if (!matchesSegment) return@filter false
        if (needle.isEmpty()) return@filter true
        tab.title.lowercase().contains(needle) ||
          tab.domain.lowercase().contains(needle) ||
          tab.url.lowercase().contains(needle)
      }
    }

  val screenBg =
    when {
      isPrivateView -> Color(0xFF14101D)
      isDark -> Color(0xFF121018)
      else -> MaterialTheme.colorScheme.background
    }
  val chromeControlBg =
    when {
      isPrivateView -> Color(0xFF261E36)
      isDark -> Color(0xFF231F2E)
      else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
  val controlContent =
    if (isPrivateView || isDark) Color(0xFFEDE8F5) else MaterialTheme.colorScheme.onSurface
  val mutedContent =
    if (isPrivateView || isDark) Color(0xFFB4AAC6) else MaterialTheme.colorScheme.onSurfaceVariant

  val tabsHeaderControls: @Composable () -> Unit = {
    // Chrome-style header bar: [ + ]    [ (count) | (grid) | (incognito) ]    [ ⋮ ]
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // Left rounded-square "+" button
      Surface(
        onClick = {
          val targetGroup = if (segment == TabSwitcherSegment.GROUPS) selectedGroupFilter else null
          onNewTab(isPrivateView, targetGroup)
        },
        shape = RoundedCornerShape(14.dp),
        color = if (isPrivateView) Color(0xFFCEBBFF) else MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(48.dp).testTag("tabs_overview_new_button"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = if (isPrivateView) "Nueva pestaña privada" else "Nueva pestaña",
            tint =
              if (isPrivateView) Color(0xFF22133F)
              else MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(24.dp),
          )
        }
      }

      // Minimalist pill switcher
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        modifier =
          Modifier.veyraMinimalSurface(
            cornerRadius = 20.dp,
            containerColor = if (isPrivateView) Color(0xFF261E36) else Color.Unspecified,
          ),
      ) {
        Row(
          modifier = Modifier.padding(4.dp),
          horizontalArrangement = Arrangement.spacedBy(2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ChromeSwitcherSegmentButton(
            selected = segment == TabSwitcherSegment.NORMAL,
            selectedBg = if (isDark || isPrivateView) Color(0xFF39324A) else MaterialTheme.colorScheme.surface,
            onClick = { segment = TabSwitcherSegment.NORMAL },
            contentDescription = "Pestañas normales ($normalCount)",
            modifier = Modifier.testTag("tabs_segment_normal"),
          ) {
            Surface(
              modifier = Modifier.size(20.dp),
              shape = RoundedCornerShape(6.dp),
              color = Color.Transparent,
              border =
                BorderStroke(
                  width = 1.6.dp,
                  color = if (segment == TabSwitcherSegment.NORMAL) controlContent else mutedContent,
                ),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = normalCount.coerceAtMost(99).toString(),
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = if (segment == TabSwitcherSegment.NORMAL) controlContent else mutedContent,
                )
              }
            }
          }

          ChromeSwitcherSegmentButton(
            selected = segment == TabSwitcherSegment.GROUPS,
            selectedBg = if (isDark || isPrivateView) Color(0xFF39324A) else MaterialTheme.colorScheme.surface,
            onClick = { segment = TabSwitcherSegment.GROUPS },
            contentDescription = "Grupos de pestañas",
            modifier = Modifier.testTag("tabs_segment_groups"),
          ) {
            Icon(
              imageVector = Icons.Rounded.GridView,
              contentDescription = null,
              tint = if (segment == TabSwitcherSegment.GROUPS) controlContent else mutedContent,
              modifier = Modifier.size(20.dp),
            )
          }

          ChromeSwitcherSegmentButton(
            selected = segment == TabSwitcherSegment.PRIVATE,
            selectedBg = Color(0xFF47366E),
            onClick = { segment = TabSwitcherSegment.PRIVATE },
            contentDescription = "Pestañas privadas ($privateCount)",
            modifier = Modifier.testTag("tabs_segment_private"),
          ) {
            Icon(
              imageVector = Icons.Outlined.VisibilityOff,
              contentDescription = null,
              tint =
                if (segment == TabSwitcherSegment.PRIVATE) Color(0xFFE7DCFF) else mutedContent,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      // Right overflow menu
      Box {
        IconButton(
          onClick = { showOverflowMenu = true },
          modifier = Modifier.testTag("tabs_overflow_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.MoreVert,
            contentDescription = "Más opciones de pestañas",
            tint = controlContent,
          )
        }
        DropdownMenu(
          expanded = showOverflowMenu,
          onDismissRequest = { showOverflowMenu = false },
        ) {
          if (!isPrivateView && canRestoreClosedTab) {
            DropdownMenuItem(
              text = { Text("Restaurar pestaña cerrada") },
              leadingIcon = { Icon(Icons.Outlined.Restore, contentDescription = null) },
              onClick = {
                showOverflowMenu = false
                onRestoreClosedTab()
              },
              modifier = Modifier.testTag("restore_closed_tab_button"),
            )
          }
          if (!isPrivateView) {
            DropdownMenuItem(
              text = { Text("Nuevo grupo de pestañas") },
              leadingIcon = { Icon(Icons.Outlined.FolderOpen, contentDescription = null) },
              onClick = {
                showOverflowMenu = false
                showCreateGroupDialog = true
              },
              modifier = Modifier.testTag("create_tab_group_button"),
            )
          }
          DropdownMenuItem(
            text = {
              Text(
                when {
                  compactListMode -> "Cuadrícula (2 columnas)"
                  gridColumns == 2 -> "Cuadrícula (3 columnas)"
                  else -> "Lista compacta"
                }
              )
            },
            leadingIcon = { Icon(Icons.Rounded.GridView, contentDescription = null) },
            onClick = {
              showOverflowMenu = false
              when {
                compactListMode -> {
                  compactListMode = false
                  onUpdateTabViewPrefs(2, null, null)
                }
                gridColumns == 2 -> {
                  compactListMode = false
                  onUpdateTabViewPrefs(3, null, null)
                }
                else -> {
                  compactListMode = true
                  onUpdateTabViewPrefs(2, null, null)
                }
              }
            },
          )
          DropdownMenuItem(
            text = { Text(if (controlsAtBottom) "Controles arriba" else "Controles abajo") },
            onClick = {
              showOverflowMenu = false
              onUpdateTabViewPrefs(null, null, !controlsAtBottom)
            },
          )
          DropdownMenuItem(
            text = { Text(if (showSearchBar) "Ocultar buscador" else "Mostrar buscador") },
            onClick = {
              showOverflowMenu = false
              onUpdateTabViewPrefs(null, !showSearchBar, null)
            },
          )
          HorizontalDivider()
          DropdownMenuItem(
            text = {
              Text(if (isPrivateView) "Cerrar todas las privadas" else "Cerrar todas las pestañas")
            },
            leadingIcon = { Icon(Icons.Outlined.DeleteSweep, contentDescription = null) },
            onClick = {
              showOverflowMenu = false
              if (isPrivateView) onCloseAllPrivateTabs() else onCloseAllTabs()
            },
            modifier = Modifier.testTag("close_all_tabs_button"),
          )
        }
      }
    }
  }

  Surface(
    modifier = Modifier.fillMaxSize().testTag("tabs_overview_sheet"),
    color = screenBg,
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .statusBarsPadding()
          .navigationBarsPadding(),
    ) {
      if (!controlsAtBottom) {
        tabsHeaderControls()
      }

      if (showSearchBar) {
        // Minimalist pill search bar + Grid/List layout toggle
        Surface(
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 14.dp)
              .padding(top = if (controlsAtBottom) 10.dp else 0.dp, bottom = 10.dp)
              .heightIn(min = 50.dp)
              .veyraMinimalSurface(
                cornerRadius = 25.dp,
                containerColor = if (isPrivateView) Color(0xFF261E36) else Color.Unspecified,
              ),
          shape = CircleShape,
          color = Color.Transparent,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Search,
              contentDescription = null,
              tint = mutedContent,
              modifier = Modifier.size(20.dp),
            )
            Box(modifier = Modifier.weight(1f).padding(vertical = 13.dp)) {
              if (searchQuery.isEmpty()) {
                Text(
                  text = if (isPrivateView) "Buscar pestañas privadas" else "Buscar tus pestañas",
                  style = MaterialTheme.typography.bodyLarge,
                  color = mutedContent,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              BasicTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = controlContent),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth().testTag("tabs_search_input"),
              )
            }
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { searchQuery = "" }) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "Limpiar búsqueda",
                  tint = mutedContent,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
            IconButton(
              onClick = { compactListMode = !compactListMode },
              modifier = Modifier.testTag("tabs_layout_toggle_button"),
            ) {
              Icon(
                imageVector = if (compactListMode) Icons.Rounded.GridView else Icons.Rounded.ViewAgenda,
                contentDescription = if (compactListMode) "Ver en cuadrícula" else "Ver en lista compacta",
                tint = mutedContent,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }

      // Group filter row shown cleanly only in Groups view
      if (segment == TabSwitcherSegment.GROUPS) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 14.dp)
              .padding(bottom = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          FilterChip(
            selected = selectedGroupFilter == null,
            onClick = { selectedGroupFilter = null },
            label = { Text("Todas") },
            modifier = Modifier.heightIn(min = 48.dp),
          )
          groups.forEach { group ->
            val groupColor = group.color.toComposeColor()
            FilterChip(
              selected = selectedGroupFilter == group.id,
              onClick = {
                selectedGroupFilter = if (selectedGroupFilter == group.id) null else group.id
              },
              leadingIcon = {
                Box(modifier = Modifier.size(10.dp).background(groupColor, CircleShape))
              },
              label = { Text(group.name) },
              trailingIcon = {
                Icon(
                  Icons.Rounded.Close,
                  contentDescription = "Eliminar grupo ${group.name}",
                  modifier =
                    Modifier.minimumInteractiveComponentSize()
                      .size(16.dp)
                      .clickable {
                        if (selectedGroupFilter == group.id) selectedGroupFilter = null
                        onDeleteGroup(group.id)
                      },
                )
              },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
          FilterChip(
            selected = false,
            onClick = { showCreateGroupDialog = true },
            leadingIcon = {
              Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            label = { Text("+ Grupo") },
            modifier = Modifier.heightIn(min = 48.dp),
          )
        }
      }

      // Main 2-column vertical grid of tall portrait tab cards
      if (filteredTabs.isEmpty()) {
        Box(
          modifier = Modifier.weight(1f).fillMaxWidth().padding(32.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector =
                if (isPrivateView) Icons.Outlined.VisibilityOff else Icons.Rounded.GridView,
              contentDescription = null,
              tint = mutedContent.copy(alpha = 0.65f),
              modifier = Modifier.size(44.dp),
            )
            Text(
              text =
                when {
                  searchQuery.isNotBlank() -> "No hay pestañas que coincidan"
                  isPrivateView -> "Sin pestañas privadas abiertas"
                  else -> "No hay pestañas abiertas"
                },
              style = MaterialTheme.typography.titleMedium,
              color = controlContent,
            )
            if (searchQuery.isBlank()) {
              FilledTonalButton(
                onClick = {
                  val targetGroup = if (segment == TabSwitcherSegment.GROUPS) selectedGroupFilter else null
                  onNewTab(isPrivateView, targetGroup)
                },
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isPrivateView) "Nueva privada" else "Nueva pestaña")
              }
            }
          }
        }
      } else if (compactListMode) {
        // Arc / Safari-inspired compact stack list for scanning 10+ tabs quickly
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 20.dp),
        ) {
          items(items = filteredTabs, key = { it.id.value }, contentType = { "tab_row" }) { tab ->
            CompactTabListRow(
              tab = tab,
              isActive = tab.id == activeTabId,
              isDark = isDark || isPrivateView,
              groupColor = tab.groupId?.let { groupsById[it]?.color?.toComposeColor() },
              onSelect = { onSelectTab(tab.id) },
              onClose = { onCloseTab(tab.id) },
            )
          }
        }
      } else {
        LazyVerticalGrid(
          columns = GridCells.Fixed(gridColumns.coerceIn(2, 3)),
          modifier = Modifier.weight(1f).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 20.dp),
        ) {
          items(
            items = filteredTabs,
            key = { it.id.value },
            contentType = { "tab_card" },
          ) { tab ->
            ChromeTabCard(
              tab = tab,
              isActive = tab.id == activeTabId,
              isDark = isDark || isPrivateView,
              groups = groups,
              groupColor = tab.groupId?.let { groupsById[it]?.color?.toComposeColor() },
              thumbnail =
                if (ultraOptimizationEnabled) null
                else remember(tab.id, thumbnailsVersion) { thumbnailProvider(tab.id) },
              ultraOptimizationEnabled = ultraOptimizationEnabled,
              onSelect = { onSelectTab(tab.id) },
              onClose = { onCloseTab(tab.id) },
              onCloseOthers = { onCloseOtherTabs(tab.id) },
              onMoveToGroup = { gid -> onMoveTabToGroup(tab.id, gid) },
            )
          }
        }
      }

      if (controlsAtBottom) {
        tabsHeaderControls()
      }
    }
  }

  if (showCreateGroupDialog) {
    CreateTabGroupDialog(
      onCreate = { name, color ->
        onCreateGroup(name, color)
        showCreateGroupDialog = false
      },
      onDismiss = { showCreateGroupDialog = false },
    )
  }
}

@Composable
private fun ChromeSwitcherSegmentButton(
  selected: Boolean,
  selectedBg: Color,
  onClick: () -> Unit,
  contentDescription: String,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    color = if (selected) selectedBg else Color.Transparent,
    modifier = modifier.heightIn(min = 42.dp).width(52.dp),
  ) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
      content()
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChromeTabCard(
  tab: BrowserTabState,
  isActive: Boolean,
  isDark: Boolean,
  groups: List<TabGroup>,
  groupColor: Color?,
  thumbnail: Bitmap?,
  ultraOptimizationEnabled: Boolean = false,
  onSelect: () -> Unit,
  onClose: () -> Unit,
  onCloseOthers: () -> Unit,
  onMoveToGroup: (TabGroupId?) -> Unit,
) {
  var showLongPressMenu by remember { mutableStateOf(false) }

  // Active card uses soft Veyra purple frame just like Chrome's highlighted active tab card
  val frameColor =
    when {
      isActive && tab.isPrivate -> Color(0xFFCEBBFF)
      isActive && isDark -> Color(0xFFD5C5FF)
      isActive -> MaterialTheme.colorScheme.primary
      tab.isPrivate -> Color(0xFF281F38)
      isDark -> Color(0xFF24202F)
      else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
  val headerContentColor =
    when {
      isActive && (isDark || tab.isPrivate) -> Color(0xFF1E1336)
      isActive -> MaterialTheme.colorScheme.onPrimary
      isDark || tab.isPrivate -> Color(0xFFECE6F5)
      else -> MaterialTheme.colorScheme.onSurface
    }
  val domain = tab.domain
  val displayTitle =
    tab.title.trim().ifBlank {
      domain.ifBlank { if (tab.isPrivate) "Pestaña privada" else "Nueva pestaña" }
    }
  val badgeTint = remember(domain, tab.isPrivate) {
    if (tab.isPrivate) Color(0xFF8C6FE8) else tabAccentColor(domain)
  }

  val scale by
    if (ultraOptimizationEnabled) {
      remember { mutableStateOf(1f) }
    } else {
      animateFloatAsState(
        targetValue = if (isActive) 1.0f else 0.975f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "tab_card_scale",
      )
    }

  Box(modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
    Surface(
      modifier =
        Modifier.fillMaxWidth()
          .aspectRatio(0.76f)
          .clip(RoundedCornerShape(22.dp))
          .combinedClickable(
            onClick = onSelect,
            onLongClick = { showLongPressMenu = true },
          )
          .testTag("tab_card_${tab.id.value}"),
      shape = RoundedCornerShape(22.dp),
      color = frameColor,
      shadowElevation = if (isActive) 4.dp else 0.dp,
      border =
        when {
          isActive -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary)
          groupColor != null -> BorderStroke(1.4.dp, groupColor.copy(alpha = 0.85f))
          else -> BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
        },
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Ultra-clean Chrome header: favicon/monogram + 1-line title + × close button
        Row(
          modifier = Modifier.fillMaxWidth().height(42.dp).padding(start = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier.size(18.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(badgeTint.copy(alpha = if (isActive) 0.28f else 0.22f)),
            contentAlignment = Alignment.Center,
          ) {
            if (tab.isPrivate) {
              Icon(
                imageVector = Icons.Outlined.VisibilityOff,
                contentDescription = null,
                tint = headerContentColor,
                modifier = Modifier.size(12.dp),
              )
            } else {
              val initial = (domain.firstOrNull() ?: displayTitle.firstOrNull() ?: 'V').uppercaseChar()
              Text(
                text = initial.toString(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (isActive) headerContentColor else badgeTint,
              )
            }
          }
          Spacer(Modifier.width(7.dp))
          Text(
            text = displayTitle,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = headerContentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = onClose,
            modifier = Modifier.testTag("close_tab_card_${tab.id.value}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Cerrar pestaña",
              tint = headerContentColor.copy(alpha = 0.88f),
              modifier = Modifier.size(18.dp),
            )
          }
        }

        // Tall rounded preview viewport
        Box(
          modifier =
            Modifier.weight(1f)
              .fillMaxWidth()
              .padding(start = 4.dp, end = 4.dp, bottom = 4.dp)
              .clip(RoundedCornerShape(16.dp))
              .background(if (tab.isPrivate) Color(0xFF1A1426) else Color(0xFF1B1922)),
          contentAlignment = Alignment.Center,
        ) {
          if (thumbnail != null && !thumbnail.isRecycled) {
            Image(
              bitmap = thumbnail.asImageBitmap(),
              contentDescription = displayTitle,
              contentScale = ContentScale.Crop,
              alignment = Alignment.TopCenter,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            // Styled domain preview fallback — never an empty blank box
            Box(
              modifier =
                Modifier.fillMaxSize()
                  .background(
                    Brush.verticalGradient(
                      colors =
                        if (isDark || tab.isPrivate) {
                          listOf(badgeTint.copy(alpha = 0.24f), Color(0xFF191522))
                        } else {
                          listOf(badgeTint.copy(alpha = 0.16f), MaterialTheme.colorScheme.surface)
                        }
                    )
                  ),
              contentAlignment = Alignment.Center,
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(14.dp),
              ) {
                Surface(
                  modifier = Modifier.size(48.dp),
                  shape = RoundedCornerShape(14.dp),
                  color = badgeTint.copy(alpha = 0.22f),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    if (tab.isLoading) {
                      CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = badgeTint,
                        modifier = Modifier.size(22.dp),
                      )
                    } else if (tab.isPrivate) {
                      Icon(
                        imageVector = Icons.Outlined.VisibilityOff,
                        contentDescription = null,
                        tint = Color(0xFFD5C5FF),
                        modifier = Modifier.size(24.dp),
                      )
                    } else {
                      val ch = (domain.firstOrNull() ?: displayTitle.firstOrNull() ?: 'V').uppercaseChar()
                      Text(
                        text = ch.toString(),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = badgeTint,
                      )
                    }
                  }
                }
                Text(
                  text = domain.ifBlank { if (tab.isPrivate) "Privado" else "Veyra" },
                  style = MaterialTheme.typography.labelMedium,
                  color = if (isDark || tab.isPrivate) Color(0xFFDAD2E8) else MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }

    // Long-press context menu keeping card headers ultra clean
    DropdownMenu(
      expanded = showLongPressMenu,
      onDismissRequest = { showLongPressMenu = false },
    ) {
      DropdownMenuItem(
        text = { Text("Cerrar pestaña") },
        onClick = {
          showLongPressMenu = false
          onClose()
        },
      )
      DropdownMenuItem(
        text = { Text("Cerrar otras pestañas") },
        onClick = {
          showLongPressMenu = false
          onCloseOthers()
        },
      )
      if (!tab.isPrivate && groups.isNotEmpty()) {
        HorizontalDivider()
        groups.forEach { g ->
          DropdownMenuItem(
            text = { Text("Mover a: ${g.name}") },
            onClick = {
              showLongPressMenu = false
              onMoveToGroup(g.id)
            },
          )
        }
        if (tab.groupId != null) {
          DropdownMenuItem(
            text = { Text("Quitar de grupo") },
            onClick = {
              showLongPressMenu = false
              onMoveToGroup(null)
            },
          )
        }
      }
    }
  }
}

@Composable
private fun CreateTabGroupDialog(
  onCreate: (String, TabGroupColor) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var selectedColor by remember { mutableStateOf(TabGroupColor.PURPLE) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Nuevo grupo de pestañas") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Nombre del grupo") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          TabGroupColor.entries.forEach { color ->
            FilterChip(
              selected = selectedColor == color,
              onClick = { selectedColor = color },
              leadingIcon = {
                Box(modifier = Modifier.size(10.dp).background(color.toComposeColor(), CircleShape))
              },
              label = { Text(color.label) },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onCreate(name.ifBlank { "Grupo" }, selectedColor) },
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Crear")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Cancelar")
      }
    },
  )
}

@Composable
private fun CompactTabListRow(
  tab: BrowserTabState,
  isActive: Boolean,
  isDark: Boolean,
  groupColor: Color?,
  onSelect: () -> Unit,
  onClose: () -> Unit,
) {
  val domain = tab.domain
  val title =
    tab.title.trim().ifBlank {
      domain.ifBlank { if (tab.isPrivate) "Pestaña privada" else "Nueva pestaña" }
    }
  val accent = remember(domain, tab.isPrivate) {
    if (tab.isPrivate) Color(0xFF8C6FE8) else tabAccentColor(domain)
  }

  Surface(
    onClick = onSelect,
    modifier =
      Modifier.fillMaxWidth()
        .veyraMinimalSurface(
          cornerRadius = 18.dp,
          containerColor = if (tab.isPrivate) Color(0xFF281F38) else Color.Unspecified,
          focusedAccent = if (isActive) (groupColor ?: MaterialTheme.colorScheme.primary) else Color.Unspecified,
          isFocused = isActive,
        )
        .testTag("tab_row_${tab.id.value}"),
    shape = RoundedCornerShape(18.dp),
    color = Color.Transparent,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (tab.isPrivate) {
        Surface(
          modifier = Modifier.size(38.dp),
          shape = RoundedCornerShape(12.dp),
          color = Color(0xFF3E2F63),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.VisibilityOff, contentDescription = null, tint = Color(0xFFE7DCFF), modifier = Modifier.size(18.dp))
          }
        }
      } else {
        VeyraDomainBadge(label = domain.ifBlank { title }, accentColor = accent, size = 38.dp, cornerRadius = 12.dp)
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
          color = if (isDark) Color(0xFFF3EEFF) else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = domain.ifBlank { if (tab.isPrivate) "Privado" else "Veyra" },
          style = MaterialTheme.typography.labelSmall,
          color = if (isDark) Color(0xFFB4AAC6) else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (tab.isLoading) {
        CircularProgressIndicator(strokeWidth = 2.dp, color = accent, modifier = Modifier.size(16.dp))
      }
      IconButton(onClick = onClose, modifier = Modifier.testTag("close_tab_row_${tab.id.value}")) {
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = "Cerrar pestaña",
          tint = if (isDark) Color(0xFFDAD2E8) else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

private fun tabAccentColor(domain: String): Color {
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

private fun TabGroupColor.toComposeColor(): Color =
  when (this) {
    TabGroupColor.PURPLE -> Color(0xFF9C7CFF)
    TabGroupColor.INDIGO -> Color(0xFF6B85FF)
    TabGroupColor.TEAL -> Color(0xFF33B8AC)
    TabGroupColor.ROSE -> Color(0xFFEB6B96)
    TabGroupColor.AMBER -> Color(0xFFF0A948)
    TabGroupColor.SLATE -> Color(0xFF8C96AD)
  }
