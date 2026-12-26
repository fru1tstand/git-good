package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.contracts.debrief.LootItemCategory
import me.fru1t.gitgood.core.contracts.debrief.LootLineItem
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.theme.GitGoodColors
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/**
 * Shared 2-line Loot Reward Card used by both the Loot Room feed (`restingBlend = 0f`) and
 * the calm Summary receipt (`restingBlend = 1f`), interpolating smoothly during close FLIP nestling.
 */
@Composable
internal fun LootRewardCard(
  item: LootLineItem,
  displayXp: Int = item.xpAmount,
  restingBlend: Float = 1f,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val clampedBlend = restingBlend.coerceIn(0f, 1f)
  val accent = resolveLootGroupAccent(item.category, colors)
  val shape = RoundedCornerShape(lerp(GitGoodRadii.md, GitGoodRadii.sm, clampedBlend))
  val roomBg = accent.copy(alpha = 0.08f).compositeOver(colors.canvas.copy(alpha = 0.72f))
  val bgColor = lerp(roomBg, colors.canvas, clampedBlend)
  val borderColor = lerp(accent.copy(alpha = 0.62f), accent.copy(alpha = 0.32f), clampedBlend)
  val xpText = if (displayXp > 0) "+$displayXp XP" else "$displayXp XP"

  Row(
    modifier = modifier
      .fillMaxWidth()
      .defaultMinSize(minHeight = 56.dp)
      .clip(shape)
      .background(bgColor)
      .border(1.dp, borderColor, shape)
      .padding(horizontal = 12.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    LootGroupBadge(item = item, accent = accent)
    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = item.label,
        style = typography.labelSm.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
        color = colors.inkPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = resolveLootSubtitle(item),
        style = typography.monoMicro.copy(fontWeight = FontWeight.Medium),
        color = colors.inkSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Text(
      text = xpText,
      style = typography.monoLabelSm.copy(fontWeight = FontWeight.ExtraBold),
      color = accent,
      maxLines = 1,
    )
  }
}

internal fun resolveLootGroupAccent(
  category: LootItemCategory,
  colors: GitGoodColors,
): Color = when (category) {
  LootItemCategory.BASE_STIMULUS,
  LootItemCategory.CAPACITY_SCALING,
  LootItemCategory.OTHER,
  -> colors.xp
  LootItemCategory.EXERCISE_BONUS,
  LootItemCategory.TEMPLATE_COMPLETION,
  LootItemCategory.CYCLE_COMPLETION,
  -> colors.commit
  LootItemCategory.CRIT_PR,
  LootItemCategory.CRIT_CAPACITY_HIGH,
  LootItemCategory.ACHIEVEMENT,
  -> colors.legendaryHi
  LootItemCategory.MULTIPLIER,
  LootItemCategory.STREAK,
  LootItemCategory.CONSISTENCY,
  -> colors.failure
}

internal fun resolveLootSubtitle(item: LootLineItem): String {
  item.subtitle?.takeIf { it.isNotBlank() }?.let { return it }
  return when (item.category) {
    LootItemCategory.BASE_STIMULUS ->
      item.muscleId?.let { "${DebriefUiMapper.muscleLabel(it)} stimulus" } ?: "Muscle Stimulus"
    LootItemCategory.EXERCISE_BONUS -> "Exercise Success Outcome"
    LootItemCategory.CAPACITY_SCALING -> "Capacity Scaling"
    LootItemCategory.CRIT_PR,
    LootItemCategory.CRIT_CAPACITY_HIGH,
    -> "Overload & PR Crit"
    LootItemCategory.MULTIPLIER -> "Session Multiplier"
    LootItemCategory.STREAK -> "Streak & Consistency"
    LootItemCategory.CONSISTENCY -> "Session Consistency"
    LootItemCategory.TEMPLATE_COMPLETION -> "Template Outcome"
    LootItemCategory.CYCLE_COMPLETION -> "Cycle Outcome"
    LootItemCategory.ACHIEVEMENT -> "Milestone Unlocked"
    LootItemCategory.OTHER -> "Bonus XP"
  }
}

@Composable
private fun LootGroupBadge(item: LootLineItem, accent: Color) {
  val badgeShape = RoundedCornerShape(8.dp)
  Box(
    modifier = Modifier
      .size(30.dp)
      .clip(badgeShape)
      .background(accent.copy(alpha = 0.14f))
      .border(1.dp, accent.copy(alpha = 0.45f), badgeShape),
    contentAlignment = Alignment.Center,
  ) {
    if (item.muscleId != null && item.category == LootItemCategory.BASE_STIMULUS) {
      MuscleIcon(muscle = item.muscleId!!, tint = accent, size = 16.dp)
    } else {
      Canvas(modifier = Modifier.size(15.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (item.category) {
          LootItemCategory.EXERCISE_BONUS,
          LootItemCategory.TEMPLATE_COMPLETION,
          LootItemCategory.CYCLE_COMPLETION,
          -> {
            val path = Path().apply {
              moveTo(w * 0.18f, h * 0.54f)
              lineTo(w * 0.42f, h * 0.78f)
              lineTo(w * 0.84f, h * 0.24f)
            }
            drawPath(path = path, color = accent, style = stroke)
          }
          LootItemCategory.CRIT_PR,
          LootItemCategory.CRIT_CAPACITY_HIGH,
          LootItemCategory.ACHIEVEMENT,
          -> {
            val path = Path().apply {
              moveTo(w * 0.50f, h * 0.10f)
              lineTo(w * 0.62f, h * 0.38f)
              lineTo(w * 0.92f, h * 0.42f)
              lineTo(w * 0.69f, h * 0.62f)
              lineTo(w * 0.76f, h * 0.90f)
              lineTo(w * 0.50f, h * 0.74f)
              lineTo(w * 0.24f, h * 0.90f)
              lineTo(w * 0.31f, h * 0.62f)
              lineTo(w * 0.08f, h * 0.42f)
              lineTo(w * 0.38f, h * 0.38f)
              close()
            }
            drawPath(path = path, color = accent, style = stroke)
          }
          LootItemCategory.MULTIPLIER,
          LootItemCategory.STREAK,
          LootItemCategory.CONSISTENCY,
          -> {
            val path = Path().apply {
              moveTo(w * 0.50f, h * 0.10f)
              lineTo(w * 0.62f, h * 0.38f)
              lineTo(w * 0.90f, h * 0.50f)
              lineTo(w * 0.62f, h * 0.62f)
              lineTo(w * 0.50f, h * 0.90f)
              lineTo(w * 0.38f, h * 0.62f)
              lineTo(w * 0.10f, h * 0.50f)
              lineTo(w * 0.38f, h * 0.38f)
              close()
            }
            drawPath(path = path, color = accent)
          }
          else -> {
            val path = Path().apply {
              moveTo(w * 0.58f, h * 0.10f)
              lineTo(w * 0.24f, h * 0.55f)
              lineTo(w * 0.50f, h * 0.55f)
              lineTo(w * 0.40f, h * 0.90f)
              lineTo(w * 0.78f, h * 0.44f)
              lineTo(w * 0.52f, h * 0.44f)
              close()
            }
            drawPath(path = path, color = accent)
          }
        }
      }
    }
  }
}
