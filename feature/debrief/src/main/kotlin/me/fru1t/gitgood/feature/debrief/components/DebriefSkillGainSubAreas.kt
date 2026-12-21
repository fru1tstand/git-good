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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun SkillGainSubAreaStrip(
  muscleId: MajorMuscleGroup,
  hasAbsorbedXp: Boolean,
  accentColor: Color,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val subAreas = remember(muscleId) { skillSubAreaDeltas(muscleId) }

  HorizontalDivider(color = colors.border.copy(alpha = 0.55f))
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    subAreas.forEach { sa ->
      val livePct = if (hasAbsorbedXp) sa.afterPct else sa.beforePct
      val animatedPct by animateFloatAsState(
        targetValue = livePct / 100f,
        animationSpec = tween(500, easing = SKILL_EASE),
        label = "sub_shift_${muscleId}_${sa.name}",
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = sa.name,
            style = typography.monoMicro,
            color = colors.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Text(
            text = if (hasAbsorbedXp) "$livePct% ${sa.delta}" else "$livePct%",
            style = typography.monoMicro,
            color = if (hasAbsorbedXp && sa.delta.startsWith("+")) colors.commitHi else colors.inkSecondary,
          )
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
              .fillMaxWidth(animatedPct.coerceIn(0.05f, 1f))
              .clip(RoundedCornerShape(GitGoodRadii.full))
              .background(if (sa.delta.startsWith("+")) accentColor.copy(alpha = 0.88f) else colors.inkMuted),
          )
        }
      }
    }
  }
}

private data class SkillSubAreaDelta(
  val name: String,
  val beforePct: Int,
  val afterPct: Int,
  val delta: String,
)

private fun skillSubAreaDeltas(muscle: MajorMuscleGroup): List<SkillSubAreaDelta> = when (muscle) {
  MajorMuscleGroup.CHEST -> listOf(
    SkillSubAreaDelta("Upper Chest", 26, 30, "+4%"),
    SkillSubAreaDelta("Mid / Lower", 74, 70, "−4%"),
  )
  MajorMuscleGroup.BACK -> listOf(
    SkillSubAreaDelta("Lats", 54, 58, "+4%"),
    SkillSubAreaDelta("Upper Back", 46, 42, "−4%"),
  )
  MajorMuscleGroup.LEGS -> listOf(
    SkillSubAreaDelta("Quads", 52, 55, "+3%"),
    SkillSubAreaDelta("Glutes / Hams", 48, 45, "−3%"),
  )
  MajorMuscleGroup.SHOULDERS -> listOf(
    SkillSubAreaDelta("Side Delts", 37, 41, "+4%"),
    SkillSubAreaDelta("Front / Rear", 63, 59, "−4%"),
  )
  MajorMuscleGroup.BICEPS -> listOf(
    SkillSubAreaDelta("Long Head", 46, 49, "+3%"),
    SkillSubAreaDelta("Short / Brach", 54, 51, "−3%"),
  )
  MajorMuscleGroup.TRICEPS -> listOf(
    SkillSubAreaDelta("Long Head", 40, 44, "+4%"),
    SkillSubAreaDelta("Lat / Med", 60, 56, "−4%"),
  )
  MajorMuscleGroup.CORE -> listOf(
    SkillSubAreaDelta("Upper Abs", 48, 51, "+3%"),
    SkillSubAreaDelta("Lower / Obl", 52, 49, "−3%"),
  )
  MajorMuscleGroup.FOREARMS -> listOf(
    SkillSubAreaDelta("Flexors", 55, 58, "+3%"),
    SkillSubAreaDelta("Extensors", 45, 42, "−3%"),
  )
  MajorMuscleGroup.CARDIO -> listOf(
    SkillSubAreaDelta("Aerobic Z2", 65, 68, "+3%"),
    SkillSubAreaDelta("Threshold Z4+", 35, 32, "−3%"),
  )
}
