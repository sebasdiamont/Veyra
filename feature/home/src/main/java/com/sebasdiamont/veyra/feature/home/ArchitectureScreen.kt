package com.sebasdiamont.veyra.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sebasdiamont.veyra.core.designsystem.component.VeyraAmbientBackground
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraThemeMode

private data class ModuleDescriptor(
  val path: String,
  val responsibility: String,
)

private val VeyraModules =
  listOf(
    ModuleDescriptor(":app", "MainActivity, DI manual y navegación Compose"),
    ModuleDescriptor(":core:designsystem", "Tema morado Veyra, fuentes y componentes"),
    ModuleDescriptor(":core:engine", "Mozilla GeckoView (${com.sebasdiamont.veyra.core.engine.BrowserEngineConfig.ARTIFACT_COORDINATE.substringAfterLast(':')})"),
    ModuleDescriptor(":core:data", "Base local Room (marcadores e historial)"),
    ModuleDescriptor(":core:sync", "Contratos Auth + Firestore sin credenciales falsas"),
    ModuleDescriptor(":feature:home", "Pantalla inicial provisional y vista técnica"),
  )

@Composable
fun ArchitectureScreen(
  uiState: HomeUiState,
  themeMode: VeyraThemeMode,
  onSelectThemeMode: (VeyraThemeMode) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  VeyraAmbientBackground(modifier = modifier) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier =
          Modifier.fillMaxSize()
            .widthIn(max = 600.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
      ) {
        // Top navigation bar
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("architecture_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Volver a inicio",
              tint = MaterialTheme.colorScheme.onBackground,
            )
          }
          Column {
            Text(
              text = "Base técnica",
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = uiState.applicationId,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Appearance selector
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "APARIENCIA",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
          )
          val options =
            listOf(
              VeyraThemeMode.SYSTEM to "Sistema",
              VeyraThemeMode.LIGHT to "Claro",
              VeyraThemeMode.DARK to "Oscuro",
            )
          SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (mode, label) ->
              SegmentedButton(
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                onClick = { onSelectThemeMode(mode) },
                selected = themeMode == mode,
                modifier = Modifier.testTag("theme_option_${mode.name.lowercase()}"),
              ) {
                Text(text = label, style = MaterialTheme.typography.labelLarge)
              }
            }
          }
        }

        // Modular architecture list
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "MÓDULOS DEL PROYECTO",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
          )
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Column(modifier = Modifier.fillMaxWidth()) {
              VeyraModules.forEachIndexed { index, module ->
                Row(
                  modifier =
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp),
                  )
                  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      text = module.path,
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                      text = module.responsibility,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                if (index < VeyraModules.lastIndex) {
                  HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                  )
                }
              }
            }
          }
        }

        if (uiState.pendingFirebaseItems.isNotEmpty()) {
          // Honest Firebase pending checklist
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              text = "PENDIENTE PARA FIREBASE",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(start = 4.dp),
            )
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                uiState.pendingFirebaseItems.forEach { item ->
                  Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.Schedule,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(16.dp).padding(top = 2.dp),
                    )
                    Text(
                      text = item,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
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
