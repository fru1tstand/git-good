package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.ui.UiLoadState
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
  fun minRepsGreaterThanMaxReps_displaysErrorAndDisablesSave() {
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
      TemplateBuilderScreenContent(
        state = TemplateBuilderUiState(loadState = UiLoadState.Success(content)),
        onEvent = {},
      )
    }

    composeRule.onNodeWithTag("template_builder_save_button").assertIsNotEnabled()
    composeRule.onNodeWithTag("template_builder_hidden_badge_item_1").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("template_builder_range_error_item_1").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("Min reps (12) cannot exceed max reps (8).", substring = true)
      .assertIsDisplayed()
  }

  @Test
  fun muscleSlotAddAndOverflowMenuActions_dispatchEvents() {
    val items = listOf(
      EditableTemplateItem(
        localId = "item_slot_1",
        itemType = TemplateItemType.MUSCLE_SLOT,
        slotMajorMuscle = MajorMuscleGroup.BACK,
        slotMovementVerb = MovementVerb.ROW,
        targetSetCount = 4,
        reactiveGoalMinText = "8",
        reactiveGoalMaxText = "12",
      ),
      EditableTemplateItem(
        localId = "item_slot_2",
        itemType = TemplateItemType.MUSCLE_SLOT,
        slotMajorMuscle = MajorMuscleGroup.BICEPS,
        targetSetCount = 3,
        reactiveGoalMinText = "10",
        reactiveGoalMaxText = "15",
      ),
    )
    val content = TemplateBuilderUiMapper.mapContent(
      name = "Pull Day",
      items = items,
      exercisesById = emptyMap(),
      defaultRestSeconds = 120,
      hasUnsavedChanges = true,
      isSubmitting = false,
    )
    val events = mutableListOf<TemplateBuilderUiEvent>()

    composeRule.setContent {
      TemplateBuilderScreenContent(
        state = TemplateBuilderUiState(loadState = UiLoadState.Success(content)),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("template_builder_save_button").assertIsEnabled()
    composeRule.onNodeWithTag("template_builder_add_item_button").performClick()
    assertTrue(events.contains(TemplateBuilderUiEvent.AddExerciseOrSlotClicked))

    composeRule.onNodeWithTag("template_builder_item_item_slot_1_overflow_trigger")
      .performScrollTo()
      .performClick()
    composeRule.onNodeWithTag("template_builder_item_item_slot_1_overflow_superset")
      .performClick()
    assertTrue(events.contains(TemplateBuilderUiEvent.ItemToggleSupersetWithNext("item_slot_1")))

    composeRule.onNodeWithTag("template_builder_item_item_slot_1_overflow_trigger")
      .performClick()
    composeRule.onNodeWithTag("template_builder_item_item_slot_1_overflow_remove")
      .performClick()
    assertTrue(events.contains(TemplateBuilderUiEvent.ItemRemoved("item_slot_1")))
  }
}
