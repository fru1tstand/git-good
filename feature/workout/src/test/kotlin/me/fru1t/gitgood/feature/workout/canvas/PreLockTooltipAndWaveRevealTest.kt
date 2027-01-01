package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.workout.entry.MetricTargetField
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiMapper
import me.fru1t.gitgood.feature.workout.entry.SetMetricEditorModal
import me.fru1t.gitgood.feature.workout.scrim.ExerciseScrimContent
import me.fru1t.gitgood.feature.workout.scrim.ExerciseScrimScreenContent
import me.fru1t.gitgood.feature.workout.scrim.ExerciseScrimUiState
import me.fru1t.gitgood.feature.workout.scrim.ScrimCalibrationUi
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class PreLockTooltipAndWaveRevealTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun buildMultiExerciseDraft(
    isEffortLocked: Boolean,
    anchor: Double = 100.0,
    reactive: Int = 6,
  ): ActiveDraftState {
    val station = StationSnapshot()
    val sets1 = listOf(
      ActiveDraftSetItem(
        setId = "set_w", draftExerciseId = "dex_1", exerciseId = "ex_1",
        exerciseCanonicalName = "Bench Press", exerciseVersionId = "v1",
        sequenceIndex = 0, isCompleted = false, plannedAnchor = 50.0, plannedReactive = 8,
        attributes = SetAttributes(warmup = true), stationSnapshot = station,
      ),
      ActiveDraftSetItem(
        setId = "set_1", draftExerciseId = "dex_1", exerciseId = "ex_1",
        exerciseCanonicalName = "Bench Press", exerciseVersionId = "v1",
        sequenceIndex = 1, isCompleted = false, plannedAnchor = anchor, plannedReactive = reactive,
        targetReactiveMin = 4, targetReactiveMax = 8, stationSnapshot = station,
      ),
      ActiveDraftSetItem(
        setId = "set_2", draftExerciseId = "dex_1", exerciseId = "ex_1",
        exerciseCanonicalName = "Bench Press", exerciseVersionId = "v1",
        sequenceIndex = 2, isCompleted = false, plannedAnchor = anchor, plannedReactive = reactive,
        targetReactiveMin = 4, targetReactiveMax = 8, stationSnapshot = station,
      ),
    )
    val extraSets = (1..18).map { idx ->
      ActiveDraftSetItem(
        setId = "set_extra_$idx", draftExerciseId = "dex_2", exerciseId = "ex_2",
        exerciseCanonicalName = "Cable Row", exerciseVersionId = "v2",
        sequenceIndex = idx - 1, isCompleted = false, plannedAnchor = 90.0, plannedReactive = 10,
        targetReactiveMin = 8, targetReactiveMax = 12, stationSnapshot = station,
      )
    }
    val ex1 = ActiveDraftExerciseItem(
      draftExerciseId = "dex_1", exerciseId = "ex_1", exerciseVersionId = "v1",
      canonicalName = "Bench Press", restSecondsEffective = 120,
      stationSnapshot = station, measurementProfile = MeasurementProfile.P01, sets = sets1,
    )
    val ex2 = ActiveDraftExerciseItem(
      draftExerciseId = "dex_2", exerciseId = "ex_2", exerciseVersionId = "v2",
      canonicalName = "Cable Row", restSecondsEffective = 90,
      stationSnapshot = station, measurementProfile = MeasurementProfile.P01, sets = extraSets,
    )
    return ActiveDraftState(
      draftId = "draft_wave", state = DraftState.DRAFT, originType = OriginType.TEMPLATE,
      originLocalDate = LocalDate.of(2026, 3, 1), effortSlider = 3,
      isEffortLocked = isEffortLocked, completedSetRowsCount = 0, totalSetRowsCount = sets1.size + extraSets.size,
      totalCompletedExercises = 0, totalCompletedReps = 0,
      sections = listOf(
        ActiveDraftSectionItem("sec_1", 0, false, listOf(ex1), emptyList(), sets1),
        ActiveDraftSectionItem("sec_2", 1, false, listOf(ex2), emptyList(), extraSets),
      ),
    )
  }

  @Test
  fun preLockTooltipOnView5HidesGoToEffortWhenVisibleAndShowsItWhenScrolledPastEffortStrip() {
    val state = ActiveWorkoutUiMapper.map(
      draft = buildMultiExerciseDraft(isEffortLocked = false),
      timer = TimerSnapshot(),
      unitSystem = UnitSystem.IMPERIAL,
      flags = CanvasInteractionFlags(),
    )
    composeRule.setContent { ActiveWorkoutContent(state = state, onEvent = {}) }

    // With draft_effort_strip visible, tapping disabled complete box shows tooltip WITHOUT Go to session effort
    composeRule.onNodeWithTag("workout_set_set_w_complete_box").performTouchInput { click() }
    composeRule.onNodeWithTag("workout_prelock_effort_tooltip").assertIsDisplayed()
    composeRule.onNodeWithTag("workout_prelock_effort_go_to_effort").assertDoesNotExist()
    composeRule.onNodeWithTag("workout_prelock_effort_dismiss").performClick()

    // Scroll far down past draft_effort_strip -> tapping disabled box shows Go to session effort
    composeRule.scrollWorkoutNodeAboveFooter("workout_set_set_extra_18", "workout_set_set_extra_18_complete_box")
    composeRule.onNodeWithTag("workout_set_set_extra_18_complete_box").performTouchInput { click() }
    composeRule.onNodeWithTag("workout_prelock_effort_tooltip").assertIsDisplayed()
    composeRule.onNodeWithTag("workout_prelock_effort_go_to_effort").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_draft_effort_strip").assertIsDisplayed()
  }

  @Test
  fun preLockTooltipOnView7AndView8TriggersGoToSessionEffort() {
    val draft = buildMultiExerciseDraft(isEffortLocked = false)
    val ex = (draft.sections.first().exercises.first())
    val set = ex.sets[1]
    val modalState = SetEntryUiMapper.buildMetricEditor(
      set = set, exercise = ex, isCustomAchievedCompletion = false,
      initialField = MetricTargetField.REACTIVE, isEffortLocked = false,
    )
    var showScrim by mutableStateOf(false)
    var view7GoToEffortCount = 0
    var view7Dismissed = false
    var view8GoToEffortCount = 0
    val scrimContent = ExerciseScrimContent(
      draftExerciseId = ex.draftExerciseId, exerciseId = ex.exerciseId, title = ex.canonicalName,
      customSectionTitle = null, draftRestSeconds = 90, restLabel = "01:30",
      stationLabel = "Barbell", stationSnapshot = ex.stationSnapshot, setupNotesInput = "",
      isCutShort = false, isBodyweightRelative = false, missingBodyweight = false, bwEffLabel = null,
      exerciseItem = ex, unitSystem = UnitSystem.IMPERIAL, isEffortLocked = false,
      todayDraftSets = ex.sets, todaySets = emptyList(), quickAddPills = emptyList(),
      showTier0Notice = false, availablePinnedTuples = emptyList(), selectedPinnedTupleKey = "",
      projectionCurve = emptyList(), todayScatterPoints = emptyList(), multiDayHistory = emptyList(),
      prTable = emptyList(), est1RmTrend = emptyList(), volumeTrend = emptyList(),
      calibrationCard = ScrimCalibrationUi("1.0", "—", "0.2", "—", "Tier 1", 2, "±10%"),
      versionHistory = emptyList(),
    )

    composeRule.setContent {
      if (!showScrim) {
        SetMetricEditorModal(
          state = modalState,
          onEvent = { if (it == SetEntryUiEvent.Dismiss) view7Dismissed = true },
          onGoToSessionEffort = { view7GoToEffortCount++ },
        )
      } else {
        ExerciseScrimScreenContent(
          state = ExerciseScrimUiState(UiLoadState.Success(scrimContent)),
          onEvent = {},
          onGoToSessionEffort = { view8GoToEffortCount++ },
        )
      }
    }

    composeRule.onNodeWithTag("entry_metric_hold_to_log").performTouchInput { click() }
    composeRule.onNodeWithTag("entry_prelock_effort_tooltip").assertIsDisplayed()
    composeRule.onNodeWithTag("entry_prelock_effort_go_to_effort").performClick()
    assertTrue(view7Dismissed)
    assertTrue(view7GoToEffortCount == 1)

    showScrim = true
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("scrim_set_set_1_complete_box").performScrollTo().performTouchInput { click() }
    composeRule.onNodeWithTag("scrim_prelock_effort_tooltip").assertIsDisplayed()
    composeRule.onNodeWithTag("scrim_prelock_effort_go_to_effort").performClick()
    assertTrue(view8GoToEffortCount == 1)
  }

  @Test
  fun waveSyncedEffortLockRevealsRowsTopToBottomInsteadOfAllAtOnce() {
    composeRule.mainClock.autoAdvance = false
    var uiState by mutableStateOf(
      ActiveWorkoutUiMapper.map(
        draft = buildMultiExerciseDraft(isEffortLocked = false, anchor = 100.0, reactive = 6),
        timer = TimerSnapshot(),
        unitSystem = UnitSystem.IMPERIAL,
        flags = CanvasInteractionFlags(effortCascadeToken = 0),
      ),
    )

    composeRule.setContent { ActiveWorkoutContent(state = uiState, onEvent = {}) }
    composeRule.mainClock.advanceTimeBy(150L)
    composeRule.waitForIdle()

    // Pre-lock: set_1 & set_2 show 4-8 and disabled "—"
    composeRule.onNodeWithTag("workout_set_set_1_reactive_metric").assertTextContains("4–8")
    composeRule.onNodeWithTag("workout_set_set_1_complete_box").assertTextContains("—")
    composeRule.onNodeWithTag("workout_set_set_2_complete_box").assertTextContains("—")

    // Lock effort -> set_w reveals immediately on slot 0 while set_1 & set_2 stay frozen pre-lock
    uiState = ActiveWorkoutUiMapper.map(
      draft = buildMultiExerciseDraft(isEffortLocked = true, anchor = 115.0, reactive = 7),
      timer = TimerSnapshot(),
      unitSystem = UnitSystem.IMPERIAL,
      flags = CanvasInteractionFlags(effortCascadeToken = 1),
    )
    composeRule.mainClock.advanceTimeBy(64L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_set_set_w_complete_box").assertTextContains("8")
    composeRule.onNodeWithTag("workout_set_set_1_reactive_metric").assertTextContains("4–8")
    composeRule.onNodeWithTag("workout_set_set_1_complete_box").assertTextContains("—")
    composeRule.onNodeWithTag("workout_set_set_2_complete_box").assertTextContains("—")

    // After 105ms stagger, set_1 reveals 115 x 7 & "7" while set_2 still holds "—"
    composeRule.mainClock.advanceTimeBy(105L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_set_set_1_reactive_metric").assertTextContains("7")
    composeRule.onNodeWithTag("workout_set_set_1_complete_box").assertTextContains("7")
    composeRule.onNodeWithTag("workout_set_set_2_complete_box").assertTextContains("—")

    // After next 105ms stagger, set_2 reveals "7"
    composeRule.mainClock.advanceTimeBy(120L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_set_set_2_reactive_metric").assertTextContains("7")
    composeRule.onNodeWithTag("workout_set_set_2_complete_box").assertTextContains("7")
  }
}
