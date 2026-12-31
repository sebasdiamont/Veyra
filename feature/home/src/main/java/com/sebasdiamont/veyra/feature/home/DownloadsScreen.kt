package com.sebasdiamont.veyra.feature.home

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sebasdiamont.veyra.core.data.local.DownloadRecordEntity
import com.sebasdiamont.veyra.core.data.local.DownloadStatus
import com.sebasdiamont.veyra.core.designsystem.component.VeyraAmbientBackground
import com.sebasdiamont.veyra.core.designsystem.component.VeyraStatusPill

@Composable
fun DownloadsScreen(
  downloads: List<DownloadRecordEntity>,
  onNavigateBack: () -> Unit,
  onOpenFile: (DownloadRecordEntity) -> Unit,
  onShareFile: (DownloadRecordEntity) -> Unit,
  onOpenDownloadsFolder: () -> Unit,
  onCancel: (Long) -> Unit,
  onRetry: (Long) -> Unit,
  onDelete: (Long) -> Unit,
  onClearHistory: () -> Unit,
  modifier: Modifier = Modifier,
) {
  VeyraAmbientBackground(modifier = modifier) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(modifier = Modifier.fillMaxSize().widthIn(max = 720.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("downloads_back_button")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
          }
          Text("Descargas", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
          IconButton(onClick = onOpenDownloadsFolder, modifier = Modifier.testTag("downloads_open_folder_button")) {
            Icon(Icons.Outlined.FolderOpen, contentDescription = "Abrir carpeta Descargas")
          }
          if (downloads.any { it.status != DownloadStatus.DOWNLOADING && it.status != DownloadStatus.WAITING }) {
            IconButton(onClick = onClearHistory, modifier = Modifier.testTag("downloads_clear_button")) {
              Icon(Icons.Outlined.DeleteSweep, contentDescription = "Limpiar historial de descargas")
            }
          }
        }

        if (downloads.isEmpty()) {
          Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Outlined.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), modifier = Modifier.size(44.dp))
              Text("Sin descargas", style = MaterialTheme.typography.titleMedium)
              Text(
                "Los archivos que descargues con GeckoView aparecerán aquí con progreso real.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(Modifier.height(8.dp))
              OutlinedButton(onClick = onOpenDownloadsFolder, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("Abrir Descargas del sistema")
              }
            }
          }
        } else {
          LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            items(downloads, key = { it.id }) { record ->
              DownloadItemCard(
                record = record,
                onOpen = { onOpenFile(record) },
                onShare = { onShareFile(record) },
                onCancel = { onCancel(record.id) },
                onRetry = { onRetry(record.id) },
                onDelete = { onDelete(record.id) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DownloadItemCard(
  record: DownloadRecordEntity,
  onOpen: () -> Unit,
  onShare: () -> Unit,
  onCancel: () -> Unit,
  onRetry: () -> Unit,
  onDelete: () -> Unit,
) {
  val (statusLabel, dotColor) =
    when (record.status) {
      DownloadStatus.WAITING -> "En espera" to MaterialTheme.colorScheme.secondary
      DownloadStatus.DOWNLOADING -> "Descargando" to MaterialTheme.colorScheme.primary
      DownloadStatus.COMPLETED -> "Completada" to MaterialTheme.colorScheme.tertiary
      DownloadStatus.CANCELLED -> "Cancelada" to MaterialTheme.colorScheme.outline
      DownloadStatus.ERROR -> "Error" to MaterialTheme.colorScheme.error
    }

  val progressFraction =
    if (record.totalBytes > 0L) {
      (record.downloadedBytes.toFloat() / record.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
      null
    }

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("download_item_${record.id}"),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = record.fileName,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.size(8.dp))
        VeyraStatusPill(label = statusLabel, dotColor = dotColor)
      }

      val details =
        buildString {
          append(formatBytes(record.downloadedBytes))
          if (record.totalBytes > 0L) {
            append(" / ")
            append(formatBytes(record.totalBytes))
            val pct = ((record.downloadedBytes * 100L) / record.totalBytes).coerceIn(0L, 100L)
            append(" ($pct%)")
          }
          if (record.status == DownloadStatus.DOWNLOADING) {
            append(" · ")
            append(formatSpeed(record.speedBytesPerSec))
          }
        }
      Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      record.mimeType?.takeIf { it.isNotBlank() }?.let { mime ->
        Text(mime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }

      if (record.status == DownloadStatus.DOWNLOADING || record.status == DownloadStatus.WAITING) {
        if (progressFraction != null) {
          LinearProgressIndicator(
            progress = { progressFraction },
            modifier = Modifier.fillMaxWidth().height(6.dp),
          )
        } else {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(6.dp))
        }
      }

      record.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        when (record.status) {
          DownloadStatus.WAITING, DownloadStatus.DOWNLOADING -> {
            IconButton(onClick = onCancel) {
              Icon(Icons.Rounded.Close, contentDescription = "Cancelar descarga")
            }
          }
          DownloadStatus.COMPLETED -> {
            IconButton(onClick = onOpen) {
              Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Abrir archivo")
            }
            IconButton(onClick = onShare) {
              Icon(Icons.Outlined.Share, contentDescription = "Compartir archivo")
            }
          }
          DownloadStatus.ERROR, DownloadStatus.CANCELLED -> {
            IconButton(onClick = onRetry) {
              Icon(Icons.Rounded.Refresh, contentDescription = "Reintentar descarga")
            }
          }
        }
        IconButton(onClick = onDelete) {
          Icon(Icons.Outlined.DeleteOutline, contentDescription = "Eliminar registro y archivo")
        }
      }
    }
  }
}
