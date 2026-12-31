package com.sebasdiamont.veyra.feature.home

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VideoFile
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sebasdiamont.veyra.core.data.local.DownloadRecordEntity
import com.sebasdiamont.veyra.core.data.local.DownloadStatus
import com.sebasdiamont.veyra.core.designsystem.component.VeyraAmbientBackground
import com.sebasdiamont.veyra.core.designsystem.component.VeyraIconSquircle
import com.sebasdiamont.veyra.core.designsystem.component.VeyraStatusPill
import com.sebasdiamont.veyra.core.designsystem.component.veyraGlassSurface
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme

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
  val isDark = VeyraTheme.extendedColors.isDark
  val activeCount =
    remember(downloads) {
      downloads.count { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.WAITING }
    }
  val completedCount =
    remember(downloads) {
      downloads.count { it.status == DownloadStatus.COMPLETED }
    }
  val totalDownloadedBytes =
    remember(downloads) {
      downloads.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
    }

  VeyraAmbientBackground(modifier = modifier) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(modifier = Modifier.fillMaxSize().widthIn(max = 720.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = Color.Transparent,
            modifier =
              Modifier.size(48.dp)
                .veyraGlassSurface(cornerRadius = 24.dp, isDark = isDark),
          ) {
            IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("downloads_back_button")) {
              Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
            }
          }
          Text(
            "Descargas",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
          )
          Surface(
            shape = CircleShape,
            color = Color.Transparent,
            modifier =
              Modifier.size(48.dp)
                .veyraGlassSurface(cornerRadius = 24.dp, isDark = isDark),
          ) {
            IconButton(onClick = onOpenDownloadsFolder, modifier = Modifier.testTag("downloads_open_folder_button")) {
              Icon(Icons.Outlined.FolderOpen, contentDescription = "Abrir carpeta Descargas")
            }
          }
          if (downloads.any { it.status != DownloadStatus.DOWNLOADING && it.status != DownloadStatus.WAITING }) {
            Surface(
              shape = CircleShape,
              color = Color.Transparent,
              modifier =
                Modifier.size(48.dp)
                  .veyraGlassSurface(cornerRadius = 24.dp, isDark = isDark),
            ) {
              IconButton(onClick = onClearHistory, modifier = Modifier.testTag("downloads_clear_button")) {
                Icon(Icons.Outlined.DeleteSweep, contentDescription = "Limpiar historial de descargas")
              }
            }
          }
        }

        if (downloads.isEmpty()) {
          Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Surface(
              modifier =
                Modifier.fillMaxWidth()
                  .widthIn(max = 380.dp)
                  .veyraGlassSurface(cornerRadius = 26.dp, isDark = isDark),
              shape = RoundedCornerShape(26.dp),
              color = Color.Transparent,
              contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                VeyraIconSquircle(
                  icon = Icons.Outlined.Download,
                  tint = MaterialTheme.colorScheme.primary,
                  size = 64.dp,
                  iconSize = 30.dp,
                  cornerRadius = 20.dp,
                )
                Text(
                  "Sin descargas",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  "Los archivos que descargues con GeckoView aparecerán aquí con progreso real.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                  onClick = onOpenDownloadsFolder,
                  shape = CircleShape,
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.size(8.dp))
                  Text("Abrir Descargas del sistema")
                }
              }
            }
          }
        } else {
          LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            item(key = "downloads_summary", contentType = "summary") {
              DownloadsSummaryStrip(
                activeCount = activeCount,
                completedCount = completedCount,
                totalBytes = totalDownloadedBytes,
                isDark = isDark,
              )
            }
            items(downloads, key = { it.id }, contentType = { "download" }) { record ->
              DownloadItemCard(
                record = record,
                isDark = isDark,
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
private fun DownloadsSummaryStrip(
  activeCount: Int,
  completedCount: Int,
  totalBytes: Long,
  isDark: Boolean,
) {
  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .veyraGlassSurface(
          cornerRadius = 20.dp,
          isDark = isDark,
          tintColor = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.14f else 0.08f),
        ),
    shape = RoundedCornerShape(20.dp),
    color = Color.Transparent,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      VeyraIconSquircle(
        icon = Icons.Outlined.Download,
        tint = MaterialTheme.colorScheme.primary,
        size = 42.dp,
        iconSize = 20.dp,
        cornerRadius = 13.dp,
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text =
            buildString {
              if (activeCount > 0) {
                append("$activeCount activa")
                if (activeCount > 1) append("s")
                append(" · ")
              }
              append("$completedCount completada")
              if (completedCount != 1) append("s")
            },
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "Total acumulado: ${formatBytes(totalBytes)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun DownloadItemCard(
  record: DownloadRecordEntity,
  isDark: Boolean,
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

  val (fileIcon, fileTint) = resolveDownloadFileVisual(record.fileName, record.mimeType)

  val progressFraction =
    if (record.totalBytes > 0L) {
      (record.downloadedBytes.toFloat() / record.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else {
      null
    }

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .veyraGlassSurface(cornerRadius = 20.dp, isDark = isDark)
        .testTag("download_item_${record.id}"),
    shape = RoundedCornerShape(20.dp),
    color = Color.Transparent,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        VeyraIconSquircle(
          icon = fileIcon,
          tint = fileTint,
          size = 42.dp,
          iconSize = 20.dp,
          cornerRadius = 13.dp,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = record.fileName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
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
          Text(
            details,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        VeyraStatusPill(label = statusLabel, dotColor = dotColor)
      }

      if (record.status == DownloadStatus.DOWNLOADING || record.status == DownloadStatus.WAITING) {
        if (progressFraction != null) {
          LinearProgressIndicator(
            progress = { progressFraction },
            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
          )
        } else {
          LinearProgressIndicator(
            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
          )
        }
      }

      record.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = record.mimeType?.takeIf { it.isNotBlank() } ?: "",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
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
}

@Composable
private fun resolveDownloadFileVisual(fileName: String, mimeType: String?): Pair<ImageVector, Color> {
  val lowerName = fileName.lowercase()
  val lowerMime = mimeType.orEmpty().lowercase()
  return when {
    lowerMime.startsWith("image/") || lowerName.endsWith(".png") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".webp") ->
      Icons.Outlined.Image to MaterialTheme.colorScheme.tertiary
    lowerMime.startsWith("video/") || lowerName.endsWith(".mp4") || lowerName.endsWith(".mkv") || lowerName.endsWith(".webm") ->
      Icons.Outlined.VideoFile to MaterialTheme.colorScheme.secondary
    lowerMime.startsWith("audio/") || lowerName.endsWith(".mp3") || lowerName.endsWith(".wav") || lowerName.endsWith(".flac") ->
      Icons.Outlined.AudioFile to MaterialTheme.colorScheme.secondary
    lowerMime.contains("pdf") || lowerMime.contains("document") || lowerName.endsWith(".pdf") || lowerName.endsWith(".doc") || lowerName.endsWith(".docx") || lowerName.endsWith(".txt") ->
      Icons.Outlined.Description to MaterialTheme.colorScheme.primary
    lowerMime.contains("zip") || lowerMime.contains("archive") || lowerName.endsWith(".zip") || lowerName.endsWith(".rar") || lowerName.endsWith(".7z") ->
      Icons.Outlined.FolderZip to MaterialTheme.colorScheme.primary
    lowerMime.contains("android") || lowerName.endsWith(".apk") ->
      Icons.Outlined.Android to MaterialTheme.colorScheme.tertiary
    else ->
      Icons.Outlined.Download to MaterialTheme.colorScheme.primary
  }
}
