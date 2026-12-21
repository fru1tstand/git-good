package me.fru1t.gitgood.feature.today.hub

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.SkillBadge
import me.fru1t.gitgood.core.ui.components.shortLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

private val ACCESSORY_MUSCLES = listOf(
  MajorMuscleGroup.TRICEPS,
  MajorMuscleGroup.FOREARMS,
  MajorMuscleGroup.CARDIO,
)

// Accessory Muscles Row (Triceps, Forearms, Cardio)
@Composable
internal fun AccessoryMusclesRow(
  musclesById: Map<MajorMuscleGroup, MuscleNodeUi>,
  isSkillOpen: Boolean,
  isNonagonOpen: Boolean,
  activeMuscle: MajorMuscleGroup,
  onOpenSkill: (MajorMuscleGroup) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val accessoryAlpha by animateFloatAsState(
    targetValue = if (isNonagonOpen) 0.72f else 1f,
    animationSpec = tween(HUD_DURATION_MS, easing = HUD_EASE),
    label = "hud_accessory_alpha",
  )
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .graphicsLayer { alpha = accessoryAlpha },
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    ACCESSORY_MUSCLES.forEach { group ->
      val node = musclesById[group]
      val isSelected = isSkillOpen && activeMuscle == group
      val style = ReadinessStyle.from(
        readinessPct = node?.freshnessPct ?: 100f,
        isNeglected = node?.neglectState == NeglectState.NEGLECTED,
      )
      Surface(
        onClick = { onOpenSkill(group) },
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = style.fill,
        border = BorderStroke(1.dp, if (isSelected) colors.xp else style.stroke.copy(alpha = 0.55f)),
        modifier = Modifier
          .weight(1f)
          .testTag("today_muscle_${group.name}"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          MuscleIcon(muscle = group, tint = style.stroke, size = 14.dp)
          Text(
            text = group.shortLabel,
            style = GitGoodTheme.typography.monoMicro,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
internal fun HudConnectorLines(
  musclesById: Map<MajorMuscleGroup, MuscleNodeUi>,
  modifier: Modifier = Modifier,
) {
  fun strokeColor(group: MajorMuscleGroup) = ReadinessStyle.from(
    readinessPct = musclesById[group]?.freshnessPct ?: 100f,
    isNeglected = musclesById[group]?.neglectState == NeglectState.NEGLECTED,
  ).stroke.copy(alpha = 0.48f)

  val chestC = strokeColor(MajorMuscleGroup.CHEST)
  val shouldersC = strokeColor(MajorMuscleGroup.SHOULDERS)
  val bicepsC = strokeColor(MajorMuscleGroup.BICEPS)
  val backC = strokeColor(MajorMuscleGroup.BACK)
  val legsC = strokeColor(MajorMuscleGroup.LEGS)
  val coreC = strokeColor(MajorMuscleGroup.CORE)

  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
    val style = Stroke(width = 1.2.dp.toPx(), pathEffect = dash)

    fun elbow(color: Color, x0: Float, y0: Float, xm: Float, ym: Float, x1: Float, y1: Float) {
      val path = Path().apply {
        moveTo(w * x0, h * y0)
        lineTo(w * xm, h * ym)
        lineTo(w * x1, h * y1)
      }
      drawPath(path, color = color, style = style)
    }

    elbow(chestC, 0f, 0.17f, 0.20f, 0.17f, 0.37f, 0.28f)
    elbow(shouldersC, 0f, 0.50f, 0.18f, 0.50f, 0.28f, 0.30f)
    elbow(bicepsC, 0f, 0.82f, 0.20f, 0.82f, 0.30f, 0.46f)
    elbow(backC, 1f, 0.17f, 0.80f, 0.17f, 0.63f, 0.29f)
    elbow(legsC, 1f, 0.50f, 0.82f, 0.50f, 0.65f, 0.70f)
    elbow(coreC, 1f, 0.82f, 0.80f, 0.82f, 0.57f, 0.52f)
  }
}

@Composable
internal fun FlankSkillBadge(
  group: MajorMuscleGroup,
  node: MuscleNodeUi?,
  isSelected: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  SkillBadge(
    muscle = group,
    seasonalLevel = node?.seasonalLevel ?: 1,
    scoreLabel = node?.let { "${it.freshnessPct.toInt()}%" } ?: "100%",
    readinessPct = node?.freshnessPct ?: 100f,
    isNeglected = node?.neglectState == NeglectState.NEGLECTED,
    isExpanded = isSelected,
    onClick = if (enabled) onClick else null,
    tagPrefix = "today_muscle_${group.name}",
    modifier = Modifier.fillMaxWidth(),
  )
}
