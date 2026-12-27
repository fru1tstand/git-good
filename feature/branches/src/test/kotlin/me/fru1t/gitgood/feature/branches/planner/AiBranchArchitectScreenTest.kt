package me.fru1t.gitgood.feature.branches.planner

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import me.fru1t.gitgood.core.contracts.branches.BranchOutputMode
import me.fru1t.gitgood.core.contracts.branches.BranchProposal
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.testing.usecase.FakeManageBranchCycleUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AiBranchArchitectScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun baseContent(
    templateCount: Int = 4,
    proposalState: UiLoadState<BranchProposalUi> = UiLoadState.Empty("Configure and generate."),
    errorInfo: ArchitectErrorInfo? = null,
  ): AiBranchArchitectContent = AiBranchArchitectContent(
    templateCount = templateCount,
    canDecrementTemplateCount = templateCount > 2,
    canIncrementTemplateCount = templateCount < 7,
    outputMode = BranchOutputMode.COMPLETE_BRANCH,
    catalogScope = CatalogScope.ENABLED_ONLY,
    focusOverrides = emptyMap(),
    selectedEquipment = emptySet(),
    goalPrompt = "",
    refinementPrompt = "",
    isGeminiKeyConfigured = true,
    authConfigWarning = null,
    proposalState = proposalState,
    lastErrorInfo = errorInfo,
  )

  @Test
  fun stepperBoundsAndSchemaInvalidErrorBannerRenderCleanly() {
    val events = mutableListOf<AiBranchArchitectUiEvent>()
    val error = AiBranchArchitectUiMapper.mapError(
      AppError.SchemaInvalid("unexpected template shape"),
    )
    val content = baseContent(
      templateCount = 2,
      proposalState = UiLoadState.Error(error.message, retryLabel = "Retry"),
      errorInfo = error,
    )

    composeRule.setContent {
      AiBranchArchitectScreenContent(
        state = AiBranchArchitectUiState(loadState = UiLoadState.Success(content)),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("architect_privacy_notice").assertIsDisplayed()
    composeRule.onNodeWithTag("architect_stepper_minus").assertIsNotEnabled()
    composeRule.onNodeWithTag("architect_stepper_plus").assertIsEnabled()

    composeRule.onNodeWithTag("architect_scroll_list")
      .performScrollToNode(hasTestTag("architect_error_banner"))
    composeRule.onNodeWithTag("architect_error_banner").assertIsDisplayed()
    composeRule.onNodeWithText("unexpected template shape", substring = true).assertIsDisplayed()

    composeRule.onNodeWithTag("architect_retry_button").performClick()
    assertTrue(events.contains(AiBranchArchitectUiEvent.RetryGeneration))

    composeRule.onNodeWithTag("architect_error_manual_builder_button").performClick()
    assertTrue(events.contains(AiBranchArchitectUiEvent.OpenBlankManualBuilder))
  }

  @Test
  fun loadingCancelAndSuccessProposalActionsWork() {
    val events = mutableListOf<AiBranchArchitectUiEvent>()
    val loadingContent = baseContent(
      templateCount = 7,
      proposalState = UiLoadState.Loading,
    )

    composeRule.setContent {
      AiBranchArchitectScreenContent(
        state = AiBranchArchitectUiState(loadState = UiLoadState.Success(loadingContent)),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("architect_stepper_plus").assertIsNotEnabled()
    composeRule.onNodeWithTag("architect_scroll_list")
      .performScrollToNode(hasTestTag("architect_cancel_button"))
    composeRule.onNodeWithTag("architect_cancel_button").performClick()
    assertTrue(events.contains(AiBranchArchitectUiEvent.CancelGeneration))
  }

  @Test
  fun successProposal_rendersTemplatesNonagonSummaryAndSaveActions() {
    val events = mutableListOf<AiBranchArchitectUiEvent>()
    val proposal = BranchProposal(
      branchName = "Upper Lower AI",
      outputMode = BranchOutputMode.BRANCH_SKELETON,
      templates = listOf(
        TemplateDraft(
          name = "Upper Day",
          items = listOf(
            TemplateItemDraft(
              itemType = TemplateItemType.MUSCLE_SLOT,
              slotMajorMuscleId = MajorMuscleGroup.CHEST,
              targetSetCount = 3,
              reactiveGoalMin = 8,
              reactiveGoalMax = 12,
            ),
          ),
        ),
        TemplateDraft(
          name = "Lower Day",
          items = listOf(
            TemplateItemDraft(
              itemType = TemplateItemType.FAMILY_SLOT,
              slotFamilyId = "fam_squat",
              targetSetCount = 4,
              reactiveGoalMin = 6,
              reactiveGoalMax = 10,
              targetZone = CardioZone.ZONE_2,
            ),
          ),
        ),
      ),
      balancePreview = FakeManageBranchCycleUseCase.defaultBalancePreview(),
      rationale = "Balanced 2-day test split.",
    )
    val content = baseContent(
      templateCount = 2,
      proposalState = UiLoadState.Success(AiBranchArchitectUiMapper.mapProposal(proposal)),
    )

    composeRule.setContent {
      AiBranchArchitectScreenContent(
        state = AiBranchArchitectUiState(loadState = UiLoadState.Success(content)),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("architect_scroll_list")
      .performScrollToNode(hasTestTag("architect_preview_tpl_1_overflow_trigger"))
    composeRule.onNodeWithTag("architect_preview_tpl_1_overflow_trigger").performClick()
    composeRule.onNodeWithTag("architect_preview_tpl_1_overflow_open_manual").performClick()
    assertTrue(events.contains(AiBranchArchitectUiEvent.OpenInManualBuilder))

    composeRule.onNodeWithTag("architect_scroll_list")
      .performScrollToNode(hasTestTag("architect_nonagon_summary"))
    composeRule.onNodeWithTag("architect_nonagon_summary").assertIsDisplayed()

    composeRule.onNodeWithTag("architect_scroll_list")
      .performScrollToNode(hasTestTag("architect_save_activate_button"))
    composeRule.onNodeWithTag("architect_save_activate_button").performClick()
    assertTrue(events.contains(AiBranchArchitectUiEvent.SaveAndActivateBranch))
  }
}
