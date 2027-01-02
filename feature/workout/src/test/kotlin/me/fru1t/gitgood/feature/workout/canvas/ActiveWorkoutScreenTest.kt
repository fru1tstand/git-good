package me.fru1t.gitgood.feature.workout.canvas

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.contracts.workout.SynergistPreFatigueWarning
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.feature.workout.sampleActiveDraftExercise
import me.fru1t.gitgood.feature.workout.sampleActiveDraftSection
import me.fru1t.gitgood.feature.workout.sampleActiveDraftSet
import me.fru1t.gitgood.feature.workout.sampleActiveDraftState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ActiveWorkoutScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun buildUiState(
    completedCount: Int = 1,
    plannedCount: Int = 1,
    tier0NoBaseline: Boolean = false,
    infinityPlanned: Boolean = false,
    missingBw: Boolean = false,
    withChip: Boolean = false,
  ): ActiveWorkoutUiState {
    val completedSets = (1..completedCount).map { idx ->
      sampleActiveDraftSet(
        setId = "set_c$idx",
        exerciseCanonicalName = "Pull-Up",
        sequenceIndex = idx - 1,
        isCompleted = true,
        plannedAnchor = 100.0,
        plannedReactive = 8,
        effectiveLoadPreviewSi = 45.36,
        isPrFlagged = idx == 1,
      )
    }
    val plannedSets = (1..plannedCount).map { idx ->
      sampleActiveDraftSet(
        setId = "set_p$idx",
        exerciseCanonicalName = "Pull-Up",
        sequenceIndex = completedCount + idx - 1,
        isCompleted = false,
        plannedAnchor = if (tier0NoBaseline) null else 100.0,
        plannedReactive = if (infinityPlanned) 35 else 8,
        predictionTier = if (tier0NoBaseline) 0 else 2,
        liveAdjustmentChip = if (withChip && idx == 1) {
          LiveAdjustmentChip("set_p$idx", 95.0, 8, "Deload fatigue")
        } else {
          null
        },
      )
    }
    val allSets = completedSets + plannedSets
    val ex = sampleActiveDraftExercise(
      canonicalName = "Pull-Up",
      bodyweightFraction = if (missingBw) 1.0 else 0.0,
      preFatigueWarnings = listOf(
        SynergistPreFatigueWarning(MajorMuscleGroup.BACK, -0.7, 0.88, "BACK pre-fatigued", readinessPct = 39f),
      ),
      sets = allSets,
      needsStationDefaultPrompt = tier0NoBaseline,
    )
    val total = allSets.size
    val draft = sampleActiveDraftState(
      originLocalDate = LocalDate.of(2026, 1, 15),
      effortSlider = 3,
      isEffortLocked = true,
      totalCompletedExercises = if (total >= 1 && completedCount == total) 1 else 0,
      sections = listOf(sampleActiveDraftSection(exercises = listOf(ex))),
      synergistPreFatigueWarnings = listOf(
        SynergistPreFatigueWarning(MajorMuscleGroup.BACK, -0.7, 0.92, "BACK pre-fatigued"),
      ),
      showDoneButton = total >= 1 && completedCount == total,
      missingBodyweightForRelativeExercise = missingBw,
    )
    return ActiveWorkoutUiMapper.map(
      draft = draft,
      timer = TimerSnapshot(elapsedWorkoutMs = 65_000L, restRemainingMs = 45_000L),
      unitSystem = UnitSystem.IMPERIAL,
      flags = CanvasInteractionFlags(),
    )
  }

  @Test
  fun rendersTier0InfinityMissingBwWarningsAndDoneReversibility() {
    var uiState by mutableStateOf(
      buildUiState(
        completedCount = 1,
        plannedCount = 1,
        tier0NoBaseline = true,
        infinityPlanned = true,
        missingBw = true,
        withChip = true,
      ),
    )
    val events = mutableListOf<ActiveWorkoutUiEvent>()

    composeRule.setContent {
      ActiveWorkoutContent(state = uiState, onEvent = { events += it })
    }

    composeRule.onNodeWithTag("state_success").assertIsDisplayed()
    composeRule.onNodeWithTag("workout_synergist_warnings").assertDoesNotExist()
    composeRule.onNodeWithTag("workout_canvas_list")
      .performScrollToNode(hasTestTag("workout_section_sec_1_fatigue_pills"))
    composeRule.onNodeWithTag("workout_section_sec_1_fatigue_pills").assertIsDisplayed()
    composeRule.onNodeWithTag("workout_fatigue_pill_sec_1_back")
      .assertIsDisplayed()
      .assertTextContains("Back 39%", substring = true)
    composeRule.scrollWorkoutNodeAboveFooter("workout_set_set_p1", "workout_set_set_p1_live_chip_apply")
    // Tier-0 tooltip stays hidden on initial load (only triggers post Lock & Set Goal cascade)
    composeRule.onNodeWithTag("workout_tier0_tooltip_dex_1").assertDoesNotExist()
    composeRule.onNodeWithTag("workout_set_set_p1_reactive_metric")
      .assertTextContains("∞")
    composeRule.onNodeWithTag("workout_set_set_p1_live_chip_apply").performClick()
    assertTrue(events.contains(ActiveWorkoutUiEvent.ApplyLiveAdjustmentChip("set_p1")))

    composeRule.onNodeWithTag("workout_canvas_list")
      .performScrollToNode(hasTestTag("workout_missing_bw_banner"))
    composeRule.onNodeWithTag("workout_missing_bw_banner").assertIsDisplayed()

    composeRule.onNodeWithTag("workout_canvas_list")
      .performScrollToNode(hasTestTag("workout_station_prompt_dex_1"))
    composeRule.onNodeWithTag("workout_station_prompt_dex_1_button").performClick()
    assertTrue(events.contains(ActiveWorkoutUiEvent.OpenStationPickerClicked("dex_1")))

    // DONE! hidden while planned set remains
    composeRule.onNodeWithTag("workout_footer_done_button").assertDoesNotExist()

    // All sets completed -> DONE! appears
    uiState = buildUiState(completedCount = 2, plannedCount = 0)
    composeRule.onNodeWithTag("workout_footer_done_button").assertIsDisplayed().assertIsEnabled()

    // Uncomplete -> DONE! disappears immediately
    uiState = buildUiState(completedCount = 1, plannedCount = 1)
    composeRule.onNodeWithTag("workout_footer_done_button").assertDoesNotExist()
  }

  @Test
  fun noVisibleOverflowMenusAndInlineGesturesAndCustomActionsDispatchEvents() {
    val state = buildUiState(completedCount = 1, plannedCount = 2)
    val events = mutableListOf<ActiveWorkoutUiEvent>()

    composeRule.setContent {
      ActiveWorkoutContent(state = state, onEvent = { events += it })
    }

    // ADR-016: Zero visible ⋮ buttons on section headers, planned set rows, or completed set rows
    composeRule.onNodeWithTag("workout_section_sec_1_overflow_trigger").assertDoesNotExist()
    composeRule.onNodeWithTag("workout_set_set_c1_overflow_trigger").assertDoesNotExist()
    composeRule.scrollWorkoutNodeAboveFooter("workout_set_set_p1")
    composeRule.onNodeWithTag("workout_set_set_p1_overflow_trigger").assertDoesNotExist()

    // Inline row gestures: short tap complete box -> Custom Achieved Entry; hold -> Complete As-Planned
    composeRule.onNodeWithTag("workout_set_set_p1_complete_box").performClick()
    assertTrue(events.contains(ActiveWorkoutUiEvent.OpenCustomAchievedEntry("set_p1")))

    composeRule.onNodeWithTag("workout_set_set_p1_complete_box").performTouchInput { longClick() }
    assertTrue(events.contains(ActiveWorkoutUiEvent.CompleteSetAsPlanned("set_p1")))

    // Inline Load, Reactive, and [W][D][F] cells dispatch respective editors
    composeRule.onNodeWithTag("workout_set_set_p1_anchor_metric", useUnmergedTree = true).performClick()
    assertEquals(ActiveWorkoutUiEvent.OpenInlineMetricEditor("set_p1", focusAnchor = true), events.last())

    composeRule.onNodeWithTag("workout_set_set_p1_reactive_metric", useUnmergedTree = true).performClick()
    assertEquals(ActiveWorkoutUiEvent.OpenInlineMetricEditor("set_p1", focusAnchor = false), events.last())

    composeRule.onNodeWithTag("workout_set_set_p1_attributes", useUnmergedTree = true).performClick()
    assertEquals(ActiveWorkoutUiEvent.OpenAttributesPopover("set_p1"), events.last())

    // TalkBack customActions preserve full accessibility parity
    val rowNode = composeRule.onNodeWithTag("workout_set_set_p1").fetchSemanticsNode()
    val actions = rowNode.config[SemanticsActions.CustomActions]
    val actionLabels = actions.map { it.label }
    assertTrue(actionLabels.containsAll(listOf("Complete set as planned", "Edit metrics", "Attributes", "Split L/R", "Move set down", "Delete set")))
    actions.first { it.label == "Delete set" }.action()
    assertEquals(ActiveWorkoutUiEvent.DeleteSet("set_p1"), events.last())
  }

  @Test
  fun systemBackInterceptedForPauseDialogAndBlankSlateDisablesFinish() {
    var uiState by mutableStateOf(buildUiState(completedCount = 1, plannedCount = 0))
    val events = mutableListOf<ActiveWorkoutUiEvent>()
    var backDispatcher: OnBackPressedDispatcher? = null

    composeRule.setContent {
      backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
      ActiveWorkoutContent(state = uiState, onEvent = { events += it })
    }

    composeRule.runOnIdle { backDispatcher?.onBackPressed() }
    assertTrue(events.contains(ActiveWorkoutUiEvent.SystemBackPressed))

    // Render Pause or Finish Confirmation Dialog
    uiState = uiState.copy(footerState = uiState.footerState.copy(isPauseDialogVisible = true))
    composeRule.onNodeWithTag("workout_back_pause_dialog").assertIsDisplayed()
    composeRule.onNodeWithText("Pause or Finish?").assertIsDisplayed()
    composeRule.onNodeWithTag("workout_back_pause_dialog_pause").performClick()
    composeRule.onNodeWithTag("workout_back_pause_dialog_complete").performClick()
    composeRule.onNodeWithTag("workout_back_pause_dialog_dismiss").performClick()

    // Render Blank Slate Draft -> Finish disabled
    uiState = ActiveWorkoutUiMapper.map(
      draft = sampleActiveDraftState(
        draftId = "d_blank",
        state = DraftState.DRAFT,
        originType = OriginType.BLANK,
        originLocalDate = LocalDate.of(2026, 1, 15),
        effortSlider = 5,
      ),
      timer = TimerSnapshot(),
      unitSystem = UnitSystem.IMPERIAL,
      flags = CanvasInteractionFlags(),
    )
    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("workout_add_exercise_card").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("workout_add_exercise_card_search").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("workout_escape_pause_back").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("workout_escape_finish").performScrollTo().assertIsNotEnabled()
    composeRule.onNodeWithTag("workout_footer_done_button").assertDoesNotExist()
  }

  @Test
  fun quickRirSelectorDispatchesWithoutMutatingAttributes() {
    val state = buildUiState(completedCount = 1, plannedCount = 0)
    val events = mutableListOf<ActiveWorkoutUiEvent>()

    composeRule.setContent {
      ActiveWorkoutContent(state = state, onEvent = { events += it })
    }

    composeRule.scrollWorkoutNodeAboveFooter("workout_rir_dex_1", "workout_rir_dex_1_moderate").performClick()
    assertEquals(ActiveWorkoutUiEvent.SetExerciseRir("dex_1", RirFeedback.MODERATE), events.last())
  }
}
