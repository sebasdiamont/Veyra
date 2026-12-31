package com.sebasdiamont.veyra.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Optical Liquid Glass modifier inspired by iOS 26 / Safari floating layers and Material 3
 * Expressive depth. All gradients and paths are cached via [drawWithCache] for zero per-frame
 * allocations.
 */
fun Modifier.veyraGlassSurface(
  cornerRadius: Dp = 24.dp,
  isDark: Boolean = true,
  tintColor: Color = Color.Unspecified,
  focusedAccent: Color = Color.Unspecified,
  isFocused: Boolean = false,
  borderWidth: Dp = 0.9.dp,
  topAlpha: Float = if (isDark) 0.14f else 0.78f,
  bottomAlpha: Float = if (isDark) 0.06f else 0.56f,
): Modifier = this.drawWithCache {
  val radiusPx = cornerRadius.toPx()
  val strokePx = (if (isFocused) 1.5.dp else borderWidth).toPx()

  val baseFillTop =
    if (tintColor != Color.Unspecified) {
      tintColor.copy(alpha = if (isDark) 0.88f else 0.92f)
    } else if (isDark) {
      Color(0xFF201A33).copy(alpha = 0.84f)
    } else {
      Color(0xFFFFFFFF).copy(alpha = 0.86f)
    }

  val baseFillBottom =
    if (tintColor != Color.Unspecified) {
      tintColor.copy(alpha = if (isDark) 0.94f else 0.96f)
    } else if (isDark) {
      Color(0xFF151024).copy(alpha = 0.90f)
    } else {
      Color(0xFFF3EEFA).copy(alpha = 0.90f)
    }

  val baseBrush = Brush.verticalGradient(colors = listOf(baseFillTop, baseFillBottom))

  val veilBrush =
    Brush.verticalGradient(
      colors =
        listOf(
          Color.White.copy(alpha = topAlpha),
          Color.White.copy(alpha = bottomAlpha * 0.25f),
          Color.Transparent,
        ),
    )

  val specularHeight = (size.height * 0.36f).coerceAtMost(28.dp.toPx())
  val specularBrush =
    Brush.verticalGradient(
      colors =
        listOf(
          Color.White.copy(alpha = if (isDark) 0.22f else 0.75f),
          Color.Transparent,
        ),
      startY = 0f,
      endY = specularHeight,
    )

  val rimBrush =
    if (isFocused && focusedAccent != Color.Unspecified) {
      Brush.verticalGradient(
        colors = listOf(focusedAccent.copy(alpha = 0.95f), focusedAccent.copy(alpha = 0.55f)),
      )
    } else {
      Brush.verticalGradient(
        colors =
          if (isDark) {
            listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.06f))
          } else {
            listOf(Color.White.copy(alpha = 0.95f), Color(0xFF5B38C9).copy(alpha = 0.14f))
          },
      )
    }

  val shapePath =
    Path().apply {
      addRoundRect(
        RoundRect(
          left = 0f,
          top = 0f,
          right = size.width,
          bottom = size.height,
          radiusX = radiusPx,
          radiusY = radiusPx,
        ),
      )
    }

  val strokeInset = strokePx / 2f
  val strokeSize = Size((size.width - strokePx).coerceAtLeast(0f), (size.height - strokePx).coerceAtLeast(0f))
  val strokeCorner = CornerRadius((radiusPx - strokeInset).coerceAtLeast(0f))
  val strokeStyle = Stroke(width = strokePx)

  onDrawBehind {
    clipPath(shapePath) {
      drawRect(brush = baseBrush)
      drawRect(brush = veilBrush)
      drawRect(brush = specularBrush, size = Size(size.width, specularHeight))
    }
    drawRoundRect(
      brush = rimBrush,
      topLeft = Offset(strokeInset, strokeInset),
      size = strokeSize,
      cornerRadius = strokeCorner,
      style = strokeStyle,
    )
  }
}

/**
 * Dimensional rounded-squircle icon badge (inspired by Arc Search / iOS Settings / Safari cards)
 * giving secondary lists and section headers instant visual hierarchy and scanability.
 */
@Composable
fun VeyraIconSquircle(
  icon: ImageVector,
  contentDescription: String? = null,
  tint: Color = MaterialTheme.colorScheme.primary,
  containerColor: Color = tint.copy(alpha = 0.15f),
  size: Dp = 36.dp,
  iconSize: Dp = 18.dp,
  cornerRadius: Dp = 11.dp,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.size(size),
    shape = RoundedCornerShape(cornerRadius),
    color = containerColor,
    border = BorderStroke(0.6.dp, tint.copy(alpha = 0.28f)),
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

/** Consistent elevated section header row combining a squircle icon badge and Sora/Jakarta label. */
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
    VeyraIconSquircle(icon = icon, tint = tint, size = 34.dp, iconSize = 18.dp)
    Box(modifier = Modifier.weight(1f)) {
      if (subtitle.isNullOrBlank()) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
      } else {
        androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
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

/** Crisp squircle monogram tile for bookmarked domains, history rows, and speed dial shortcuts. */
@Composable
fun VeyraDomainBadge(
  label: String,
  accentColor: Color,
  size: Dp = 38.dp,
  cornerRadius: Dp = 12.dp,
  modifier: Modifier = Modifier,
) {
  val initial = (label.trim().firstOrNull() ?: 'V').uppercaseChar().toString()
  Box(
    modifier =
      modifier
        .size(size)
        .clip(RoundedCornerShape(cornerRadius))
        .background(
          Brush.linearGradient(
            colors = listOf(accentColor.copy(alpha = 0.28f), accentColor.copy(alpha = 0.12f)),
          ),
        )
        .drawWithCache {
          val radiusPx = cornerRadius.toPx()
          val strokePx = 0.8.dp.toPx()
          val borderBrush =
            Brush.verticalGradient(
              colors = listOf(accentColor.copy(alpha = 0.45f), accentColor.copy(alpha = 0.14f)),
            )
          onDrawBehind {
            drawRoundRect(
              brush = borderBrush,
              topLeft = Offset(strokePx / 2f, strokePx / 2f),
              size = Size(this.size.width - strokePx, this.size.height - strokePx),
              cornerRadius = CornerRadius(radiusPx),
              style = Stroke(width = strokePx),
            )
          }
        },
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = initial,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.Bold,
      color = accentColor,
    )
  }
}
