package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.NonagonRadar
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.defaultNonagonTargetShares
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/**
 * Phase B `Body` card (`ObsidianCard`):
 * - Smooth choreographed entry + live-morphing Before/After [NonagonRadar]
 * - Capacity High pills (`accent.legendary`)
 * - Sequential full-width animated [DebriefSkillGainCard]s (Z-drop `+XP` -> suck-in -> bar/level explosion)
 * - Sub-region balance L1 error shift summary.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DebriefBodySection(
  content: DebriefContent,
  onEvent: (DebriefUiEvent) -> Unit,
  bodyVisible: Boolean = true,
  nonagonMorphProgress: Float = 1f,
  skillStages: Map<MajorMuscleGroup, SkillCardAnimStage> = emptyMap(),
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val density = LocalDensity.current
  val badges = content.trainedMuscleBadges
  val readinessMap = badges.associate { it.muscleId to it.readinessPct }
  val trainedSet = badges.map { it.muscleId }.toSet()

  val bodyAlpha by animateFloatAsState(
    targetValue = if (bodyVisible) 1f else 0f,
    animationSpec = tween(360, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
    label = "debrief_body_alpha",
  )
  val bodyTy by animateFloatAsState(
    targetValue = if (bodyVisible) 0f else with(density) { 10.dp.toPx() },
    animationSpec = tween(420, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
    label = "debrief_body_ty",
  )
  val bodyScale by animateFloatAsState(
    targetValue = if (bodyVisible) 1f else 0.98f,
    animationSpec = tween(420, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
    label = "debrief_body_scale",
  )

  ObsidianCard(
    modifier = modifier
      .fillMaxWidth()
      .graphicsLayer {
        alpha = bodyAlpha
        translationY = bodyTy
        scaleX = bodyScale
        scaleY = bodyScale
      }
      .testTag("debrief_body_section"),
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(14.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Body",
          style = typography.titleMd,
          color = colors.inkPrimary,
        )
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.full),
          color = colors.xpSoftFill,
          border = BorderStroke(1.dp, colors.xpSoftBorder),
        ) {
          Text(
            text = if (badges.isEmpty()) "Baseline Held" else "${badges.size} muscles trained",
            style = typography.monoMicro,
            color = colors.xpHi,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }

      if (content.nonagonAfterScores.isNotEmpty()) {
        val resolvedTargets = content.nonagonTargetShares.ifEmpty { defaultNonagonTargetShares() }
        val beforePct = computeBalancePct(content.nonagonBeforeScores, resolvedTargets)
        val afterPct = computeBalancePct(content.nonagonAfterScores, resolvedTargets)
        val livePct = (beforePct + (afterPct - beforePct) * nonagonMorphProgress).roundToInt()
        val deltaPct = afterPct - beforePct

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GitGoodRadii.md))
            .background(colors.canvas)
            .padding(vertical = 10.dp, horizontal = 10.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
              Text(text = "MUSCLE BALANCE", style = typography.monoMicro, color = colors.xp)
              Text(text = "9-Axis", style = typography.monoMicro, color = colors.inkMuted)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
              if (beforePct > 0 && deltaPct != 0) {
                Text(text = "$beforePct% →", style = typography.monoMicro, color = colors.inkMuted)
              }
              Text(text = "$livePct%", style = typography.monoLabelSm, color = colors.inkPrimary)
              if (deltaPct > 0 && nonagonMorphProgress > 0.35f) {
                Text(text = "+$deltaPct%", style = typography.monoMicro, color = colors.commitHi)
              }
            }
          }

          NonagonRadar(
            shares = content.nonagonAfterScores,
            targetShares = resolvedTargets,
            beforeShares = content.nonagonBeforeScores.takeIf { it.isNotEmpty() },
            readinessByMuscle = readinessMap,
            highlightedMuscles = trainedSet,
            morphProgress = nonagonMorphProgress,
            mini = false,
            size = 204.dp,
            showLegend = true,
            onAxisClick = { muscle -> onEvent(DebriefUiEvent.TapMuscleRow(muscle)) },
            tagPrefix = "debrief_nonagon_radar",
          )
        }
      }

      if (content.capacityHighMuscles.isNotEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          content.capacityHighMuscles.forEach { muscle ->
            Surface(
              onClick = { onEvent(DebriefUiEvent.TapMuscleRow(muscle)) },
              shape = RoundedCornerShape(GitGoodRadii.full),
              color = colors.legendarySoftFill,
              border = BorderStroke(1.dp, colors.legendarySoftBorder),
              modifier = Modifier.testTag("debrief_capacity_high_badge_${muscle.name}"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                GitGoodIcon(
                  icon = GitGoodIconType.STAR,
                  contentDescription = null,
                  tint = colors.legendaryHi,
                  size = 11.dp,
                )
                Text(
                  text = "Capacity High · ${muscle.displayName}",
                  style = typography.monoMicro,
                  color = colors.legendaryHi,
                )
              }
            }
          }
        }
      }

      if (badges.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          badges.forEach { badge ->
            key(badge.muscleId) {
              val defaultStage = if (bodyVisible) SkillCardAnimStage.FINAL else SkillCardAnimStage.PRE_ENTER
              val stage = skillStages[badge.muscleId] ?: defaultStage
              AnimatedVisibility(
                visible = stage != SkillCardAnimStage.PRE_ENTER,
                enter = expandVertically(
                  animationSpec = tween(260, easing = SKILL_EASE),
                  expandFrom = Alignment.Top,
                ) + fadeIn(tween(240, easing = SKILL_EASE)),
              ) {
                DebriefSkillGainCard(
                  badge = badge,
                  stage = stage,
                  onClick = { onEvent(DebriefUiEvent.TapMuscleRow(badge.muscleId)) },
                )
              }
            }
          }
        }
      } else {
        Text(
          text = "No working sets logged — readiness & balance baseline preserved.",
          style = typography.labelSm,
          color = colors.roughDayInk,
        )
      }

      content.subRegionShift?.let { shift ->
        val windowLabel = when (shift.window) {
          SubRegionWindow.DAYS_7 -> "7d"
          SubRegionWindow.DAYS_42 -> "42d"
          SubRegionWindow.SEASON -> "Season"
        }
        val improved = shift.afterL1Error <= shift.beforeL1Error
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.canvas,
          border = BorderStroke(
            width = 1.dp,
            color = if (improved) colors.commitSoftBorder else colors.border,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("debrief_body_subregion_summary"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Sub-Region Balance ($windowLabel)",
              style = typography.labelSm,
              color = colors.inkSecondary,
            )
            Text(
              text = "L1 ${DebriefUiMapper.formatDecimal3(shift.beforeL1Error)} → " +
                DebriefUiMapper.formatDecimal3(shift.afterL1Error),
              style = typography.monoLabelSm,
              color = if (improved) colors.commitHi else colors.roughDayInk,
            )
          }
        }
      }
    }
  }
}

private fun computeBalancePct(
  shares: Map<MajorMuscleGroup, Float>,
  targetShares: Map<MajorMuscleGroup, Float>,
): Int {
  if (shares.isEmpty()) return 0
  val ratios = shares.mapNotNull { (muscle, share) ->
    val target = targetShares[muscle] ?: muscle.defaultNonagonShare.toFloat()
    if (target <= 0f) return@mapNotNull null
    val s = (share / target).coerceIn(0f, 2f)
    if (s <= 1f) s else (1f / s)
  }
  if (ratios.isEmpty()) return 0
  return (ratios.average() * 100.0).roundToInt().coerceIn(0, 100)
}
