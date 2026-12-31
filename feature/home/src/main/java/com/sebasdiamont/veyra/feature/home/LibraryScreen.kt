package com.sebasdiamont.veyra.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sebasdiamont.veyra.core.data.local.BookmarkEntity
import com.sebasdiamont.veyra.core.data.local.BookmarkFolderEntity
import com.sebasdiamont.veyra.core.data.local.HistoryEntryEntity
import com.sebasdiamont.veyra.core.data.local.ReadingListItemEntity
import com.sebasdiamont.veyra.core.designsystem.component.VeyraAmbientBackground
import com.sebasdiamont.veyra.core.designsystem.component.VeyraDomainBadge
import com.sebasdiamont.veyra.core.designsystem.component.VeyraIconSquircle
import com.sebasdiamont.veyra.core.designsystem.component.VeyraStatusPill
import com.sebasdiamont.veyra.core.designsystem.component.veyraGlassSurface
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme
import com.sebasdiamont.veyra.core.engine.UrlInputParser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun LibraryScreen(
  uiState: BrowserUiState,
  onNavigateBack: () -> Unit,
  onOpenBookmark: (BookmarkEntity) -> Unit,
  onDeleteBookmark: (Long) -> Unit,
  onUpdateBookmark: (id: Long, title: String, url: String, folder: String) -> Unit,
  onToggleBookmarkFavorite: (id: Long, isFavorite: Boolean) -> Unit,
  onCreateFolder: (name: String, parentFolderName: String?) -> Unit,
  onDeleteFolder: (Long) -> Unit,
  onOpenUrl: (String) -> Unit,
  onToggleReadingListRead: (ReadingListItemEntity) -> Unit,
  onDeleteReadingListItem: (Long) -> Unit,
  onDeleteHistoryEntry: (Long) -> Unit,
  onClearHistory: (ClearDataRange) -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedTabIndex by remember { mutableIntStateOf(0) }
  var searchQuery by remember { mutableStateOf("") }
  var showCreateFolderDialog by remember { mutableStateOf(false) }
  var editingBookmark by remember { mutableStateOf<BookmarkEntity?>(null) }
  var showClearHistoryDialog by remember { mutableStateOf(false) }

  VeyraAmbientBackground(modifier = modifier) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(modifier = Modifier.fillMaxSize().widthIn(max = 720.dp)) {
        // Header
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("library_back_button")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
          }
          Column(modifier = Modifier.weight(1f)) {
            Text("Biblioteca", style = MaterialTheme.typography.titleLarge)
            VeyraStatusPill(
              label = if (uiState.activeOwnerUid != null) "Cuenta activa" else "Solo local",
              dotColor = MaterialTheme.colorScheme.tertiary,
            )
          }
          if (selectedTabIndex == 0) {
            IconButton(
              onClick = { showCreateFolderDialog = true },
              modifier = Modifier.testTag("library_create_folder_button"),
            ) {
              Icon(Icons.Outlined.CreateNewFolder, contentDescription = "Crear carpeta")
            }
          } else if (selectedTabIndex == 2 && uiState.history.isNotEmpty()) {
            IconButton(
              onClick = { showClearHistoryDialog = true },
              modifier = Modifier.testTag("library_clear_history_button"),
            ) {
              Icon(Icons.Outlined.DeleteSweep, contentDescription = "Limpiar historial")
            }
          }
        }

        // Tabs
        val tabs = listOf("Marcadores", "Lectura", "Historial")
        PrimaryTabRow(selectedTabIndex = selectedTabIndex) {
          tabs.forEachIndexed { idx, label ->
            Tab(
              selected = selectedTabIndex == idx,
              onClick = { selectedTabIndex = idx },
              text = { Text(label) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("library_tab_$idx"),
            )
          }
        }

        // Pill search box
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Buscar en ${tabs[selectedTabIndex].lowercase()}…") },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          singleLine = true,
          shape = CircleShape,
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 12.dp)
              .testTag("library_search_input"),
        )

        when (selectedTabIndex) {
          0 ->
            BookmarksTabContent(
              bookmarks = uiState.bookmarks,
              folders = uiState.bookmarkFolders,
              query = searchQuery,
              onOpen = onOpenBookmark,
              onEdit = { editingBookmark = it },
              onDelete = onDeleteBookmark,
              onToggleFavorite = onToggleBookmarkFavorite,
              onDeleteFolder = onDeleteFolder,
            )
          1 ->
            ReadingListTabContent(
              items = uiState.readingList,
              query = searchQuery,
              onOpen = { onOpenUrl(it.url) },
              onToggleRead = onToggleReadingListRead,
              onDelete = onDeleteReadingListItem,
            )
          2 ->
            HistoryTabContent(
              entries = uiState.history,
              query = searchQuery,
              onOpen = { onOpenUrl(it.url) },
              onDelete = onDeleteHistoryEntry,
            )
        }
      }
    }
  }

  if (showCreateFolderDialog) {
    CreateBookmarkFolderDialog(
      existingFolders = uiState.bookmarkFolders,
      onCreate = { name, parent ->
        onCreateFolder(name, parent)
        showCreateFolderDialog = false
      },
      onDismiss = { showCreateFolderDialog = false },
    )
  }

  editingBookmark?.let { bm ->
    EditBookmarkDialog(
      bookmark = bm,
      folders = uiState.bookmarkFolders,
      onSave = { title, url, folder ->
        onUpdateBookmark(bm.id, title, url, folder)
        editingBookmark = null
      },
      onDismiss = { editingBookmark = null },
    )
  }

  if (showClearHistoryDialog) {
    ClearHistoryRangeDialog(
      onClear = { range ->
        onClearHistory(range)
        showClearHistoryDialog = false
      },
      onDismiss = { showClearHistoryDialog = false },
    )
  }
}

@Composable
private fun BookmarksTabContent(
  bookmarks: List<BookmarkEntity>,
  folders: List<BookmarkFolderEntity>,
  query: String,
  onOpen: (BookmarkEntity) -> Unit,
  onEdit: (BookmarkEntity) -> Unit,
  onDelete: (Long) -> Unit,
  onToggleFavorite: (Long, Boolean) -> Unit,
  onDeleteFolder: (Long) -> Unit,
) {
  var selectedFolder by remember { mutableStateOf<String?>(null) }
  var favoritesOnly by remember { mutableStateOf(false) }
  var sortOrder by remember { mutableStateOf(BookmarkSortOrder.RECENT) }

  val folderNames =
    remember(bookmarks, folders) {
      (listOf(BookmarkEntity.DEFAULT_FOLDER) +
          folders.map { it.name } +
          bookmarks.map { it.folder })
        .filter { it.isNotBlank() }
        .distinct()
    }

  val filtered =
    remember(bookmarks, query, selectedFolder, favoritesOnly, sortOrder) {
      val needle = query.trim().lowercase()
      val base =
        bookmarks.filter { bm ->
          (!favoritesOnly || bm.isFavorite) &&
            (selectedFolder == null || bm.folder.equals(selectedFolder, ignoreCase = true)) &&
            (needle.isEmpty() ||
              bm.title.lowercase().contains(needle) ||
              bm.url.lowercase().contains(needle))
        }
      when (sortOrder) {
        BookmarkSortOrder.RECENT -> base.sortedByDescending { it.updatedAtMillis }
        BookmarkSortOrder.NAME -> base.sortedBy { it.title.lowercase() }
        BookmarkSortOrder.MOST_USED -> base.sortedByDescending { it.useCount }
      }
    }

  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FilterChip(
        selected = selectedFolder == null && !favoritesOnly,
        onClick = {
          selectedFolder = null
          favoritesOnly = false
        },
        label = { Text("Todos") },
        modifier = Modifier.heightIn(min = 48.dp),
      )
      FilterChip(
        selected = favoritesOnly,
        onClick = { favoritesOnly = !favoritesOnly },
        leadingIcon = { Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp)) },
        label = { Text("Favoritos") },
        modifier = Modifier.heightIn(min = 48.dp),
      )
      folderNames.forEach { folder ->
        FilterChip(
          selected = selectedFolder == folder,
          onClick = { selectedFolder = if (selectedFolder == folder) null else folder },
          label = { Text(folder) },
          modifier = Modifier.heightIn(min = 48.dp),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      BookmarkSortOrder.entries.forEach { order ->
        FilterChip(
          selected = sortOrder == order,
          onClick = { sortOrder = order },
          label = { Text(order.label) },
          modifier = Modifier.heightIn(min = 48.dp),
        )
      }
    }

    if (filtered.isEmpty()) {
      LibraryEmptyState(Icons.Outlined.BookmarkBorder, "No hay marcadores", "Guarda páginas o cambia los filtros.")
    } else {
      LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(filtered, key = { it.id }, contentType = { "bookmark" }) { bm ->
          val isDark = VeyraTheme.extendedColors.isDark
          val domain = remember(bm.url) { UrlInputParser.extractDomain(bm.url).ifBlank { bm.url } }
          val accent = remember(domain) { libraryDomainAccent(domain) }
          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .veyraGlassSurface(cornerRadius = 18.dp, isDark = isDark)
                .clickable { onOpen(bm) }
                .testTag("library_bookmark_${bm.id}"),
            shape = RoundedCornerShape(18.dp),
            color = Color.Transparent,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              VeyraDomainBadge(label = domain.ifBlank { bm.title }, accentColor = accent, size = 38.dp, cornerRadius = 12.dp)
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(bm.title.ifBlank { domain }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(domain, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${bm.folder} · ${bm.useCount} aperturas", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
              }
              IconButton(onClick = { onToggleFavorite(bm.id, !bm.isFavorite) }) {
                Icon(
                  if (bm.isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                  contentDescription = if (bm.isFavorite) "Quitar de favoritos" else "Marcar favorito",
                  tint = if (bm.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              IconButton(onClick = { onEdit(bm) }) {
                Icon(Icons.Outlined.Edit, contentDescription = "Editar marcador", tint = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              IconButton(onClick = { onDelete(bm.id) }) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Eliminar marcador", tint = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        }
        val deletableFolder = folders.firstOrNull { it.name == selectedFolder }
        if (deletableFolder != null) {
          item {
            TextButton(
              onClick = {
                onDeleteFolder(deletableFolder.id)
                selectedFolder = null
              },
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
              Text("Eliminar carpeta \"${deletableFolder.name}\"", color = MaterialTheme.colorScheme.error)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ReadingListTabContent(
  items: List<ReadingListItemEntity>,
  query: String,
  onOpen: (ReadingListItemEntity) -> Unit,
  onToggleRead: (ReadingListItemEntity) -> Unit,
  onDelete: (Long) -> Unit,
) {
  var showPendingOnly by remember { mutableStateOf(false) }
  val dateFormat = remember { SimpleDateFormat("dd MMM", Locale.getDefault()) }

  val filtered =
    remember(items, query, showPendingOnly) {
      val needle = query.trim().lowercase()
      items.filter { item ->
        (!showPendingOnly || !item.isRead) &&
          (needle.isEmpty() ||
            item.title.lowercase().contains(needle) ||
            item.url.lowercase().contains(needle))
      }
    }

  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FilterChip(
        selected = !showPendingOnly,
        onClick = { showPendingOnly = false },
        label = { Text("Todo (${items.size})") },
        modifier = Modifier.heightIn(min = 48.dp),
      )
      FilterChip(
        selected = showPendingOnly,
        onClick = { showPendingOnly = true },
        label = { Text("Pendientes (${items.count { !it.isRead }})") },
        modifier = Modifier.heightIn(min = 48.dp),
      )
    }

    if (filtered.isEmpty()) {
      LibraryEmptyState(Icons.AutoMirrored.Outlined.MenuBook, "Lista de lectura vacía", "Guarda artículos desde el menú del navegador.")
    } else {
      LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(filtered, key = { it.id }, contentType = { "reading" }) { item ->
          val isDark = VeyraTheme.extendedColors.isDark
          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .veyraGlassSurface(cornerRadius = 18.dp, isDark = isDark)
                .clickable { onOpen(item) }
                .testTag("reading_item_${item.id}"),
            shape = RoundedCornerShape(18.dp),
            color = Color.Transparent,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(onClick = { onToggleRead(item) }) {
                Icon(
                  if (item.isRead) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircle,
                  contentDescription = if (item.isRead) "Marcar pendiente" else "Marcar como leído",
                  tint = if (item.isRead) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                  text = "${if (item.isRead) "Leído" else "Pendiente"} · ${dateFormat.format(Date(item.savedAtMillis))}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              IconButton(onClick = { onDelete(item.id) }) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun HistoryTabContent(
  entries: List<HistoryEntryEntity>,
  query: String,
  onOpen: (HistoryEntryEntity) -> Unit,
  onDelete: (Long) -> Unit,
) {
  var dateFilter by remember { mutableStateOf(HistoryDateFilter.ALL) }
  val timeFormat = remember { SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()) }
  val now = remember(entries) { System.currentTimeMillis() }

  val filtered =
    remember(entries, query, dateFilter, now) {
      val needle = query.trim().lowercase()
      val minTimestamp =
        when (dateFilter) {
          HistoryDateFilter.ALL -> 0L
          HistoryDateFilter.TODAY -> now - 24L * 60L * 60L * 1000L
          HistoryDateFilter.LAST_7_DAYS -> now - 7L * 24L * 60L * 60L * 1000L
          HistoryDateFilter.LAST_30_DAYS -> now - 30L * 24L * 60L * 60L * 1000L
        }
      entries.filter { entry ->
        entry.visitedAtMillis >= minTimestamp &&
          (needle.isEmpty() ||
            entry.title.lowercase().contains(needle) ||
            entry.url.lowercase().contains(needle))
      }
    }

  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      HistoryDateFilter.entries.forEach { filter ->
        FilterChip(
          selected = dateFilter == filter,
          onClick = { dateFilter = filter },
          label = { Text(filter.label) },
          modifier = Modifier.heightIn(min = 48.dp),
        )
      }
    }

    if (filtered.isEmpty()) {
      LibraryEmptyState(Icons.Outlined.History, "Sin historial en este rango", "Las páginas que visites aparecerán aquí.")
    } else {
      LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(filtered, key = { it.id }, contentType = { "history" }) { entry ->
          val isDark = VeyraTheme.extendedColors.isDark
          val domain = remember(entry.url) { UrlInputParser.extractDomain(entry.url).ifBlank { entry.url } }
          val accent = remember(domain) { libraryDomainAccent(domain) }
          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .veyraGlassSurface(cornerRadius = 18.dp, isDark = isDark)
                .clickable { onOpen(entry) }
                .testTag("history_item_${entry.id}"),
            shape = RoundedCornerShape(18.dp),
            color = Color.Transparent,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              VeyraDomainBadge(label = domain.ifBlank { entry.title }, accentColor = accent, size = 36.dp, cornerRadius = 11.dp)
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(entry.title.ifBlank { domain }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(domain, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(timeFormat.format(Date(entry.visitedAtMillis)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              IconButton(onClick = { onDelete(entry.id) }) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Eliminar del historial", tint = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        }
      }
    }
  }
}

private fun libraryDomainAccent(domain: String): Color {
  val palette = listOf(Color(0xFF9C7CFF), Color(0xFF6B85FF), Color(0xFF33B8AC), Color(0xFFEB6B96), Color(0xFFF0A948), Color(0xFF5FA8E8))
  if (domain.isBlank()) return palette.first()
  return palette[abs(domain.hashCode()) % palette.size]
}

@Composable
private fun LibraryEmptyState(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
) {
  Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      VeyraIconSquircle(icon = icon, tint = MaterialTheme.colorScheme.primary, size = 60.dp, iconSize = 28.dp, cornerRadius = 20.dp)
      Text(title, style = MaterialTheme.typography.titleMedium)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Spacer(Modifier.size(4.dp))
    }
  }
}

@Composable
private fun CreateBookmarkFolderDialog(
  existingFolders: List<BookmarkFolderEntity>,
  onCreate: (name: String, parentFolderName: String?) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var parent by remember { mutableStateOf<String?>(null) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Nueva carpeta") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Nombre") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (existingFolders.isNotEmpty()) {
          Text("Carpeta superior (opcional)", style = MaterialTheme.typography.labelMedium)
          Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = parent == null, onClick = { parent = null }, label = { Text("Raíz") }, modifier = Modifier.heightIn(min = 48.dp))
            existingFolders.forEach { folder ->
              FilterChip(
                selected = parent == folder.name,
                onClick = { parent = folder.name },
                label = { Text(folder.name) },
                modifier = Modifier.heightIn(min = 48.dp),
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { if (name.isNotBlank()) onCreate(name.trim(), parent) },
        enabled = name.isNotBlank(),
        modifier = Modifier.heightIn(min = 48.dp),
      ) { Text("Crear") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancelar") }
    },
  )
}

@Composable
private fun EditBookmarkDialog(
  bookmark: BookmarkEntity,
  folders: List<BookmarkFolderEntity>,
  onSave: (title: String, url: String, folder: String) -> Unit,
  onDismiss: () -> Unit,
) {
  var title by remember(bookmark) { mutableStateOf(bookmark.title) }
  var url by remember(bookmark) { mutableStateOf(bookmark.url) }
  var folder by remember(bookmark) { mutableStateOf(bookmark.folder) }
  val folderOptions = (listOf(BookmarkEntity.DEFAULT_FOLDER) + folders.map { it.name } + bookmark.folder).distinct()

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Editar marcador") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Título") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Carpeta", style = MaterialTheme.typography.labelMedium)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          folderOptions.forEach { option ->
            FilterChip(
              selected = folder == option,
              onClick = { folder = option },
              label = { Text(option) },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(title, url, folder) },
        enabled = url.isNotBlank(),
        modifier = Modifier.heightIn(min = 48.dp),
      ) { Text("Guardar") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancelar") }
    },
  )
}

@Composable
private fun ClearHistoryRangeDialog(
  onClear: (ClearDataRange) -> Unit,
  onDismiss: () -> Unit,
) {
  var selected by remember { mutableStateOf(ClearDataRange.LAST_HOUR) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Limpiar historial") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ClearDataRange.entries.forEach { range ->
          FilterChip(
            selected = selected == range,
            onClick = { selected = range },
            label = { Text(range.label) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          )
        }
      }
    },
    confirmButton = {
      Button(onClick = { onClear(selected) }, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Borrar")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancelar") }
    },
  )
}
