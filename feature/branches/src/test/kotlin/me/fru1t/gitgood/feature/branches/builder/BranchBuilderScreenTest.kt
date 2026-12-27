package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import me.fru1t.gitgood.core.contracts.branches.BalancePreview
import me.fru1t.gitgood.core.contracts.branches.BalanceSuggestion
import me.fru1t.gitgood.core.contracts.branches.BalanceSuggestionSeverity
import me.fru1t.gitgood.core.contracts.branches.SubRegionBalancePreviewItem
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BranchBuilderScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun lessThanTwoTemplates_disablesSaveButtonsAndShowsValidationNotice() {
    val tpl1 = SyntheticFixtures.workoutTemplate(id = "tpl_1", name = "Upper A")
    val content = BranchBuilderUiMapper.mapContent(
      name = "Incomplete Split",
      orderedTemplateIds = listOf("tpl_1"),
      templatesById = mapOf("tpl_1" to tpl1),
      exercisesById = emptyMap(),
      defaultRestSeconds = 120,
      isEditingActiveBranch = false,
      focusOverrides = emptyMap(),
      balancePreview = null,
      isComputingPreview = false,
      hasUnsavedChanges = true,
      isSubmitting = false,
    )

    composeRule.setContent {
      BranchBuilderScreenContent(
        state = BranchBuilderUiState(loadState = UiLoadState.Success(content)),
        onEvent = {},
      )
    }

    composeRule.onNodeWithTag("branch_builder_template_count_error").assertIsDisplayed()
    composeRule.onNodeWithText("Add between 2 and 7 Workout Templates", substring = true)
      .assertIsDisplayed()
    composeRule.onNodeWithTag("branch_builder_save_button").assertIsNotEnabled()
    composeRule.onNodeWithTag("branch_builder_save_activate_button").assertIsNotEnabled()
  }

  @Test
  fun validBranch_rendersNonagonPreviewAbductorsBonusAndOverflowMenuActions() {
    val tpl1 = SyntheticFixtures.workoutTemplate(id = "tpl_1", name = "Upper A")
    val tpl2 = SyntheticFixtures.workoutTemplate(
      id = "tpl_2",
      name = "Conditioning",
      items = listOf(
        TemplateItem(
          id = "item_fam_1",
          templateId = "tpl_2",
          sortOrder = 0,
          itemType = TemplateItemType.FAMILY_SLOT,
          slotFamilyId = "fam_run",
          targetSetCount = 1,
          reactiveGoalMin = 720,
          reactiveGoalMax = 720,
          targetZone = CardioZone.ZONE_2,
        ),
      ),
    )
    val preview = BalancePreview(
      nonagonProjectedScores = MajorMuscleGroup.entries.associateWith { 1.0 },
      projectedMuscleShares = MajorMuscleGroup.defaultNonagonTargetShares(),
      targetMuscleShares = MajorMuscleGroup.defaultNonagonTargetShares(),
      subRegionPreviews = mapOf(
        MajorMuscleGroup.LEGS to listOf(
          SubRegionBalancePreviewItem(MuscleSubRegion.QUADS, projectedShare = 0.35, targetShare = 0.35),
          SubRegionBalancePreviewItem(MuscleSubRegion.ABDUCTORS, projectedShare = 0.08, targetShare = 0.0),
        ),
      ),
      suggestions = listOf(
        BalanceSuggestion(
          code = "UNDER_TARGETED_BACK",
          muscleId = MajorMuscleGroup.BACK,
          message = "BACK is under-targeted.",
          severity = BalanceSuggestionSeverity.WARNING,
        ),
      ),
    )
    val drafts = BranchBuilderUiMapper.toTemplateDrafts(listOf("tpl_2"), mapOf("tpl_2" to tpl2))
    assertEquals("fam_run", drafts.single().items.single().slotFamilyId)
    assertEquals(CardioZone.ZONE_2, drafts.single().items.single().targetZone)

    val content = BranchBuilderUiMapper.mapContent(
      name = "Upper / Lower",
      orderedTemplateIds = listOf("tpl_1", "tpl_2"),
      templatesById = mapOf("tpl_1" to tpl1, "tpl_2" to tpl2),
      exercisesById = emptyMap(),
      defaultRestSeconds = 120,
      isEditingActiveBranch = false,
      focusOverrides = emptyMap(),
      balancePreview = preview,
      isComputingPreview = false,
      hasUnsavedChanges = true,
      isSubmitting = false,
    )
    val events = mutableListOf<BranchBuilderUiEvent>()

    composeRule.setContent {
      BranchBuilderScreenContent(
        state = BranchBuilderUiState(loadState = UiLoadState.Success(content)),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("branch_builder_save_button").assertIsEnabled()
    composeRule.onNodeWithTag("branch_builder_save_activate_button").assertIsEnabled()

    composeRule.onNodeWithTag("branch_builder_list")
      .performScrollToNode(hasTestTag("branch_builder_tpl_tpl_1_overflow_trigger"))
    composeRule.onNodeWithTag("branch_builder_tpl_tpl_1_overflow_trigger").performClick()
    composeRule.onNodeWithTag("branch_builder_tpl_tpl_1_overflow_move_down").performClick()
    assertTrue(events.contains(BranchBuilderUiEvent.MoveTemplateDown("tpl_1")))

    composeRule.onNodeWithTag("branch_builder_list")
      .performScrollToNode(hasTestTag("branch_builder_balance_preview"))
    composeRule.onNodeWithTag("branch_builder_balance_preview").assertIsDisplayed()
    composeRule.onNodeWithTag("branch_builder_list")
      .performScrollToNode(hasTestTag("branch_builder_subregions"))
    composeRule.onNodeWithText("ABDUCTORS 8% (Bonus 0%)", substring = true).assertIsDisplayed()
    composeRule.onNodeWithTag("branch_builder_list")
      .performScrollToNode(hasTestTag("branch_builder_suggestion_UNDER_TARGETED_BACK"))
    composeRule.onNodeWithTag("branch_builder_suggestion_UNDER_TARGETED_BACK").performClick()
    assertTrue(events.any { it is BranchBuilderUiEvent.SuggestionClicked })

    composeRule.onNodeWithTag("branch_builder_save_activate_button").performClick()
    assertTrue(events.contains(BranchBuilderUiEvent.SaveClicked(setActive = true)))
  }
}
