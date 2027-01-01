package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import kotlin.math.abs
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
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
  fun lessThanTwoTemplates_disablesSaveShowsCounterHintAndFallbackBalanceBars() {
    val tpl1 = SyntheticFixtures.workoutTemplate(id = "tpl_1", name = "Upper A")
    val content = BranchBuilderUiMapper.mapContent(
      name = "",
      orderedTemplateIds = listOf("tpl_1"),
      templatesById = mapOf("tpl_1" to tpl1),
      exercisesById = emptyMap(),
      defaultRestSeconds = 120,
      isEditingActiveBranch = false,
      balancePreview = null,
      isComputingPreview = false,
      hasUnsavedChanges = true,
      isSubmitting = false,
    )

    val events = mutableListOf<BranchBuilderUiEvent>()
    composeRule.setContent {
      GitGoodTheme {
        BranchBuilderScreenContent(
          state = BranchBuilderUiState(loadState = UiLoadState.Success(content)),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("branch_builder_header_title").assertTextEquals("New Rotation")
    composeRule.onNodeWithTag("branch_builder_back_button").assertIsDisplayed()
    composeRule.onNodeWithText("Name (Required)").assertIsDisplayed()
    composeRule.onNodeWithTag("branch_builder_name_error").assertDoesNotExist()
    composeRule.onNodeWithTag("branch_builder_focus_overrides").assertDoesNotExist()

    composeRule.onNodeWithTag("branch_builder_workouts_card").assertIsDisplayed()
    composeRule.onNodeWithTag("branch_builder_workout_counter").assertTextEquals("1/7")
    composeRule.onNodeWithTag("branch_builder_workout_count_hint")
      .assertTextEquals("Add at least 2 workouts to make a rotation")
    composeRule.onNodeWithTag("branch_builder_save_button")
      .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Unavailable"))
    composeRule.onNodeWithTag("branch_builder_save_button").performClick()
    composeRule.onNodeWithTag("branch_builder_save_button_warning_popup")
      .assertIsDisplayed()
      .assertTextEquals("Rotation name is required.")
    assertFalse(events.any { it is BranchBuilderUiEvent.SaveClicked })
    composeRule.onNodeWithTag("branch_builder_save_activate_button").assertDoesNotExist()

    composeRule.onNodeWithTag("branch_builder_list")
      .performScrollToNode(hasTestTag("branch_builder_balance_preview"))
    composeRule.onNodeWithTag("branch_builder_balance_title").assertTextEquals("Muscle Balance")
    composeRule.onNodeWithTag("branch_builder_holo_backdrop", useUnmergedTree = true).assertExists()
    composeRule.onNodeWithTag("floating_geometric_backdrop", useUnmergedTree = true).assertExists()
    composeRule.onNodeWithTag("branch_builder_nonagon_canvas", useUnmergedTree = true)
      .assertIsDisplayed()
    composeRule.onNodeWithTag("branch_builder_nonagon_LEGS", useUnmergedTree = true).assertExists()
    composeRule.onNodeWithTag("branch_builder_nonagon_FOREARMS", useUnmergedTree = true)
      .assertExists()
    composeRule.onNodeWithTag("branch_builder_subregions").assertDoesNotExist()
  }

  @Test
  fun maxSevenTemplates_disablesAddButtonsAndShowsMaxHint() {
    val templates = (1..7).map { idx ->
      SyntheticFixtures.workoutTemplate(id = "tpl_$idx", name = "Workout $idx")
    }
    val content = BranchBuilderUiMapper.mapContent(
      name = "7 Day Split",
      orderedTemplateIds = templates.map { it.template.id },
      templatesById = templates.associateBy { it.template.id },
      exercisesById = emptyMap(),
      defaultRestSeconds = 120,
      isEditingActiveBranch = false,
      balancePreview = null,
      isComputingPreview = false,
      hasUnsavedChanges = true,
      isSubmitting = false,
    )

    val events = mutableListOf<BranchBuilderUiEvent>()
    composeRule.setContent {
      GitGoodTheme {
        BranchBuilderScreenContent(
          state = BranchBuilderUiState(loadState = UiLoadState.Success(content)),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("branch_builder_workout_counter").assertTextEquals("7/7")
    composeRule.onNodeWithTag("branch_builder_workout_count_hint")
      .assertTextEquals("7 workouts max per rotation")
    composeRule.onNodeWithTag("branch_builder_add_existing_button").assertIsNotEnabled()
    composeRule.onNodeWithTag("branch_builder_create_template_button").assertIsNotEnabled()
    composeRule.onNodeWithTag("branch_builder_save_button").assertIsEnabled()
  }

  @Test
  fun validRotation_togglesSubRegionsShowsAbductorsBonusAndDispatchesActions() {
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
      balancePreview = preview,
      isComputingPreview = false,
      hasUnsavedChanges = true,
      isSubmitting = false,
    )
    val events = mutableListOf<BranchBuilderUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        BranchBuilderScreenContent(
          state = BranchBuilderUiState(loadState = UiLoadState.Success(content)),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("branch_builder_workout_counter").assertTextEquals("2/7")
    composeRule.onNodeWithTag("branch_builder_workout_count_hint")
      .assertTextEquals("7 workouts max per rotation")
    composeRule.onNodeWithTag("branch_builder_save_button").assertIsEnabled()
    composeRule.onNodeWithTag("branch_builder_save_activate_button").assertDoesNotExist()

    composeRule.onNodeWithTag("branch_builder_list")
      .performScrollToNode(hasTestTag("branch_builder_tpl_tpl_1_overflow_trigger"))
    val cardBounds = composeRule.onNodeWithTag("branch_builder_tpl_tpl_1").fetchSemanticsNode().boundsInRoot
    val overflowBounds = composeRule.onNodeWithTag("branch_builder_tpl_tpl_1_overflow_trigger").fetchSemanticsNode().boundsInRoot
    assertTrue(overflowBounds.right < cardBounds.right && overflowBounds.width <= 36f * composeRule.density.density)
    composeRule.onNodeWithTag("branch_builder_tpl_tpl_1_overflow_trigger").performClick()
    composeRule.onNodeWithTag("branch_builder_tpl_tpl_1_overflow_move_down").performClick()
    assertTrue(events.contains(BranchBuilderUiEvent.MoveTemplateDown("tpl_1")))

    composeRule.onNodeWithTag("branch_builder_list")
      .performScrollToNode(hasTestTag("branch_builder_toggle_subregions"))
    composeRule.onNodeWithTag("branch_builder_subregion_ABDUCTORS").assertDoesNotExist()
    composeRule.onNodeWithText("Show sub-regions").assertIsDisplayed()

    composeRule.onNodeWithTag("branch_builder_toggle_subregions").performClick()
    composeRule.onNodeWithText("Hide sub-regions").assertIsDisplayed()
    composeRule.onNodeWithTag("branch_builder_subregion_ABDUCTORS", useUnmergedTree = true)
      .assertExists()
    composeRule.onNodeWithTag("branch_builder_subregion_bonus_ABDUCTORS", useUnmergedTree = true)
      .assertExists()
    val quadsBarBounds = composeRule.onNodeWithTag("branch_builder_subregion_QUADS_bar", useUnmergedTree = true)
      .fetchSemanticsNode().boundsInRoot
    val abductorsBarBounds = composeRule.onNodeWithTag("branch_builder_subregion_ABDUCTORS_bar", useUnmergedTree = true)
      .fetchSemanticsNode().boundsInRoot
    assertTrue(abs(quadsBarBounds.left - abductorsBarBounds.left) < 1f)
    assertTrue(abs(quadsBarBounds.right - abductorsBarBounds.right) < 1f)

    composeRule.onNodeWithTag("branch_builder_list")
      .performScrollToNode(hasTestTag("branch_builder_suggestion_UNDER_TARGETED_BACK"))
    composeRule.onNodeWithTag("branch_builder_suggestion_UNDER_TARGETED_BACK").performClick()
    assertTrue(events.any { it is BranchBuilderUiEvent.SuggestionClicked })

    composeRule.onNodeWithTag("branch_builder_save_button").performClick()
    assertTrue(events.contains(BranchBuilderUiEvent.SaveClicked(setActive = false)))
  }

  @Test
  fun balanceBarHelpers_enforceToleranceAndScaleMaxEdges() {
    assertEquals(0.01f, computeScaleMax(listOf(0f, 0f), listOf(0f)), 1e-6f)
    assertEquals(0.25f, computeScaleMax(listOf(0.10f, 0.25f), listOf(0.22f)), 1e-6f)

    assertTrue(isWithinTargetTolerance(actual = 0.08f, target = 0.10f))
    assertTrue(isWithinTargetTolerance(actual = 0.12f, target = 0.10f))
    assertFalse(isWithinTargetTolerance(actual = 0.079f, target = 0.10f))
    assertFalse(isWithinTargetTolerance(actual = 0.121f, target = 0.10f))
    assertFalse(isWithinTargetTolerance(actual = 0.08f, target = 0f))
  }

  @Test
  fun tappingOutsideNameInput_clearsFocus() {
    val tpl1 = SyntheticFixtures.workoutTemplate(id = "tpl_1", name = "Upper A")
    val content = BranchBuilderUiMapper.mapContent(
      name = "My Rotation",
      orderedTemplateIds = listOf("tpl_1"),
      templatesById = mapOf("tpl_1" to tpl1),
      exercisesById = emptyMap(),
      defaultRestSeconds = 120,
      isEditingActiveBranch = false,
      balancePreview = null,
      isComputingPreview = false,
      hasUnsavedChanges = false,
      isSubmitting = false,
    )

    val events = mutableListOf<BranchBuilderUiEvent>()
    composeRule.setContent {
      GitGoodTheme {
        BranchBuilderScreenContent(
          state = BranchBuilderUiState(loadState = UiLoadState.Success(content)),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("branch_builder_name_input").performClick()
    composeRule.onNodeWithTag("branch_builder_name_input").assertIsFocused()

    composeRule.onNodeWithTag("branch_builder_header_title").performTouchInput { click() }
    composeRule.onNodeWithTag("branch_builder_name_input").assertIsNotFocused()
  }

  @Test
  @Config(sdk = [35], qualifiers = "w344dp-h800dp-xxhdpi")
  fun folded344dp_addWorkoutButtonsShareSingleRowWithoutOverlap() {
    val content = BranchBuilderUiMapper.mapContent(
      name = "",
      orderedTemplateIds = emptyList(),
      templatesById = emptyMap(),
      exercisesById = emptyMap(),
      defaultRestSeconds = 120,
      isEditingActiveBranch = false,
      balancePreview = null,
      isComputingPreview = false,
      hasUnsavedChanges = false,
      isSubmitting = false,
    )
    composeRule.setContent {
      GitGoodTheme {
        BranchBuilderScreenContent(
          state = BranchBuilderUiState(loadState = UiLoadState.Success(content)),
          onEvent = {},
        )
      }
    }

    val existingNode = composeRule.onNodeWithTag("branch_builder_add_existing_button")
      .assertIsDisplayed().assertIsEnabled().fetchSemanticsNode()
    val createNode = composeRule.onNodeWithTag("branch_builder_create_template_button")
      .assertIsDisplayed().assertIsEnabled().fetchSemanticsNode()
    val density = composeRule.density.density
    val existingCenterY = (existingNode.boundsInRoot.top + existingNode.boundsInRoot.bottom) / 2f
    val createCenterY = (createNode.boundsInRoot.top + createNode.boundsInRoot.bottom) / 2f

    assertTrue(existingNode.boundsInRoot.right < createNode.boundsInRoot.left)
    assertTrue(abs(existingCenterY - createCenterY) < 4f)
    assertTrue(existingNode.boundsInRoot.height >= 44f * density - 1f && existingNode.boundsInRoot.height <= 52f * density)
    assertTrue(createNode.boundsInRoot.height >= 44f * density - 1f && createNode.boundsInRoot.height <= 52f * density)
  }
}
