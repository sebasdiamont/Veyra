package com.sebasdiamont.veyra.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sebasdiamont.veyra.core.data.preferences.HomeShortcutItem
import com.sebasdiamont.veyra.core.designsystem.component.VeyraDomainBadge
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme
import com.sebasdiamont.veyra.core.engine.UrlInputParser
import java.util.UUID
import kotlin.math.abs

@Composable
fun HomeShortcutsSection(
  shortcuts: List<HomeShortcutItem>,
  labelColor: Color,
  mutedColor: Color,
  dividerColor: Color,
  onOpenShortcut: (HomeShortcutItem) -> Unit,
  onEditClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().widthIn(max = 520.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    HorizontalDivider(
      thickness = 0.75.dp,
      color = dividerColor,
    )

    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Accesos directos",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Medium,
        color = mutedColor,
      )
      IconButton(
        onClick = onEditClick,
        modifier = Modifier.testTag("home_edit_shortcuts_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Edit,
          contentDescription = "Editar o agregar accesos directos",
          tint = mutedColor,
          modifier = Modifier.size(20.dp),
        )
      }
    }

    if (shortcuts.isEmpty()) {
      Surface(
        onClick = onEditClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.65f),
        border = BorderStroke(0.75.dp, dividerColor),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("home_empty_shortcuts_card"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = "Toca el lápiz para agregar tus accesos directos",
            style = MaterialTheme.typography.bodySmall,
            color = mutedColor,
          )
        }
      }
    } else {
      val rows = remember(shortcuts) { shortcuts.chunked(4) }
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { rowItems ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            rowItems.forEach { item ->
              CustomShortcutTile(
                item = item,
                labelColor = labelColor,
                onClick = { onOpenShortcut(item) },
                modifier = Modifier.weight(1f),
              )
            }
            repeat(4 - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
          }
        }
      }
    }
  }
}

@Composable
private fun CustomShortcutTile(
  item: HomeShortcutItem,
  labelColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val domain = remember(item.url) { UrlInputParser.extractDomain(item.url) }
  val label = item.title.trim().ifBlank { domain.ifBlank { item.url } }
  val accent = remember(domain) { shortcutAccentColor(domain) }
  val radius = VeyraTheme.uiStyle.iconTileRadius() + 4.dp

  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(radius))
        .clickable(onClick = onClick)
        .padding(vertical = 8.dp, horizontal = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(7.dp),
  ) {
    VeyraDomainBadge(
      label = domain.ifBlank { label },
      accentColor = accent,
      size = 50.dp,
      cornerRadius = radius,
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
fun HomeShortcutsEditorDialog(
  initialShortcuts: List<HomeShortcutItem>,
  onSave: (List<HomeShortcutItem>) -> Unit,
  onDismiss: () -> Unit,
) {
  var items by remember(initialShortcuts) { mutableStateOf(initialShortcuts) }
  var editingItemId by remember { mutableStateOf<String?>(null) }
  var showForm by remember { mutableStateOf(initialShortcuts.isEmpty()) }
  var titleDraft by remember { mutableStateOf("") }
  var urlDraft by remember { mutableStateOf("") }
  var formError by remember { mutableStateOf<String?>(null) }

  val startNewForm = {
    editingItemId = null
    titleDraft = ""
    urlDraft = ""
    formError = null
    showForm = true
  }

  val startEditForm: (HomeShortcutItem) -> Unit = { target ->
    editingItemId = target.id
    titleDraft = target.title
    urlDraft = target.url
    formError = null
    showForm = true
  }

  val applyForm: () -> Unit = {
    val normalizedUrl = normalizeShortcutUrl(urlDraft)
    if (normalizedUrl == null) {
      formError = "Escribe una URL válida (por ejemplo, wattpad.com o https://ejemplo.com)."
    } else {
      val resolvedTitle =
        titleDraft.trim().ifBlank {
          UrlInputParser.extractDomain(normalizedUrl).ifBlank { normalizedUrl }
        }
      val currentId = editingItemId
      items =
        if (currentId != null) {
          items.map { existing ->
            if (existing.id == currentId) {
              existing.copy(title = resolvedTitle, url = normalizedUrl)
            } else {
              existing
            }
          }
        } else {
          items + HomeShortcutItem(
            id = UUID.randomUUID().toString(),
            title = resolvedTitle,
            url = normalizedUrl,
          )
        }
      editingItemId = null
      titleDraft = ""
      urlDraft = ""
      formError = null
      showForm = false
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(24.dp),
    title = {
      Text(
        text = "Accesos directos",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (showForm) {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = if (editingItemId != null) "Editar acceso directo" else "Nuevo acceso directo",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
              )
              OutlinedTextField(
                value = titleDraft,
                onValueChange = { titleDraft = it },
                label = { Text("Nombre") },
                placeholder = { Text("Ej. Wattpad") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("shortcut_title_input"),
              )
              OutlinedTextField(
                value = urlDraft,
                onValueChange = {
                  urlDraft = it
                  if (formError != null) formError = null
                },
                label = { Text("Dirección web (URL)") },
                placeholder = { Text("https://wattpad.com") },
                singleLine = true,
                isError = formError != null,
                modifier = Modifier.fillMaxWidth().testTag("shortcut_url_input"),
              )
              formError?.let { msg ->
                Text(
                  text = msg,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.error,
                )
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
              ) {
                if (items.isNotEmpty()) {
                  TextButton(
                    onClick = {
                      showForm = false
                      editingItemId = null
                      formError = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                  ) {
                    Text("Cancelar")
                  }
                }
                FilledTonalButton(
                  onClick = applyForm,
                  modifier = Modifier.heightIn(min = 48.dp).testTag("shortcut_apply_button"),
                ) {
                  Text(if (editingItemId != null) "Actualizar" else "Agregar")
                }
              }
            }
          }
        } else {
          OutlinedButton(
            onClick = startNewForm,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("shortcut_add_button"),
          ) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(8.dp))
            Text("Agregar acceso directo")
          }
        }

        if (items.isNotEmpty()) {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = item.title,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.Medium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = item.url,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  IconButton(
                    onClick = {
                      if (index > 0) {
                        val copy = items.toMutableList()
                        val moved = copy.removeAt(index)
                        copy.add(index - 1, moved)
                        items = copy
                      }
                    },
                    enabled = index > 0,
                  ) {
                    Icon(
                      Icons.Rounded.KeyboardArrowUp,
                      contentDescription = "Subir acceso directo",
                      modifier = Modifier.size(20.dp),
                    )
                  }
                  IconButton(
                    onClick = {
                      if (index < items.lastIndex) {
                        val copy = items.toMutableList()
                        val moved = copy.removeAt(index)
                        copy.add(index + 1, moved)
                        items = copy
                      }
                    },
                    enabled = index < items.lastIndex,
                  ) {
                    Icon(
                      Icons.Rounded.KeyboardArrowDown,
                      contentDescription = "Bajar acceso directo",
                      modifier = Modifier.size(20.dp),
                    )
                  }
                  IconButton(onClick = { startEditForm(item) }) {
                    Icon(
                      Icons.Outlined.Edit,
                      contentDescription = "Editar acceso directo",
                      modifier = Modifier.size(18.dp),
                    )
                  }
                  IconButton(
                    onClick = {
                      items = items.filterNot { it.id == item.id }
                      if (editingItemId == item.id) {
                        editingItemId = null
                        showForm = false
                      }
                    },
                  ) {
                    Icon(
                      Icons.Outlined.DeleteOutline,
                      contentDescription = "Eliminar acceso directo",
                      tint = MaterialTheme.colorScheme.error,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(items)
          onDismiss()
        },
        modifier = Modifier.heightIn(min = 48.dp).testTag("shortcut_save_dialog_button"),
      ) {
        Text("Guardar")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Cerrar")
      }
    },
  )
}

private fun normalizeShortcutUrl(raw: String): String? {
  val trimmed = raw.trim()
  if (trimmed.isEmpty() || trimmed.contains(' ')) return null
  val candidate =
    when {
      trimmed.startsWith("https://", ignoreCase = true) ||
        trimmed.startsWith("http://", ignoreCase = true) -> trimmed
      trimmed.contains("://") -> return null
      trimmed.contains('.') -> "https://$trimmed"
      else -> return null
    }
  return candidate.takeIf { UrlInputParser.isAllowedNavigationUri(it) }
}

private fun shortcutAccentColor(domain: String): Color {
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
