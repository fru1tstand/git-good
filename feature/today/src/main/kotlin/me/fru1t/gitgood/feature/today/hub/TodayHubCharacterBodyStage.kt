package me.fru1t.gitgood.feature.today.hub

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.ui.components.MajorLiftingMuscle
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.feature.today.common.FlankSkillBadge
import me.fru1t.gitgood.feature.today.common.HudConnectorLines
import me.fru1t.gitgood.feature.today.common.SHARED_STAGE_HEIGHT
import me.fru1t.gitgood.feature.today.common.SILHOUETTE_ASPECT_RATIO
import me.fru1t.gitgood.feature.today.common.SharedMuscleBodySilhouette

private val OVERVIEW_STAGE_HEIGHT = SHARED_STAGE_HEIGHT
private val SKILL_STAGE_HEIGHT = 292.dp
private val NONAGON_STAGE_HEIGHT = 194.dp

// Interactive Iron Man Body Stage: badges slide away, character dances left/right or shrinks!
@Composable
internal fun CharacterBodyStage(
  hudMode: HudFocusMode,
  activeSelection: HudSelection,
  activeNode: MuscleNodeUi?,
  armsNode: MuscleNodeUi,
  isLeftSide: Boolean,
  playerVisualMode: PlayerVisualMode,
  musclesById: Map<MajorMuscleGroup, MuscleNodeUi>,
  onOpenSelection: (HudSelection) -> Unit,
  onResetOverview: () -> Unit,
  onMuscleClick: (MajorMuscleGroup) -> Unit,
) {
  val isSkillOpen = hudMode == HudFocusMode.SKILL
  val isNonagonOpen = hudMode == HudFocusMode.NONAGON

  val stageHeight by animateDpAsState(
    targetValue = when (hudMode) {
      HudFocusMode.NONAGON -> NONAGON_STAGE_HEIGHT
      HudFocusMode.SKILL -> SKILL_STAGE_HEIGHT
      HudFocusMode.OVERVIEW -> OVERVIEW_STAGE_HEIGHT
    },
    animationSpec = tween(HUD_DURATION_MS, easing = HUD_EASE),
    label = "hud_stage_height",
  )

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxWidth()
      .height(stageHeight)
      .clipToBounds(),
  ) {
    val density = LocalDensity.current
    val stageWidthPx = with(density) { maxWidth.toPx() }
    val slideOutPx = with(density) { 36.dp.toPx() }
    val statsSlidePx = with(density) { 44.dp.toPx() }
    val badgeColWidth = (maxWidth * 0.34f).coerceIn(96.dp, 152.dp)
    val compactBadges = badgeColWidth < 126.dp
    val centerGap = (maxWidth - badgeColWidth * 2).coerceAtLeast(88.dp)
    val silhouetteWidth = (centerGap - 10.dp).coerceIn(78.dp, 124.dp)
    val silhouetteHeight = (silhouetteWidth * SILHOUETTE_ASPECT_RATIO).coerceIn(144.dp, 224.dp)

    val badgesAlpha by animateFloatAsState(
      targetValue = when (hudMode) {
        HudFocusMode.SKILL -> 0f
        HudFocusMode.NONAGON -> 0.68f
        HudFocusMode.OVERVIEW -> 1f
      },
      animationSpec = tween(HUD_DURATION_MS, easing = HUD_EASE),
      label = "hud_badges_alpha",
    )
    val badgesScale by animateFloatAsState(
      targetValue = when (hudMode) {
        HudFocusMode.SKILL -> 0.90f
        HudFocusMode.NONAGON -> 0.72f
        HudFocusMode.OVERVIEW -> 1f
      },
      animationSpec = tween(HUD_DURATION_MS, easing = HUD_EASE),
      label = "hud_badges_scale",
    )
    val leftBadgesTx by animateFloatAsState(
      targetValue = if (isSkillOpen) -slideOutPx else 0f,
      animationSpec = tween(HUD_DURATION_MS, easing = HUD_EASE),
      label = "hud_left_tx",
    )
    val rightBadgesTx by animateFloatAsState(
      targetValue = if (isSkillOpen) slideOutPx else 0f,
      animationSpec = tween(HUD_DURATION_MS, easing = HUD_EASE),
      label = "hud_right_tx",
    )

    val bodyShiftFraction = if (maxWidth < 340.dp) 0.39f else 0.36f
    val statsPanelWidthFraction = if (maxWidth < 340.dp) 0.78f else 0.72f
    val bodyTx by animateFloatAsState(
      targetValue = when {
        isSkillOpen -> if (isLeftSide) stageWidthPx * bodyShiftFraction else -stageWidthPx * bodyShiftFraction
        else -> 0f
      },
      animationSpec = tween(HUD_DURATION_MS, easing = HUD_EASE),
      label = "hud_body_tx",
    )
    val bodyScale by animateFloatAsState(
      targetValue = when (hudMode) {
        HudFocusMode.NONAGON -> 0.74f
        HudFocusMode.SKILL -> 0.90f
        HudFocusMode.OVERVIEW -> 1f
      },
      animationSpec = tween(HUD_DURATION_MS, easing = HUD_EASE),
      label = "hud_body_scale",
    )
    val bodyAlpha by animateFloatAsState(
      targetValue = if (isNonagonOpen) 0.85f else 1f,
      animationSpec = tween(HUD_DURATION_MS, easing = HUD_EASE),
      label = "hud_body_alpha",
    )
    val connectorsAlpha by animateFloatAsState(
      targetValue = if (hudMode == HudFocusMode.OVERVIEW) 1f else 0f,
      animationSpec = tween(320, easing = HUD_EASE),
      label = "hud_connectors_alpha",
    )
    val statsAlpha by animateFloatAsState(
      targetValue = if (isSkillOpen) 1f else 0f,
      animationSpec = tween(HUD_DURATION_MS, easing = HUD_EASE),
      label = "hud_stats_alpha",
    )
    val statsTx by animateFloatAsState(
      targetValue = when {
        isSkillOpen -> 0f
        isLeftSide -> -statsSlidePx
        else -> statsSlidePx
      },
      animationSpec = tween(HUD_DURATION_MS, easing = HUD_EASE),
      label = "hud_stats_tx",
    )
    val statsScale by animateFloatAsState(
      targetValue = if (isSkillOpen) 1f else 0.92f,
      animationSpec = tween(HUD_DURATION_MS, easing = HUD_EASE),
      label = "hud_stats_scale",
    )

    // Dashed Reticle Connector Lines bridging flanking badges to body regions
    if (connectorsAlpha > 0.02f) {
      HudConnectorLines(
        musclesById = musclesById,
        armsNode = armsNode,
        silhouetteWidth = silhouetteWidth,
        silhouetteHeight = silhouetteHeight,
        modifier = Modifier
          .align(Alignment.Center)
          .width(centerGap)
          .requiredHeight(OVERVIEW_STAGE_HEIGHT)
          .graphicsLayer { alpha = connectorsAlpha },
      )
    }

    // Center Body Silhouette
    Box(
      modifier = Modifier
        .align(Alignment.Center)
        .graphicsLayer {
          translationX = bodyTx
          scaleX = bodyScale
          scaleY = bodyScale
          alpha = bodyAlpha
        }
        .clickable(
          enabled = hudMode != HudFocusMode.OVERVIEW,
          indication = null,
          interactionSource = remember { MutableInteractionSource() },
          onClick = onResetOverview,
        ),
      contentAlignment = Alignment.Center,
    ) {
      SharedMuscleBodySilhouette(
        muscles = musclesById,
        visualMode = playerVisualMode,
        selectedMuscles = if (isSkillOpen) activeSelection.selectedBodyMuscles() else emptySet(),
        reticleAnchor = if (isSkillOpen) activeSelection.reticleAnchor() else null,
        width = silhouetteWidth,
        height = silhouetteHeight,
      )
    }

    // Left Skill Badges Column (lay out at full overview height so scale(0.72) fits cleanly inside NONAGON mode)
    Column(
      modifier = Modifier
        .align(Alignment.CenterStart)
        .width(badgeColWidth)
        .requiredHeight(OVERVIEW_STAGE_HEIGHT)
        .graphicsLayer {
          translationX = leftBadgesTx
          scaleX = badgesScale
          scaleY = badgesScale
          alpha = badgesAlpha
          transformOrigin = TransformOrigin(0f, 0.5f)
        },
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      LEFT_FLANK_MUSCLES.forEach { group ->
        val selection = HudSelection.Single(group)
        FlankSkillBadge(
          iconMuscle = group,
          label = group.displayName,
          tagPrefix = "today_muscle_${group.name}",
          node = musclesById[group],
          isSelected = isSkillOpen && activeSelection == selection,
          enabled = !isSkillOpen,
          compact = compactBadges,
          onClick = { onOpenSelection(selection) },
        )
      }
    }

    // Right Skill Badges Column (Back, Arms rollup, Core)
    val rightBadges = listOf(
      Triple(MajorMuscleGroup.BACK, MajorMuscleGroup.BACK.displayName, HudSelection.Single(MajorMuscleGroup.BACK) to musclesById[MajorMuscleGroup.BACK]),
      Triple(MajorLiftingMuscle.ARMS.iconMuscle, MajorLiftingMuscle.ARMS.displayName, HudSelection.Arms to armsNode),
      Triple(MajorMuscleGroup.CORE, MajorMuscleGroup.CORE.displayName, HudSelection.Single(MajorMuscleGroup.CORE) to musclesById[MajorMuscleGroup.CORE]),
    )
    Column(
      modifier = Modifier
        .align(Alignment.CenterEnd)
        .width(badgeColWidth)
        .requiredHeight(OVERVIEW_STAGE_HEIGHT)
        .graphicsLayer {
          translationX = rightBadgesTx
          scaleX = badgesScale
          scaleY = badgesScale
          alpha = badgesAlpha
          transformOrigin = TransformOrigin(1f, 0.5f)
        },
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      rightBadges.forEach { (iconMuscle, label, selAndNode) ->
        val (selection, node) = selAndNode
        val tagPrefix = if (selection is HudSelection.Arms) "today_muscle_ARMS" else "today_muscle_${iconMuscle.name}"
        FlankSkillBadge(
          iconMuscle = iconMuscle,
          label = label,
          tagPrefix = tagPrefix,
          node = node,
          isSelected = isSkillOpen && activeSelection == selection,
          enabled = !isSkillOpen,
          compact = compactBadges,
          onClick = { onOpenSelection(selection) },
        )
      }
    }

    // Holographic Inline Stats Panel sliding beside shifted body
    if (isSkillOpen || statsAlpha > 0.02f) {
      InlineSkillStatsHudPanel(
        selection = activeSelection,
        node = activeNode,
        musclesById = musclesById,
        onMuscleClick = onMuscleClick,
        onBackClick = onResetOverview,
        modifier = Modifier
          .align(if (isLeftSide) Alignment.CenterStart else Alignment.CenterEnd)
          .fillMaxWidth(statsPanelWidthFraction)
          .fillMaxHeight()
          .graphicsLayer {
            translationX = statsTx
            scaleX = statsScale
            scaleY = statsScale
            alpha = statsAlpha
          },
      )
    }
  }
}
