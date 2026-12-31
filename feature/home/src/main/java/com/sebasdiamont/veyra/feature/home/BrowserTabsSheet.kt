package com.sebasdiamont.veyra.feature.home

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sebasdiamont.veyra.core.engine.BrowserTabId
import com.sebasdiamont.veyra.core.engine.BrowserTabState
import com.sebasdiamont.veyra.core.engine.TabGroup
import com.sebasdiamont.veyra.core.engine.TabGroupColor
import com.sebasdiamont.veyra.core.engine.TabGroupId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserTabsOverviewSheet(
  tabs: List<BrowserTabState>,
  activeTabId: BrowserTabId?,
  groups: List<TabGroup>,
  canRestoreClosedTab: Boolean,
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
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var showPrivate by remember { mutableStateOf(tabs.firstOrNull { it.id == activeTabId }?.isPrivate == true) }
  var selectedGroupFilter by remember { mutableStateOf<TabGroupId?>(null) }
  var showCreateGroupDialog by remember { mutableStateOf(false) }

  val filteredTabs =
    remember(tabs, showPrivate, selectedGroupFilter) {
      tabs.filter { tab ->
        tab.isPrivate == showPrivate &&
          (showPrivate || selectedGroupFilter == null || tab.groupId == selectedGroupFilter)
      }
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier.testTag("tabs_overview_sheet"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = if (showPrivate) "Pestañas privadas" else "Pestañas abiertas",
          style = MaterialTheme.typography.titleLarge,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          if (!showPrivate && canRestoreClosedTab) {
            IconButton(
              onClick = onRestoreClosedTab,
              modifier = Modifier.testTag("restore_closed_tab_button"),
            ) {
              Icon(Icons.Outlined.Restore, contentDescription = "Restaurar última pestaña cerrada")
            }
          }
          IconButton(
            onClick = { if (showPrivate) onCloseAllPrivateTabs() else onCloseAllTabs() },
            modifier = Modifier.testTag("close_all_tabs_button"),
          ) {
            Icon(Icons.Outlined.DeleteSweep, contentDescription = "Cerrar todas las pestañas")
          }
          FilledTonalButton(
            onClick = { onNewTab(showPrivate, if (showPrivate) null else selectedGroupFilter) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("tabs_overview_new_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(4.dp))
            Text(if (showPrivate) "Privada" else "Nueva")
          }
        }
      }

      // Normal / Private segmented switcher
      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        val normalCount = tabs.count { !it.isPrivate }
        val privateCount = tabs.count { it.isPrivate }
        SegmentedButton(
          selected = !showPrivate,
          onClick = { showPrivate = false },
          shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("Normales ($normalCount)")
        }
        SegmentedButton(
          selected = showPrivate,
          onClick = { showPrivate = true },
          shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
          icon = {
            Icon(Icons.Outlined.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
          },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("Privadas ($privateCount)")
        }
      }

      // Group filter row (normal tabs only)
      if (!showPrivate) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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
                Box(
                  modifier =
                    Modifier.size(10.dp).background(groupColor, RoundedCornerShape(5.dp))
                )
              },
              label = { Text(group.name) },
              trailingIcon = {
                Icon(
                  Icons.Rounded.Close,
                  contentDescription = "Eliminar grupo ${group.name}",
                  modifier = Modifier.size(16.dp).clickable {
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
            modifier = Modifier.heightIn(min = 48.dp).testTag("create_tab_group_button"),
          )
        }
      }

      if (filteredTabs.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text =
              if (showPrivate) "No hay pestañas privadas abiertas."
              else "No hay pestañas en esta vista.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 152.dp),
          modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          contentPadding = PaddingValues(vertical = 4.dp),
        ) {
          items(filteredTabs, key = { it.id.value }) { tab ->
            TabOverviewCard(
              tab = tab,
              isActive = tab.id == activeTabId,
              groups = groups,
              groupColor = groups.firstOrNull { it.id == tab.groupId }?.color?.toComposeColor(),
              thumbnail = remember(tab.id) { thumbnailProvider(tab.id) },
              onSelect = { onSelectTab(tab.id) },
              onClose = { onCloseTab(tab.id) },
              onCloseOthers = { onCloseOtherTabs(tab.id) },
              onMoveToGroup = { gid -> onMoveTabToGroup(tab.id, gid) },
            )
          }
        }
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
private fun TabOverviewCard(
  tab: BrowserTabState,
  isActive: Boolean,
  groups: List<TabGroup>,
  groupColor: Color?,
  thumbnail: Bitmap?,
  onSelect: () -> Unit,
  onClose: () -> Unit,
  onCloseOthers: () -> Unit,
  onMoveToGroup: (TabGroupId?) -> Unit,
) {
  var showMenu by remember { mutableStateOf(false) }
  val borderColor =
    when {
      isActive && tab.isPrivate -> Color(0xFF9C7CFF)
      isActive -> MaterialTheme.colorScheme.primary
      groupColor != null -> groupColor.copy(alpha = 0.7f)
      else -> MaterialTheme.colorScheme.outlineVariant
    }

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onSelect)
        .testTag("tab_card_${tab.id.value}"),
    shape = RoundedCornerShape(16.dp),
    color =
      if (tab.isPrivate) {
        Color(0xFF211B2E)
      } else {
        MaterialTheme.colorScheme.surfaceContainer
      },
    border = BorderStroke(if (isActive) 2.dp else 1.dp, borderColor),
  ) {
    Column {
      // Card header
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = if (tab.isPrivate) Icons.Outlined.VisibilityOff else Icons.Outlined.Public,
          contentDescription = null,
          tint = if (tab.isPrivate) Color(0xFFCBB6FF) else MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.size(6.dp))
        Text(
          text = tab.displayTitle.ifBlank { "Nueva pestaña" },
          style = MaterialTheme.typography.labelMedium,
          fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
          color = if (tab.isPrivate) Color.White else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Box {
          IconButton(onClick = { showMenu = true }) {
            Icon(
              Icons.Rounded.MoreVert,
              contentDescription = "Más opciones de pestaña",
              tint = if (tab.isPrivate) Color(0xFFCBB6FF) else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
          DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            DropdownMenuItem(
              text = { Text("Cerrar otras pestañas") },
              onClick = {
                showMenu = false
                onCloseOthers()
              },
            )
            if (!tab.isPrivate && groups.isNotEmpty()) {
              groups.forEach { g ->
                DropdownMenuItem(
                  text = { Text("Mover a: ${g.name}") },
                  onClick = {
                    showMenu = false
                    onMoveToGroup(g.id)
                  },
                )
              }
              if (tab.groupId != null) {
                DropdownMenuItem(
                  text = { Text("Quitar de grupo") },
                  onClick = {
                    showMenu = false
                    onMoveToGroup(null)
                  },
                )
              }
            }
          }
        }
        IconButton(onClick = onClose, modifier = Modifier.testTag("close_tab_card_${tab.id.value}")) {
          Icon(
            Icons.Rounded.Close,
            contentDescription = "Cerrar pestaña",
            tint = if (tab.isPrivate) Color(0xFFCBB6FF) else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      // Thumbnail area
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(92.dp)
            .padding(horizontal = 8.dp)
            .background(
              color =
                if (tab.isPrivate) Color(0xFF171222)
                else MaterialTheme.colorScheme.surfaceContainerLowest,
              shape = RoundedCornerShape(10.dp),
            ),
        contentAlignment = Alignment.Center,
      ) {
        if (thumbnail != null && !thumbnail.isRecycled) {
          Image(
            bitmap = thumbnail.asImageBitmap(),
            contentDescription = tab.displayTitle,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(92.dp),
          )
        } else {
          Text(
            text = tab.domain.ifBlank { "Veyra" },
            style = MaterialTheme.typography.bodySmall,
            color =
              if (tab.isPrivate) Color(0xFFB39EE8)
              else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      // Domain footer
      Text(
        text = tab.domain.ifBlank { tab.url.ifBlank { "about:blank" } },
        style = MaterialTheme.typography.labelSmall,
        color = if (tab.isPrivate) Color(0xFFB39EE8) else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      )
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
                Box(
                  modifier =
                    Modifier.size(10.dp).background(color.toComposeColor(), RoundedCornerShape(5.dp))
                )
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

private fun TabGroupColor.toComposeColor(): Color =
  when (this) {
    TabGroupColor.PURPLE -> Color(0xFF9C7CFF)
    TabGroupColor.INDIGO -> Color(0xFF6B85FF)
    TabGroupColor.TEAL -> Color(0xFF33B8AC)
    TabGroupColor.ROSE -> Color(0xFFEB6B96)
    TabGroupColor.AMBER -> Color(0xFFF0A948)
    TabGroupColor.SLATE -> Color(0xFF8C96AD)
  }
