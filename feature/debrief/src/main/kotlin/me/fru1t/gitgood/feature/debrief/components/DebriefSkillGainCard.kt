package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle
import me.fru1t.gitgood.feature.debrief.contract.TrainedMuscleBadgeUi

/** Choreography stage for a single muscle card inside Phase B Body section. */
internal enum class SkillCardAnimStage {
  PRE_ENTER,
  ENTERED,
  XP_DROPPED,
  SUCKING,
  CHARGING_MAX,
  EXPLODING,
  REPLACED,
  FILLED,
  FINAL,
}

internal val SKILL_EASE = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val SLAM_EASE = CubicBezierEasing(0.18f, 0.89f, 0.32f, 1.15f)

/**
 * Full-width animated Debrief Skill Gain Card matching the prototype's Phase B choreography:
 * - Sequential card entry (fade + rise + scale)
 * - Overlapping Z-axis `+XP` chip slam at center -> sucked right into Level badge
 * - XP progress bar fill, or 3-stage explosive Level-Up (charge 100% -> shard burst + Lv pop/shake -> fresh bar slides in from left)
 * - Sub-area / readiness shift strip underneath.
 */
@Composable
internal fun DebriefSkillGainCard(
  badge: TrainedMuscleBadgeUi,
  stage: SkillCardAnimStage,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val density = LocalDensity.current
  val readinessStyle = ReadinessStyle.from(readinessPct = badge.readinessPct)

  val isFinal = stage == SkillCardAnimStage.FINAL
  val isPreEnter = stage == SkillCardAnimStage.PRE_ENTER
  val isChargingMax = stage == SkillCardAnimStage.CHARGING_MAX
  val isExploding = stage == SkillCardAnimStage.EXPLODING
  val isReplaced = if (isFinal) badge.leveledUp else stage == SkillCardAnimStage.REPLACED
  val isLeveledVisual = if (isFinal) badge.leveledUp else (isExploding || isReplaced)
  val isFilled = isFinal || stage == SkillCardAnimStage.FILLED
  val hasAbsorbedXp = isFinal || isChargingMax || isExploding || isReplaced || isFilled
  val showXpDrop = stage == SkillCardAnimStage.XP_DROPPED || stage == SkillCardAnimStage.SUCKING

  val parsedXp = remember(badge.xpGainLabel) {
    badge.xpGainLabel?.filter { it.isDigit() }?.toIntOrNull() ?: 0
  }
  val accentColor = when {
    isLeveledVisual || badge.isCapacityHigh -> colors.legendaryHi
    else -> readinessStyle.stroke
  }

  val cardAlpha by animateFloatAsState(
    targetValue = if (isPreEnter) 0f else 1f,
    animationSpec = tween(320, easing = SKILL_EASE),
    label = "skill_card_alpha_${badge.muscleId}",
  )
  val cardOffsetY by animateFloatAsState(
    targetValue = if (isPreEnter) with(density) { 12.dp.toPx() } else 0f,
    animationSpec = tween(360, easing = SKILL_EASE),
    label = "skill_card_ty_${badge.muscleId}",
  )
  val cardScale by animateFloatAsState(
    targetValue = if (isPreEnter) 0.96f else 1f,
    animationSpec = tween(360, easing = SKILL_EASE),
    label = "skill_card_scale_${badge.muscleId}",
  )

  val beforeBarPct = (badge.progressFraction - 0.24f).coerceIn(0.12f, 0.88f)
  val afterBarPct = if (badge.leveledUp) {
    (badge.progressFraction * 0.38f).coerceIn(0.10f, 0.45f)
  } else {
    badge.progressFraction.coerceIn(0.18f, 1f)
  }
  val targetBarWidth = when {
    isChargingMax || isExploding -> 1f
    isReplaced -> afterBarPct
    isFilled -> afterBarPct
    else -> beforeBarPct
  }
  val animatedBarWidth by animateFloatAsState(
    targetValue = targetBarWidth,
    animationSpec = tween(420, easing = SKILL_EASE),
    label = "skill_bar_${badge.muscleId}",
  )

  // Dramatic Level-Up pop & shake
  val lvScale = remember(badge.muscleId) { Animatable(1f) }
  val lvRot = remember(badge.muscleId) { Animatable(0f) }
  val barSlideInX = remember(badge.muscleId) { Animatable(0f) }
  val shardProgress = remember(badge.muscleId) { Animatable(0f) }

  LaunchedEffect(stage) {
    if (stage == SkillCardAnimStage.EXPLODING) {
      launch {
        lvScale.snapTo(1f)
        lvScale.animateTo(1.85f, tween(130, easing = SKILL_EASE))
        lvScale.animateTo(1.65f, tween(120))
        lvScale.animateTo(1.12f, tween(340, easing = SKILL_EASE))
      }
      launch {
        lvRot.snapTo(0f)
        lvRot.animateTo(-7f, tween(90))
        lvRot.animateTo(7f, tween(90))
        lvRot.animateTo(-4f, tween(90))
        lvRot.animateTo(0f, tween(140))
      }
      launch {
        shardProgress.snapTo(0f)
        shardProgress.animateTo(1f, tween(600, easing = SKILL_EASE))
      }
    } else if (stage == SkillCardAnimStage.REPLACED) {
      barSlideInX.snapTo(-1f)
      barSlideInX.animateTo(0f, tween(420, easing = SKILL_EASE))
    } else if (stage == SkillCardAnimStage.FINAL) {
      lvScale.snapTo(1f)
      lvRot.snapTo(0f)
      barSlideInX.snapTo(0f)
    }
  }

  // Z-axis "+XP" drop & suck-in into level badge
  val xpChipScale = remember(badge.muscleId) { Animatable(1.85f) }
  val xpChipAlpha = remember(badge.muscleId) { Animatable(0f) }
  val xpChipTx = remember(badge.muscleId) { Animatable(0f) }
  val xpChipTy = remember(badge.muscleId) { Animatable(0f) }
  val xpChipRot = remember(badge.muscleId) { Animatable(-6f) }

  LaunchedEffect(stage) {
    val suckDx = with(density) { 108.dp.toPx() }
    val suckDy = with(density) { -22.dp.toPx() }
    when (stage) {
      SkillCardAnimStage.XP_DROPPED -> {
        xpChipScale.snapTo(1.85f)
        xpChipAlpha.snapTo(0f)
        xpChipTx.snapTo(0f)
        xpChipTy.snapTo(0f)
        xpChipRot.snapTo(-6f)
        launch { xpChipAlpha.animateTo(1f, tween(160)) }
        launch { xpChipScale.animateTo(1f, tween(320, easing = SLAM_EASE)) }
        launch { xpChipRot.animateTo(0f, tween(300, easing = SLAM_EASE)) }
      }
      SkillCardAnimStage.SUCKING -> {
        launch { xpChipTx.animateTo(suckDx, tween(320, easing = CubicBezierEasing(0.55f, 0.06f, 0.92f, 0.48f))) }
        launch { xpChipTy.animateTo(suckDy, tween(320)) }
        launch { xpChipScale.animateTo(0.24f, tween(320)) }
        launch { xpChipAlpha.animateTo(0f, tween(320)) }
      }
      else -> Unit
    }
  }

  val animatedXpCount by animateIntAsState(
    targetValue = if (hasAbsorbedXp) parsedXp else 0,
    animationSpec = tween(420, easing = SKILL_EASE),
    label = "skill_xp_count_${badge.muscleId}",
  )

  val cardShape = RoundedCornerShape(GitGoodRadii.md)
  val borderColor = if (isLeveledVisual) {
    colors.legendaryHi.copy(alpha = 0.8f)
  } else {
    colors.borderStrong.copy(alpha = 0.8f)
  }
  val bgBrush = if (isLeveledVisual) {
    Brush.horizontalGradient(listOf(Color(0xFF241D11), colors.canvas, Color(0xFF161B29)))
  } else {
    Brush.horizontalGradient(listOf(colors.canvas, colors.canvas))
  }

  Box(
    modifier = modifier
      .fillMaxWidth()
      .graphicsLayer {
        alpha = cardAlpha
        translationY = cardOffsetY
        scaleX = cardScale
        scaleY = cardScale
      },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(cardShape)
        .background(bgBrush)
        .border(1.dp, borderColor, cardShape)
        .clickable(onClick = onClick)
        .padding(horizontal = 11.dp, vertical = 9.dp)
        .testTag("debrief_skill_badge_${badge.muscleId.name.lowercase()}"),
      verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
      SkillGainCardHeader(
        badge = badge,
        accentColor = accentColor,
        isLeveledVisual = isLeveledVisual,
        isFinal = isFinal,
        parsedXp = parsedXp,
        animatedXpCount = animatedXpCount,
        lvScale = { lvScale.value },
        lvRot = { lvRot.value },
      )

      SkillGainProgressBar(
        accentColor = accentColor,
        isChargingMax = isChargingMax,
        isExploding = isExploding,
        isReplaced = isReplaced,
        isFinal = isFinal,
        animatedBarWidth = animatedBarWidth,
        shardProgress = { shardProgress.value },
        barSlideInX = { barSlideInX.value },
      )

      SkillGainSubAreaStrip(
        muscleId = badge.muscleId,
        hasAbsorbedXp = hasAbsorbedXp,
        accentColor = accentColor,
      )
    }

    if (showXpDrop && parsedXp > 0) {
      SkillGainXpDropChip(
        parsedXp = parsedXp,
        accentColor = accentColor,
        tx = { xpChipTx.value },
        ty = { xpChipTy.value },
        scale = { xpChipScale.value },
        rotation = { xpChipRot.value },
        alpha = { xpChipAlpha.value },
        modifier = Modifier.align(Alignment.Center),
      )
    }
  }
}
