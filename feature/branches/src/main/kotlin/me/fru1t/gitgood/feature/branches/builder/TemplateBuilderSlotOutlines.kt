package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Read-only placeholder set outlines rendered inside [MuscleSlotCard] in ManualTemplateBuilder so
 * users can preview planned set count and warmup/working structure before picking an exercise.
 */
@Composable
internal fun MuscleSlotPlaceholderSetOutlines(
  rows: List<PlannedSetRowPreviewUi>,
  itemLocalId: String,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val rowShape = RoundedCornerShape(GitGoodRadii.sm)

  val previewRow = rows.firstOrNull() ?: return

  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("template_builder_slot_${itemLocalId}_set_outlines"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    val borderColor = if (previewRow.isWarmup) {
      colors.warmup.copy(alpha = 0.45f)
    } else {
      colors.borderStrong.copy(alpha = 0.7f)
    }
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
          drawContent()
          drawRect(
            brush = Brush.verticalGradient(
              0f to Color.Black,
              0.667f to Color.Black,
              1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
          )
        }
        .clip(rowShape)
        .background(colors.canvas.copy(alpha = 0.45f))
        .drawBehind {
          val radiusPx = GitGoodRadii.sm.toPx()
          drawRoundRect(
            color = borderColor,
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(
              width = 1.dp.toPx(),
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            ),
          )
        }
        .padding(horizontal = 10.dp, vertical = 7.dp)
        .testTag("template_builder_slot_${itemLocalId}_set_${previewRow.rowIndex}"),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = previewRow.label,
          style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
          color = if (previewRow.isWarmup) colors.warmup else colors.inkSecondary,
          modifier = Modifier.widthIn(min = 38.dp),
        )
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.xs),
          color = if (previewRow.isWarmup) colors.softFill(colors.warmup, 0.16f) else colors.interactive,
          border = BorderStroke(
            1.dp,
            if (previewRow.isWarmup) colors.softBorder(colors.warmup, 0.45f) else colors.border,
          ),
        ) {
          Text(
            text = if (previewRow.isWarmup) "WARMUP" else "WORKING",
            style = typography.monoMicro,
            color = if (previewRow.isWarmup) colors.warmup else colors.inkMuted,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        PlaceholderMetricOutlineBox(borderColor = colors.borderStrong.copy(alpha = 0.65f))
        Text(
          text = "×",
          style = typography.monoLabelSm,
          color = colors.inkMuted.copy(alpha = 0.55f),
        )
        PlaceholderMetricOutlineBox(borderColor = colors.borderStrong.copy(alpha = 0.65f))
      }
    }
  }
}

@Composable
private fun PlaceholderMetricOutlineBox(borderColor: Color) {
  Box(
    modifier = Modifier
      .width(46.dp)
      .height(24.dp)
      .drawBehind {
        val radiusPx = GitGoodRadii.xs.toPx()
        drawRoundRect(
          color = borderColor,
          cornerRadius = CornerRadius(radiusPx, radiusPx),
          style = Stroke(
            width = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
          ),
        )
      },
  )
}
