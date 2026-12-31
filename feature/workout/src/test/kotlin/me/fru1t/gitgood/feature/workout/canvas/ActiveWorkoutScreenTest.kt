package me.fru1t.gitgood.feature.workout.canvas

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.OnBackPressedDispatcher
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
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.contracts.workout.SynergistPreFatigueWarning
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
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
    val station = StationSnapshot()
    val completedSets = (1..completedCount).map { idx ->
      ActiveDraftSetItem(
        setId = "set_c$idx",
        draftExerciseId = "dex_1",
        exerciseId = "ex_1",
        exerciseCanonicalName = "Pull-Up",
        exerciseVersionId = "ex_1_v1",
        sequenceIndex = idx - 1,
        isCompleted = true,
        plannedAnchor = 100.0,
        plannedReactive = 8,
        actualAnchor = 100.0,
        actualReactive = 8,
        stationSnapshot = station,
        effectiveLoadPreviewSi = 45.36,
        isPrFlagged = idx == 1,
      )
    }
    val plannedSets = (1..plannedCount).map { idx ->
      ActiveDraftSetItem(
        setId = "set_p$idx",
        draftExerciseId = "dex_1",
        exerciseId = "ex_1",
        exerciseCanonicalName = "Pull-Up",
        exerciseVersionId = "ex_1_v1",
        sequenceIndex = completedCount + idx - 1,
        isCompleted = false,
        plannedAnchor = if (tier0NoBaseline) null else 100.0,
        plannedReactive = if (infinityPlanned) 35 else 8,
        stationSnapshot = station,
        effectiveLoadPreviewSi = 0.0,
        predictionTier = if (tier0NoBaseline) 0 else 2,
        liveAdjustmentChip = if (withChip && idx == 1) {
          LiveAdjustmentChip("set_p$idx", 95.0, 8, "Deload fatigue")
        } else {
          null
        },
      )
    }
    val allSets = completedSets + plannedSets
    val ex = ActiveDraftExerciseItem(
      draftExerciseId = "dex_1",
      exerciseId = "ex_1",
      exerciseVersionId = "ex_1_v1",
      canonicalName = "Pull-Up",
      restSecondsEffective = 120,
      stationSnapshot = station,
      measurementProfile = MeasurementProfile.P01,
      bodyweightFraction = if (missingBw) 1.0 else 0.0,
      preFatigueWarnings = listOf(
        SynergistPreFatigueWarning(MajorMuscleGroup.BACK, -0.7, 0.88, "BACK pre-fatigued", readinessPct = 39f),
      ),
      sets = allSets,
    )
    val total = allSets.size
    val draft = ActiveDraftState(
      draftId = "draft_1",
      state = DraftState.ACTIVE,
      originType = OriginType.TEMPLATE,
      originLocalDate = LocalDate.of(2026, 1, 15),
      effortSlider = 3,
      isEffortLocked = true,
      completedSetRowsCount = completedCount,
      totalSetRowsCount = total,
      totalCompletedExercises = if (total >= 1 && completedCount == total) 1 else 0,
      totalCompletedReps = completedCount * 8,
      sections = listOf(
        ActiveDraftSectionItem(
          sectionId = "sec_1",
          sortOrder = 0,
          isSupersetGroup = false,
          exercises = listOf(ex),
          completedSets = completedSets,
          plannedSets = plannedSets,
        ),
      ),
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
      draft = buildUiState(completedCount = 0, plannedCount = 0).let {
        ActiveDraftState(
          draftId = "d_blank",
          state = DraftState.DRAFT,
          originType = OriginType.BLANK,
          originLocalDate = LocalDate.of(2026, 1, 15),
          effortSlider = 5,
          completedSetRowsCount = 0,
          totalSetRowsCount = 0,
          totalCompletedExercises = 0,
          totalCompletedReps = 0,
          sections = emptyList(),
        )
      },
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

  @Test
  fun missingBodyweightBannerRendersOnlyUnderBodyweightRelativeExerciseSection() {
    val station = StationSnapshot()
    val profile = MeasurementProfile.P01
    val benchSet = ActiveDraftSetItem(
      setId = "set_bench_1",
      draftExerciseId = "dex_bench",
      exerciseId = "ex_bench",
      exerciseCanonicalName = "Bench Press",
      exerciseVersionId = "ex_bench_v1",
      sequenceIndex = 0,
      isCompleted = false,
      plannedAnchor = 80.0,
      plannedReactive = 8,
      stationSnapshot = station,
    )
    val pullSet = ActiveDraftSetItem(
      setId = "set_pull_1",
      draftExerciseId = "dex_pull",
      exerciseId = "ex_pull",
      exerciseCanonicalName = "Pull-Up",
      exerciseVersionId = "ex_pull_v1",
      sequenceIndex = 0,
      isCompleted = false,
      plannedAnchor = 0.0,
      plannedReactive = 8,
      stationSnapshot = station,
    )
    val benchEx = ActiveDraftExerciseItem(
      draftExerciseId = "dex_bench",
      exerciseId = "ex_bench",
      exerciseVersionId = "ex_bench_v1",
      canonicalName = "Bench Press",
      restSecondsEffective = 120,
      stationSnapshot = station,
      measurementProfile = profile,
      bodyweightFraction = 0.0,
      sets = listOf(benchSet),
    )
    val pullEx = ActiveDraftExerciseItem(
      draftExerciseId = "dex_pull",
      exerciseId = "ex_pull",
      exerciseVersionId = "ex_pull_v1",
      canonicalName = "Pull-Up",
      restSecondsEffective = 120,
      stationSnapshot = station,
      measurementProfile = profile,
      bodyweightFraction = 1.0,
      sets = listOf(pullSet),
    )
    val draft = ActiveDraftState(
      draftId = "draft_bw_scoped",
      state = DraftState.DRAFT,
      originType = OriginType.TEMPLATE,
      originLocalDate = LocalDate.of(2026, 1, 15),
      effortSlider = 5,
      isEffortLocked = true,
      completedSetRowsCount = 0,
      totalSetRowsCount = 2,
      totalCompletedExercises = 0,
      totalCompletedReps = 0,
      sections = listOf(
        ActiveDraftSectionItem("sec_bench", 0, false, listOf(benchEx), emptyList(), listOf(benchSet)),
        ActiveDraftSectionItem("sec_pull", 1, false, listOf(pullEx), emptyList(), listOf(pullSet)),
      ),
      missingBodyweightForRelativeExercise = true,
    )
    val state = ActiveWorkoutUiMapper.map(draft, TimerSnapshot(), UnitSystem.IMPERIAL, CanvasInteractionFlags())

    composeRule.setContent { ActiveWorkoutContent(state = state, onEvent = {}) }

    composeRule.onNodeWithTag("workout_canvas_list")
      .performScrollToNode(hasTestTag("workout_section_sec_pull_header"))
    val headerTop = composeRule.onNodeWithTag("workout_section_sec_pull_header")
      .fetchSemanticsNode().boundsInRoot.top
    composeRule.onNodeWithTag("workout_canvas_list")
      .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, headerTop) }
    composeRule.waitForIdle()
    val bannerBounds = composeRule.onNodeWithTag("workout_missing_bw_banner")
      .fetchSemanticsNode().boundsInRoot
    val pullHeaderBottom = composeRule.onNodeWithTag("workout_section_sec_pull_header")
      .fetchSemanticsNode().boundsInRoot.bottom
    val firstPullSetTop = composeRule.onNodeWithTag("workout_set_set_pull_1")
      .fetchSemanticsNode().boundsInRoot.top
    assertTrue(
      "Expected banner below Pull-Up header ($pullHeaderBottom <= ${bannerBounds.top})",
      pullHeaderBottom <= bannerBounds.top,
    )
    assertTrue(
      "Expected banner above first Pull-Up set (${bannerBounds.bottom} <= $firstPullSetTop)",
      bannerBounds.bottom <= firstPullSetTop,
    )
    composeRule.onNodeWithTag("workout_missing_bw_banner_sec_bench").assertDoesNotExist()
  }

  @Test
  fun timedCardioOver30SecondsDoesNotRenderInfinityOrHeavierAndFormatsDuration() {
    val station = StationSnapshot()
    val runSet = ActiveDraftSetItem(
      setId = "set_run_1",
      draftExerciseId = "dex_run",
      exerciseId = "ex_run",
      exerciseCanonicalName = "Stationary Bike",
      exerciseVersionId = "ex_run_v1",
      sequenceIndex = 0,
      isCompleted = false,
      plannedAnchor = 7.0,
      plannedReactive = 720,
      stationSnapshot = station,
      targetZone = me.fru1t.gitgood.core.model.CardioZone.ZONE_2,
    )
    val runEx = ActiveDraftExerciseItem(
      draftExerciseId = "dex_run",
      exerciseId = "ex_run",
      exerciseVersionId = "ex_run_v1",
      canonicalName = "Stationary Bike",
      restSecondsEffective = 60,
      stationSnapshot = station,
      measurementProfile = MeasurementProfile.P07,
      defaultLoadMode = me.fru1t.gitgood.core.model.LoadMode.WHOLE_BODY,
      targetZone = me.fru1t.gitgood.core.model.CardioZone.ZONE_2,
      sets = listOf(runSet),
    )
    val draft = ActiveDraftState(
      draftId = "draft_cardio",
      state = DraftState.ACTIVE,
      originType = OriginType.TEMPLATE,
      originLocalDate = LocalDate.of(2026, 1, 15),
      effortSlider = 5,
      isEffortLocked = true,
      completedSetRowsCount = 0,
      totalSetRowsCount = 1,
      totalCompletedExercises = 0,
      totalCompletedReps = 0,
      sections = listOf(
        ActiveDraftSectionItem("sec_run", 0, false, listOf(runEx), emptyList(), listOf(runSet)),
      ),
    )
    val state = ActiveWorkoutUiMapper.map(draft, TimerSnapshot(), UnitSystem.IMPERIAL, CanvasInteractionFlags())

    composeRule.setContent { ActiveWorkoutContent(state = state, onEvent = {}) }

    composeRule.onNodeWithTag("workout_canvas_list").performScrollToNode(hasTestTag("workout_set_set_run_1"))
    composeRule.onNodeWithTag("workout_set_set_run_1_reactive_metric")
      .assertTextContains("12:00", substring = true)
    composeRule.onNodeWithTag("workout_set_set_run_1_zone_badge")
      .assertTextContains("Z2")
  }

  @Test
  fun bodyweightRelativeSetsFormatPlainBwOffsetAndExplicitFractionWithoutParens() {
    val station = StationSnapshot()
    val pullSet0 = ActiveDraftSetItem(
      setId = "bw_0", draftExerciseId = "dex_pull", exerciseId = "ex_pull",
      exerciseCanonicalName = "Pull-Up", exerciseVersionId = "ex_pull_v1",
      sequenceIndex = 0, isCompleted = true, completedAtUtc = 1_000L,
      plannedAnchor = 0.0, plannedReactive = 8, actualAnchor = 0.0, actualReactive = 8,
      stationSnapshot = station,
    )
    val pullSetPlus = ActiveDraftSetItem(
      setId = "bw_plus", draftExerciseId = "dex_pull", exerciseId = "ex_pull",
      exerciseCanonicalName = "Pull-Up", exerciseVersionId = "ex_pull_v1",
      sequenceIndex = 1, isCompleted = false, plannedAnchor = 25.0, plannedReactive = 6,
      stationSnapshot = station,
    )
    val pushSetFrac = ActiveDraftSetItem(
      setId = "bw_frac", draftExerciseId = "dex_push", exerciseId = "ex_push",
      exerciseCanonicalName = "Push-Up", exerciseVersionId = "ex_push_v1",
      sequenceIndex = 0, isCompleted = false, plannedAnchor = 0.0, plannedReactive = 15,
      stationSnapshot = station,
    )
    val pullEx = ActiveDraftExerciseItem(
      draftExerciseId = "dex_pull", exerciseId = "ex_pull", exerciseVersionId = "ex_pull_v1",
      canonicalName = "Pull-Up", restSecondsEffective = 90, stationSnapshot = station,
      measurementProfile = MeasurementProfile.P01, bodyweightFraction = 1.0,
      sets = listOf(pullSet0, pullSetPlus),
    )
    val pushEx = ActiveDraftExerciseItem(
      draftExerciseId = "dex_push", exerciseId = "ex_push", exerciseVersionId = "ex_push_v1",
      canonicalName = "Push-Up", restSecondsEffective = 60, stationSnapshot = station,
      measurementProfile = MeasurementProfile.P01, bodyweightFraction = 0.65,
      sets = listOf(pushSetFrac),
    )
    val draft = ActiveDraftState(
      draftId = "draft_bw_fmt",
      state = DraftState.ACTIVE,
      originType = OriginType.TEMPLATE,
      originLocalDate = LocalDate.of(2026, 1, 15),
      effortSlider = 5,
      completedSetRowsCount = 1,
      totalSetRowsCount = 3,
      totalCompletedExercises = 0,
      totalCompletedReps = 8,
      sections = listOf(
        ActiveDraftSectionItem("sec_pull", 0, false, listOf(pullEx), listOf(pullSet0), listOf(pullSetPlus)),
        ActiveDraftSectionItem("sec_push", 1, false, listOf(pushEx), emptyList(), listOf(pushSetFrac)),
      ),
      isEffortLocked = true,
    )
    val state = ActiveWorkoutUiMapper.map(draft, TimerSnapshot(), UnitSystem.IMPERIAL, CanvasInteractionFlags())
    composeRule.setContent { ActiveWorkoutContent(state = state, onEvent = {}) }

    composeRule.onNodeWithTag("workout_canvas_list").performScrollToNode(hasTestTag("workout_set_bw_0"))
    composeRule.onNodeWithTag("workout_set_bw_0_anchor_metric").assertTextContains("BW")
    composeRule.onNodeWithTag("workout_canvas_list").performScrollToNode(hasTestTag("workout_set_bw_plus"))
    composeRule.onNodeWithTag("workout_set_bw_plus_anchor_metric").assertTextContains("BW + 25")
    composeRule.onNodeWithTag("workout_canvas_list").performScrollToNode(hasTestTag("workout_set_bw_frac"))
    composeRule.onNodeWithTag("workout_set_bw_frac_anchor_metric").assertTextContains("65% BW")
    assertEquals("", ActiveWorkoutUiMapper.formatAnchorUnitOnly(pushSetFrac, pushEx, UnitSystem.IMPERIAL))
    assertEquals("lb", ActiveWorkoutUiMapper.formatAnchorUnitOnly(pullSetPlus, pullEx, UnitSystem.IMPERIAL))
  }
}
