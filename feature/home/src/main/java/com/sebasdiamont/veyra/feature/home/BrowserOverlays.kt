package com.sebasdiamont.veyra.feature.home

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CircleShape
import com.sebasdiamont.veyra.core.data.preferences.ReaderThemeMode
import com.sebasdiamont.veyra.core.designsystem.component.VeyraIconSquircle
import com.sebasdiamont.veyra.core.designsystem.component.VeyraStatusPill
import com.sebasdiamont.veyra.core.designsystem.component.veyraMinimalSurface
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme
import com.sebasdiamont.veyra.core.engine.BrowserSecurityState
import com.sebasdiamont.veyra.core.engine.BrowserSecurityStatus
import com.sebasdiamont.veyra.core.engine.ChoicePromptMode
import com.sebasdiamont.veyra.core.engine.FindInPageState
import com.sebasdiamont.veyra.core.engine.PageContextMenuTarget
import com.sebasdiamont.veyra.core.engine.PageTranslationState
import com.sebasdiamont.veyra.core.engine.PendingPermissionPrompt
import com.sebasdiamont.veyra.core.engine.PendingWebPrompt
import com.sebasdiamont.veyra.core.engine.ReaderBlock
import com.sebasdiamont.veyra.core.engine.TextSelectionTarget
import com.sebasdiamont.veyra.core.engine.TranslationLanguageOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FindInPageBar(
  findState: FindInPageState,
  onQueryChange: (String) -> Unit,
  onFindNext: (String) -> Unit,
  onFindPrev: (String) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var localQuery by remember(findState.isActive) { mutableStateOf(findState.query) }
  Surface(
    modifier = modifier.fillMaxWidth().testTag("find_in_page_bar"),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    tonalElevation = 3.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Surface(
        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
          Box(modifier = Modifier.weight(1f)) {
            if (localQuery.isEmpty()) {
              Text(
                text = "Buscar en la página",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            BasicTextField(
              value = localQuery,
              onValueChange = {
                localQuery = it
                onQueryChange(it)
              },
              singleLine = true,
              textStyle =
                MaterialTheme.typography.bodyMedium.copy(
                  color = MaterialTheme.colorScheme.onSurface
                ),
              cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
              keyboardActions = KeyboardActions(onSearch = { onFindNext(localQuery) }),
              modifier = Modifier.fillMaxWidth().testTag("find_in_page_input"),
            )
          }
          if (localQuery.isNotBlank()) {
            val counterText =
              if (findState.totalMatches > 0) {
                "${findState.currentMatch}/${findState.totalMatches}"
              } else {
                "0/0"
              }
            Text(
              text = counterText,
              style = MaterialTheme.typography.labelSmall,
              color =
                if (findState.totalMatches > 0) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.error
                },
            )
          }
        }
      }
      IconButton(
        onClick = { onFindPrev(localQuery) },
        enabled = localQuery.isNotBlank(),
        modifier = Modifier.testTag("find_prev_button"),
      ) {
        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Anterior coincidencia")
      }
      IconButton(
        onClick = { onFindNext(localQuery) },
        enabled = localQuery.isNotBlank(),
        modifier = Modifier.testTag("find_next_button"),
      ) {
        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Siguiente coincidencia")
      }
      IconButton(onClick = onClose, modifier = Modifier.testTag("find_close_button")) {
        Icon(Icons.Rounded.Close, contentDescription = "Cerrar búsqueda en página")
      }
    }
  }
}

@Composable
fun SecurityDetailsDialog(
  url: String,
  security: BrowserSecurityState,
  blockedTrackersCount: Int,
  isPrivate: Boolean,
  onClearSiteData: () -> Unit,
  onDismiss: () -> Unit,
) {
  val isDark = VeyraTheme.extendedColors.isDark
  val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
  val (title, description, icon, tint) =
    when (security.status) {
      BrowserSecurityStatus.SECURE ->
        Quad(
          "Conexión segura (HTTPS)",
          "La comunicación con este sitio está cifrada.",
          Icons.Rounded.Lock,
          MaterialTheme.colorScheme.tertiary,
        )
      BrowserSecurityStatus.MIXED_CONTENT ->
        Quad(
          "Contenido mixto",
          "Esta página HTTPS incluye recursos cargados sin cifrar.",
          Icons.Outlined.WarningAmber,
          MaterialTheme.colorScheme.error,
        )
      BrowserSecurityStatus.SECURITY_EXCEPTION ->
        Quad(
          "Advertencia de certificado",
          "Se detectó una excepción de seguridad en el certificado de este sitio.",
          Icons.Outlined.WarningAmber,
          MaterialTheme.colorScheme.error,
        )
      BrowserSecurityStatus.INSECURE ->
        Quad(
          "Conexión no segura (HTTP)",
          "Evita ingresar contraseñas o datos sensibles en esta página.",
          Icons.Outlined.WarningAmber,
          MaterialTheme.colorScheme.error,
        )
      BrowserSecurityStatus.UNKNOWN ->
        Quad(
          "Información del sitio",
          "No hay detalles de cifrado disponibles para esta dirección.",
          Icons.Outlined.Info,
          MaterialTheme.colorScheme.primary,
        )
    }

  val statusBadgeLabel =
    when (security.status) {
      BrowserSecurityStatus.SECURE -> "Cifrado activo"
      BrowserSecurityStatus.MIXED_CONTENT -> "Mixto"
      BrowserSecurityStatus.SECURITY_EXCEPTION -> "Certificado"
      BrowserSecurityStatus.INSECURE -> "Sin cifrar"
      BrowserSecurityStatus.UNKNOWN -> "Información"
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(26.dp),
    icon = {
      VeyraIconSquircle(
        icon = icon,
        tint = tint,
        size = 48.dp,
        iconSize = 24.dp,
        cornerRadius = 15.dp,
      )
    },
    title = {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(text = title, style = MaterialTheme.typography.titleLarge)
        VeyraStatusPill(label = statusBadgeLabel, dotColor = tint)
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text = description, style = MaterialTheme.typography.bodyMedium)

        // Brave Shields-inspired privacy readout card
        val shieldAccent =
          if (blockedTrackersCount > 0) MaterialTheme.colorScheme.tertiary
          else MaterialTheme.colorScheme.primary
        Surface(
          modifier =
            Modifier.fillMaxWidth()
              .veyraMinimalSurface(
                cornerRadius = 18.dp,
                containerColor = shieldAccent.copy(alpha = if (isDark) 0.14f else 0.08f),
              ),
          shape = RoundedCornerShape(18.dp),
          color = Color.Transparent,
          contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            VeyraIconSquircle(
              icon = Icons.Outlined.Shield,
              tint = shieldAccent,
              size = 44.dp,
              iconSize = 22.dp,
              cornerRadius = 14.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = blockedTrackersCount.toString(),
                  style = MaterialTheme.typography.headlineMedium,
                  fontWeight = FontWeight.Bold,
                  color = shieldAccent,
                )
                Text(
                  text = if (blockedTrackersCount == 1) "rastreador bloqueado" else "rastreadores bloqueados",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.padding(bottom = 4.dp),
                )
              }
              Text(
                text =
                  if (isPrivate) "Pestaña privada · sin historial ni cookies persistentes"
                  else "Escudo activo de GeckoView en esta pestaña",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        if (security.host?.isNotBlank() == true || url.isNotBlank()) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = security.host ?: url,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        security.certificate?.let { cert ->
          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .veyraMinimalSurface(cornerRadius = 16.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = "Detalles del certificado",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
              )
              cert.subject?.let {
                Text("Titular: $it", style = MaterialTheme.typography.bodySmall)
              }
              cert.issuer?.let {
                Text(
                  "Emisor: $it",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              val validFrom = cert.validFromMillis
              val validTo = cert.validToMillis
              if (validFrom != null && validTo != null) {
                Text(
                  "Vigencia: ${dateFormat.format(Date(validFrom))} – ${dateFormat.format(Date(validTo))}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Listo")
      }
    },
    dismissButton = {
      if (!security.host.isNullOrBlank()) {
        TextButton(
          onClick = {
            onClearSiteData()
            onDismiss()
          },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("Limpiar sitio")
        }
      }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageContextMenuSheet(
  target: PageContextMenuTarget,
  onOpenInNewTab: (String) -> Unit,
  onOpenInBackgroundTab: (String) -> Unit,
  onOpenExternalApp: (String) -> Unit,
  onCopyText: (String) -> Unit,
  onShareText: (String) -> Unit,
  onSearchTerm: (String) -> Unit,
  onSaveToReadingList: (String, String) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val primaryUri = target.linkUri ?: target.srcUri.orEmpty()
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text =
          when {
            target.linkUri != null -> target.linkText?.takeIf { it.isNotBlank() } ?: "Enlace"
            target.isImage -> target.altText?.takeIf { it.isNotBlank() } ?: "Imagen"
            else -> "Opciones del elemento"
          },
        style = MaterialTheme.typography.titleMedium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (primaryUri.isNotBlank()) {
        Text(
          text = primaryUri,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(modifier = Modifier.height(4.dp))

      val linkUri = target.linkUri
      if (linkUri != null) {
        SheetActionRow(Icons.Rounded.Tab, "Abrir en nueva pestaña") {
          onOpenInNewTab(linkUri)
          onDismiss()
        }
        SheetActionRow(Icons.Rounded.Tab, "Abrir en pestaña en segundo plano") {
          onOpenInBackgroundTab(linkUri)
          onDismiss()
        }
        SheetActionRow(Icons.Outlined.Download, "Guardar enlace en lista de lectura") {
          onSaveToReadingList(target.linkText?.ifBlank { linkUri } ?: linkUri, linkUri)
          onDismiss()
        }
      }
      val srcUri = target.srcUri
      if (srcUri != null && target.isImage) {
        SheetActionRow(Icons.Rounded.Search, "Buscar esta imagen en la web") {
          onSearchTerm(target.altText?.takeIf { it.isNotBlank() } ?: srcUri)
          onDismiss()
        }
        SheetActionRow(Icons.AutoMirrored.Rounded.OpenInNew, "Abrir imagen en nueva pestaña") {
          onOpenInNewTab(srcUri)
          onDismiss()
        }
      }
      if (primaryUri.isNotBlank()) {
        SheetActionRow(Icons.Outlined.ContentCopy, "Copiar dirección") {
          onCopyText(primaryUri)
          onDismiss()
        }
        SheetActionRow(Icons.Outlined.Share, "Compartir dirección") {
          onShareText(primaryUri)
          onDismiss()
        }
        SheetActionRow(Icons.AutoMirrored.Rounded.OpenInNew, "Abrir en aplicación externa") {
          onOpenExternalApp(primaryUri)
          onDismiss()
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextSelectionSheet(
  target: TextSelectionTarget,
  onCopy: (String) -> Unit,
  onShare: (String) -> Unit,
  onSearch: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "Texto seleccionado",
        style = MaterialTheme.typography.titleMedium,
      )
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = target.text,
          style = MaterialTheme.typography.bodyMedium,
          maxLines = 4,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(12.dp),
        )
      }
      SheetActionRow(Icons.Outlined.ContentCopy, "Copiar") {
        onCopy(target.text)
        onDismiss()
      }
      SheetActionRow(Icons.Outlined.Share, "Compartir") {
        onShare(target.text)
        onDismiss()
      }
      SheetActionRow(Icons.Rounded.Search, "Buscar en la web") {
        onSearch(target.text)
        onDismiss()
      }
    }
  }
}

@Composable
fun ChromeTranslationBar(
  translationState: PageTranslationState,
  availableLanguages: List<TranslationLanguageOption>,
  defaultTargetLang: String,
  onTranslate: (sourceLang: String?, targetLang: String) -> Unit,
  onRestoreOriginal: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var sourceLang by remember(translationState.selectedSourceLang) {
    mutableStateOf(translationState.selectedSourceLang.ifBlank { "auto" })
  }
  var targetLang by remember(translationState.targetLang, defaultTargetLang) {
    mutableStateOf(translationState.targetLang.ifBlank { defaultTargetLang.ifBlank { "es" } })
  }
  var showSourceMenu by remember { mutableStateOf(false) }
  var showTargetMenu by remember { mutableStateOf(false) }

  val sourceOptions =
    remember(availableLanguages) {
      listOf(TranslationLanguageOption("auto", "Detectar idioma")) + availableLanguages
    }
  val sourceLabel =
    remember(sourceLang, sourceOptions, translationState.detectedSourceLang) {
      if (sourceLang.equals("auto", ignoreCase = true)) {
        val detected = translationState.detectedSourceLang
        if (!detected.isNullOrBlank()) {
          val match = availableLanguages.firstOrNull { it.code.equals(detected, ignoreCase = true) }
          "Detectar (${match?.displayName ?: detected.uppercase()})"
        } else {
          "Detectar"
        }
      } else {
        sourceOptions.firstOrNull { it.code.equals(sourceLang, ignoreCase = true) }?.displayName
          ?: sourceLang.uppercase()
      }
    }
  val targetLabel =
    remember(targetLang, availableLanguages) {
      availableLanguages.firstOrNull { it.code.equals(targetLang, ignoreCase = true) }?.displayName
        ?: targetLang.uppercase()
    }

  Surface(
    modifier = modifier.fillMaxWidth().testTag("chrome_translation_bar"),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    tonalElevation = 2.dp,
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Translate,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )

        // Source language picker
        Box {
          TextButton(
            onClick = { showSourceMenu = true },
            modifier = Modifier.heightIn(min = 48.dp).testTag("translate_source_button"),
            contentPadding = PaddingValues(horizontal = 8.dp),
          ) {
            Text(
              text = sourceLabel,
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Icon(
              Icons.Rounded.KeyboardArrowDown,
              contentDescription = "Elegir idioma de origen",
              modifier = Modifier.size(16.dp),
            )
          }
          DropdownMenu(
            expanded = showSourceMenu,
            onDismissRequest = { showSourceMenu = false },
          ) {
            sourceOptions.forEach { option ->
              DropdownMenuItem(
                text = { Text(option.displayName) },
                onClick = {
                  showSourceMenu = false
                  sourceLang = option.code
                  onTranslate(option.code, targetLang)
                },
              )
            }
          }
        }

        Text(
          text = "→",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Target language picker
        Box(modifier = Modifier.weight(1f)) {
          TextButton(
            onClick = { showTargetMenu = true },
            modifier = Modifier.heightIn(min = 48.dp).testTag("translate_target_button"),
            contentPadding = PaddingValues(horizontal = 8.dp),
          ) {
            Text(
              text = targetLabel,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Icon(
              Icons.Rounded.KeyboardArrowDown,
              contentDescription = "Elegir idioma de destino",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(16.dp),
            )
          }
          DropdownMenu(
            expanded = showTargetMenu,
            onDismissRequest = { showTargetMenu = false },
          ) {
            availableLanguages.forEach { option ->
              DropdownMenuItem(
                text = { Text(option.displayName) },
                onClick = {
                  showTargetMenu = false
                  targetLang = option.code
                  onTranslate(sourceLang, option.code)
                },
              )
            }
          }
        }

        IconButton(
          onClick = onClose,
          modifier = Modifier.testTag("translate_close_button"),
        ) {
          Icon(
            Icons.Rounded.Close,
            contentDescription = "Cerrar barra de traducción",
            modifier = Modifier.size(18.dp),
          )
        }
      }

      // Toggle pills: Original / Traducido + status/retry
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = !translationState.isTranslated && !translationState.isTranslating,
          onClick = { if (translationState.isTranslated || translationState.isTranslating) onRestoreOriginal() },
          label = { Text("Original") },
          modifier = Modifier.heightIn(min = 48.dp).testTag("translate_original_chip"),
        )
        FilterChip(
          selected = translationState.isTranslated || translationState.isTranslating,
          onClick = { onTranslate(sourceLang, targetLang) },
          label = {
            Text(
              if (translationState.isTranslating) "Traduciendo…" else "Traducido",
            )
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("translate_apply_chip"),
        )
        Spacer(modifier = Modifier.weight(1f))
        if (translationState.errorMessage != null) {
          TextButton(
            onClick = { onTranslate(sourceLang, targetLang) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("translate_retry_button"),
          ) {
            Text("Reintentar", color = MaterialTheme.colorScheme.error)
          }
        }
      }

      if (translationState.isTranslating) {
        LinearProgressIndicator(
          modifier = Modifier.fillMaxWidth().height(2.dp),
          color = MaterialTheme.colorScheme.primary,
        )
      }

      translationState.errorMessage?.let { errorMsg ->
        Text(
          text = errorMsg,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
      }

      HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslationSheet(
  translationState: PageTranslationState,
  availableLanguages: List<TranslationLanguageOption>,
  defaultTargetLang: String,
  onTranslate: (String) -> Unit,
  onRestoreOriginal: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          Icons.Outlined.Translate,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Column {
          Text("Traducir página", style = MaterialTheme.typography.titleLarge)
          val detectedLang = translationState.detectedSourceLang
          Text(
            text =
              if (detectedLang != null) {
                "Idioma detectado: ${detectedLang.uppercase()}"
              } else {
                "Traducción integrada en el dispositivo"
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      translationState.errorMessage?.let { errorMsg ->
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = errorMsg,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      if (translationState.isTranslated) {
        OutlinedButton(
          onClick = {
            onRestoreOriginal()
            onDismiss()
          },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
          Text("Restaurar idioma original")
        }
      }

      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        items(availableLanguages, key = { it.code }) { lang ->
          val isCurrent = translationState.isTranslated && translationState.targetLang == lang.code
          val isDefault = lang.code == defaultTargetLang
          Surface(
            onClick = {
              onTranslate(lang.code)
              onDismiss()
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
            color =
              if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
              else MaterialTheme.colorScheme.surfaceContainer,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "${lang.displayName} (${lang.code.uppercase()})",
                style = MaterialTheme.typography.bodyMedium,
              )
              if (isCurrent) {
                Text("Activa", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
              } else if (isDefault) {
                Text("Predet.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun ReaderModeOverlay(
  readerState: ReaderUiState,
  fontSizeSp: Int,
  columnWidthDp: Int,
  themeMode: ReaderThemeMode,
  onFontSizeChange: (Int) -> Unit,
  onThemeChange: (ReaderThemeMode) -> Unit,
  onWidthChange: (Int) -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val (bg, fg, muted) =
    when (themeMode) {
      ReaderThemeMode.LIGHT -> Triple(Color(0xFFFAF8F5), Color(0xFF1F1C18), Color(0xFF665E55))
      ReaderThemeMode.DARK -> Triple(Color(0xFF14121A), Color(0xFFEAE6F2), Color(0xFF9F96B0))
      ReaderThemeMode.SEPIA -> Triple(Color(0xFFF3E8D2), Color(0xFF3E301F), Color(0xFF7A654C))
    }

  Column(
    modifier = modifier.fillMaxSize().background(bg).testTag("reader_mode_overlay"),
  ) {
    Surface(color = bg.copy(alpha = 0.96f), tonalElevation = 2.dp) {
      Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = onClose, modifier = Modifier.testTag("reader_close_button")) {
            Icon(Icons.Rounded.Close, contentDescription = "Salir del modo lector", tint = fg)
          }
          Text("Modo lector", style = MaterialTheme.typography.titleMedium, color = fg)
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onFontSizeChange((fontSizeSp - 2).coerceAtLeast(13)) }) {
              Icon(Icons.Rounded.Remove, contentDescription = "Reducir texto", tint = fg)
            }
            Text("${fontSizeSp}sp", style = MaterialTheme.typography.labelSmall, color = muted)
            IconButton(onClick = { onFontSizeChange((fontSizeSp + 2).coerceAtMost(28)) }) {
              Icon(Icons.Rounded.Add, contentDescription = "Aumentar texto", tint = fg)
            }
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ReaderThemeMode.entries.forEach { mode ->
            FilterChip(
              selected = mode == themeMode,
              onClick = { onThemeChange(mode) },
              label = { Text(mode.label) },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
          Spacer(modifier = Modifier.weight(1f))
          TextButton(
            onClick = { onWidthChange(if (columnWidthDp >= 720) 540 else 760) },
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text(if (columnWidthDp >= 720) "Estrecho" else "Ancho", color = fg)
          }
        }
        HorizontalDivider(color = muted.copy(alpha = 0.25f))
      }
    }

    Box(
      modifier = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding(),
      contentAlignment = Alignment.TopCenter,
    ) {
      when {
        readerState.isLoading -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
              Text("Extrayendo artículo…", color = muted)
            }
          }
        }
        readerState.errorMessage != null -> {
          val readerError = readerState.errorMessage
          Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text("Modo lector no disponible", style = MaterialTheme.typography.titleMedium, color = fg)
              Text(readerError, style = MaterialTheme.typography.bodyMedium, color = muted)
              Button(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Volver a la página")
              }
            }
          }
        }
        readerState.article != null -> {
          val article = readerState.article
          Column(
            modifier =
              Modifier.widthIn(max = columnWidthDp.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            Text(
              text = article.title,
              fontSize = (fontSizeSp + 8).sp,
              lineHeight = (fontSizeSp + 14).sp,
              fontWeight = FontWeight.Bold,
              color = fg,
            )
            Text(text = article.url, style = MaterialTheme.typography.labelSmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            HorizontalDivider(color = muted.copy(alpha = 0.25f))
            article.blocks.forEach { block ->
              when (block) {
                is ReaderBlock.Heading ->
                  Text(
                    text = block.text,
                    fontSize = (fontSizeSp + 3).sp,
                    lineHeight = (fontSizeSp + 9).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = fg,
                  )
                is ReaderBlock.Paragraph ->
                  Text(
                    text = block.text,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.55f).sp,
                    color = fg,
                  )
                is ReaderBlock.Quote ->
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = muted.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Text(
                      text = block.text,
                      fontSize = fontSizeSp.sp,
                      lineHeight = (fontSizeSp * 1.5f).sp,
                      fontStyle = FontStyle.Italic,
                      color = muted,
                      modifier = Modifier.padding(14.dp),
                    )
                  }
                is ReaderBlock.Bullet ->
                  Text(
                    text = "• ${block.text}",
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.5f).sp,
                    color = fg,
                  )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun PermissionPromptDialog(
  prompt: PendingPermissionPrompt,
  onDecision: (allow: Boolean, remember: Boolean) -> Unit,
) {
  var rememberChoice by remember(prompt) { mutableStateOf(true) }
  AlertDialog(
    onDismissRequest = { onDecision(false, false) },
    title = { Text("Permiso solicitado: ${prompt.kind.label}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "El sitio ${prompt.origin} solicita acceso a ${prompt.kind.label.lowercase()}.",
          style = MaterialTheme.typography.bodyMedium,
        )
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .clickable { rememberChoice = !rememberChoice },
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(checked = rememberChoice, onCheckedChange = { rememberChoice = it })
          Text("Recordar mi decisión para este sitio", style = MaterialTheme.typography.bodySmall)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onDecision(true, rememberChoice) },
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Permitir")
      }
    },
    dismissButton = {
      TextButton(
        onClick = { onDecision(false, rememberChoice) },
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Bloquear")
      }
    },
  )
}

@Composable
fun DuplicateDownloadDialog(
  prompt: DuplicateDownloadPrompt,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Descarga duplicada") },
    text = {
      Text(
        text = "Ya existe una descarga reciente de \"${prompt.existingFileName}\". ¿Deseas volver a descargarlo?",
        style = MaterialTheme.typography.bodyMedium,
      )
    },
    confirmButton = {
      Button(onClick = onConfirm, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Descargar de nuevo")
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
fun WebPromptDialog(
  prompt: PendingWebPrompt,
  onResolved: () -> Unit,
) {
  when (prompt) {
    is PendingWebPrompt.Alert -> {
      AlertDialog(
        onDismissRequest = {
          prompt.onDismiss()
          onResolved()
        },
        title = { Text(prompt.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
          Text(
            text = prompt.message,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()),
          )
        },
        confirmButton = {
          Button(
            onClick = {
              prompt.onDismiss()
              onResolved()
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("web_prompt_confirm_button"),
          ) {
            Text("Aceptar")
          }
        },
      )
    }
    is PendingWebPrompt.Confirm -> {
      AlertDialog(
        onDismissRequest = {
          prompt.onDecision(false)
          onResolved()
        },
        title = { Text(prompt.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
          Text(
            text = prompt.message,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()),
          )
        },
        confirmButton = {
          Button(
            onClick = {
              prompt.onDecision(true)
              onResolved()
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("web_prompt_confirm_button"),
          ) {
            Text(prompt.positiveLabel)
          }
        },
        dismissButton = {
          TextButton(
            onClick = {
              prompt.onDecision(false)
              onResolved()
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("web_prompt_dismiss_button"),
          ) {
            Text(prompt.negativeLabel)
          }
        },
      )
    }
    is PendingWebPrompt.TextInput -> {
      var inputText by remember(prompt) { mutableStateOf(prompt.defaultValue) }
      AlertDialog(
        onDismissRequest = {
          prompt.onDismiss()
          onResolved()
        },
        title = { Text(prompt.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (prompt.message.isNotBlank()) {
              Text(text = prompt.message, style = MaterialTheme.typography.bodyMedium)
            }
            OutlinedTextField(
              value = inputText,
              onValueChange = { inputText = it },
              singleLine = false,
              maxLines = 4,
              modifier = Modifier.fillMaxWidth().testTag("web_prompt_text_input"),
            )
          }
        },
        confirmButton = {
          Button(
            onClick = {
              prompt.onConfirm(inputText)
              onResolved()
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("web_prompt_confirm_button"),
          ) {
            Text("Aceptar")
          }
        },
        dismissButton = {
          TextButton(
            onClick = {
              prompt.onDismiss()
              onResolved()
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("web_prompt_dismiss_button"),
          ) {
            Text("Cancelar")
          }
        },
      )
    }
    is PendingWebPrompt.Choice -> {
      var selectedIds by remember(prompt) {
        mutableStateOf(prompt.items.filter { it.selected && !it.disabled }.map { it.id }.toSet())
      }
      AlertDialog(
        onDismissRequest = {
          prompt.onDismiss()
          onResolved()
        },
        title = { Text(prompt.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (prompt.message.isNotBlank()) {
              Text(text = prompt.message, style = MaterialTheme.typography.bodySmall)
            }
            LazyColumn(
              modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              items(prompt.items.size) { index ->
                val item = prompt.items[index]
                when {
                  item.isSeparator -> {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                  }
                  item.isGroupHeader -> {
                    Text(
                      text = item.label,
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.primary,
                      fontWeight = FontWeight.SemiBold,
                      modifier =
                        Modifier.fillMaxWidth()
                          .padding(
                            start = (12 + item.indentLevel * 12).dp,
                            top = 8.dp,
                            bottom = 4.dp,
                          ),
                    )
                  }
                  else -> {
                    val isSelected = item.id in selectedIds
                    Row(
                      modifier =
                        Modifier.fillMaxWidth()
                          .heightIn(min = 48.dp)
                          .clickable(enabled = !item.disabled) {
                            if (prompt.mode == ChoicePromptMode.MULTIPLE) {
                              selectedIds =
                                if (isSelected) selectedIds - item.id else selectedIds + item.id
                            } else if (prompt.mode == ChoicePromptMode.MENU) {
                              prompt.onConfirmIds(listOf(item.id))
                              onResolved()
                            } else {
                              selectedIds = setOf(item.id)
                            }
                          }
                          .padding(
                            start = (4 + item.indentLevel * 14).dp,
                            end = 8.dp,
                            top = 4.dp,
                            bottom = 4.dp,
                          ),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      if (prompt.mode == ChoicePromptMode.MULTIPLE) {
                        Checkbox(
                          checked = isSelected,
                          onCheckedChange = null,
                          enabled = !item.disabled,
                        )
                      } else if (prompt.mode == ChoicePromptMode.SINGLE) {
                        RadioButton(
                          selected = isSelected,
                          onClick = null,
                          enabled = !item.disabled,
                        )
                      }
                      Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color =
                          if (item.disabled) {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                          } else {
                            MaterialTheme.colorScheme.onSurface
                          },
                      )
                    }
                  }
                }
              }
            }
          }
        },
        confirmButton = {
          if (prompt.mode != ChoicePromptMode.MENU) {
            Button(
              onClick = {
                prompt.onConfirmIds(selectedIds.toList())
                onResolved()
              },
              modifier = Modifier.heightIn(min = 48.dp).testTag("web_prompt_confirm_button"),
            ) {
              Text("Aceptar")
            }
          }
        },
        dismissButton = {
          TextButton(
            onClick = {
              prompt.onDismiss()
              onResolved()
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("web_prompt_dismiss_button"),
          ) {
            Text("Cancelar")
          }
        },
      )
    }
    is PendingWebPrompt.Auth -> {
      var username by remember(prompt) { mutableStateOf(prompt.initialUsername) }
      var password by remember(prompt) { mutableStateOf(prompt.initialPassword) }
      var showPassword by remember(prompt) { mutableStateOf(false) }
      AlertDialog(
        onDismissRequest = {
          prompt.onDismiss()
          onResolved()
        },
        title = { Text(prompt.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (prompt.hostOrRealm.isNotBlank()) {
              VeyraStatusPill(
                label = if (prompt.isProxy) "Proxy: ${prompt.hostOrRealm}" else prompt.hostOrRealm,
                dotColor = MaterialTheme.colorScheme.primary,
              )
            }
            if (prompt.previousFailed) {
              Text(
                text = "El usuario o la contraseña anteriores no funcionaron.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
              )
            }
            if (prompt.message.isNotBlank()) {
              Text(text = prompt.message, style = MaterialTheme.typography.bodySmall)
            }
            if (!prompt.isOnlyPassword) {
              OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Usuario") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("web_auth_username_input"),
              )
            }
            OutlinedTextField(
              value = password,
              onValueChange = { password = it },
              label = { Text("Contraseña") },
              singleLine = true,
              visualTransformation =
                if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
              trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                  Icon(
                    imageVector =
                      if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription =
                      if (showPassword) "Ocultar contraseña" else "Mostrar contraseña",
                  )
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("web_auth_password_input"),
            )
          }
        },
        confirmButton = {
          Button(
            onClick = {
              prompt.onConfirm(username, password)
              onResolved()
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("web_prompt_confirm_button"),
          ) {
            Text("Iniciar sesión")
          }
        },
        dismissButton = {
          TextButton(
            onClick = {
              prompt.onDismiss()
              onResolved()
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("web_prompt_dismiss_button"),
          ) {
            Text("Cancelar")
          }
        },
      )
    }
    is PendingWebPrompt.FilePicker -> Unit
  }
}

@Composable
private fun SheetActionRow(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
      Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
  }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
