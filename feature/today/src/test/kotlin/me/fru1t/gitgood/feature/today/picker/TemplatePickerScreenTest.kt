package me.fru1t.gitgood.feature.today.picker

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import me.fru1t.gitgood.core.contracts.workout.InactiveBranchPickerGroup
import me.fru1t.gitgood.core.contracts.workout.MuscleHubSummary
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerItem
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerState
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.MajorLiftingMuscle
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class TemplatePickerScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun threeModeDeck_hasNoEffortSliderAndSupportsRotationsWorkoutsAndVibesPickMuscles() {
    val tplPush = TemplatePickerItem(
      templateId = "tpl_1",
      name = "Upper Push A",
      targetedMuscleIds = listOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.SHOULDERS),
      exerciseCount = 4,
      hasMuscleSlots = true,
      estimatedDurationMinutes = 45,
      cycleStatus = CycleTemplateStatus.PENDING,
      muscleSetCounts = mapOf(MajorMuscleGroup.CHEST to 7, MajorMuscleGroup.SHOULDERS to 3),
    )
    val tplPull = TemplatePickerItem(
      templateId = "tpl_2",
      name = "Upper Pull A",
      targetedMuscleIds = listOf(MajorMuscleGroup.BACK),
      exerciseCount = 4,
      hasMuscleSlots = false,
      estimatedDurationMinutes = 40,
      cycleStatus = CycleTemplateStatus.COMPLETE,
      muscleSetCounts = mapOf(MajorMuscleGroup.BACK to 9),
    )
    val tplInactive = TemplatePickerItem(
      templateId = "tpl_3",
      name = "PPL Legs",
      targetedMuscleIds = listOf(MajorMuscleGroup.LEGS),
      exerciseCount = 5,
      hasMuscleSlots = false,
      estimatedDurationMinutes = 55,
      muscleSetCounts = mapOf(MajorMuscleGroup.LEGS to 15),
    )
    val pickerState = TemplatePickerState(
      activeBranchId = "b_active",
      activeBranchName = "Upper / Lower",
      nextExpectedTemplate = tplPush,
      bestFitTemplate = tplPull,
      branchTemplates = listOf(tplPush, tplPull),
      inactiveBranches = listOf(InactiveBranchPickerGroup("b_ppl", "Push Pull Legs", listOf(tplInactive))),
      activeDeload = true,
      injuredMuscleIds = setOf(MajorMuscleGroup.SHOULDERS),
      hasAnyCommitsForCopy = true,
      playerVisualMode = PlayerVisualMode.FEMALE,
      muscleReadinessPct = mapOf(
        MajorMuscleGroup.CHEST to 100,
        MajorMuscleGroup.BICEPS to 60,
        MajorMuscleGroup.TRICEPS to 80,
      ),
      muscleSummaries = listOf(
        MuscleHubSummary(
          muscleId = MajorMuscleGroup.CHEST,
          capacity42d = 20.0,
          acute7d = 0.0,
          freshness = 1.0,
          nonagonNormalizedScore = 1.0,
          neglectState = NeglectState.NONE,
          isColdStart = false,
          readinessPct = 100f,
          seasonalLevel = 9,
          lifetimeLevel = 21,
        ),
      ),
    )
    var filters by mutableStateOf(PickerUiFilterState(selectedMode = PickerDeckMode.ROTATIONS))
    val events = mutableListOf<TemplatePickerUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        val content = TemplatePickerUiMapper.map(
          state = pickerState,
          filters = filters,
          preselectedTemplateId = "tpl_2",
          isLaunching = false,
          launchError = null,
        )
        TemplatePickerScreenContent(
          state = TemplatePickerUiState(loadState = UiLoadState.Success(content)),
          onEvent = { event ->
            events += event
            when (event) {
              is TemplatePickerUiEvent.DeckModeSelected -> filters = filters.copy(selectedMode = event.mode)
              is TemplatePickerUiEvent.VibeMuscleToggled -> {
                val cur = filters.selectedVibeMuscles
                filters = filters.copy(
                  selectedVibeMuscles = if (event.muscle in cur) cur - event.muscle else cur + event.muscle,
                )
              }
              else -> Unit
            }
          },
        )
      }
    }

    // 1-step launcher: zero pre-launch effort slider; close button, green launch cue & Copy Past visible
    composeRule.onNodeWithTag("picker_effort_slider").assertDoesNotExist()
    composeRule.onNodeWithTag("picker_close_button").assertIsDisplayed()
    composeRule.onNodeWithContentDescription("Close", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("picker_launch_header_cue", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("picker_deload_badge").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_guard_badge").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_copy_commit_button").assertIsDisplayed()

    // Rotations tab: root tag, active rotation + edit buttons + green launch cue + expandable inactive rotation
    composeRule.onNodeWithTag("picker_rotations_tab").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_active_rotation_card").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_active_rotation_edit").performClick()
    assertTrue(events.contains(TemplatePickerUiEvent.EditRotationClicked("b_active")))
    composeRule.onNodeWithTag("picker_next_expected").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_next_expected_launch_cue", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("picker_next_expected_edit").performClick()
    assertTrue(events.contains(TemplatePickerUiEvent.EditTemplateClicked("tpl_1")))
    // Active rotation card toggles collapse/expand on header tap
    composeRule.onNodeWithTag("picker_active_rotation_toggle").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("picker_next_expected").assertDoesNotExist()
    composeRule.onNodeWithTag("picker_active_rotation_toggle").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("picker_next_expected").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_active_rot_muscle_overflow", useUnmergedTree = true).assertDoesNotExist()
    composeRule.onNodeWithTag("picker_list").performScrollToNode(hasTestTag("picker_inactive_rotation_b_ppl"))
    composeRule.onNodeWithTag("picker_inactive_rotation_edit_b_ppl").performClick()
    assertTrue(events.contains(TemplatePickerUiEvent.EditRotationClicked("b_ppl")))
    composeRule.onNodeWithTag("picker_inactive_tpl_tpl_3").assertDoesNotExist()
    composeRule.onNodeWithTag("picker_inactive_rotation_toggle_b_ppl").performClick()
    composeRule.onNodeWithTag("picker_list").performScrollToNode(hasTestTag("picker_inactive_tpl_tpl_3"))
    composeRule.onNodeWithTag("picker_inactive_tpl_tpl_3").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_inactive_tpl_tpl_3_edit").performClick()
    assertTrue(events.contains(TemplatePickerUiEvent.EditTemplateClicked("tpl_3")))

    // Workouts tab: unified 7 muscle filters + All, search, filters drawer, edit icon
    composeRule.onNodeWithTag("picker_list").performScrollToNode(hasTestTag("picker_mode_deck"))
    composeRule.onNodeWithTag("picker_tab_workouts").performClick()
    composeRule.onNodeWithTag("picker_workouts_search").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_template_tpl_1_launch_cue", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("picker_template_tpl_1_edit").performClick()
    assertFalse(events.contains(TemplatePickerUiEvent.TemplateSelected("tpl_1", isBranchTemplate = false)))
    composeRule.onNodeWithTag("picker_filter_muscle_ALL").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_filter_muscle_ARMS").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_filter_muscle_BICEPS").assertDoesNotExist()
    composeRule.onNodeWithTag("picker_filters_toggle").performClick()
    composeRule.onNodeWithTag("picker_filters_drawer").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_sort_NAME_AZ").assertTextContains("↑ A-Z")

    // Vibes tab: shared 3L/body/3R stage with levels & readiness; Blank Slate disappears once picked
    composeRule.onNodeWithTag("picker_tab_vibes").performClick()
    composeRule.onNodeWithTag("picker_vibes_pick_muscles").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_vibe_body_silhouette", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithContentDescription("Body Map: Female", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("picker_blank_slate_button").assertIsDisplayed()
    MajorLiftingMuscle.entries.forEach { muscle ->
      composeRule.onNodeWithTag("picker_vibe_muscle_${muscle.name}").assertIsDisplayed()
      composeRule.onNodeWithTag("picker_vibe_muscle_${muscle.name}_level", useUnmergedTree = true).assertIsDisplayed()
      composeRule.onNodeWithTag("picker_vibe_muscle_${muscle.name}_status", useUnmergedTree = true).assertIsDisplayed()
    }
    composeRule.onNodeWithTag("picker_vibe_muscle_CHEST_level", useUnmergedTree = true).assertTextContains("9")
    composeRule.onNodeWithTag("picker_vibe_muscle_BICEPS").assertDoesNotExist()

    composeRule.onNodeWithTag("picker_vibe_muscle_CHEST").performClick()
    composeRule.onNodeWithTag("picker_vibe_muscle_ARMS").performClick()
    composeRule.onNodeWithTag("picker_blank_slate_button").assertDoesNotExist()
    composeRule.onNodeWithTag("picker_stage_muscles_button")
      .assertIsDisplayed()
      .assertTextContains("Stage 3 Muscle Slots")
      .performClick()
    assertTrue(events.contains(TemplatePickerUiEvent.StageMuscleSlotsClicked))
    composeRule.onNodeWithTag("picker_best_fit").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_plan_ai_local_button").assertIsDisplayed()
  }

  @Test
  fun emptyTemplatesState_showsNoRotationsYetCopyAndOmitsAllRotationsDivider() {
    val emptyPickerState = TemplatePickerState(hasAnyCommitsForCopy = false)
    val emptyContent = TemplatePickerUiMapper.map(
      state = emptyPickerState,
      filters = PickerUiFilterState(selectedMode = PickerDeckMode.ROTATIONS),
      preselectedTemplateId = null,
      isLaunching = false,
      launchError = null,
    )
    val events = mutableListOf<TemplatePickerUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        TemplatePickerScreenContent(
          state = TemplatePickerUiState(
            loadState = UiLoadState.Empty(message = "Should not overwrite card copy"),
            emptyContent = emptyContent,
          ),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_rotations_tab").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_no_rotations_card").assertIsDisplayed()
    composeRule.onNodeWithText("No Rotations Yet").assertIsDisplayed()
    composeRule.onNodeWithText(
      "Rotations let you plan a series of workouts. Bonus XP is rewarded for completing balanced rotations!",
    ).assertIsDisplayed()
    composeRule.onNodeWithText("ALL ROTATIONS").assertDoesNotExist()
    composeRule.onNodeWithTag("picker_copy_commit_button").assertDoesNotExist()
    composeRule.onNodeWithTag("picker_new_rotation_button").performClick()
    assertTrue(events.contains(TemplatePickerUiEvent.CreateRotationClicked))
  }

  @Test
  fun inactiveRotationsOnlyState_showsNoActiveRotationCopyAndAllRotationsDivider() {
    val tpl = TemplatePickerItem(
      templateId = "tpl_ppl",
      name = "PPL Push",
      targetedMuscleIds = listOf(MajorMuscleGroup.CHEST),
      exerciseCount = 4,
      hasMuscleSlots = false,
      estimatedDurationMinutes = 40,
    )
    val pickerState = TemplatePickerState(
      activeBranchId = null,
      inactiveBranches = listOf(InactiveBranchPickerGroup("br_ppl", "PPL", listOf(tpl))),
    )
    val content = TemplatePickerUiMapper.map(
      state = pickerState,
      filters = PickerUiFilterState(selectedMode = PickerDeckMode.ROTATIONS),
      preselectedTemplateId = null,
      isLaunching = false,
      launchError = null,
    )

    composeRule.setContent {
      GitGoodTheme {
        TemplatePickerScreenContent(
          state = TemplatePickerUiState(loadState = UiLoadState.Success(content)),
          onEvent = {},
        )
      }
    }

    composeRule.onNodeWithTag("picker_rotations_tab").assertIsDisplayed()
    composeRule.onNodeWithText("No Active Rotation").assertIsDisplayed()
    composeRule.onNodeWithText("Activate a rotation below or create a new one.").assertIsDisplayed()
    composeRule.onNodeWithText("ALL ROTATIONS").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_inactive_rotation_br_ppl").assertIsDisplayed()
  }
}
