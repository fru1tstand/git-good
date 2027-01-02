package me.fru1t.gitgood.feature.today.picker

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerItem
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerState
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.MajorLiftingMuscle
import me.fru1t.gitgood.core.ui.components.WorkoutFilterMuscle
import me.fru1t.gitgood.core.ui.components.WorkoutSortBy
import me.fru1t.gitgood.core.ui.components.WorkoutSortDirection
import me.fru1t.gitgood.core.ui.components.defaultDirection
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class TemplatePickerPolishTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun pickerPolish_pulsingDotMarqueeBadgeAnimatedTabsAndRotatingVibesPrompt() {
    val tpl = TemplatePickerItem(
      templateId = "tpl_long",
      name = "Heavy Push",
      targetedMuscleIds = listOf(MajorMuscleGroup.CHEST),
      exerciseCount = 4,
      hasMuscleSlots = false,
      estimatedDurationMinutes = 45,
      cycleStatus = CycleTemplateStatus.PENDING,
      muscleSetCounts = mapOf(MajorMuscleGroup.CHEST to 8),
    )
    val longBranchName = "Super Long Hypertrophy Powerbuilding Rotation"
    val pickerState = TemplatePickerState(
      activeBranchId = "b_long",
      activeBranchName = longBranchName,
      nextExpectedTemplate = tpl,
      bestFitTemplate = tpl,
      branchTemplates = listOf(tpl),
    )
    var filters by mutableStateOf(PickerUiFilterState(selectedMode = PickerDeckMode.ROTATIONS))
    val events = mutableListOf<TemplatePickerUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        val content = TemplatePickerUiMapper.map(
          state = pickerState,
          filters = filters,
          preselectedTemplateId = null,
          isLaunching = false,
          launchError = null,
        )
        TemplatePickerScreenContent(
          state = TemplatePickerUiState(loadState = UiLoadState.Success(content)),
          onEvent = { event ->
            events += event
            if (event is TemplatePickerUiEvent.DeckModeSelected) {
              filters = filters.copy(selectedMode = event.mode)
            }
          },
        )
      }
    }

    composeRule.onNodeWithTag("picker_mode_deck").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_launch_header_cue", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("picker_next_expected_launch_cue", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("picker_rotations_tab").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_active_rotation_dot", useUnmergedTree = true).assertIsDisplayed()

    // Switch to Workouts tab -> long rotation badge renders with marquee enabled.
    composeRule.onNodeWithTag("picker_tab_workouts").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText(longBranchName, useUnmergedTree = true).assertIsDisplayed()

    // Switch to Vibes tab first so AnimatedContent settles cleanly, then pause mainClock to assert prompt rotation.
    composeRule.onNodeWithTag("picker_tab_vibes").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("picker_plan_ai_local_button").assertIsDisplayed()

    composeRule.mainClock.autoAdvance = false
    composeRule.onNodeWithTag("picker_vibes_rotating_prompt", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("“I want to work on my back”", useUnmergedTree = true).assertIsDisplayed()

    composeRule.mainClock.advanceTimeBy(2900L)
    composeRule.mainClock.advanceTimeBy(400L)
    composeRule.waitForIdle()
    composeRule.onNodeWithText("“leg day”", useUnmergedTree = true).assertIsDisplayed()

    composeRule.mainClock.autoAdvance = true
    composeRule.onNodeWithTag("picker_plan_ai_local_button").performClick()
    assertTrue(events.contains(TemplatePickerUiEvent.PlanWithAiLocalClicked))
  }

  @Test
  fun vibesStage_stableHeaderHeightAndClearRestoresBlankSlate_andSortDrawerTogglesArrows() {
    var filters by mutableStateOf(PickerUiFilterState(selectedMode = PickerDeckMode.WORKOUTS))
    val state = TemplatePickerState(
      standaloneTemplates = listOf(
        TemplatePickerItem("t1", "Alpha", listOf(MajorMuscleGroup.CHEST), 3, false, 35),
        TemplatePickerItem("t2", "Beta", listOf(MajorMuscleGroup.BACK), 4, false, 45),
      ),
    )

    composeRule.setContent {
      GitGoodTheme {
        val content = TemplatePickerUiMapper.map(state, filters, null, false, null)
        TemplatePickerScreenContent(
          state = TemplatePickerUiState(loadState = UiLoadState.Success(content)),
          onEvent = { event ->
            when (event) {
              is TemplatePickerUiEvent.DeckModeSelected -> filters = filters.copy(selectedMode = event.mode)
              is TemplatePickerUiEvent.SortBySelected -> {
                val nextDir = if (event.sortBy == filters.sortBy) {
                  if (filters.sortDirection == WorkoutSortDirection.ASC) WorkoutSortDirection.DESC else WorkoutSortDirection.ASC
                } else {
                  event.sortBy.defaultDirection()
                }
                filters = filters.copy(sortBy = event.sortBy, sortDirection = nextDir)
              }
              is TemplatePickerUiEvent.VibeMuscleToggled -> {
                val cur = filters.selectedVibeMuscles
                filters = filters.copy(selectedVibeMuscles = if (event.muscle in cur) cur - event.muscle else cur + event.muscle)
              }
              TemplatePickerUiEvent.ClearVibeMuscles -> filters = filters.copy(selectedVibeMuscles = emptyList())
              else -> Unit
            }
          },
        )
      }
    }

    composeRule.onNodeWithTag("picker_filters_toggle").performClick()
    composeRule.onNodeWithTag("picker_sort_NAME_AZ").assertTextContains("↑ A-Z")
    composeRule.onNodeWithTag("picker_sort_SETS_DESC").assertTextContains("↓ Sets")
    composeRule.onNodeWithTag("picker_sort_DURATION_ASC").assertTextContains("↑ Time")
    composeRule.onNodeWithTag("picker_sort_NAME_AZ").performClick()
    composeRule.onNodeWithTag("picker_sort_NAME_AZ").assertTextContains("↓ A-Z")

    composeRule.onNodeWithTag("picker_tab_vibes").performClick()
    composeRule.waitForIdle()
    val headerBefore = composeRule.onNodeWithTag("picker_vibes_header_row", useUnmergedTree = true).getBoundsInRoot()
    composeRule.onNodeWithTag("picker_vibe_muscle_CHEST").performClick()
    composeRule.waitForIdle()
    val headerAfter = composeRule.onNodeWithTag("picker_vibes_header_row", useUnmergedTree = true).getBoundsInRoot()
    assertEquals(headerBefore.bottom - headerBefore.top, headerAfter.bottom - headerAfter.top)
    composeRule.onNodeWithTag("picker_vibes_clear_muscles").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("picker_blank_slate_button").assertIsDisplayed()
  }

  @Test
  fun vibesStage_at344dpWidth_rendersAllSixMusclesAndBodyCleanly() {
    val content = TemplatePickerUiMapper.map(
      state = TemplatePickerState(),
      filters = PickerUiFilterState(selectedMode = PickerDeckMode.VIBES),
      preselectedTemplateId = null,
      isLaunching = false,
      launchError = null,
    )

    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(344.dp)) {
          TemplatePickerScreenContent(
            state = TemplatePickerUiState(loadState = UiLoadState.Success(content)),
            onEvent = {},
          )
        }
      }
    }

    composeRule.onNodeWithTag("picker_vibe_body_silhouette", useUnmergedTree = true).assertIsDisplayed()
    MajorLiftingMuscle.entries.forEach { muscle ->
      composeRule.onNodeWithTag("picker_vibe_muscle_${muscle.name}").assertIsDisplayed()
      composeRule.onNodeWithTag("picker_vibe_muscle_${muscle.name}_status", useUnmergedTree = true).assertIsDisplayed()
    }
    composeRule.onNodeWithText(WorkoutFilterMuscle.SHOULDERS.displayName, useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun emptyAndSuccessStates_shareIdenticalCompactHorizontalInsetsWithoutDoublePadding() {
    val emptyContent = TemplatePickerUiMapper.map(
      state = TemplatePickerState(hasAnyCommitsForCopy = false),
      filters = PickerUiFilterState(selectedMode = PickerDeckMode.ROTATIONS),
      preselectedTemplateId = null,
      isLaunching = false,
      launchError = null,
    )
    val successContent = TemplatePickerUiMapper.map(
      state = TemplatePickerState(
        standaloneTemplates = listOf(
          TemplatePickerItem("t1", "Alpha", listOf(MajorMuscleGroup.CHEST), 3, false, 35),
        ),
      ),
      filters = PickerUiFilterState(selectedMode = PickerDeckMode.ROTATIONS),
      preselectedTemplateId = null,
      isLaunching = false,
      launchError = null,
    )
    var uiState by mutableStateOf(
      TemplatePickerUiState(
        loadState = UiLoadState.Empty(message = "Empty", actionLabel = "Start Blank Slate"),
        emptyContent = emptyContent,
      ),
    )

    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(390.dp)) {
          TemplatePickerScreenContent(state = uiState, onEvent = {})
        }
      }
    }

    val emptyRoot = composeRule.onNodeWithTag("template_picker_root").getBoundsInRoot()
    val emptyDeck = composeRule.onNodeWithTag("picker_mode_deck").getBoundsInRoot()
    val emptyLeftInset = emptyDeck.left - emptyRoot.left
    val emptyRightInset = emptyRoot.right - emptyDeck.right
    assertTrue("Expected compact ~8.dp left inset in Empty state, got $emptyLeftInset", emptyLeftInset in 7.dp..9.dp)
    assertTrue("Expected compact ~8.dp right inset in Empty state, got $emptyRightInset", emptyRightInset in 7.dp..9.dp)

    uiState = TemplatePickerUiState(loadState = UiLoadState.Success(successContent))
    composeRule.waitForIdle()
    val successDeck = composeRule.onNodeWithTag("picker_mode_deck").getBoundsInRoot()
    assertEquals(emptyDeck.left.value, successDeck.left.value, 0.5f)
    assertEquals(emptyDeck.right.value, successDeck.right.value, 0.5f)
  }

  @Test
  fun activeRotationHeader_centersProgressPillAndEditIconAt390dpAnd344dp() {
    val rotationsState = pickerNormalRotationsState()
    var widthDp by mutableStateOf(390.dp)

    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(widthDp)) {
          TemplatePickerScreenContent(state = rotationsState, onEvent = {})
        }
      }
    }

    assertActiveRotationHeaderAligned(widthLabel = "390dp")
    widthDp = 344.dp
    composeRule.waitForIdle()
    assertActiveRotationHeaderAligned(widthLabel = "344dp")
  }

  private fun assertActiveRotationHeaderAligned(widthLabel: String) {
    val pillBounds = composeRule
      .onNodeWithTag("picker_active_rotation_progress_pill", useUnmergedTree = true)
      .assertIsDisplayed()
      .getBoundsInRoot()
    val editBounds = composeRule
      .onNodeWithTag("picker_active_rotation_edit", useUnmergedTree = true)
      .assertIsDisplayed()
      .getBoundsInRoot()
    val headerBounds = composeRule
      .onNodeWithTag("picker_active_rotation_header", useUnmergedTree = true)
      .assertIsDisplayed()
      .getBoundsInRoot()

    with(composeRule.density) {
      val tolerancePx = 4.dp.toPx()
      val pillCenterY = ((pillBounds.top + pillBounds.bottom) / 2f).toPx()
      val editCenterY = ((editBounds.top + editBounds.bottom) / 2f).toPx()
      val headerCenterY = ((headerBounds.top + headerBounds.bottom) / 2f).toPx()
      assertTrue(
        "Expected progress pill ($pillCenterY) vertically centered with edit icon ($editCenterY) at $widthLabel",
        abs(pillCenterY - editCenterY) <= tolerancePx,
      )
      assertTrue(
        "Expected progress pill ($pillCenterY) vertically centered with header column ($headerCenterY) at $widthLabel",
        abs(pillCenterY - headerCenterY) <= tolerancePx,
      )
    }
  }
}
