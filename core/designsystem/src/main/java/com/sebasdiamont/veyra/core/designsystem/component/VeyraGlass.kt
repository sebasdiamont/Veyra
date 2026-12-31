package com.sebasdiamont.veyra.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraSurfaceStyle
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme

/**
 * Clean, zero-glare minimalist surface modifier respecting the user's surface style (HAIRLINE,
 * TONAL, or FLAT) and corner radius. Replaces all previous glass/refraction styling.
 */
@Composable
fun Modifier.veyraMinimalSurface(
  cornerRadius: Dp = VeyraTheme.uiStyle.cardRadius(),
  containerColor: Color = Color.Unspecified,
  focusedAccent: Color = Color.Unspecified,
  isFocused: Boolean = false,
  surfaceStyle: VeyraSurfaceStyle = VeyraTheme.uiStyle.surfaceStyle,
): Modifier {
  val scheme = MaterialTheme.colorScheme
  val shape = RoundedCornerShape(cornerRadius)
  val resolvedBg =
    when {
      containerColor != Color.Unspecified -> containerColor
      surfaceStyle == VeyraSurfaceStyle.FLAT -> scheme.surfaceContainerLowest
      surfaceStyle == VeyraSurfaceStyle.TONAL -> scheme.surfaceContainerLow
      else -> scheme.surfaceContainerLow
    }
  val borderStrokeWidth =
    when {
      isFocused -> 1.4.dp
      surfaceStyle == VeyraSurfaceStyle.HAIRLINE -> 0.75.dp
      else -> 0.dp
    }
  val borderColor =
    when {
      isFocused && focusedAccent != Color.Unspecified -> focusedAccent
      isFocused -> scheme.primary
      surfaceStyle == VeyraSurfaceStyle.HAIRLINE -> scheme.outlineVariant
      else -> Color.Transparent
    }

  return this
    .clip(shape)
    .background(resolvedBg, shape)
    .then(
      if (borderStrokeWidth > 0.dp && borderColor != Color.Transparent) {
        Modifier.border(borderStrokeWidth, borderColor, shape)
      } else {
        Modifier
      },
    )
}

/** Minimalist flat/tonal rounded icon badge for headers and list items. */
@Composable
fun VeyraIconSquircle(
  icon: ImageVector,
  contentDescription: String? = null,
  tint: Color = MaterialTheme.colorScheme.primary,
  containerColor: Color = tint.copy(alpha = 0.12f),
  size: Dp = 36.dp,
  iconSize: Dp = 18.dp,
  cornerRadius: Dp = VeyraTheme.uiStyle.iconTileRadius(),
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.size(size),
    shape = RoundedCornerShape(cornerRadius),
    color = containerColor,
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = tint,
        modifier = Modifier.size(iconSize),
      )
    }
  }
}

/** Minimalist section header combining a clean icon badge and title. */
@Composable
fun VeyraSectionHeader(
  icon: ImageVector,
  title: String,
  tint: Color = MaterialTheme.colorScheme.primary,
  subtitle: String? = null,
  trailing: (@Composable () -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    VeyraIconSquircle(icon = icon, tint = tint, size = 32.dp, iconSize = 17.dp)
    Box(modifier = Modifier.weight(1f)) {
      if (subtitle.isNullOrBlank()) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
    if (trailing != null) trailing()
  }
}

/** Clean minimalist monogram tile for bookmarked domains, history rows, and favorites. */
@Composable
fun VeyraDomainBadge(
  label: String,
  accentColor: Color,
  size: Dp = 38.dp,
  cornerRadius: Dp = VeyraTheme.uiStyle.iconTileRadius(),
  modifier: Modifier = Modifier,
) {
  val initial = (label.trim().firstOrNull() ?: 'V').uppercaseChar().toString()
  Surface(
    modifier = modifier.size(size),
    shape = RoundedCornerShape(cornerRadius),
    color = accentColor.copy(alpha = 0.14f),
    border =
      if (VeyraTheme.uiStyle.surfaceStyle == VeyraSurfaceStyle.HAIRLINE) {
        BorderStroke(0.6.dp, accentColor.copy(alpha = 0.28f))
      } else {
        null
      },
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = initial,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = accentColor,
      )
    }
  }
}
