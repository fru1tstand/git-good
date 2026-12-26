package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.SkillSubAreaShiftUi

@Composable
internal fun SkillGainSubAreaStrip(
  muscleId: MajorMuscleGroup,
  subAreaShifts: List<SkillSubAreaShiftUi>,
  hasAbsorbedXp: Boolean,
  accentColor: Color,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val subAreas = remember(muscleId, subAreaShifts) {
    subAreaShifts.ifEmpty { fallbackSubAreaShifts(muscleId) }.take(2)
  }
  val deltaAlpha by animateFloatAsState(
    targetValue = if (hasAbsorbedXp) 1f else 0f,
    animationSpec = tween(300, easing = SKILL_EASE),
    label = "sub_delta_alpha_${muscleId.name}",
  )

  HorizontalDivider(color = colors.border.copy(alpha = 0.55f))
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    subAreas.forEach { sa ->
      val livePct = if (hasAbsorbedXp) sa.afterPct else sa.beforePct
      val animatedPct by animateFloatAsState(
        targetValue = (livePct / 100f).coerceIn(0f, 1f),
        animationSpec = tween(500, easing = SKILL_EASE),
        label = "sub_shift_${muscleId.name}_${sa.name}",
      )
      val isGain = sa.isPositive && sa.deltaLabel.startsWith("+")
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = sa.name,
            style = typography.monoMicro,
            color = colors.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = buildAnnotatedString {
                withStyle(SpanStyle(color = colors.inkSecondary, fontWeight = FontWeight.SemiBold)) {
                  append("$livePct%")
                }
              },
              style = typography.monoMicro,
            )
            Text(
              text = sa.deltaLabel,
              style = typography.monoMicro.copy(fontWeight = FontWeight.Bold),
              color = if (isGain) colors.commitHi else colors.inkMuted,
              modifier = Modifier.graphicsLayer { alpha = deltaAlpha },
            )
          }
        }
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(GitGoodRadii.full))
            .background(Color.White.copy(alpha = 0.08f)),
        ) {
          Box(
            modifier = Modifier
              .fillMaxHeight()
              .fillMaxWidth(animatedPct.coerceIn(0.04f, 1f))
              .clip(RoundedCornerShape(GitGoodRadii.full))
              .background(if (isGain) accentColor.copy(alpha = 0.85f) else colors.inkMuted.copy(alpha = 0.65f)),
          )
          Box(
            modifier = Modifier
              .align(Alignment.CenterStart)
              .fillMaxHeight()
              .fillMaxWidth((sa.beforePct / 100f).coerceIn(0.02f, 1f)),
          ) {
            Box(
              modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(1.5.dp)
                .background(colors.inkSecondary.copy(alpha = 0.6f)),
            )
          }
        }
      }
    }
  }
}

private fun fallbackSubAreaShifts(muscle: MajorMuscleGroup): List<SkillSubAreaShiftUi> = when (muscle) {
  MajorMuscleGroup.CHEST -> listOf(
    SkillSubAreaShiftUi("Upper Chest", 26, 30, "+4%", isPositive = true),
    SkillSubAreaShiftUi("Mid / Lower", 74, 70, "−4%", isPositive = false),
  )
  MajorMuscleGroup.BACK -> listOf(
    SkillSubAreaShiftUi("Lats", 54, 58, "+4%", isPositive = true),
    SkillSubAreaShiftUi("Upper Back", 46, 42, "−4%", isPositive = false),
  )
  MajorMuscleGroup.LEGS -> listOf(
    SkillSubAreaShiftUi("Quads", 52, 55, "+3%", isPositive = true),
    SkillSubAreaShiftUi("Glutes / Hams", 48, 45, "−3%", isPositive = false),
  )
  MajorMuscleGroup.SHOULDERS -> listOf(
    SkillSubAreaShiftUi("Side Delts", 37, 41, "+4%", isPositive = true),
    SkillSubAreaShiftUi("Front / Rear", 63, 59, "−4%", isPositive = false),
  )
  MajorMuscleGroup.BICEPS -> listOf(
    SkillSubAreaShiftUi("Long Head", 46, 49, "+3%", isPositive = true),
    SkillSubAreaShiftUi("Short / Brach", 54, 51, "−3%", isPositive = false),
  )
  MajorMuscleGroup.TRICEPS -> listOf(
    SkillSubAreaShiftUi("Long Head", 40, 44, "+4%", isPositive = true),
    SkillSubAreaShiftUi("Lat / Med", 60, 56, "−4%", isPositive = false),
  )
  MajorMuscleGroup.CORE -> listOf(
    SkillSubAreaShiftUi("Upper Abs", 48, 51, "+3%", isPositive = true),
    SkillSubAreaShiftUi("Lower / Obl", 52, 49, "−3%", isPositive = false),
  )
  MajorMuscleGroup.FOREARMS -> listOf(
    SkillSubAreaShiftUi("Flexors", 55, 58, "+3%", isPositive = true),
    SkillSubAreaShiftUi("Extensors", 45, 42, "−3%", isPositive = false),
  )
  MajorMuscleGroup.CARDIO -> listOf(
    SkillSubAreaShiftUi("Aerobic Z2", 65, 68, "+3%", isPositive = true),
    SkillSubAreaShiftUi("Threshold Z4+", 35, 32, "−3%", isPositive = false),
  )
}
