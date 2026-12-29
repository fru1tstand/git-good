package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent
import me.fru1t.gitgood.feature.debrief.contract.MuscleStaminaUsageUi
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/**
 * Phase B `Muscle Stamina Used` card (`ObsidianCard`):
 * - Header + optional `Cycle X/Y` green pill
 * - Per-muscle pre-workout ghost bar + `(−used%) after% ← before%` readiness readout
 * - Indented left-bordered sub-region stamina bars grouped under parent major muscles
 */
@Composable
internal fun DebriefMuscleStaminaCard(
  content: DebriefContent,
  onEvent: (DebriefUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val items = content.muscleStaminaItems.ifEmpty { fallbackStaminaItems(content) }
  if (items.isEmpty()) return

  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("debrief_muscle_stamina_card"),
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(14.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("debrief_muscle_loads_section"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Muscle Stamina Used",
          style = typography.titleMd,
          color = colors.inkPrimary,
        )
        content.cycleBadgeLabel?.let { cycleLabel ->
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.xs),
            color = colors.commitSoftFill,
            border = BorderStroke(1.dp, colors.commitSoftBorder),
          ) {
            Text(
              text = cycleLabel,
              style = typography.monoMicro.copy(fontWeight = FontWeight.Bold),
              color = colors.commitHi,
              modifier = Modifier
                .padding(horizontal = 7.dp, vertical = 3.dp)
                .testTag("debrief_cycle_badge"),
            )
          }
        }
      }

      items.forEach { item ->
        MuscleStaminaRow(
          item = item,
          onTapMuscle = { onEvent(DebriefUiEvent.TapMuscleRow(item.muscleId)) },
        )
      }
    }
  }
}

@Composable
private fun MuscleStaminaRow(
  item: MuscleStaminaUsageUi,
  onTapMuscle: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val readinessStyle = ReadinessStyle.from(item.afterPct.toFloat())
  val barColor = readinessStyle.stroke
  val leftRuleColor = colors.border.copy(alpha = 0.7f)

  val ghostFraction = (item.beforePct / 100f).coerceIn(0.05f, 1f)
  val animatedRemaining by animateFloatAsState(
    targetValue = (item.afterPct / 100f).coerceIn(0.04f, ghostFraction),
    animationSpec = tween(360),
    label = "stamina_bar_${item.muscleId.name}",
  )

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(GitGoodRadii.sm))
      .clickable(onClick = onTapMuscle)
      .padding(vertical = 2.dp)
      .testTag("debrief_muscle_load_row_${item.muscleId.name}"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        MuscleIcon(muscle = item.muscleId, tint = barColor, size = 16.dp)
        Text(
          text = DebriefUiMapper.muscleLabel(item.muscleId),
          style = typography.labelSm.copy(fontWeight = FontWeight.SemiBold),
          color = colors.inkPrimary,
        )
        if (item.isCapacityHigh) {
          GitGoodIcon(
            icon = GitGoodIconType.STAR,
            contentDescription = null,
            tint = colors.legendaryHi,
            size = 11.dp,
          )
        }
      }
      Text(
        text = buildAnnotatedString {
          withStyle(SpanStyle(color = colors.inkMuted, fontSize = 10.sp)) {
            append("(−${item.usedDeltaPct}%) ")
          }
          withStyle(SpanStyle(color = readinessStyle.ink, fontWeight = FontWeight.Bold)) {
            append("${item.afterPct}%")
          }
          withStyle(SpanStyle(color = colors.inkMuted)) {
            append(" ← ${item.beforePct}%")
          }
        },
        style = typography.monoLabelSm,
      )
    }

    GhostComparisonBar(
      ghostFraction = ghostFraction,
      activeFraction = animatedRemaining,
      barColor = barColor,
      heightDp = 10,
    )

    if (item.subRegions.isNotEmpty()) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 2.dp)
          .drawBehind {
            drawLine(
              color = leftRuleColor,
              start = Offset(0f, 0f),
              end = Offset(0f, size.height),
              strokeWidth = 1.dp.toPx(),
            )
          }
          .padding(start = 12.dp, top = 2.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        item.subRegions.forEach { sr ->
          SubRegionStaminaRow(item = sr)
        }
      }
    }
  }
}
