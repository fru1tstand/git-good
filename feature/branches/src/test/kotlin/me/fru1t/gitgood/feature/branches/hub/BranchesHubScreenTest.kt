package me.fru1t.gitgood.feature.branches.hub

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.branches.ActiveBranchHubDetail
import me.fru1t.gitgood.core.contracts.branches.BranchesHubState
import me.fru1t.gitgood.core.contracts.branches.InactiveBranchSummary
import me.fru1t.gitgood.core.contracts.branches.StandaloneTemplateSummary
import me.fru1t.gitgood.core.contracts.branches.TemplateWithCycleStatus
import me.fru1t.gitgood.core.model.Branch
import me.fru1t.gitgood.core.model.BranchCycle
import me.fru1t.gitgood.core.model.CycleStatus
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BranchesHubScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun populatedContent(): BranchesHubContent {
    val state = BranchesHubState(
      activeBranch = ActiveBranchHubDetail(
        branch = Branch("b_1", "Upper / Lower", createdAtUtc = 1L, updatedAtUtc = 1L),
        openCycle = BranchCycle(
          id = "c_1",
          branchId = "b_1",
          status = CycleStatus.OPEN,
          startedLocalDate = LocalDate.of(2026, 1, 12),
          sequenceIntact = true,
        ),
        templatesWithStatus = listOf(
          TemplateWithCycleStatus(
            templateId = "t_upper",
            name = "Upper A",
            status = CycleTemplateStatus.PENDING,
            targetedMuscleIds = listOf(MajorMuscleGroup.CHEST),
            exerciseCount = 4,
            estimatedDurationMinutes = 40,
          ),
        ),
        nextExpectedTemplateId = "t_upper",
      ),
      inactiveBranches = listOf(
        InactiveBranchSummary(
          branch = Branch("b_2", "Full Body", createdAtUtc = 1L, updatedAtUtc = 1L),
          templateCount = 3,
          completedCyclesCount = 1,
          templateNames = listOf("Day A", "Day B", "Day C"),
        ),
      ),
      standaloneTemplates = listOf(
        StandaloneTemplateSummary(
          templateId = "t_solo",
          name = "Conditioning",
          targetedMuscleIds = listOf(MajorMuscleGroup.CARDIO),
          exerciseCount = 2,
          estimatedDurationMinutes = 25,
        ),
      ),
    )
    return BranchesHubUiMapper.map(state)
  }

  @Test
  fun activeCycleControlsAndOverflowMenuActions_dispatchEvents() {
    val events = mutableListOf<BranchesHubUiEvent>()
    val content = populatedContent()

    composeRule.setContent {
      BranchesHubScreenContent(
        state = BranchesHubUiState(loadState = UiLoadState.Success(content)),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("hub_active_branch_name").assertIsDisplayed()
    composeRule.onNodeWithTag("hub_skip_current_button").performClick()
    assertTrue(events.contains(BranchesHubUiEvent.SkipCurrentWorkoutClicked))

    composeRule.onNodeWithTag("hub_reset_cycle_button").performClick()
    assertTrue(
      events.contains(BranchesHubUiEvent.RequestResetCycle("c_1", "Upper / Lower")),
    )

    val cardBounds = composeRule.onNodeWithTag("hub_active_tpl_card_t_upper").fetchSemanticsNode().boundsInRoot
    val triggerBounds = composeRule.onNodeWithTag("hub_active_tpl_t_upper_overflow_trigger").fetchSemanticsNode().boundsInRoot
    assertTrue(triggerBounds.right < cardBounds.right)
    composeRule.onNodeWithTag("hub_active_tpl_t_upper_overflow_trigger").performClick()
    composeRule.onNodeWithTag("hub_active_tpl_t_upper_overflow_skip").performClick()
    assertTrue(events.contains(BranchesHubUiEvent.SkipTemplateClicked("c_1", "t_upper")))

    composeRule.onNodeWithTag("hub_content_list")
      .performScrollToNode(hasTestTag("hub_branch_b_2_overflow_trigger"))
    composeRule.onNodeWithTag("hub_branch_b_2_overflow_trigger").performClick()
    composeRule.onNodeWithTag("hub_branch_b_2_overflow_duplicate").performClick()
    assertTrue(events.contains(BranchesHubUiEvent.DuplicateBranchClicked("b_2")))

    composeRule.onNodeWithTag("hub_content_list")
      .performScrollToNode(hasTestTag("hub_tpl_t_solo_overflow_trigger"))
    composeRule.onNodeWithTag("hub_tpl_t_solo_overflow_trigger").performClick()
    composeRule.onNodeWithTag("hub_tpl_t_solo_overflow_delete").performClick()
    assertTrue(events.contains(BranchesHubUiEvent.RequestDeleteTemplate("t_solo", "Conditioning")))
  }

  @Test
  fun resetCycleConfirmationAndEmptyState_renderExpectedElements() {
    val events = mutableListOf<BranchesHubUiEvent>()

    composeRule.setContent {
      BranchesHubScreenContent(
        state = BranchesHubUiState(
          loadState = UiLoadState.Empty(message = "No branches or templates yet."),
          pendingConfirmation = BranchesHubConfirmation.ResetCycle("c_1", "Upper / Lower"),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("hub_create_branch_button").performClick()
    assertTrue(events.contains(BranchesHubUiEvent.CreateBranchClicked))

    composeRule.onNodeWithTag("hub_reset_cycle_dialog").assertIsDisplayed()
    composeRule.onNodeWithText("0 Branch Completion Bonus", substring = true).assertIsDisplayed()
    composeRule.onNodeWithTag("hub_reset_cycle_dialog_confirm").performClick()
    assertTrue(events.contains(BranchesHubUiEvent.ConfirmPendingAction))
  }
}
