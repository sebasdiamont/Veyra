package com.sebasdiamont.veyra.feature.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sebasdiamont.veyra.core.designsystem.component.VeyraAmbientBackground
import com.sebasdiamont.veyra.core.designsystem.component.VeyraDomainBadge
import com.sebasdiamont.veyra.core.designsystem.component.VeyraIconSquircle
import com.sebasdiamont.veyra.core.designsystem.component.VeyraStatusPill
import com.sebasdiamont.veyra.core.designsystem.component.veyraMinimalSurface
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme
import com.sebasdiamont.veyra.core.engine.ActiveExtensionPopup
import com.sebasdiamont.veyra.core.engine.BrowserExtensionInfo
import com.sebasdiamont.veyra.core.engine.GeckoWebExtensionManager
import com.sebasdiamont.veyra.core.engine.PendingExtensionInstallPrompt
import org.mozilla.geckoview.GeckoView

/**
 * Kiwi Browser-inspired minimalist WebExtensions manager supporting real GeckoView `.xpi` sideloading,
 * remote `.xpi` URL install, Developer Mode, AMO storefront browsing, private-mode toggles,
 * extension popups, and option pages.
 */
@Composable
fun ExtensionsScreen(
  extensions: List<BrowserExtensionInfo>,
  developerMode: Boolean,
  isBusy: Boolean,
  pendingInstallPrompt: PendingExtensionInstallPrompt?,
  activePopup: ActiveExtensionPopup?,
  onNavigateBack: () -> Unit,
  onRefresh: () -> Unit,
  onToggleDeveloperMode: (Boolean) -> Unit,
  onInstallFromDocument: (Uri) -> Unit,
  onInstallFromUrl: (String) -> Unit,
  onOpenStorefront: (String) -> Unit,
  onSetEnabled: (String, Boolean) -> Unit,
  onSetPrivateAllowed: (String, Boolean) -> Unit,
  onUninstall: (String) -> Unit,
  onUpdateAll: () -> Unit,
  onTriggerAction: (String) -> Unit,
  onOpenOptions: (String) -> Unit,
  onAnswerInstallPrompt: (allow: Boolean, allowInPrivate: Boolean) -> Unit,
  onDismissPopup: () -> Unit,
  contentPadding: PaddingValues = PaddingValues(0.dp),
  modifier: Modifier = Modifier,
) {
  var showUrlDialog by remember { mutableStateOf(false) }

  val xpiPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) onInstallFromDocument(uri)
    }

  LaunchedEffect(Unit) { onRefresh() }

  VeyraAmbientBackground(modifier = modifier) {
    Box(modifier = Modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.TopCenter) {
      Column(modifier = Modifier.fillMaxSize().widthIn(max = 720.dp)) {
        // Minimalist Top Bar
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = Color.Transparent,
            modifier = Modifier.size(48.dp).veyraMinimalSurface(cornerRadius = 24.dp),
          ) {
            IconButton(
              onClick = onNavigateBack,
              modifier = Modifier.testTag("extensions_back_button"),
            ) {
              Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
            }
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Extensiones",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text =
                if (extensions.isEmpty()) "Compatible con paquetes .xpi de Gecko"
                else "${extensions.count { it.enabled }} activas · ${extensions.size} instaladas",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (developerMode && extensions.isNotEmpty()) {
            Surface(
              shape = CircleShape,
              color = Color.Transparent,
              modifier = Modifier.size(48.dp).veyraMinimalSurface(cornerRadius = 24.dp),
            ) {
              IconButton(
                onClick = onUpdateAll,
                enabled = !isBusy,
                modifier = Modifier.testTag("extensions_update_all_button"),
              ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Buscar actualizaciones")
              }
            }
          }
        }

        if (isBusy) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        LazyColumn(
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          // Kiwi-style action deck: Load .xpi file, Install URL, Storefront, Developer Mode
          item(key = "ext_controls", contentType = "controls") {
            Surface(
              modifier = Modifier.fillMaxWidth().veyraMinimalSurface(),
              shape = RoundedCornerShape(VeyraTheme.uiStyle.cardRadius()),
              color = Color.Transparent,
              contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "Modo desarrollador",
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.Medium,
                    )
                    Text(
                      text = "Permite cargar archivos .xpi locales, URLs directas y actualizar manualmente.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Switch(
                    checked = developerMode,
                    onCheckedChange = onToggleDeveloperMode,
                    modifier = Modifier.testTag("extensions_dev_mode_switch"),
                  )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  FilledTonalButton(
                    onClick = {
                      xpiPickerLauncher.launch(
                        arrayOf(
                          "application/x-xpinstall",
                          "application/zip",
                          "application/octet-stream",
                          "*/*",
                        )
                      )
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier =
                      Modifier.weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("extensions_pick_xpi_button"),
                  ) {
                    Icon(
                      Icons.Outlined.FolderOpen,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(6.dp))
                    Text("Cargar .xpi", maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }

                  OutlinedButton(
                    onClick = {
                      onOpenStorefront(GeckoWebExtensionManager.MOZILLA_ADDONS_ANDROID_URL)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier =
                      Modifier.weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("extensions_store_button"),
                  ) {
                    Icon(
                      Icons.AutoMirrored.Rounded.OpenInNew,
                      contentDescription = null,
                      modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.size(6.dp))
                    Text("Add-ons", maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }

                if (developerMode) {
                  OutlinedButton(
                    onClick = { showUrlDialog = true },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier =
                      Modifier.fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("extensions_install_url_button"),
                  ) {
                    Icon(
                      Icons.Outlined.Link,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text("Instalar desde URL directa (.xpi)")
                  }
                }
              }
            }
          }

          if (extensions.isEmpty()) {
            item(key = "ext_empty", contentType = "empty") {
              Surface(
                modifier = Modifier.fillMaxWidth().veyraMinimalSurface(),
                shape = RoundedCornerShape(VeyraTheme.uiStyle.cardRadius()),
                color = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(28.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  VeyraIconSquircle(
                    icon = Icons.Outlined.Extension,
                    tint = MaterialTheme.colorScheme.primary,
                    size = 56.dp,
                    iconSize = 26.dp,
                  )
                  Text(
                    text = "Sin extensiones instaladas",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text =
                      "Explora Mozilla Add-ons para Android o importa un archivo .xpi local como uBlock Origin o Dark Reader.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                  )
                }
              }
            }
          } else {
            items(extensions, key = { it.id }, contentType = { "extension" }) { ext ->
              ExtensionItemCard(
                ext = ext,
                onToggleEnabled = { onSetEnabled(ext.id, it) },
                onTogglePrivate = { onSetPrivateAllowed(ext.id, it) },
                onOpenAction = { onTriggerAction(ext.id) },
                onOpenOptions = { onOpenOptions(ext.id) },
                onUninstall = { onUninstall(ext.id) },
              )
            }
          }
        }
      }
    }
  }

  if (showUrlDialog) {
    InstallExtensionUrlDialog(
      onInstall = { url ->
        showUrlDialog = false
        onInstallFromUrl(url)
      },
      onDismiss = { showUrlDialog = false },
    )
  }

  pendingInstallPrompt?.let { prompt ->
    ExtensionInstallPromptDialog(
      prompt = prompt,
      onDecision = onAnswerInstallPrompt,
    )
  }

  activePopup?.let { popup ->
    ExtensionPopupDialog(
      popup = popup,
      onDismiss = onDismissPopup,
    )
  }
}

@Composable
private fun ExtensionItemCard(
  ext: BrowserExtensionInfo,
  onToggleEnabled: (Boolean) -> Unit,
  onTogglePrivate: (Boolean) -> Unit,
  onOpenAction: () -> Unit,
  onOpenOptions: () -> Unit,
  onUninstall: () -> Unit,
) {
  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .veyraMinimalSurface()
        .testTag("extension_card_${ext.id}"),
    shape = RoundedCornerShape(VeyraTheme.uiStyle.cardRadius()),
    color = Color.Transparent,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        val iconBmp = ext.icon
        if (iconBmp != null && !iconBmp.isRecycled) {
          Image(
            bitmap = iconBmp.asImageBitmap(),
            contentDescription = ext.name,
            contentScale = ContentScale.Fit,
            modifier =
              Modifier.size(40.dp)
                .clip(RoundedCornerShape(VeyraTheme.uiStyle.iconTileRadius())),
          )
        } else {
          VeyraDomainBadge(
            label = ext.name,
            accentColor = MaterialTheme.colorScheme.primary,
            size = 40.dp,
          )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = ext.name,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            if (ext.version.isNotBlank()) {
              VeyraStatusPill(label = "v${ext.version}", dotColor = MaterialTheme.colorScheme.primary)
            }
          }
          if (ext.description.isNotBlank()) {
            Text(
              text = ext.description,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Switch(
          checked = ext.enabled,
          onCheckedChange = onToggleEnabled,
          modifier = Modifier.testTag("extension_toggle_${ext.id}"),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier =
            Modifier.heightIn(min = 48.dp)
              .clip(RoundedCornerShape(12.dp))
              .clickable { onTogglePrivate(!ext.allowedInPrivateBrowsing) }
              .padding(horizontal = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.VisibilityOff,
            contentDescription = null,
            tint =
              if (ext.allowedInPrivateBrowsing) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = if (ext.allowedInPrivateBrowsing) "Privado: Sí" else "Privado: No",
            style = MaterialTheme.typography.labelMedium,
            color =
              if (ext.allowedInPrivateBrowsing) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          if (ext.enabled && ext.hasAction) {
            TextButton(onClick = onOpenAction, modifier = Modifier.heightIn(min = 48.dp)) {
              Text("Abrir")
            }
          }
          if (!ext.optionsPageUrl.isNullOrBlank()) {
            IconButton(onClick = onOpenOptions) {
              Icon(
                Icons.Outlined.Settings,
                contentDescription = "Opciones de ${ext.name}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          IconButton(onClick = onUninstall) {
            Icon(
              Icons.Outlined.DeleteOutline,
              contentDescription = "Desinstalar ${ext.name}",
              tint = MaterialTheme.colorScheme.error,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun InstallExtensionUrlDialog(
  onInstall: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var url by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Instalar extensión (.xpi)") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Pega la URL directa del paquete .xpi (por ejemplo desde Mozilla Add-ons o GitHub Releases).",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = url,
          onValueChange = { url = it },
          label = { Text("URL .xpi") },
          placeholder = { Text("https://addons.mozilla.org/.../file.xpi") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("extension_url_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onInstall(url) },
        enabled = url.isNotBlank(),
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Instalar")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Cancelar")
      }
    },
  )
}

/** Quick-access Kiwi-style extension menu displayed right inside BrowserScreen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsQuickSheet(
  extensions: List<BrowserExtensionInfo>,
  onTriggerExtension: (String) -> Unit,
  onOpenOptions: (String) -> Unit,
  onOpenManager: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val activeList = remember(extensions) { extensions.filter { it.enabled } }

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Extensiones", style = MaterialTheme.typography.titleLarge)
        TextButton(
          onClick = {
            onDismiss()
            onOpenManager()
          },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("Gestionar (${extensions.size})")
        }
      }

      if (activeList.isEmpty()) {
        Surface(
          modifier = Modifier.fillMaxWidth().veyraMinimalSurface(),
          shape = RoundedCornerShape(VeyraTheme.uiStyle.cardRadius()),
          color = Color.Transparent,
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "No hay extensiones activas",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Medium,
            )
            Text(
              text = "Instala complementos .xpi desde el gestor o desde Mozilla Add-ons.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
            Button(
              onClick = {
                onDismiss()
                onOpenManager()
              },
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.size(6.dp))
              Text("Abrir gestor de extensiones")
            }
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(activeList, key = { it.id }) { ext ->
            Surface(
              onClick = {
                onDismiss()
                onTriggerExtension(ext.id)
              },
              modifier = Modifier.fillMaxWidth().veyraMinimalSurface(),
              shape = RoundedCornerShape(VeyraTheme.uiStyle.cardRadius()),
              color = Color.Transparent,
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                val bmp = ext.icon
                if (bmp != null && !bmp.isRecycled) {
                  Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = ext.name,
                    modifier =
                      Modifier.size(34.dp)
                        .clip(RoundedCornerShape(VeyraTheme.uiStyle.iconTileRadius())),
                  )
                } else {
                  VeyraDomainBadge(
                    label = ext.name,
                    accentColor = MaterialTheme.colorScheme.primary,
                    size = 34.dp,
                  )
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = ext.actionTitle ?: ext.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = if (ext.hasAction) "Toca para abrir ventana" else "Activa en segundo plano",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                ext.badgeText?.let { badge ->
                  VeyraStatusPill(label = badge, dotColor = MaterialTheme.colorScheme.primary)
                }
                if (!ext.optionsPageUrl.isNullOrBlank()) {
                  IconButton(
                    onClick = {
                      onDismiss()
                      onOpenOptions(ext.id)
                    },
                  ) {
                    Icon(
                      Icons.Outlined.Settings,
                      contentDescription = "Opciones",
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
}

@Composable
fun ExtensionInstallPromptDialog(
  prompt: PendingExtensionInstallPrompt,
  onDecision: (allow: Boolean, allowInPrivate: Boolean) -> Unit,
) {
  var allowPrivate by remember(prompt) { mutableStateOf(true) }
  AlertDialog(
    onDismissRequest = { onDecision(false, false) },
    title = { Text("¿Instalar ${prompt.name}?") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (prompt.version.isNotBlank()) {
          Text(
            text = "Versión ${prompt.version}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        val summaryPerms = (prompt.permissions + prompt.origins).distinct().take(6)
        if (summaryPerms.isNotEmpty()) {
          Text(
            text = "Permisos solicitados:\n" + summaryPerms.joinToString(separator = "\n") { "• $it" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          Text(
            text = "Esta extensión se ejecutará de forma aislada en el motor GeckoView.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .clickable { allowPrivate = !allowPrivate },
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(checked = allowPrivate, onCheckedChange = { allowPrivate = it })
          Text("Permitir en navegación privada", style = MaterialTheme.typography.bodySmall)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onDecision(true, allowPrivate) },
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Instalar")
      }
    },
    dismissButton = {
      TextButton(
        onClick = { onDecision(false, false) },
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Cancelar")
      }
    },
  )
}

@Composable
fun ExtensionPopupDialog(
  popup: ActiveExtensionPopup,
  onDismiss: () -> Unit,
) {
  val bgColorArgb = MaterialTheme.colorScheme.surface.toArgb()
  var viewRef by remember { mutableStateOf<GeckoView?>(null) }

  DisposableEffect(popup.session) {
    onDispose {
      viewRef?.releaseSession()
      viewRef = null
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 24.dp)
          .heightIn(min = 360.dp, max = 580.dp),
      shape = RoundedCornerShape(VeyraTheme.uiStyle.cardRadius()),
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = popup.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          IconButton(onClick = onDismiss) {
            Icon(Icons.Rounded.Close, contentDescription = "Cerrar ventana de extensión")
          }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AndroidView(
          factory = { context ->
            GeckoView(context).also { view ->
              view.setBackgroundColor(bgColorArgb)
              viewRef = view
              view.setSession(popup.session)
            }
          },
          update = { view ->
            if (view.session !== popup.session) {
              view.releaseSession()
              view.setSession(popup.session)
            }
          },
          modifier = Modifier.weight(1f).fillMaxWidth(),
        )
      }
    }
  }
}
