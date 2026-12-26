package me.fru1t.gitgood.feature.debrief.screen

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.feature.debrief.components.SkillCardAnimStage
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent

internal class DebriefIntroState(
  shouldAnimateIntro: Boolean,
  muscles: List<MajorMuscleGroup>,
) {
  var introSkipped by mutableStateOf(!shouldAnimateIntro)
  var bodyVisible by mutableStateOf(!shouldAnimateIntro)
  val nonagonMorph = Animatable(if (shouldAnimateIntro) 0f else 1f)
  val skillStages = mutableStateMapOf<MajorMuscleGroup, SkillCardAnimStage>().apply {
    val initialStage = if (shouldAnimateIntro) SkillCardAnimStage.PRE_ENTER else SkillCardAnimStage.FINAL
    muscles.forEach { muscle -> put(muscle, initialStage) }
  }
  var portalHatchOpen by mutableStateOf(!shouldAnimateIntro)
  var belowCardsVisible by mutableStateOf(!shouldAnimateIntro)
}

@Composable
internal fun rememberDebriefIntroState(
  content: DebriefContent,
  isFinalized: Boolean,
  replayKey: Int,
  replayUnopenedChest: Boolean,
  scrollState: ScrollState,
): DebriefIntroState {
  // Phase B Intro Choreography State (Body Nonagon -> Sequential Skill Cards -> Portal Hatch -> Below Cards)
  val shouldAnimateIntro = isFinalized && (replayUnopenedChest || (!content.lootboxOpened && !content.isReadOnlyHistory))
  val state = remember(content.segmentId, isFinalized, replayKey) {
    DebriefIntroState(
      shouldAnimateIntro = shouldAnimateIntro,
      muscles = content.trainedMuscleBadges.map { it.muscleId },
    )
  }

  LaunchedEffect(content.segmentId, isFinalized, replayKey, state.introSkipped) {
    if (!isFinalized) return@LaunchedEffect
    if (state.introSkipped || !shouldAnimateIntro) {
      state.bodyVisible = true
      state.nonagonMorph.snapTo(1f)
      content.trainedMuscleBadges.forEach { b ->
        state.skillStages[b.muscleId] = SkillCardAnimStage.FINAL
      }
      state.portalHatchOpen = true
      state.belowCardsVisible = true
      return@LaunchedEffect
    }

    scrollState.scrollTo(0)
    state.bodyVisible = false
    state.nonagonMorph.snapTo(0f)
    state.portalHatchOpen = false
    state.belowCardsVisible = false
    content.trainedMuscleBadges.forEach { b ->
      state.skillStages[b.muscleId] = SkillCardAnimStage.PRE_ENTER
    }

    // Stage 1: Reveal Body section + morph 9-Axis Nonagon before -> after
    delay(60L)
    state.bodyVisible = true
    delay(160L)
    state.nonagonMorph.animateTo(1f, tween(700, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)))

    // Stage 2: Sequential Muscle Skill Cards (Enter -> Z-drop XP -> Sucked Right -> Fill / Level-Up Explosion)
    content.trainedMuscleBadges.forEach { badge ->
      state.skillStages[badge.muscleId] = SkillCardAnimStage.ENTERED
      delay(200L)
      state.skillStages[badge.muscleId] = SkillCardAnimStage.XP_DROPPED
      delay(310L)
      state.skillStages[badge.muscleId] = SkillCardAnimStage.SUCKING
      delay(230L)
      if (badge.leveledUp) {
        state.skillStages[badge.muscleId] = SkillCardAnimStage.CHARGING_MAX
        delay(260L)
        state.skillStages[badge.muscleId] = SkillCardAnimStage.EXPLODING
        delay(600L)
        state.skillStages[badge.muscleId] = SkillCardAnimStage.REPLACED
        delay(220L)
      } else {
        state.skillStages[badge.muscleId] = SkillCardAnimStage.FILLED
        delay(260L)
      }
    }

    // Stage 3: Unfold Lootbox Portal Hatch
    delay(120L)
    state.portalHatchOpen = true
    // Stage 4: Fade in cards below
    delay(360L)
    state.belowCardsVisible = true
  }

  return state
}
