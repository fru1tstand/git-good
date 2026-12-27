package me.fru1t.gitgood.feature.workout.swap

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import me.fru1t.gitgood.core.contracts.workout.SwapScope
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SmartSwapScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun sampleCandidate(
    id: String = "ex_alt_1",
    isTier0: Boolean = false,
    hasInjury: Boolean = false,
    recommended: Boolean = false,
  ) = SwapCandidateRowUi(
    exerciseId = id,
    canonicalName = "Synthetic Incline Dumbbell Press",
    overlapPct = 88,
    overlapLabel = "88% Overlap",
    sameFamily = true,
    sameSubRegion = false,
    equipmentLabel = "Dumbbell",
    isHidden = false,
    predictionTier = if (isTier0) 0 else 1,
    targetPreviewLabel = if (isTier0) "Tier 0 · No baseline yet" else "Tier 1 · 50 lb × 10",
    isTier0NoBaseline = isTier0,
    activeInjuryFlag = hasInjury,
    activeInjurySwapRecommended = recommended,
  )

  @Test
  fun step1RendersRankedCandidatesBadgesAndFilterClicks() {
    val events = mutableListOf<SmartSwapUiEvent>()
    composeRule.setContent {
      SmartSwapScreenContent(
        state = SmartSwapUiState(
          draftSetId = "set_1",
          sourceExerciseName = "Synthetic Barbell Bench",
          loadState = UiLoadState.Success(
            SmartSwapCandidatesContent(
              candidates = listOf(
                sampleCandidate(id = "ex_alt_1", hasInjury = true, recommended = true),
              ),
            ),
          ),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("swap_source_exercise")
      .assertTextContains("Synthetic Barbell Bench", substring = true)

    composeRule.onNodeWithTag("swap_filter_same_family").performClick()
    composeRule.onNodeWithTag("swap_filter_same_subregion").performClick()

    composeRule.onNodeWithTag("swap_candidates_list")
      .performScrollToNode(hasTestTag("swap_same_family_strip"))
    composeRule.onNodeWithTag("swap_variant_chip_ex_alt_1", useUnmergedTree = true).assertIsDisplayed()

    composeRule.onNodeWithTag("swap_candidates_list")
      .performScrollToNode(hasTestTag("swap_candidate_ex_alt_1"))
    composeRule.onNodeWithTag("swap_candidate_ex_alt_1_overlap", useUnmergedTree = true)
      .assertTextContains("88% Overlap")
    composeRule.onNodeWithTag("swap_candidate_ex_alt_1_injury_flag", useUnmergedTree = true)
      .assertIsDisplayed()
    composeRule.onNodeWithTag("swap_candidate_ex_alt_1_injury_recommended", useUnmergedTree = true)
      .assertIsDisplayed()
    composeRule.onNodeWithTag("swap_candidate_ex_alt_1").performClick()

    assertTrue(events.contains(SmartSwapUiEvent.SameFamilyToggled))
    assertTrue(events.contains(SmartSwapUiEvent.SameSubRegionToggled))
    assertTrue(events.contains(SmartSwapUiEvent.CandidateSelected("ex_alt_1")))
  }

  @Test
  fun step2RequiresScopeSelectionShowsSupersetAndTier0NoticeAndConfirms() {
    val events = mutableListOf<SmartSwapUiEvent>()
    val candidate = sampleCandidate(id = "ex_tier0", isTier0 = true)

    composeRule.setContent {
      SmartSwapScreenContent(
        state = SmartSwapUiState(
          draftSetId = "set_1",
          step = SmartSwapStep.CONFIRMATION,
          remainingUncompletedSetsCount = 3,
          inheritsSupersetGroup = true,
          selectedCandidate = candidate,
          selectedScope = null,
          loadState = UiLoadState.Success(SmartSwapCandidatesContent(listOf(candidate))),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("swap_confirmation_step").assertIsDisplayed()
    composeRule.onNodeWithTag("swap_tier0_notice")
      .performScrollTo()
      .assertTextContains("No baseline yet", substring = true)
    composeRule.onNodeWithTag("swap_superset_indicator")
      .performScrollTo()
      .assertTextContains("Will inherit active superset link", substring = true)
    composeRule.onNodeWithTag("swap_scope_remaining_sets")
      .performScrollTo()
      .assertTextContains("3 uncompleted set(s)", substring = true)
    composeRule.onNodeWithTag("swap_confirm_button").performScrollTo().assertIsNotEnabled()

    composeRule.onNodeWithTag("swap_scope_remaining_sets").performScrollTo().performClick()
    assertTrue(events.contains(SmartSwapUiEvent.ScopeSelected(SwapScope.REMAINING_SETS)))
  }

  @Test
  fun step2WithSelectedScopeEnablesConfirmAndBackToCandidatesWorks() {
    val events = mutableListOf<SmartSwapUiEvent>()
    val candidate = sampleCandidate(id = "ex_1")

    composeRule.setContent {
      SmartSwapScreenContent(
        state = SmartSwapUiState(
          draftSetId = "set_1",
          step = SmartSwapStep.CONFIRMATION,
          remainingUncompletedSetsCount = 2,
          inheritsSupersetGroup = false,
          selectedCandidate = candidate,
          selectedScope = SwapScope.THIS_SET_ONLY,
          loadState = UiLoadState.Success(SmartSwapCandidatesContent(listOf(candidate))),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("swap_superset_indicator")
      .performScrollTo()
      .assertTextContains("Standalone exercise section", substring = true)
    composeRule.onNodeWithTag("swap_confirm_button").performScrollTo().assertIsEnabled().performClick()
    assertTrue(events.contains(SmartSwapUiEvent.ConfirmSwapClicked))

    composeRule.onNodeWithTag("swap_back_to_candidates_button").performScrollTo().performClick()
    assertTrue(events.contains(SmartSwapUiEvent.BackToCandidatesClicked))
  }

  @Test
  fun emptyStatePromptsClearingFiltersAndShowingHidden() {
    val events = mutableListOf<SmartSwapUiEvent>()
    composeRule.setContent {
      SmartSwapScreenContent(
        state = SmartSwapUiState(
          draftSetId = "set_1",
          sameFamilyOnly = true,
          showHidden = false,
          loadState = UiLoadState.Empty(message = "No matching swap candidates found."),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("swap_empty_clear_filters").performScrollTo().performClick()
    composeRule.onNodeWithTag("swap_empty_show_hidden").performScrollTo().performClick()
    composeRule.onNodeWithTag("swap_empty_create_exercise").performScrollTo().performClick()

    assertTrue(events.contains(SmartSwapUiEvent.ClearFiltersClicked))
    assertTrue(events.contains(SmartSwapUiEvent.ShowHiddenToggled))
    assertTrue(events.contains(SmartSwapUiEvent.CreateNewExerciseClicked))
  }
}
