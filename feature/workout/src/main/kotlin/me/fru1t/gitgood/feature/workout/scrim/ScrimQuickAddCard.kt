package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.SetStatusTagPill
import me.fru1t.gitgood.core.ui.components.WorkoutSetMetricPair
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Dotted-outline quick-add set card matching `ActiveWorkoutSetRow` geometry (`View 8`). */
@Composable
internal fun QuickAddDottedSetCard(
  pill: ScrimQuickAddPillUi,
  onClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val shape = RoundedCornerShape(GitGoodRadii.md)
  val borderColor = if (pill.enabled) colors.borderStrong else colors.border.copy(alpha = 0.5f)
  val badgeAccent = when (pill.type) {
    QuickAddPillType.WARMUP_SINGLE, QuickAddPillType.WARMUP_RAMP -> colors.warmup
    QuickAddPillType.STRENGTH -> colors.xpHi
    QuickAddPillType.ENDURANCE -> colors.commitHi
    QuickAddPillType.LAST_SET -> colors.inkSecondary
  }
  val badgeTitle = when (pill.type) {
    QuickAddPillType.WARMUP_SINGLE -> "Warmup"
    QuickAddPillType.WARMUP_RAMP -> "Warmup Ramp"
    QuickAddPillType.STRENGTH -> "Strength"
    QuickAddPillType.ENDURANCE -> "Endurance"
    QuickAddPillType.LAST_SET -> "Last Set"
  }

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .clip(shape)
      .drawBehind {
        val strokePx = 1.dp.toPx()
        val half = strokePx / 2f
        val r = GitGoodRadii.md.toPx()
        drawRoundRect(
          color = borderColor,
          topLeft = Offset(half, half),
          size = Size(size.width - strokePx, size.height - strokePx),
          cornerRadius = CornerRadius(r, r),
          style = Stroke(
            width = strokePx,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
          ),
        )
      }
      .clickable(enabled = pill.enabled, onClick = onClick)
      .testTag("scrim_quick_add_${pill.type.name}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SetStatusTagPill(
            label = if (pill.countPrefix != null) "${pill.countPrefix} $badgeTitle" else badgeTitle,
            accent = badgeAccent,
          )
          if (pill.isWarmup) {
            SetStatusTagPill(label = "[W]", accent = colors.warmup)
          }
        }
        WorkoutSetMetricPair(
          anchorValue = pill.anchorValue,
          anchorUnit = pill.anchorUnit,
          reactiveValue = pill.reactiveValue,
          reactiveUnit = pill.reactiveUnit,
          isTooLightReactive = pill.reactiveValue == "∞",
          isDimmed = !pill.enabled,
        )
      }
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = if (pill.enabled) colors.interactive else colors.card,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.size(width = 48.dp, height = 42.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          GitGoodIcon(
            icon = GitGoodIconType.ADD,
            contentDescription = "Add ${pill.label}",
            tint = if (pill.enabled) colors.commitHi else colors.inkMuted,
            size = 20.dp,
          )
        }
      }
    }
  }
}
