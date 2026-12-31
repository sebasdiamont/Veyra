package com.sebasdiamont.veyra.feature.home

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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sebasdiamont.veyra.core.data.local.HistoryEntryEntity
import com.sebasdiamont.veyra.core.designsystem.component.VeyraAmbientBackground
import com.sebasdiamont.veyra.core.designsystem.component.VeyraDomainBadge
import com.sebasdiamont.veyra.core.designsystem.component.VeyraIconSquircle
import com.sebasdiamont.veyra.core.designsystem.component.veyraMinimalSurface
import com.sebasdiamont.veyra.core.engine.UrlInputParser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun HistoryScreen(
  history: List<HistoryEntryEntity>,
  onNavigateBack: () -> Unit,
  onOpenUrl: (String) -> Unit,
  onDeleteHistoryEntry: (Long) -> Unit,
  onClearHistory: (ClearDataRange) -> Unit,
  contentPadding: PaddingValues = PaddingValues(0.dp),
  modifier: Modifier = Modifier,
) {
  var query by remember { mutableStateOf("") }
  var dateFilter by remember { mutableStateOf(HistoryDateFilter.ALL) }
  var showClearDialog by remember { mutableStateOf(false) }

  val timeFormat = remember { SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()) }
  val now = remember(history) { System.currentTimeMillis() }

  val filtered =
    remember(history, query, dateFilter, now) {
      val needle = query.trim().lowercase()
      val minTimestamp =
        when (dateFilter) {
          HistoryDateFilter.ALL -> 0L
          HistoryDateFilter.TODAY -> now - 24L * 60L * 60L * 1000L
          HistoryDateFilter.LAST_7_DAYS -> now - 7L * 24L * 60L * 60L * 1000L
          HistoryDateFilter.LAST_30_DAYS -> now - 30L * 24L * 60L * 60L * 1000L
        }
      history.filter { entry ->
        entry.visitedAtMillis >= minTimestamp &&
          (needle.isEmpty() ||
            entry.title.lowercase().contains(needle) ||
            entry.url.lowercase().contains(needle))
      }
    }

  VeyraAmbientBackground(modifier = modifier) {
    Box(
      modifier = Modifier.fillMaxSize().padding(contentPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(modifier = Modifier.fillMaxSize().widthIn(max = 720.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = Color.Transparent,
            modifier = Modifier.size(48.dp).veyraMinimalSurface(cornerRadius = 24.dp),
          ) {
            IconButton(
              onClick = onNavigateBack,
              modifier = Modifier.testTag("history_back_button"),
            ) {
              Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
            }
          }

          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Historial",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text =
                if (history.isEmpty()) "Sin búsquedas ni visitas guardadas"
                else "${history.size} entradas registradas",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          if (history.isNotEmpty()) {
            Surface(
              shape = CircleShape,
              color = Color.Transparent,
              modifier = Modifier.size(48.dp).veyraMinimalSurface(cornerRadius = 24.dp),
            ) {
              IconButton(
                onClick = { showClearDialog = true },
                modifier = Modifier.testTag("history_clear_button"),
              ) {
                Icon(Icons.Outlined.DeleteSweep, contentDescription = "Limpiar historial")
              }
            }
          }
        }

        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          placeholder = { Text("Buscar búsquedas o sitios visitados…") },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          trailingIcon = {
            if (query.isNotEmpty()) {
              IconButton(onClick = { query = "" }) {
                Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
              }
            }
          },
          singleLine = true,
          shape = CircleShape,
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 4.dp)
              .testTag("history_search_input"),
        )

        Row(
          modifier =
            Modifier.fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 16.dp, vertical = 8.dp),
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
          Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              VeyraIconSquircle(
                icon = Icons.Outlined.History,
                tint = MaterialTheme.colorScheme.primary,
                size = 60.dp,
                iconSize = 28.dp,
                cornerRadius = 20.dp,
              )
              Text("Sin historial en este rango", style = MaterialTheme.typography.titleMedium)
              Text(
                text = "Todo lo que busques y las páginas que abras aparecerán aquí.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(Modifier.size(4.dp))
            }
          }
        } else {
          LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            items(filtered, key = { it.id }, contentType = { "history" }) { entry ->
              val isSearchQuery = entry.title.startsWith("Búsqueda:")
              val domain = remember(entry.url) { UrlInputParser.extractDomain(entry.url).ifBlank { entry.url } }
              val accent = remember(domain) { historyDomainAccent(domain) }
              Surface(
                modifier =
                  Modifier.fillMaxWidth()
                    .veyraMinimalSurface(cornerRadius = 18.dp)
                    .clickable { onOpenUrl(entry.url) }
                    .testTag("history_item_${entry.id}"),
                shape = RoundedCornerShape(18.dp),
                color = Color.Transparent,
              ) {
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  if (isSearchQuery) {
                    VeyraIconSquircle(
                      icon = Icons.Rounded.Search,
                      tint = MaterialTheme.colorScheme.primary,
                      size = 36.dp,
                      iconSize = 18.dp,
                      cornerRadius = 11.dp,
                    )
                  } else {
                    VeyraDomainBadge(
                      label = domain.ifBlank { entry.title },
                      accentColor = accent,
                      size = 36.dp,
                      cornerRadius = 11.dp,
                    )
                  }
                  Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                  ) {
                    Text(
                      text = entry.title.ifBlank { domain },
                      style = MaterialTheme.typography.titleSmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = if (isSearchQuery) domain else entry.url,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = timeFormat.format(Date(entry.visitedAtMillis)),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  IconButton(onClick = { onDeleteHistoryEntry(entry.id) }) {
                    Icon(
                      imageVector = Icons.Outlined.DeleteOutline,
                      contentDescription = "Eliminar del historial",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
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

  if (showClearDialog) {
    ClearHistoryDialog(
      onClear = { range ->
        onClearHistory(range)
        showClearDialog = false
      },
      onDismiss = { showClearDialog = false },
    )
  }
}

@Composable
private fun ClearHistoryDialog(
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
      Button(
        onClick = { onClear(selected) },
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Borrar")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Cancelar")
      }
    },
  )
}

private fun historyDomainAccent(domain: String): Color {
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
