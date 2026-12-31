package me.fru1t.gitgood.feature.debrief.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.debrief.MuscleLoadPercentItem
import me.fru1t.gitgood.core.contracts.debrief.SubRegionShiftItem
import me.fru1t.gitgood.core.contracts.debrief.SubRegionShiftSummary
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.DebriefTestFixtures.finalizedSnapshot
import me.fru1t.gitgood.feature.debrief.DebriefTestFixtures.uiFinalizedContent
import me.fru1t.gitgood.feature.debrief.DebriefTestFixtures.uiPendingContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiState
import me.fru1t.gitgood.feature.debrief.contract.SkillSubAreaShiftUi
import me.fru1t.gitgood.feature.debrief.contract.TrainedMuscleBadgeUi
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DebriefChoreographyAndSubRegionTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun pendingToFinalized_triggersStrictTopToBottomChoreographySequence() {
    var state by mutableStateOf(
      DebriefUiState(loadState = UiLoadState.Success(uiPendingContent(canUpdateTemplate = true))),
    )

    composeRule.setContent {
      GitGoodTheme {
        DebriefScreen(state = state, onEvent = {})
      }
    }
    composeRule.waitForIdle()

    composeRule.mainClock.autoAdvance = false
    Snapshot.withMutableSnapshot {
      state = DebriefUiState(
        loadState = UiLoadState.Success(
          uiFinalizedContent(
            launchMode = DebriefLaunchMode.LIVE,
            lootboxOpened = false,
            isSoleZeroRep = false,
            totalSegments = 1,
          ),
        ),
      )
    }
    composeRule.mainClock.advanceTimeByFrame()

    // t=0: intro active; Skip visible and later stages have not entered
    composeRule.onNodeWithTag("debrief_intro_skip_button").assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_capacity_high_badge_CHEST").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_skill_badge_chest").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_body_subregion_summary").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_loot_chest_card").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_prediction_engine_card").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_muscle_stamina_card").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_done_button").assertDoesNotExist()

    // During Stage 1 (Nonagon morph ~680ms): Body + Nonagon visible, Capacity High still gated
    composeRule.mainClock.advanceTimeBy(550L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_nonagon_radar").assertExists()
    composeRule.onNodeWithTag("debrief_capacity_high_badge_CHEST").assertDoesNotExist()

    // Stage 2 (~770ms): Capacity High appears before Skill Card
    composeRule.mainClock.advanceTimeBy(250L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_capacity_high_badge_CHEST").assertExists()
    composeRule.onNodeWithTag("debrief_skill_badge_chest").assertDoesNotExist()

    // Stage 3 (~850ms+): Skill card enters while Sub-Region Summary and Lootbox remain hidden
    composeRule.mainClock.advanceTimeBy(120L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_skill_badge_chest").assertExists()
    composeRule.onNodeWithTag("debrief_body_subregion_summary").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_loot_chest_card").assertDoesNotExist()

    // After Skill Card finishes exploding & cascades subareas, Lootbox unfolds after Chest settles
    composeRule.mainClock.advanceTimeBy(1_850L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_body_subregion_summary").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_loot_chest_card").assertDoesNotExist()

    // After Chest SUBAREAS_CASCADING + FINAL settle: Lootbox unfolds while post-lootbox cards remain hidden
    composeRule.mainClock.advanceTimeBy(750L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_body_subregion_summary").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_loot_chest_card").assertExists()
    composeRule.onNodeWithTag("debrief_prediction_engine_card").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_muscle_stamina_card").assertDoesNotExist()

    // After Lootbox settle + pause: Prediction card staggers in before Stamina & Footer
    composeRule.mainClock.advanceTimeBy(700L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_prediction_engine_card").assertExists()
    composeRule.onNodeWithTag("debrief_muscle_stamina_card").assertDoesNotExist()

    // +180ms: Stamina card enters before Footer
    composeRule.mainClock.advanceTimeBy(180L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_muscle_stamina_card").assertExists()
    composeRule.onNodeWithTag("debrief_done_button").assertDoesNotExist()

    // +300ms: Footer enters and Skip disappears; L1 summary never exists
    composeRule.mainClock.advanceTimeBy(300L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_done_button").assertExists()
    composeRule.onNodeWithTag("debrief_intro_skip_button").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_body_subregion_summary").assertDoesNotExist()
  }

  @Test
  fun subRegionDeltaStrip_rendersAllCanonicalBicepsSubRegionsViaDisplayName() {
    val snapshot = finalizedSnapshot(lootboxOpened = true).copy(
      muscleLoadPercents = listOf(
        MuscleLoadPercentItem(MajorMuscleGroup.BICEPS, 1.15, 1.0, 115.0, isCapacityHigh = false),
      ),
      subRegionShift = SubRegionShiftSummary(
        window = SubRegionWindow.DAYS_42,
        beforeL1Error = 0.16,
        afterL1Error = 0.12,
        items = listOf(
          SubRegionShiftItem(MuscleSubRegion.LONG_HEAD_BICEPS, 0.34, 0.38, 0.34),
          SubRegionShiftItem(MuscleSubRegion.SHORT_HEAD_BICEPS, 0.36, 0.34, 0.33),
          SubRegionShiftItem(MuscleSubRegion.BRACHIALIS, 0.30, 0.28, 0.33),
        ),
      ),
    )
    val mapped = DebriefUiMapper.map(snapshot, DebriefLaunchMode.LIVE, UnitSystem.IMPERIAL)
    val bicepsBadge = mapped.trainedMuscleBadges.single { it.muscleId == MajorMuscleGroup.BICEPS }
    assertEquals(3, bicepsBadge.subAreaShifts.size)
    assertEquals(listOf("Long Head", "Short Head", "Brachialis"), bicepsBadge.subAreaShifts.map { it.name })
    assertEquals(listOf(4, -2, -2), bicepsBadge.subAreaShifts.map { it.deltaPct })

    composeRule.setContent {
      GitGoodTheme {
        DebriefScreen(
          state = DebriefUiState(loadState = UiLoadState.Success(mapped)),
          onEvent = {},
        )
      }
    }

    composeRule.onNodeWithTag("debrief_skill_badge_biceps").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_skill_subregion_biceps_long_head", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_skill_subregion_biceps_short_head", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_skill_subregion_biceps_brachialis", useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun autoScroll_yieldsOnManualDragWhileIntroChoreographyCompletes() {
    val content = uiFinalizedContent(
      launchMode = DebriefLaunchMode.LIVE,
      lootboxOpened = false,
      isSoleZeroRep = false,
      totalSegments = 1,
    ).copy(
      trainedMuscleBadges = listOf(
        TrainedMuscleBadgeUi(MajorMuscleGroup.CHEST, 3, xpGainLabel = "+140 XP", leveledUp = true, seasonalLevelBefore = 2),
        TrainedMuscleBadgeUi(MajorMuscleGroup.BACK, 4, xpGainLabel = "+110 XP", leveledUp = false, seasonalLevelBefore = 4),
        TrainedMuscleBadgeUi(MajorMuscleGroup.TRICEPS, 2, xpGainLabel = "+80 XP", leveledUp = false, seasonalLevelBefore = 2),
        TrainedMuscleBadgeUi(MajorMuscleGroup.BICEPS, 2, xpGainLabel = "+65 XP", leveledUp = false, seasonalLevelBefore = 2),
      ),
    )

    composeRule.mainClock.autoAdvance = false
    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(344.dp).height(420.dp)) {
          DebriefScreen(
            state = DebriefUiState(loadState = UiLoadState.Success(content)),
            onEvent = {},
          )
        }
      }
    }

    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_intro_skip_button").assertIsDisplayed()
    composeRule.mainClock.advanceTimeBy(1_200L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_intro_skip_button").assertExists()

    // Manual touch/drag interrupts auto-scroll without cancelling the choreography coroutine
    composeRule.onNodeWithTag("debrief_success_body").performTouchInput {
      swipeUp()
    }
    composeRule.mainClock.advanceTimeByFrame()

    // Choreography continues smoothly to completion
    composeRule.mainClock.advanceTimeBy(10_500L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_loot_chest_card").assertExists()
    composeRule.onNodeWithTag("debrief_prediction_engine_card").assertExists()
    composeRule.onNodeWithTag("debrief_muscle_stamina_card").assertExists()
    composeRule.onNodeWithTag("debrief_done_button").assertExists()
    composeRule.onNodeWithTag("debrief_intro_skip_button").assertDoesNotExist()
  }

  @Test
  @Config(sdk = [35], qualifiers = "w390dp-h1200dp")
  fun subMuscleBars_cascadeSequentiallyStrictlyAfterXpBarFinishes() {
    val content = uiFinalizedContent(
      launchMode = DebriefLaunchMode.LIVE,
      lootboxOpened = false,
      isSoleZeroRep = false,
      totalSegments = 1,
    ).copy(
      capacityHighMuscles = emptyList(),
      trainedMuscleBadges = listOf(
        TrainedMuscleBadgeUi(
          muscleId = MajorMuscleGroup.BACK,
          seasonalLevel = 4,
          xpGainLabel = "+110 XP",
          leveledUp = false,
          seasonalLevelBefore = 4,
          subAreaShifts = listOf(
            SkillSubAreaShiftUi("Lats", 0, 53, "+53%", true, deltaPct = 53),
            SkillSubAreaShiftUi("Upper Back", 0, 35, "+35%", true, deltaPct = 35),
            SkillSubAreaShiftUi("Traps", 0, 12, "+12%", true, deltaPct = 12),
            SkillSubAreaShiftUi("Lower Back", 0, 0, "0%", true, deltaPct = 0),
          ),
        ),
      ),
    )

    composeRule.mainClock.autoAdvance = false
    composeRule.setContent {
      GitGoodTheme {
        DebriefScreen(
          state = DebriefUiState(loadState = UiLoadState.Success(content)),
          onEvent = {},
        )
      }
    }
    composeRule.mainClock.advanceTimeByFrame()

    // While Back XP bar is still in FILLED (t ~ 1632ms < ~1690ms), sub-muscles stay at beforePct (0%)
    composeRule.mainClock.advanceTimeBy(1_600L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_skill_badge_back").assertExists()
    listOf("lats", "upper_back", "traps", "lower_back").forEach { sub ->
      composeRule.onNode(
        hasTestTag("debrief_skill_subregion_back_$sub") and hasAnyDescendant(hasText("0%")),
        useUnmergedTree = true,
      ).assertExists()
    }

    // Advance frame-by-frame until SUBAREAS_CASCADING starts and Lats (0ms delay) leaves 0%
    var latsStarted = false
    repeat(25) {
      if (!latsStarted) {
        composeRule.mainClock.advanceTimeByFrame()
        latsStarted = composeRule.onAllNodes(
          hasTestTag("debrief_skill_subregion_back_lats") and hasAnyDescendant(hasText("0%")),
          useUnmergedTree = true,
        ).fetchSemanticsNodes().isEmpty()
      }
    }
    assertTrue("Lats should begin cascading after Back XP bar finishes", latsStarted)
    listOf("upper_back", "traps", "lower_back").forEach { sub ->
      composeRule.onNode(
        hasTestTag("debrief_skill_subregion_back_$sub") and hasAnyDescendant(hasText("0%")),
        useUnmergedTree = true,
      ).assertExists()
    }

    // +96ms into cascade: Upper Back (80ms delay) has started moving while Traps (160ms delay) is still 0%
    composeRule.mainClock.advanceTimeBy(80L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNode(
      hasTestTag("debrief_skill_subregion_back_upper_back") and hasAnyDescendant(hasText("0%")),
      useUnmergedTree = true,
    ).assertDoesNotExist()
    composeRule.onNode(
      hasTestTag("debrief_skill_subregion_back_traps") and hasAnyDescendant(hasText("0%")),
      useUnmergedTree = true,
    ).assertExists()

    // Past full cascade (+400ms): all changed rows settled to final percentages and Lower Back stays 0%
    composeRule.mainClock.advanceTimeBy(400L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNode(
      hasTestTag("debrief_skill_subregion_back_lats") and hasAnyDescendant(hasText("53%")),
      useUnmergedTree = true,
    ).assertExists()
    composeRule.onNode(
      hasTestTag("debrief_skill_subregion_back_upper_back") and hasAnyDescendant(hasText("35%")),
      useUnmergedTree = true,
    ).assertExists()
    composeRule.onNode(
      hasTestTag("debrief_skill_subregion_back_traps") and hasAnyDescendant(hasText("12%")),
      useUnmergedTree = true,
    ).assertExists()
    composeRule.onNode(
      hasTestTag("debrief_skill_subregion_back_lower_back") and hasAnyDescendant(hasText("0%")),
      useUnmergedTree = true,
    ).assertExists()
  }
}
