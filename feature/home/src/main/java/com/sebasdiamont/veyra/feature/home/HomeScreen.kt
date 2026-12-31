package com.sebasdiamont.veyra.feature.home

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sebasdiamont.veyra.core.designsystem.component.VeyraAmbientBackground
import com.sebasdiamont.veyra.core.designsystem.component.VeyraBrandMark
import com.sebasdiamont.veyra.core.designsystem.component.VeyraStatusPill
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraThemeMode
import com.sebasdiamont.veyra.core.engine.BrowserEngineState
import com.sebasdiamont.veyra.core.sync.AuthSessionState
import com.sebasdiamont.veyra.core.sync.SyncStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
  uiState: HomeUiState,
  themeMode: VeyraThemeMode,
  onCycleThemeMode: () -> Unit,
  onOpenArchitecture: () -> Unit,
  onSignInWithGoogle: (Context) -> Unit = {},
  onSignOut: () -> Unit = {},
  onRequestSync: () -> Unit = {},
  onConfirmClaimUnownedData: () -> Unit = {},
  onDeclineClaimUnownedData: () -> Unit = {},
  onReopenClaimPrompt: () -> Unit = {},
  onDismissAuthError: () -> Unit = {},
  onDismissAuthNotice: () -> Unit = {},
  openTabCount: Int = 0,
  onSubmitBrowserInput: (String) -> Boolean = { false },
  onOpenBrowser: () -> Unit = {},
  onOpenPrivateTab: () -> Unit = {},
  onOpenLibrary: () -> Unit = {},
  onOpenDownloads: () -> Unit = {},
  onOpenPrivacy: () -> Unit = {},
  onOpenSettings: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val focusManager = LocalFocusManager.current
  var visible by remember { mutableStateOf(false) }
  var omniboxText by remember { mutableStateOf("") }
  var isOmniboxFocused by remember { mutableStateOf(false) }
  var omniboxError by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(Unit) { visible = true }

  VeyraAmbientBackground(modifier = modifier) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier =
          Modifier.fillMaxSize()
            .widthIn(max = 600.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
      ) {
        // Header bar
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            VeyraBrandMark(contentDescription = "Logotipo de Veyra", size = 40.dp)
            Column {
              Text(
                text = "Veyra",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
              )
              Text(
                text = "v${uiState.appVersionName} · base modular",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          IconButton(
            onClick = onCycleThemeMode,
            modifier = Modifier.testTag("home_theme_toggle_button"),
          ) {
            AnimatedContent(
              targetState = themeMode,
              transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) },
              label = "theme_icon_transition",
            ) { mode ->
              val (icon, desc) =
                when (mode) {
                  VeyraThemeMode.SYSTEM ->
                    Icons.Rounded.BrightnessAuto to "Tema automático del sistema"
                  VeyraThemeMode.LIGHT -> Icons.Outlined.LightMode to "Tema claro activo"
                  VeyraThemeMode.DARK -> Icons.Outlined.DarkMode to "Tema oscuro activo"
                }
              Icon(
                imageVector = icon,
                contentDescription = desc,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }

        // Hero identity section
        AnimatedVisibility(
          visible = visible,
          enter =
            fadeIn(tween(320)) +
              slideInVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                initialOffsetY = { it / 6 },
              ),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            VeyraStatusPill(
              label = "ESQUELETO DE PRODUCCIÓN",
              dotColor = MaterialTheme.colorScheme.primary,
              containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
              contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )

            Text(
              text = "Una web más clara,\nsin ruido.",
              style = MaterialTheme.typography.displayMedium,
              color = MaterialTheme.colorScheme.onBackground,
            )

            Text(
              text =
                "Pantalla inicial provisional. La arquitectura base con GeckoView, Room y " +
                  "contratos de sincronización ya está lista para crecer por módulos.",
              style = MaterialTheme.typography.bodyLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Interactive omnibox connected to GeckoView BrowserScreen
        AnimatedVisibility(
          visible = visible,
          enter =
            fadeIn(tween(360, delayMillis = 60)) +
              slideInVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                initialOffsetY = { it / 5 },
              ),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 52.dp)
                  .testTag("provisional_omnibox_preview"),
              shape = CircleShape,
              color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
              border =
                BorderStroke(
                  width = if (isOmniboxFocused) 1.5.dp else 1.dp,
                  color =
                    if (omniboxError != null) {
                      MaterialTheme.colorScheme.error
                    } else if (isOmniboxFocused) {
                      MaterialTheme.colorScheme.primary
                    } else {
                      MaterialTheme.colorScheme.outlineVariant
                    },
                ),
              tonalElevation = 2.dp,
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector =
                    if (omniboxText.isBlank()) Icons.Rounded.Search else Icons.Rounded.Lock,
                  contentDescription = "Buscar o escribir dirección web",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
                Box(
                  modifier = Modifier.weight(1f).padding(vertical = 14.dp),
                  contentAlignment = Alignment.CenterStart,
                ) {
                  if (omniboxText.isEmpty()) {
                    Text(
                      text = "Buscar o escribir dirección web",
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  BasicTextField(
                    value = omniboxText,
                    onValueChange = { next ->
                      omniboxText = next
                      if (omniboxError != null) omniboxError = null
                    },
                    singleLine = true,
                    textStyle =
                      MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                      ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions =
                      KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go,
                      ),
                    keyboardActions =
                      KeyboardActions(
                        onGo = {
                          val query = omniboxText.trim()
                          if (query.isEmpty()) {
                            focusManager.clearFocus()
                            onOpenBrowser()
                          } else if (onSubmitBrowserInput(query)) {
                            omniboxError = null
                            omniboxText = ""
                            focusManager.clearFocus()
                          } else {
                            omniboxError = "Dirección no válida o esquema no permitido."
                          }
                        },
                      ),
                    modifier =
                      Modifier.fillMaxWidth()
                        .onFocusChanged { isOmniboxFocused = it.isFocused }
                        .testTag("home_omnibox_input"),
                  )
                }
                IconButton(
                  onClick = {
                    val query = omniboxText.trim()
                    if (query.isEmpty()) {
                      focusManager.clearFocus()
                      onOpenBrowser()
                    } else if (onSubmitBrowserInput(query)) {
                      omniboxError = null
                      omniboxText = ""
                      focusManager.clearFocus()
                    } else {
                      omniboxError = "Dirección no válida o esquema no permitido."
                    }
                  },
                  modifier = Modifier.testTag("home_omnibox_submit_button"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription =
                      if (omniboxText.isBlank()) "Abrir navegador" else "Navegar",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
            }

            if (omniboxError != null) {
              Text(
                text = omniboxError.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 16.dp).testTag("home_omnibox_error_text"),
              )
            } else if (openTabCount > 0) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.End,
              ) {
                TextButton(
                  onClick = onOpenBrowser,
                  modifier =
                    Modifier.heightIn(min = 48.dp).testTag("home_open_browser_button"),
                ) {
                  Text(
                    text =
                      if (openTabCount == 1) {
                        "Volver a 1 pestaña abierta"
                      } else {
                        "Volver a $openTabCount pestañas abiertas"
                      },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              AssistChip(
                onClick = onOpenPrivateTab,
                label = { Text("Privado") },
                leadingIcon = {
                  Icon(Icons.Outlined.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("home_quick_private"),
              )
              AssistChip(
                onClick = onOpenLibrary,
                label = { Text("Biblioteca") },
                leadingIcon = {
                  Icon(Icons.Outlined.Bookmarks, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("home_quick_library"),
              )
              AssistChip(
                onClick = onOpenDownloads,
                label = { Text("Descargas") },
                leadingIcon = {
                  Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("home_quick_downloads"),
              )
              AssistChip(
                onClick = onOpenPrivacy,
                label = { Text("Privacidad") },
                leadingIcon = {
                  Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("home_quick_privacy"),
              )
              AssistChip(
                onClick = onOpenSettings,
                label = { Text("Ajustes") },
                leadingIcon = {
                  Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("home_quick_settings"),
              )
            }
          }
        }

        // Live module foundation snapshot
        AnimatedVisibility(
          visible = visible,
          enter =
            fadeIn(tween(400, delayMillis = 110)) +
              slideInVertically(
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                initialOffsetY = { it / 5 },
              ),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
              text = "ESTADO DE LA BASE",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(start = 4.dp),
            )

            FoundationStatusCard(
              icon = Icons.Outlined.Memory,
              title = uiState.engineName,
              subtitle = "Motor v${uiState.engineVersion} · carga diferida (API 26+)",
              badge =
                when (uiState.engineState) {
                  BrowserEngineState.NotInitialized -> "En espera"
                  BrowserEngineState.Initializing -> "Iniciando"
                  BrowserEngineState.Ready -> "Activo"
                  is BrowserEngineState.Failed -> "Error"
                },
              badgeDotColor =
                when (uiState.engineState) {
                  BrowserEngineState.Ready -> MaterialTheme.colorScheme.tertiary
                  is BrowserEngineState.Failed -> MaterialTheme.colorScheme.error
                  else -> MaterialTheme.colorScheme.primary
                },
              modifier = Modifier.testTag("status_card_geckoview"),
            )

            FoundationStatusCard(
              icon = Icons.Outlined.Storage,
              title = "Room local",
              subtitle =
                if (uiState.activeOwnerUid != null) {
                  "${uiState.bookmarkCount} marcadores · ${uiState.historyCount} entradas (cuenta)"
                } else {
                  "${uiState.bookmarkCount} marcadores · ${uiState.historyCount} entradas (locales)"
                },
              badge = if (uiState.activeOwnerUid != null) "Cuenta" else "Local",
              badgeDotColor = MaterialTheme.colorScheme.tertiary,
              modifier = Modifier.testTag("status_card_room"),
            )

            FirebaseAccountCard(
              uiState = uiState,
              onSignInWithGoogle = { onSignInWithGoogle(context) },
              onSignOut = onSignOut,
              onRequestSync = onRequestSync,
              onReopenClaimPrompt = onReopenClaimPrompt,
              onDismissAuthError = onDismissAuthError,
              onDismissAuthNotice = onDismissAuthNotice,
              modifier = Modifier.testTag("status_card_firebase"),
            )
          }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Navigation action to secondary technical screen
        FilledTonalButton(
          onClick = onOpenArchitecture,
          modifier =
            Modifier.fillMaxWidth().height(52.dp).testTag("open_architecture_button"),
          shape = MaterialTheme.shapes.medium,
        ) {
          Icon(
            imageVector = Icons.Outlined.Layers,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = "Revisar arquitectura y apariencia",
            style = MaterialTheme.typography.labelLarge,
          )
          Spacer(modifier = Modifier.weight(1f))
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }

    uiState.pendingUnownedClaim?.let { claim ->
      ClaimUnownedDataDialog(
        claim = claim,
        isBusy = uiState.isClaimBusy,
        onConfirm = onConfirmClaimUnownedData,
        onDecline = onDeclineClaimUnownedData,
      )
    }
  }
}

@Composable
private fun FoundationStatusCard(
  icon: ImageVector,
  title: String,
  subtitle: String,
  badge: String,
  badgeDotColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.size(40.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      VeyraStatusPill(label = badge, dotColor = badgeDotColor)
    }
  }
}

@Composable
private fun FirebaseAccountCard(
  uiState: HomeUiState,
  onSignInWithGoogle: () -> Unit,
  onSignOut: () -> Unit,
  onRequestSync: () -> Unit,
  onReopenClaimPrompt: () -> Unit,
  onDismissAuthError: () -> Unit,
  onDismissAuthNotice: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val authState = uiState.authSessionState
  val signedIn = authState as? AuthSessionState.SignedIn
  val accountInitial =
    signedIn?.let {
      (it.displayName?.trim()?.firstOrNull() ?: it.email?.trim()?.firstOrNull())?.uppercaseChar()
    }
  val title =
    when (authState) {
      AuthSessionState.NotConfigured -> "Firebase Auth y Firestore"
      AuthSessionState.SignedOut -> "Cuenta de Veyra"
      is AuthSessionState.SignedIn ->
        authState.displayName?.takeIf { it.isNotBlank() } ?: "Cuenta de Google"
    }
  val subtitle =
    when (authState) {
      AuthSessionState.NotConfigured -> "Contratos definidos sin credenciales ficticias"
      AuthSessionState.SignedOut ->
        if (uiState.isOnline) {
          "Sin sesión · navegación y datos locales activos"
        } else {
          "Sin conexión · modo local activo en este dispositivo"
        }
      is AuthSessionState.SignedIn ->
        authState.email?.takeIf { it.isNotBlank() } ?: "ID: ${authState.uid.take(10)}…"
    }
  val isOffline = !uiState.isOnline || uiState.syncStatus is SyncStatus.Offline
  val (badge, badgeDotColor) =
    when (authState) {
      AuthSessionState.NotConfigured ->
        "Pendiente" to MaterialTheme.colorScheme.outline
      AuthSessionState.SignedOut ->
        if (uiState.isOnline) {
          "Local" to MaterialTheme.colorScheme.primary
        } else {
          "Sin conexión" to MaterialTheme.colorScheme.outline
        }
      is AuthSessionState.SignedIn ->
        when (uiState.syncStatus) {
          SyncStatus.Syncing ->
            "Sincronizando" to MaterialTheme.colorScheme.primary
          is SyncStatus.Error ->
            if (isOffline) {
              "Sin conexión" to MaterialTheme.colorScheme.outline
            } else {
              "Error" to MaterialTheme.colorScheme.error
            }
          SyncStatus.Offline ->
            "Sin conexión" to MaterialTheme.colorScheme.outline
          else ->
            when {
              isOffline -> "Sin conexión" to MaterialTheme.colorScheme.outline
              uiState.pendingSyncCount > 0 ->
                "Cambios pendientes" to MaterialTheme.colorScheme.secondary
              uiState.syncStatus is SyncStatus.Synced || uiState.lastSyncedAtMillis != null ->
                "Sincronizado" to MaterialTheme.colorScheme.tertiary
              else ->
                "Sesión activa" to MaterialTheme.colorScheme.tertiary
            }
        }
    }

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = if (signedIn != null) CircleShape else MaterialTheme.shapes.small,
          color =
            if (signedIn != null) {
              MaterialTheme.colorScheme.primaryContainer
            } else {
              MaterialTheme.colorScheme.surfaceContainerHigh
            },
          modifier = Modifier.size(40.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            if (signedIn != null && accountInitial != null) {
              Text(
                text = accountInitial.toString(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            } else {
              Icon(
                imageVector =
                  if (authState == AuthSessionState.NotConfigured) {
                    Icons.Outlined.CloudOff
                  } else {
                    Icons.Outlined.AccountCircle
                  },
                contentDescription = null,
                tint =
                  if (authState == AuthSessionState.NotConfigured) {
                    MaterialTheme.colorScheme.outline
                  } else {
                    MaterialTheme.colorScheme.primary
                  },
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        VeyraStatusPill(
          label = badge,
          dotColor = badgeDotColor,
          modifier = Modifier.testTag("sync_status_pill"),
        )
      }

      if (uiState.authErrorMessage != null) {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("auth_error_banner"),
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.ErrorOutline,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = uiState.authErrorMessage,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = onDismissAuthError,
              modifier = Modifier.testTag("auth_error_dismiss_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Cerrar mensaje de error",
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      } else if (uiState.authStatusNotice != null) {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("auth_notice_banner"),
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.CheckCircle,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = uiState.authStatusNotice,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = onDismissAuthNotice,
              modifier = Modifier.testTag("auth_notice_dismiss_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Cerrar aviso",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }

      if (uiState.isUnownedClaimDeclinedForSession && signedIn != null) {
        val totalUnowned = uiState.unownedBookmarkCount + uiState.unownedHistoryCount
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "$totalUnowned datos locales sin vincular",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.weight(1f),
            )
            TextButton(
              onClick = onReopenClaimPrompt,
              modifier = Modifier.heightIn(min = 48.dp).testTag("claim_unowned_reopen_button"),
            ) {
              Text(text = "Incorporar", style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

      when (authState) {
        AuthSessionState.SignedOut -> {
          Button(
            onClick = onSignInWithGoogle,
            enabled = !uiState.isAuthBusy && !uiState.isClaimBusy,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("google_sign_in_button"),
            shape = MaterialTheme.shapes.small,
          ) {
            if (uiState.isAuthBusy) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
              )
              Spacer(modifier = Modifier.size(10.dp))
              Text(
                text = "Conectando con Google...",
                style = MaterialTheme.typography.labelLarge,
              )
            } else {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Login,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.size(8.dp))
              Text(
                text = "Iniciar sesión con Google",
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }
        }

        is AuthSessionState.SignedIn -> {
          val isSyncing = uiState.syncStatus is SyncStatus.Syncing
          val isSyncError = uiState.syncStatus is SyncStatus.Error && !isOffline
          val lastSyncFormatted = uiState.lastSyncedAtMillis?.let { formatSyncTimestamp(it) }

          SyncStatusPanel(
            uiState = uiState,
            isOffline = isOffline,
            lastSyncFormatted = lastSyncFormatted,
            modifier = Modifier.testTag("sync_status_panel"),
          )

          FilledTonalButton(
            onClick = onRequestSync,
            enabled = !uiState.isAuthBusy && !uiState.isClaimBusy && !isSyncing,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("sync_now_button"),
            shape = MaterialTheme.shapes.small,
          ) {
            if (isSyncing) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
              )
              Spacer(modifier = Modifier.size(10.dp))
              Text(
                text = "Sincronizando...",
                style = MaterialTheme.typography.labelLarge,
              )
            } else {
              Icon(
                imageVector = Icons.Rounded.Sync,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.size(8.dp))
              Text(
                text = if (isSyncError || isOffline) "Reintentar" else "Sincronizar ahora",
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }

          OutlinedButton(
            onClick = onSignOut,
            enabled = !uiState.isAuthBusy && !uiState.isClaimBusy && !isSyncing,
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("google_sign_out_button"),
            shape = MaterialTheme.shapes.small,
          ) {
            if (uiState.isAuthBusy) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.size(10.dp))
              Text(
                text = "Cerrando sesión...",
                style = MaterialTheme.typography.labelLarge,
              )
            } else {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Logout,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.size(8.dp))
              Text(
                text = "Cerrar sesión",
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }
        }

        AuthSessionState.NotConfigured -> {
          Text(
            text = "Firebase no está inicializado en esta compilación.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun ClaimUnownedDataDialog(
  claim: PendingUnownedClaim,
  isBusy: Boolean,
  onConfirm: () -> Unit,
  onDecline: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = {
      if (!isBusy) onDecline()
    },
    modifier = Modifier.testTag("claim_unowned_dialog"),
    icon = {
      Icon(
        imageVector = Icons.Outlined.CloudUpload,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = {
      Text(
        text = "¿Incorporar datos locales a tu cuenta?",
        style = MaterialTheme.typography.headlineSmall,
      )
    },
    text = {
      Text(
        text =
          "Tienes ${claim.unownedBookmarkCount} marcadores y ${claim.unownedHistoryCount} entradas de historial guardados sin cuenta en este dispositivo.\n\n" +
            "Puedes incorporarlos a ${claim.accountLabel} o mantenerlos solo en este dispositivo sin eliminarlos. No se mezclarán datos de otras cuentas.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        enabled = !isBusy,
        modifier = Modifier.heightIn(min = 48.dp).testTag("claim_unowned_confirm_button"),
      ) {
        if (isBusy) {
          CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(text = "Incorporando...")
        } else {
          Text(text = "Incorporar a mi cuenta")
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDecline,
        enabled = !isBusy,
        modifier = Modifier.heightIn(min = 48.dp).testTag("claim_unowned_decline_button"),
      ) {
        Text(text = "Mantener solo locales")
      }
    },
  )
}

@Composable
private fun SyncStatusPanel(
  uiState: HomeUiState,
  isOffline: Boolean,
  lastSyncFormatted: String?,
  modifier: Modifier = Modifier,
) {
  val status = uiState.syncStatus
  val pendingCount = uiState.pendingSyncCount

  val (containerColor, contentColor, icon) =
    when {
      status is SyncStatus.Syncing ->
        Triple(
          MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
          MaterialTheme.colorScheme.onPrimaryContainer,
          null,
        )
      isOffline ->
        Triple(
          MaterialTheme.colorScheme.surfaceContainerHigh,
          MaterialTheme.colorScheme.onSurfaceVariant,
          Icons.Outlined.CloudOff,
        )
      status is SyncStatus.Error ->
        Triple(
          MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
          MaterialTheme.colorScheme.onErrorContainer,
          Icons.Outlined.ErrorOutline,
        )
      pendingCount > 0 ->
        Triple(
          MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
          MaterialTheme.colorScheme.onSecondaryContainer,
          Icons.Outlined.CloudUpload,
        )
      status is SyncStatus.Synced || lastSyncFormatted != null ->
        Triple(
          MaterialTheme.colorScheme.surfaceContainerHigh,
          MaterialTheme.colorScheme.onSurfaceVariant,
          Icons.Outlined.CloudDone,
        )
      else ->
        Triple(
          MaterialTheme.colorScheme.surfaceContainerHigh,
          MaterialTheme.colorScheme.onSurfaceVariant,
          Icons.Outlined.CloudDone,
        )
    }

  val primaryText =
    when {
      status is SyncStatus.Syncing -> "Sincronizando marcadores e historial..."
      isOffline && pendingCount > 0 ->
        "Sin conexión · $pendingCount cambios locales pendientes"
      isOffline -> "Sin conexión · datos guardados en este dispositivo"
      status is SyncStatus.Error -> status.message
      pendingCount > 0 -> "$pendingCount cambios pendientes por sincronizar"
      status is SyncStatus.Synced ->
        "Sincronizado (${status.uploadedCount} subidos · ${status.downloadedCount} recibidos)"
      lastSyncFormatted != null -> "Sincronizado al día"
      else -> "Listo para sincronizar con tu cuenta"
    }

  val primaryTag =
    when {
      status is SyncStatus.Error && !isOffline -> "sync_error_text"
      status is SyncStatus.Synced || lastSyncFormatted != null -> "sync_summary_text"
      else -> "sync_detail_text"
    }

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.small,
    color = containerColor,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint =
            if (status is SyncStatus.Error && !isOffline) {
              MaterialTheme.colorScheme.onErrorContainer
            } else {
              MaterialTheme.colorScheme.primary
            },
          modifier = Modifier.size(18.dp),
        )
      } else {
        CircularProgressIndicator(
          modifier = Modifier.size(18.dp),
          strokeWidth = 2.dp,
          color = MaterialTheme.colorScheme.primary,
        )
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = primaryText,
          style = MaterialTheme.typography.bodySmall,
          color = contentColor,
          modifier = Modifier.testTag(primaryTag),
        )
        if (lastSyncFormatted != null && status !is SyncStatus.Syncing) {
          Text(
            text = "Última sincronización: $lastSyncFormatted",
            style = MaterialTheme.typography.labelSmall,
            color = contentColor.copy(alpha = 0.8f),
            modifier = Modifier.testTag("sync_last_time_text"),
          )
        }
      }
    }
  }
}

private fun formatSyncTimestamp(timestampMillis: Long): String {
  val formatter = SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault())
  return formatter.format(Date(timestampMillis))
}
