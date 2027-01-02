package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import me.fru1t.gitgood.core.contracts.branches.BalancePreview
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TemplateBuilderScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun newWorkoutCanvas_usesWorkoutTerminologyHasDisabledTopSaveAndCollapsedFooter() {
    val content = TemplateBuilderUiMapper.mapContent(
      name = "",
      items = emptyList(),
      exercisesById = emptyMap(),
      defaultRestSeconds = 120,
      hasUnsavedChanges = false,
      isSubmitting = false,
    )
    val events = mutableListOf<TemplateBuilderUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        TemplateBuilderScreenContent(
          state = TemplateBuilderUiState(loadState = UiLoadState.Success(content)),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("template_builder_header_title").assertTextEquals("New Workout")
    composeRule.onAllNodesWithText("Template", substring = true, ignoreCase = true).assertCountEquals(0)
    composeRule.onNodeWithTag("template_builder_save_button")
      .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Unavailable"))
    composeRule.onNodeWithTag("template_builder_save_button").performClick()
    composeRule.onNodeWithTag("template_builder_save_button_warning_popup")
      .assertIsDisplayed()
      .assertTextEquals("Add at least 1 exercise or slot.")
    assertFalse(events.contains(TemplateBuilderUiEvent.SaveClicked))

    composeRule.onNodeWithTag("template_builder_footer_est_time", useUnmergedTree = true).assertTextEquals("0m")
    composeRule.onNodeWithTag("template_builder_footer_total_rest", useUnmergedTree = true).assertTextEquals("00:00")
    composeRule.onNodeWithTag("template_builder_footer_name", useUnmergedTree = true).assertTextEquals("Tap to set name")

    composeRule.onNodeWithTag("template_builder_footer_bar").performClick()
    assertTrue(events.contains(TemplateBuilderUiEvent.OpenSettingsDrawer))

    composeRule.onNodeWithTag("template_builder_header_title").performClick()
    assertTrue(events.contains(TemplateBuilderUiEvent.OpenSettingsDrawerFocusName))

    composeRule.onNodeWithTag("template_builder_add_exercise_card_search").performClick()
    assertTrue(events.contains(TemplateBuilderUiEvent.AddExerciseOrSlotClicked))
  }

  @Test
  fun settingsDrawerTabs_renderWorkoutBarsWithoutNonagonAndRotationTabWithNonagon() {
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion(id = "ex_press_1", isHidden = true)
    val family = SyntheticFixtures.exerciseFamily()
    val exercisesById = mapOf("ex_press_1" to ExerciseWithActiveVersion(ex, ver, family))
    val items = listOf(
      EditableTemplateItem("item_1", itemType = TemplateItemType.EXACT_EXERCISE, exerciseId = "ex_press_1", targetSetCount = 3),
    )
    val shares = MajorMuscleGroup.entries.associateWith { if (it == MajorMuscleGroup.CHEST) 1.0 else 0.0 }
    val workoutPreview = BalancePreview(
      nonagonProjectedScores = MajorMuscleGroup.entries.associateWith { if (it == MajorMuscleGroup.CHEST) 2.0 else 0.0 },
      projectedMuscleShares = shares,
      targetMuscleShares = MajorMuscleGroup.defaultNonagonTargetShares(),
    )
    val rotationPreview = BalancePreview(
      nonagonProjectedScores = MajorMuscleGroup.entries.associateWith { 1.0 },
      projectedMuscleShares = MajorMuscleGroup.defaultNonagonTargetShares(),
      targetMuscleShares = MajorMuscleGroup.defaultNonagonTargetShares(),
    )
    val content = TemplateBuilderUiMapper.mapContent(
      name = "Push Day",
      items = items,
      exercisesById = exercisesById,
      defaultRestSeconds = 120,
      hasUnsavedChanges = true,
      isSubmitting = false,
      workoutBalancePreview = workoutPreview,
      rotationBalancePreview = rotationPreview,
      rotationContextName = "Upper / Lower",
      hasRotationContext = true,
    )

    composeRule.setContent {
      GitGoodTheme {
        TemplateBuilderScreenContent(
          state = TemplateBuilderUiState(
            isEditMode = true,
            loadState = UiLoadState.Success(content),
            isSettingsDrawerOpen = true,
            focusNameOnDrawerOpen = true,
            activeBalanceTab = TemplateBalanceTab.WORKOUT,
          ),
          onEvent = {},
        )
      }
    }

    composeRule.onNodeWithTag("template_builder_header_title").assertTextEquals("Edit Workout: Push Day")
    composeRule.onNodeWithTag("template_builder_item_item_1_overflow_trigger").assertDoesNotExist()
    composeRule.onNodeWithTag("template_builder_settings_drawer").assertIsDisplayed()
    composeRule.onNodeWithTag("template_builder_validation_summary").assertDoesNotExist()
    composeRule.onNodeWithTag("template_builder_name_input").assertIsFocused()
    composeRule.onNodeWithTag("scrim_drag_handle_hint", useUnmergedTree = true).assertTextEquals("Swipe down to save")
    composeRule.onNodeWithTag("template_builder_save_button").assertIsEnabled()
    composeRule.onNodeWithTag("template_builder_rotation_nonagon").assertDoesNotExist()
    composeRule.onNodeWithTag("branch_builder_nonagon_CHEST").assertExists()
    composeRule.onNodeWithTag("branch_builder_nonagon_LEGS").assertDoesNotExist()
  }

  @Test
  fun rotationTabAndEmptyWorkoutTab_renderExpectedContent() {
    val rotationPreview = BalancePreview(
      nonagonProjectedScores = MajorMuscleGroup.entries.associateWith { 1.0 },
      projectedMuscleShares = MajorMuscleGroup.defaultNonagonTargetShares(),
      targetMuscleShares = MajorMuscleGroup.defaultNonagonTargetShares(),
    )
    val emptyContent = TemplateBuilderUiMapper.mapContent(
      name = "",
      items = emptyList(),
      exercisesById = emptyMap(),
      defaultRestSeconds = 120,
      hasUnsavedChanges = false,
      isSubmitting = false,
      rotationBalancePreview = rotationPreview,
      rotationContextName = "PPL",
      hasRotationContext = true,
    )

    var isDrawerOpen by mutableStateOf(true)
    val events = mutableListOf<TemplateBuilderUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        TemplateBuilderScreenContent(
          state = TemplateBuilderUiState(
            loadState = UiLoadState.Success(emptyContent),
            isSettingsDrawerOpen = isDrawerOpen,
            activeBalanceTab = TemplateBalanceTab.ROTATION,
          ),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("template_builder_validation_summary").assertDoesNotExist()
    composeRule.onNodeWithTag("template_builder_save_button")
      .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Unavailable"))
    composeRule.onNodeWithTag("template_builder_rotation_name").assertTextContains("PPL", substring = true)
    composeRule.onNodeWithTag("template_builder_rotation_nonagon").assertExists()
    composeRule.onNodeWithTag("floating_geometric_backdrop", useUnmergedTree = true).assertExists()
    composeRule.onNodeWithTag("branch_builder_nonagon_LEGS").assertExists()

    isDrawerOpen = false
    composeRule.onNodeWithTag("template_builder_save_button").performClick()
    composeRule.onNodeWithTag("template_builder_save_button_warning_popup")
      .assertIsDisplayed()
      .assertTextEquals("Add at least 1 exercise or slot.")
    assertFalse(events.contains(TemplateBuilderUiEvent.SaveClicked))
  }

  @Test
  fun canvasMuscleSlotCardOmitsAutoFill_andExerciseSheetDispatchesConfigActions() {
    val cardioFamily = SyntheticFixtures.exerciseFamily(
      id = "fam_run",
      name = "Treadmill Run",
      primaryMuscle = MajorMuscleGroup.CARDIO,
      reactiveDimension = ReactiveDimension.DURATION,
    )
    val items = listOf(
      EditableTemplateItem("item_slot_1", itemType = TemplateItemType.MUSCLE_SLOT, slotMajorMuscle = MajorMuscleGroup.BACK, slotMovementVerb = MovementVerb.ROW, targetSetCount = 4),
      EditableTemplateItem("item_family_cardio", itemType = TemplateItemType.FAMILY_SLOT, slotFamilyId = "fam_run", targetSetCount = 1, reactiveGoalMinText = "12:00", reactiveGoalMaxText = "12:00", targetZone = CardioZone.ZONE_2),
    )
    val content = TemplateBuilderUiMapper.mapContent(
      name = "Pull + Conditioning",
      items = items,
      exercisesById = emptyMap(),
      familiesById = mapOf("fam_run" to cardioFamily),
      defaultRestSeconds = 120,
      hasUnsavedChanges = true,
      isSubmitting = false,
    )
    val events = mutableListOf<TemplateBuilderUiEvent>()
    var editingId by mutableStateOf<String?>(null)

    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(344.dp)) {
          TemplateBuilderScreenContent(
            state = TemplateBuilderUiState(
              loadState = UiLoadState.Success(content),
              editingItemLocalId = editingId,
            ),
            onEvent = { events += it },
          )
        }
      }
    }

    composeRule.onNodeWithTag("template_builder_slot_item_slot_1_autofill").assertDoesNotExist()
    composeRule.onNodeWithTag("template_builder_slot_item_slot_1_set_outlines").assertDoesNotExist()
    composeRule.onAllNodesWithText("4 sets", substring = true).assertCountEquals(0)
    composeRule.onNodeWithTag("template_builder_slot_item_slot_1_pick").performScrollTo().performClick()
    assertTrue(events.contains(TemplateBuilderUiEvent.ReplaceMuscleSlotClicked("item_slot_1")))

    editingId = "item_slot_1"
    composeRule.onNodeWithTag("template_builder_exercise_sheet").assertIsDisplayed()
    composeRule.onNodeWithTag("template_builder_slot_muscle_item_slot_1_CHEST").assertIsDisplayed()
    composeRule.onNodeWithTag("template_builder_move_up_item_slot_1").assertDoesNotExist()
    composeRule.onNodeWithTag("template_builder_sets_plus_item_slot_1").assertDoesNotExist()
    composeRule.onNodeWithTag("template_builder_rest_item_slot_1_input").assertDoesNotExist()

    editingId = "item_family_cardio"
    composeRule.onNodeWithTag("template_builder_exercise_sheet").assertDoesNotExist()

    editingId = null
    composeRule.onNodeWithTag("template_builder_list")
      .performScrollToNode(hasTestTag("template_builder_item_item_family_cardio"))
    val cardBounds = composeRule.onNodeWithTag("template_builder_item_item_family_cardio").fetchSemanticsNode().boundsInRoot
    val setsPlus = composeRule.onNodeWithTag("template_builder_sets_plus_item_family_cardio").fetchSemanticsNode().boundsInRoot
    val warmupsPlus = composeRule.onNodeWithTag("template_builder_warmups_plus_item_family_cardio").fetchSemanticsNode().boundsInRoot
    assertTrue(setsPlus.right <= cardBounds.right && warmupsPlus.right <= cardBounds.right)

    composeRule.scrollBuilderNodeAboveFooter("template_builder_zone_item_family_cardio_ZONE_5").performClick()
    assertTrue(events.contains(TemplateBuilderUiEvent.ItemTargetZoneChanged("item_family_cardio", CardioZone.ZONE_5)))

    composeRule.scrollBuilderNodeAboveFooter("template_builder_remove_item_family_cardio").performClick()
    assertTrue(events.contains(TemplateBuilderUiEvent.ItemRemoved("item_family_cardio")))
  }

  @Test
  fun minRepsGreaterThanMaxReps_displaysCanvasRangeErrorAndHiddenBadge() {
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion(id = "ex_press_1", isHidden = true)
    val family = SyntheticFixtures.exerciseFamily()
    val exercisesById = mapOf("ex_press_1" to ExerciseWithActiveVersion(ex, ver, family))
    val items = listOf(
      EditableTemplateItem(
        localId = "item_1",
        itemType = TemplateItemType.EXACT_EXERCISE,
        exerciseId = "ex_press_1",
        targetSetCount = 3,
        reactiveGoalMinText = "12",
        reactiveGoalMaxText = "8",
      ),
    )
    val content = TemplateBuilderUiMapper.mapContent(
      name = "Push Day",
      items = items,
      exercisesById = exercisesById,
      defaultRestSeconds = 120,
      hasUnsavedChanges = true,
      isSubmitting = false,
    )

    composeRule.setContent {
      GitGoodTheme {
        TemplateBuilderScreenContent(
          state = TemplateBuilderUiState(loadState = UiLoadState.Success(content)),
          onEvent = {},
        )
      }
    }

    composeRule.onNodeWithTag("template_builder_header_title").assertTextEquals("New Workout: Push Day")
    composeRule.onNodeWithTag("template_builder_item_item_1_overflow_trigger").assertDoesNotExist()
    composeRule.onNodeWithTag("template_builder_list")
      .performScrollToNode(hasTestTag("template_builder_range_error_item_1"))
    composeRule.onNodeWithTag("template_builder_hidden_badge_item_1").assertIsDisplayed()
    composeRule.onNodeWithTag("template_builder_range_error_item_1").assertIsDisplayed()
    composeRule.onNodeWithText("Min reps (12) cannot exceed max reps (8).", substring = true).assertIsDisplayed()

    composeRule.onNodeWithTag("template_builder_add_warmup_item_1").assertDoesNotExist()
    composeRule.onNodeWithTag("template_builder_add_set_item_1").assertDoesNotExist()
    composeRule.onNodeWithTag("template_builder_sets_input_item_1").assertExists()
    composeRule.onNodeWithTag("template_builder_rest_item_1_input").assertExists()
    val warmupsTop = composeRule.onNodeWithText("Warmup sets").fetchSemanticsNode().boundsInRoot.top
    val workingTop = composeRule.onNodeWithText("Working sets").fetchSemanticsNode().boundsInRoot.top
    assertTrue(warmupsTop < workingTop)
  }
}
