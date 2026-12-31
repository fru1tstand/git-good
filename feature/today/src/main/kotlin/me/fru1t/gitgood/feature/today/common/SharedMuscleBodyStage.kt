package me.fru1t.gitgood.feature.today.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.ui.components.MajorLiftingMuscle
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

internal val SHARED_STAGE_HEIGHT = 268.dp
internal const val SILHOUETTE_ASPECT_RATIO = 186f / 104f
private val DEFAULT_SILHOUETTE_WIDTH = 104.dp
private val DEFAULT_SILHOUETTE_HEIGHT = 186.dp

private val LEFT_FLANK_LIFTING = listOf(
  MajorLiftingMuscle.CHEST,
  MajorLiftingMuscle.SHOULDERS,
  MajorLiftingMuscle.LEGS,
)

private val RIGHT_FLANK_LIFTING = listOf(
  MajorLiftingMuscle.BACK,
  MajorLiftingMuscle.ARMS,
  MajorLiftingMuscle.CORE,
)

/**
 * Reusable 3-left / body-silhouette / 3-right muscle selection stage shared between TodayHub's
 * overview state and TemplatePicker Vibes `Pick Muscles`.
 */
@Composable
internal fun SelectableBodyMuscleStage(
  musclesById: Map<MajorMuscleGroup, MuscleNodeUi>,
  armsNode: MuscleNodeUi,
  playerVisualMode: PlayerVisualMode,
  selectedLiftingMuscles: Set<MajorLiftingMuscle>,
  enabled: Boolean = true,
  tagPrefix: String = "picker_vibe_muscle",
  silhouetteTag: String = "picker_vibe_body_silhouette",
  onMuscleToggle: (MajorLiftingMuscle) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val selectedBodyMuscles = selectedLiftingMuscles.flatMapTo(HashSet()) { it.memberMuscles }

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxWidth()
      .height(SHARED_STAGE_HEIGHT),
  ) {
    val badgeColWidth = (maxWidth * 0.34f).coerceIn(96.dp, 152.dp)
    val compactBadges = badgeColWidth < 126.dp
    val centerGap = (maxWidth - badgeColWidth * 2).coerceAtLeast(88.dp)
    val silhouetteWidth = (centerGap - 10.dp).coerceIn(78.dp, 124.dp)
    val silhouetteHeight = (silhouetteWidth * SILHOUETTE_ASPECT_RATIO).coerceIn(144.dp, 224.dp)

    HudConnectorLines(
      musclesById = musclesById,
      armsNode = armsNode,
      silhouetteWidth = silhouetteWidth,
      silhouetteHeight = silhouetteHeight,
      modifier = Modifier
        .align(Alignment.Center)
        .width(centerGap)
        .requiredHeight(SHARED_STAGE_HEIGHT),
    )

    Box(
      modifier = Modifier.align(Alignment.Center),
      contentAlignment = Alignment.Center,
    ) {
      SharedMuscleBodySilhouette(
        muscles = musclesById,
        visualMode = playerVisualMode,
        selectedMuscles = selectedBodyMuscles,
        reticleAnchor = null,
        tagPrefix = silhouetteTag,
        width = silhouetteWidth,
        height = silhouetteHeight,
      )
    }

    FlankBadgeColumn(
      muscles = LEFT_FLANK_LIFTING,
      musclesById = musclesById,
      armsNode = armsNode,
      selectedMuscles = selectedLiftingMuscles,
      enabled = enabled,
      compact = compactBadges,
      tagPrefix = tagPrefix,
      selectedAccentColor = colors.commit,
      selectedContainerColor = colors.commitSoftFill,
      onMuscleClick = onMuscleToggle,
      modifier = Modifier
        .align(Alignment.CenterStart)
        .width(badgeColWidth)
        .requiredHeight(SHARED_STAGE_HEIGHT),
    )

    FlankBadgeColumn(
      muscles = RIGHT_FLANK_LIFTING,
      musclesById = musclesById,
      armsNode = armsNode,
      selectedMuscles = selectedLiftingMuscles,
      enabled = enabled,
      compact = compactBadges,
      tagPrefix = tagPrefix,
      selectedAccentColor = colors.commit,
      selectedContainerColor = colors.commitSoftFill,
      onMuscleClick = onMuscleToggle,
      modifier = Modifier
        .align(Alignment.CenterEnd)
        .width(badgeColWidth)
        .requiredHeight(SHARED_STAGE_HEIGHT),
    )
  }
}

@Composable
private fun FlankBadgeColumn(
  muscles: List<MajorLiftingMuscle>,
  musclesById: Map<MajorMuscleGroup, MuscleNodeUi>,
  armsNode: MuscleNodeUi,
  selectedMuscles: Set<MajorLiftingMuscle>,
  enabled: Boolean,
  compact: Boolean,
  tagPrefix: String,
  selectedAccentColor: Color,
  selectedContainerColor: Color,
  onMuscleClick: (MajorLiftingMuscle) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    muscles.forEach { muscle ->
      val node = if (muscle == MajorLiftingMuscle.ARMS) armsNode else musclesById[muscle.iconMuscle]
      FlankSkillBadge(
        iconMuscle = muscle.iconMuscle,
        label = muscle.displayName,
        tagPrefix = "${tagPrefix}_${muscle.name}",
        node = node,
        isSelected = muscle in selectedMuscles,
        enabled = enabled,
        compact = compact,
        selectedAccentColor = selectedAccentColor,
        selectedContainerColor = selectedContainerColor,
        onClick = { onMuscleClick(muscle) },
      )
    }
  }
}

/**
 * Dashed elbow leader lines connecting the 6 flanking major muscle [FlankSkillBadge]s
 * (Left: Chest, Shoulders, Legs; Right: Back, Arms, Core) to their regions on the
 * centered [SharedMuscleBodySilhouette].
 */
@Composable
internal fun HudConnectorLines(
  musclesById: Map<MajorMuscleGroup, MuscleNodeUi>,
  armsNode: MuscleNodeUi,
  modifier: Modifier = Modifier,
  silhouetteWidth: Dp = DEFAULT_SILHOUETTE_WIDTH,
  silhouetteHeight: Dp = DEFAULT_SILHOUETTE_HEIGHT,
) {
  fun strokeColor(node: MuscleNodeUi?) = ReadinessStyle.from(
    readinessPct = node?.freshnessPct ?: 100f,
    isNeglected = node?.neglectState == NeglectState.NEGLECTED,
  ).stroke.copy(alpha = 0.48f)

  val chestC = strokeColor(musclesById[MajorMuscleGroup.CHEST])
  val shouldersC = strokeColor(musclesById[MajorMuscleGroup.SHOULDERS])
  val legsC = strokeColor(musclesById[MajorMuscleGroup.LEGS])
  val backC = strokeColor(musclesById[MajorMuscleGroup.BACK])
  val armsC = strokeColor(armsNode)
  val coreC = strokeColor(musclesById[MajorMuscleGroup.CORE])

  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val bodyW = silhouetteWidth.toPx()
    val bodyH = silhouetteHeight.toPx()
    val bodyLeft = (w - bodyW) / 2f
    val bodyRight = bodyLeft + bodyW
    val bodyTop = (h - bodyH) / 2f
    val elbowInset = 5.dp.toPx()
    val minRun = 6.dp.toPx()
    val xmLeft = (bodyLeft - elbowInset).coerceAtLeast(minRun)
    val xmRight = (bodyRight + elbowInset).coerceAtMost(w - minRun)

    val yTop = h * 0.15f
    val yMid = h * 0.50f
    val yBot = h * 0.85f

    val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
    val style = Stroke(width = 1.2.dp.toPx(), pathEffect = dash)

    fun bodyPoint(sx: Float, sy: Float): Offset = Offset(
      x = bodyLeft + bodyW * sx,
      y = bodyTop + bodyH * sy,
    )

    fun elbow(color: Color, x0: Float, y0: Float, xm: Float, target: Offset) {
      val path = Path().apply {
        moveTo(x0, y0)
        lineTo(xm, y0)
        lineTo(target.x, target.y)
      }
      drawPath(path, color = color, style = style)
    }

    elbow(chestC, 0f, yTop, xmLeft, bodyPoint(0.36f, 0.28f))
    elbow(shouldersC, 0f, yMid, xmLeft, bodyPoint(0.22f, 0.27f))
    elbow(legsC, 0f, yBot, xmLeft, bodyPoint(0.38f, 0.72f))

    elbow(backC, w, yTop, xmRight, bodyPoint(0.68f, 0.30f))
    elbow(armsC, w, yMid, xmRight, bodyPoint(0.82f, 0.37f))
    elbow(coreC, w, yBot, xmRight, bodyPoint(0.60f, 0.48f))
  }
}
