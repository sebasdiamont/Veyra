package com.sebasdiamont.veyra.feature.home

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sebasdiamont.veyra.core.data.local.SitePermissionRecordEntity
import com.sebasdiamont.veyra.core.data.preferences.BrowserPreferences
import com.sebasdiamont.veyra.core.data.preferences.DefaultPermissionPolicy
import com.sebasdiamont.veyra.core.designsystem.component.VeyraAmbientBackground
import com.sebasdiamont.veyra.core.designsystem.component.VeyraIconSquircle
import com.sebasdiamont.veyra.core.designsystem.component.VeyraSectionHeader
import com.sebasdiamont.veyra.core.designsystem.component.VeyraStatusPill
import com.sebasdiamont.veyra.core.designsystem.component.veyraMinimalSurface
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme
import com.sebasdiamont.veyra.core.engine.BrowserPermissionKind
import com.sebasdiamont.veyra.core.engine.BrowsingDataSelection
import com.sebasdiamont.veyra.core.engine.TrackingProtectionMode

@Composable
fun PrivacyScreen(
  preferences: BrowserPreferences,
  sitePermissions: List<SitePermissionRecordEntity>,
  privateTabCount: Int,
  onNavigateBack: () -> Unit,
  onOpenPrivateTab: () -> Unit,
  onCloseAllPrivateTabs: () -> Unit,
  onSetTrackingProtection: (TrackingProtectionMode) -> Unit,
  onUpdatePreferences: ((BrowserPreferences) -> BrowserPreferences) -> Unit,
  onRevokePermission: (origin: String, permissionKey: String) -> Unit,
  onClearBrowsingData: (BrowsingDataSelection, ClearDataRange) -> Unit,
  contentPadding: PaddingValues = PaddingValues(0.dp),
  modifier: Modifier = Modifier,
) {
  var showClearDialog by remember { mutableStateOf(false) }
  val activeTrackingMode =
    TrackingProtectionMode.entries.firstOrNull { it.name == preferences.trackingProtectionMode }
      ?: TrackingProtectionMode.STANDARD

  val isDark = VeyraTheme.extendedColors.isDark
  val shieldColor =
    if (activeTrackingMode == TrackingProtectionMode.OFF) MaterialTheme.colorScheme.outline
    else MaterialTheme.colorScheme.tertiary

  VeyraAmbientBackground(modifier = modifier) {
    Box(modifier = Modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier =
          Modifier.fillMaxSize()
            .widthIn(max = 720.dp)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = Color.Transparent,
            modifier =
              Modifier.size(48.dp)
                .veyraMinimalSurface(cornerRadius = 24.dp),
          ) {
            IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("privacy_back_button")) {
              Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
            }
          }
          Text(
            "Privacidad y seguridad",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
          )
        }

        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          // Privacy Shield Hero Card (Brave Shields-inspired overview)
          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .veyraMinimalSurface(
                  cornerRadius = 24.dp,
                  containerColor = shieldColor.copy(alpha = if (isDark) 0.14f else 0.08f),
                ),
            shape = RoundedCornerShape(24.dp),
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(18.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              VeyraIconSquircle(
                icon = Icons.Outlined.Shield,
                tint = shieldColor,
                size = 54.dp,
                iconSize = 28.dp,
                cornerRadius = 17.dp,
              )
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = "Escudo ${activeTrackingMode.label}",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text =
                    if (activeTrackingMode == TrackingProtectionMode.OFF) {
                      "La protección contra rastreadores está pausada."
                    } else {
                      "Aislamiento de cookies y bloqueo de rastreadores activo en GeckoView."
                    },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  VeyraStatusPill(
                    label =
                      when {
                        privateTabCount == 1 -> "1 privada"
                        privateTabCount > 1 -> "$privateTabCount privadas"
                        else -> "Modo estándar"
                      },
                    dotColor =
                      if (privateTabCount > 0) MaterialTheme.colorScheme.primary
                      else shieldColor,
                  )
                }
              }
            }
          }

          // Private browsing card
          PrivacySectionCard(
            title = "Navegación privada",
            icon = Icons.Outlined.VisibilityOff,
            tint = MaterialTheme.colorScheme.primary,
            isDark = isDark,
          ) {
            Text(
              text = "Las pestañas privadas usan usePrivateMode(true) en GeckoView: no guardan historial, no añaden marcadores automáticos y se limpian al cerrarlas.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              FilledTonalButton(
                onClick = onOpenPrivateTab,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("privacy_new_private_tab_button"),
              ) {
                Icon(Icons.Outlined.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Nueva privada")
              }
              if (privateTabCount > 0) {
                TextButton(
                  onClick = onCloseAllPrivateTabs,
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text("Cerrar ($privateTabCount)", color = MaterialTheme.colorScheme.error)
                }
              }
            }
          }

          // Tracking protection (honestly labeled)
          PrivacySectionCard(
            title = "Protección contra rastreadores",
            icon = Icons.Outlined.Shield,
            tint = shieldColor,
            isDark = isDark,
          ) {
            Text(
              text = "Motor GeckoView Enhanced Tracking Protection. Bloquea rastreadores conocidos y aísla cookies; no equivale a un bloqueador completo de anuncios.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              TrackingProtectionMode.entries.forEach { mode ->
                FilterChip(
                  selected = mode == activeTrackingMode,
                  onClick = { onSetTrackingProtection(mode) },
                  label = { Text(mode.label) },
                  modifier = Modifier.heightIn(min = 48.dp).testTag("tracking_mode_${mode.name}"),
                )
              }
            }
          }

          // Popups & global permission defaults
          PrivacySectionCard(
            title = "Ventanas emergentes y permisos",
            icon = Icons.Outlined.AdminPanelSettings,
            tint = MaterialTheme.colorScheme.secondary,
            isDark = isDark,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Bloquear ventanas emergentes", style = MaterialTheme.typography.bodyMedium)
                Text(
                  "Impide que los sitios abran pestañas automáticamente sin interacción.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = preferences.blockPopups,
                onCheckedChange = { checked -> onUpdatePreferences { it.copy(blockPopups = checked) } },
                modifier = Modifier.testTag("privacy_block_popups_switch"),
              )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            DefaultPermissionPolicyRow("Cámara", preferences.defaultCameraPolicy) { next ->
              onUpdatePreferences { it.copy(defaultCameraPolicy = next) }
            }
            DefaultPermissionPolicyRow("Micrófono", preferences.defaultMicPolicy) { next ->
              onUpdatePreferences { it.copy(defaultMicPolicy = next) }
            }
            DefaultPermissionPolicyRow("Ubicación", preferences.defaultLocationPolicy) { next ->
              onUpdatePreferences { it.copy(defaultLocationPolicy = next) }
            }
            DefaultPermissionPolicyRow("Notificaciones", preferences.defaultNotificationPolicy) { next ->
              onUpdatePreferences { it.copy(defaultNotificationPolicy = next) }
            }
          }

          // Per-site permissions list
          PrivacySectionCard(
            title = "Permisos por sitio (${sitePermissions.size})",
            icon = Icons.Outlined.Public,
            tint = MaterialTheme.colorScheme.tertiary,
            isDark = isDark,
          ) {
            if (sitePermissions.isEmpty()) {
              Text(
                text = "Aún no has guardado permisos específicos para ningún sitio.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              sitePermissions.forEach { record ->
                val kindLabel =
                  BrowserPermissionKind.entries.firstOrNull { it.key == record.permissionKey }?.label
                    ?: record.permissionKey
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(record.origin, style = MaterialTheme.typography.bodyMedium)
                    Text(
                      "$kindLabel · ${if (record.decision == "ALLOW") "Permitido" else "Bloqueado"}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  IconButton(onClick = { onRevokePermission(record.origin, record.permissionKey) }) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Revocar permiso")
                  }
                }
              }
            }
          }

          // Clear browsing data trigger
          Button(
            onClick = { showClearDialog = true },
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("privacy_clear_data_button"),
          ) {
            Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text("Borrar datos de navegación")
          }
        }
      }
    }
  }

  if (showClearDialog) {
    ClearBrowsingDataDialog(
      onConfirm = { selection, range ->
        onClearBrowsingData(selection, range)
        showClearDialog = false
      },
      onDismiss = { showClearDialog = false },
    )
  }
}

@Composable
private fun PrivacySectionCard(
  title: String,
  icon: ImageVector,
  tint: Color,
  isDark: Boolean,
  content: @Composable () -> Unit,
) {
  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .veyraMinimalSurface(cornerRadius = 22.dp),
    shape = RoundedCornerShape(22.dp),
    color = Color.Transparent,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      VeyraSectionHeader(icon = icon, title = title, tint = tint)
      content()
    }
  }
}

@Composable
private fun DefaultPermissionPolicyRow(
  label: String,
  current: DefaultPermissionPolicy,
  onSelect: (DefaultPermissionPolicy) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodyMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      DefaultPermissionPolicy.entries.forEach { option ->
        FilterChip(
          selected = option == current,
          onClick = { onSelect(option) },
          label = { Text(option.label) },
          modifier = Modifier.heightIn(min = 48.dp),
        )
      }
    }
  }
}

@Composable
private fun ClearBrowsingDataDialog(
  onConfirm: (BrowsingDataSelection, ClearDataRange) -> Unit,
  onDismiss: () -> Unit,
) {
  var range by remember { mutableStateOf(ClearDataRange.LAST_HOUR) }
  var history by remember { mutableStateOf(true) }
  var cookies by remember { mutableStateOf(true) }
  var cache by remember { mutableStateOf(true) }
  var siteData by remember { mutableStateOf(false) }
  var permissions by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Borrar datos de navegación") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text("Rango de tiempo (para historial)", style = MaterialTheme.typography.labelMedium)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ClearDataRange.entries.forEach { r ->
            FilterChip(
              selected = range == r,
              onClick = { range = r },
              label = { Text(r.label) },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
        }
        DataCheckRow("Historial", history) { history = it }
        DataCheckRow("Cookies", cookies) { cookies = it }
        DataCheckRow("Caché", cache) { cache = it }
        DataCheckRow("Datos de sitios y almacenamiento", siteData) { siteData = it }
        DataCheckRow("Permisos guardados", permissions) { permissions = it }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onConfirm(
            BrowsingDataSelection(
              history = history,
              cookies = cookies,
              cache = cache,
              siteData = siteData,
              permissions = permissions,
            ),
            range,
          )
        },
        enabled = history || cookies || cache || siteData || permissions,
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Limpiar ahora")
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
private fun DataCheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Checkbox(checked = checked, onCheckedChange = onChange)
    Text(label, style = MaterialTheme.typography.bodyMedium)
  }
}
