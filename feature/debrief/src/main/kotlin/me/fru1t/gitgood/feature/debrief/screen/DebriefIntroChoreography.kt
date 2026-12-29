package me.fru1t.gitgood.feature.debrief.screen

import androidx.compose.animation.core.Animatable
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
import me.fru1t.gitgood.feature.debrief.components.SKILL_EASE
import me.fru1t.gitgood.feature.debrief.components.SkillCardAnimStage
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent

internal class DebriefIntroState(
  shouldAnimateIntro: Boolean,
  muscles: List<MajorMuscleGroup>,
) {
  var introSkipped by mutableStateOf(!shouldAnimateIntro)
  var autoScrollCancelled by mutableStateOf(false)
  var bodyVisible by mutableStateOf(!shouldAnimateIntro)
  val nonagonMorph = Animatable(if (shouldAnimateIntro) 0f else 1f)
  var capacityHighVisible by mutableStateOf(!shouldAnimateIntro)
  val skillStages = mutableStateMapOf<MajorMuscleGroup, SkillCardAnimStage>().apply {
    val initialStage = if (shouldAnimateIntro) SkillCardAnimStage.PRE_ENTER else SkillCardAnimStage.FINAL
    muscles.forEach { muscle -> put(muscle, initialStage) }
  }
  var subRegionSummaryVisible by mutableStateOf(!shouldAnimateIntro)
  var portalHatchOpen by mutableStateOf(!shouldAnimateIntro)
  var predictionCardVisible by mutableStateOf(!shouldAnimateIntro)
  var staminaCardVisible by mutableStateOf(!shouldAnimateIntro)
  var footerVisible by mutableStateOf(!shouldAnimateIntro)
}

@Composable
internal fun rememberDebriefIntroState(
  content: DebriefContent,
  isFinalized: Boolean,
  replayKey: Int,
  replayUnopenedChest: Boolean,
  scrollState: ScrollState,
  scrollAnchors: DebriefScrollAnchors,
): DebriefIntroState {
  // Phase B Intro Choreography State (Body + Nonagon -> Capacity High -> Skill Cards -> SubRegion -> Lootbox -> Post-Lootbox)
  val shouldAnimateIntro = isFinalized && (replayUnopenedChest || !content.lootboxOpened)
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
      state.capacityHighVisible = true
      content.trainedMuscleBadges.forEach { b ->
        state.skillStages[b.muscleId] = SkillCardAnimStage.FINAL
      }
      state.subRegionSummaryVisible = true
      state.portalHatchOpen = true
      state.predictionCardVisible = true
      state.staminaCardVisible = true
      state.footerVisible = true
      return@LaunchedEffect
    }

    state.autoScrollCancelled = false
    scrollAnchors.clearItems()
    scrollState.scrollTo(0)
    state.bodyVisible = false
    state.nonagonMorph.snapTo(0f)
    state.capacityHighVisible = false
    state.subRegionSummaryVisible = false
    state.portalHatchOpen = false
    state.predictionCardVisible = false
    state.staminaCardVisible = false
    state.footerVisible = false
    content.trainedMuscleBadges.forEach { b ->
      state.skillStages[b.muscleId] = SkillCardAnimStage.PRE_ENTER
    }

    // Stage 1: Reveal Body section + morph 9-Axis Nonagon before -> after (1:1 without double lag)
    delay(60L)
    state.bodyVisible = true
    delay(100L)
    state.nonagonMorph.animateTo(1f, tween(520, easing = SKILL_EASE))
    delay(90L)

    // Stage 2: Capacity High pills
    if (content.capacityHighMuscles.isNotEmpty()) {
      state.capacityHighVisible = true
      delay(80L)
    } else {
      state.capacityHighVisible = true
    }

    // Stage 3: Sequential Muscle Skill Cards (Enter + center scroll -> Z-drop XP -> Suck -> Fill / Level-Up)
    content.trainedMuscleBadges.forEach { badge ->
      state.skillStages[badge.muscleId] = SkillCardAnimStage.ENTERED
      delay(200L)
      centerScrollToAnchor("skill_${badge.muscleId.name}", scrollAnchors, scrollState, state)
      state.skillStages[badge.muscleId] = SkillCardAnimStage.XP_DROPPED
      delay(200L)
      state.skillStages[badge.muscleId] = SkillCardAnimStage.SUCKING
      delay(240L)
      if (badge.leveledUp) {
        state.skillStages[badge.muscleId] = SkillCardAnimStage.CHARGING_MAX
        delay(260L)
        state.skillStages[badge.muscleId] = SkillCardAnimStage.EXPLODING
        delay(500L)
        state.skillStages[badge.muscleId] = SkillCardAnimStage.REPLACED
        delay(300L)
      } else {
        state.skillStages[badge.muscleId] = SkillCardAnimStage.FILLED
        delay(300L)
      }
      delay(90L)
    }

    // Stage 4: Sub-Region Balance summary
    if (content.subRegionShift != null) {
      state.subRegionSummaryVisible = true
      delay(200L)
      centerScrollToAnchor("subregion_summary", scrollAnchors, scrollState, state)
      delay(90L)
    } else {
      state.subRegionSummaryVisible = true
    }

    // Stage 5: Unfold Lootbox Portal Hatch and center it (auto-scroll stops permanently afterward)
    state.portalHatchOpen = true
    if (content.lootChest != null) {
      delay(340L)
      centerScrollToAnchor("lootbox", scrollAnchors, scrollState, state)
      delay(110L)
    }

    // Stage 6: Stagger in post-lootbox sections without any further auto-scrolling
    state.predictionCardVisible = true
    delay(180L)
    state.staminaCardVisible = true
    delay(180L)
    state.footerVisible = true
  }

  return state
}
