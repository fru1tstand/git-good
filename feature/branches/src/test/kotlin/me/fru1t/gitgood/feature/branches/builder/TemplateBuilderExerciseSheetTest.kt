package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TemplateBuilderExerciseSheetTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun exerciseSheetAt344dp_rendersSteppersInlineRestHeaderMoveArrowsAndLeftRemove() {
    val fam = SyntheticFixtures.exerciseFamily("fam_1", "Bench", MajorMuscleGroup.CHEST, ReactiveDimension.REPS)
    val (ex1, ver1) = SyntheticFixtures.exerciseWithVersion("ex_1", canonicalName = "Incline Barbell Bench Press", familyId = "fam_1")
    val (ex2, ver2) = SyntheticFixtures.exerciseWithVersion("ex_2", canonicalName = "Cable Fly", familyId = "fam_1")
    val exercisesById = mapOf(
      "ex_1" to ExerciseWithActiveVersion(ex1, ver1, fam),
      "ex_2" to ExerciseWithActiveVersion(ex2, ver2, fam),
    )
    val items = listOf(
      EditableTemplateItem("i1", itemType = TemplateItemType.EXACT_EXERCISE, exerciseId = "ex_1", targetSetCount = 3, warmupSetCount = 1),
      EditableTemplateItem("i2", itemType = TemplateItemType.EXACT_EXERCISE, exerciseId = "ex_2", targetSetCount = 3),
    )
    val content = TemplateBuilderUiMapper.mapContent(
      name = "Push",
      items = items,
      exercisesById = exercisesById,
      defaultRestSeconds = 120,
      hasUnsavedChanges = true,
      isSubmitting = false,
    )
    val events = mutableListOf<TemplateBuilderUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(344.dp)) {
          TemplateBuilderScreenContent(
            state = TemplateBuilderUiState(
              loadState = UiLoadState.Success(content),
              editingItemLocalId = "i1",
            ),
            onEvent = { events += it },
          )
        }
      }
    }

    composeRule.onNodeWithTag("scrim_drag_handle_hint", useUnmergedTree = true).assertTextEquals("Swipe down to save")
    composeRule.onNodeWithTag("scrim_dismiss").assertTextEquals("Save")

    val sheetBounds = composeRule.onNodeWithTag("scrim_sheet").fetchSemanticsNode().boundsInRoot
    val moveUpBounds = composeRule.onNodeWithTag("template_builder_move_up_i1").fetchSemanticsNode().boundsInRoot
    val moveDownBounds = composeRule.onNodeWithTag("template_builder_move_down_i1").fetchSemanticsNode().boundsInRoot
    val dismissBounds = composeRule.onNodeWithTag("scrim_dismiss").fetchSemanticsNode().boundsInRoot
    assertTrue(moveUpBounds.right <= moveDownBounds.left)
    assertTrue(moveDownBounds.right <= dismissBounds.left)

    val minPlusBounds = composeRule.onNodeWithTag("template_builder_min_reps_plus_i1").fetchSemanticsNode().boundsInRoot
    val maxPlusBounds = composeRule.onNodeWithTag("template_builder_max_reps_plus_i1").fetchSemanticsNode().boundsInRoot
    assertTrue(minPlusBounds.right <= sheetBounds.right)
    assertTrue(maxPlusBounds.right <= sheetBounds.right)

    composeRule.onNodeWithTag("template_builder_rest_i1_plus_30").performScrollTo().performClick()
    assertTrue(events.contains(TemplateBuilderUiEvent.ItemRestOverrideSet("i1", 150)))

    composeRule.onNodeWithTag("template_builder_sheet_remove_i1").performScrollTo().assertIsDisplayed()
    val removeBounds = composeRule.onNodeWithTag("template_builder_sheet_remove_i1").fetchSemanticsNode().boundsInRoot
    assertTrue(removeBounds.left <= sheetBounds.width / 2f)

    composeRule.onNodeWithTag("template_builder_rest_i1_input").performScrollTo().performTextReplacement("95")
    composeRule.onNodeWithTag("scrim_dismiss").performClick()
    composeRule.waitForIdle()
    assertTrue(events.contains(TemplateBuilderUiEvent.ItemRestOverrideSet("i1", 95)))
    assertTrue(events.contains(TemplateBuilderUiEvent.CloseItemConfigSheet))
  }

  @Test
  fun durationItemSteppers_parseAndStepMmSsByFiveSeconds() {
    val fam = SyntheticFixtures.exerciseFamily("fam_run", "Run", MajorMuscleGroup.CARDIO, ReactiveDimension.DURATION)
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_run",
      canonicalName = "Treadmill Run",
      familyId = "fam_run",
      profile = MeasurementProfile.P06,
    )
    val item = EditableTemplateItem(
      localId = "i_dur",
      itemType = TemplateItemType.EXACT_EXERCISE,
      exerciseId = "ex_run",
      targetSetCount = 1,
      reactiveGoalMinText = "00:45",
      reactiveGoalMaxText = "01:00",
    )
    val content = TemplateBuilderUiMapper.mapContent(
      name = "Cardio",
      items = listOf(item),
      exercisesById = mapOf("ex_run" to ExerciseWithActiveVersion(ex, ver, fam)),
      defaultRestSeconds = 90,
      hasUnsavedChanges = true,
      isSubmitting = false,
    )
    val events = mutableListOf<TemplateBuilderUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(344.dp)) {
          TemplateBuilderScreenContent(
            state = TemplateBuilderUiState(
              loadState = UiLoadState.Success(content),
              editingItemLocalId = "i_dur",
            ),
            onEvent = { events += it },
          )
        }
      }
    }

    composeRule.onNodeWithTag("template_builder_min_reps_plus_i_dur").performScrollTo().performClick()
    composeRule.onNodeWithTag("template_builder_max_reps_minus_i_dur").performScrollTo().performClick()
    assertEquals(TemplateBuilderUiEvent.ItemReactiveMinChanged("i_dur", "00:50"), events[0])
    assertEquals(TemplateBuilderUiEvent.ItemReactiveMaxChanged("i_dur", "00:55"), events[1])
  }

  @Test
  fun longFooterName_rendersFullTextWithMarqueeWithoutTruncation() {
    val longName = "Very Long Push Pull Hypertrophy Workout Name"
    val content = TemplateBuilderUiMapper.mapContent(
      name = longName,
      items = emptyList(),
      exercisesById = emptyMap(),
      defaultRestSeconds = 120,
      hasUnsavedChanges = false,
      isSubmitting = false,
    )

    composeRule.mainClock.autoAdvance = false
    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(344.dp)) {
          TemplateBuilderScreenContent(
            state = TemplateBuilderUiState(loadState = UiLoadState.Success(content)),
            onEvent = {},
          )
        }
      }
    }
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("template_builder_footer_name", useUnmergedTree = true).assertTextEquals(longName)
  }
}
