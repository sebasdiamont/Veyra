package com.sebasdiamont.veyra.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sebasdiamont.veyra.core.designsystem.theme.VeyraTheme

/** Subtle radial-glow backdrop honoring Veyra's purple atmospheric identity in dark & light mode. */
@Composable
fun VeyraAmbientBackground(
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit,
) {
  val background = MaterialTheme.colorScheme.background
  val extended = VeyraTheme.extendedColors
  val glowPrimary = extended.glowPrimary
  val glowSecondary = extended.glowSecondary

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(background)
        .drawWithCache {
          val primaryCenter = Offset(size.width * 0.22f, size.height * 0.14f)
          val primaryRadius = size.maxDimension * 0.62f
          val primaryBrush =
            Brush.radialGradient(
              colors = listOf(glowPrimary, Color.Transparent),
              center = primaryCenter,
              radius = primaryRadius,
            )
          val secondaryCenter = Offset(size.width * 0.88f, size.height * 0.82f)
          val secondaryRadius = size.maxDimension * 0.48f
          val secondaryBrush =
            Brush.radialGradient(
              colors = listOf(glowSecondary, Color.Transparent),
              center = secondaryCenter,
              radius = secondaryRadius,
            )
          onDrawBehind {
            drawCircle(brush = primaryBrush, radius = primaryRadius, center = primaryCenter)
            drawCircle(brush = secondaryBrush, radius = secondaryRadius, center = secondaryCenter)
          }
        },
  ) {
    content()
  }
}

/** Custom geometric Veyra "V" ribbon emblem rendered natively with Compose drawWithCache. */
@Composable
fun VeyraBrandMark(
  contentDescription: String,
  modifier: Modifier = Modifier,
  size: Dp = 56.dp,
) {
  val primary = MaterialTheme.colorScheme.primary
  val primaryContainer = MaterialTheme.colorScheme.primaryContainer
  val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer

  Surface(
    modifier =
      modifier.size(size).semantics { this.contentDescription = contentDescription },
    shape = MaterialTheme.shapes.large,
    color = primaryContainer.copy(alpha = 0.65f),
    border = BorderStroke(1.dp, primary.copy(alpha = 0.35f)),
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(size * 0.22f)
          .drawWithCache {
            val w = this.size.width
            val h = this.size.height
            val strokeWidth = w * 0.16f
            val arcColor = primary.copy(alpha = 0.42f)
            val arcPath =
              Path().apply {
                moveTo(w * 0.08f, h * 0.86f)
                cubicTo(w * 0.22f, h * 0.22f, w * 0.78f, h * 0.22f, w * 0.92f, h * 0.86f)
              }
            val arcStroke = Stroke(width = strokeWidth * 0.75f, cap = StrokeCap.Round)
            val chevronPath =
              Path().apply {
                moveTo(w * 0.16f, h * 0.20f)
                lineTo(w * 0.50f, h * 0.84f)
                lineTo(w * 0.84f, h * 0.20f)
              }
            val chevronBrush = Brush.linearGradient(colors = listOf(onPrimaryContainer, primary))
            val chevronStroke =
              Stroke(
                width = strokeWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
              )
            onDrawBehind {
              drawPath(path = arcPath, color = arcColor, style = arcStroke)
              drawPath(path = chevronPath, brush = chevronBrush, style = chevronStroke)
            }
          }
    )
  }
}

/** Compact pill badge used to communicate module readiness and architectural status honestly. */
@Composable
fun VeyraStatusPill(
  label: String,
  dotColor: Color,
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
  contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
  Surface(
    modifier = modifier.semantics(mergeDescendants = true) {},
    shape = CircleShape,
    color = containerColor,
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(dotColor))
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = contentColor,
        maxLines = 1,
      )
    }
  }
}
