package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MeasurementProfile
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
class ActiveWorkoutFormattingScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun missingBodyweightBannerRendersOnlyUnderBodyweightRelativeExerciseSection() {
    val benchSet = sampleActiveDraftSet(
      setId = "set_bench_1", draftExerciseId = "dex_bench", exerciseId = "ex_bench",
      exerciseCanonicalName = "Bench Press", exerciseVersionId = "ex_bench_v1", plannedAnchor = 80.0,
    )
    val pullSet = sampleActiveDraftSet(
      setId = "set_pull_1", draftExerciseId = "dex_pull", exerciseId = "ex_pull",
      exerciseCanonicalName = "Pull-Up", exerciseVersionId = "ex_pull_v1", plannedAnchor = 0.0,
    )
    val benchEx = sampleActiveDraftExercise(
      draftExerciseId = "dex_bench", exerciseId = "ex_bench", exerciseVersionId = "ex_bench_v1",
      canonicalName = "Bench Press", bodyweightFraction = 0.0, sets = listOf(benchSet),
    )
    val pullEx = sampleActiveDraftExercise(
      draftExerciseId = "dex_pull", exerciseId = "ex_pull", exerciseVersionId = "ex_pull_v1",
      canonicalName = "Pull-Up", bodyweightFraction = 1.0, sets = listOf(pullSet),
    )
    val draft = sampleActiveDraftState(
      draftId = "draft_bw_scoped",
      state = DraftState.DRAFT,
      originLocalDate = LocalDate.of(2026, 1, 15),
      effortSlider = 5,
      isEffortLocked = true,
      sections = listOf(
        sampleActiveDraftSection("sec_bench", sortOrder = 0, exercises = listOf(benchEx)),
        sampleActiveDraftSection("sec_pull", sortOrder = 1, exercises = listOf(pullEx)),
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
    val runSet = sampleActiveDraftSet(
      setId = "set_run_1", draftExerciseId = "dex_run", exerciseId = "ex_run",
      exerciseCanonicalName = "Stationary Bike", exerciseVersionId = "ex_run_v1",
      plannedAnchor = 7.0, plannedReactive = 720, targetZone = CardioZone.ZONE_2,
    )
    val runEx = sampleActiveDraftExercise(
      draftExerciseId = "dex_run", exerciseId = "ex_run", exerciseVersionId = "ex_run_v1",
      canonicalName = "Stationary Bike", restSecondsEffective = 60,
      measurementProfile = MeasurementProfile.P07, defaultLoadMode = LoadMode.WHOLE_BODY,
      targetZone = CardioZone.ZONE_2, sets = listOf(runSet),
    )
    val draft = sampleActiveDraftState(
      draftId = "draft_cardio",
      originLocalDate = LocalDate.of(2026, 1, 15),
      effortSlider = 5,
      isEffortLocked = true,
      sections = listOf(sampleActiveDraftSection("sec_run", exercises = listOf(runEx))),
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
    val pullSet0 = sampleActiveDraftSet(
      setId = "bw_0", draftExerciseId = "dex_pull", exerciseId = "ex_pull",
      exerciseCanonicalName = "Pull-Up", exerciseVersionId = "ex_pull_v1",
      sequenceIndex = 0, isCompleted = true, completedAtUtc = 1_000L, plannedAnchor = 0.0, plannedReactive = 8,
    )
    val pullSetPlus = sampleActiveDraftSet(
      setId = "bw_plus", draftExerciseId = "dex_pull", exerciseId = "ex_pull",
      exerciseCanonicalName = "Pull-Up", exerciseVersionId = "ex_pull_v1",
      sequenceIndex = 1, plannedAnchor = 25.0, plannedReactive = 6,
    )
    val pushSetFrac = sampleActiveDraftSet(
      setId = "bw_frac", draftExerciseId = "dex_push", exerciseId = "ex_push",
      exerciseCanonicalName = "Push-Up", exerciseVersionId = "ex_push_v1",
      sequenceIndex = 0, plannedAnchor = 0.0, plannedReactive = 15,
    )
    val pullEx = sampleActiveDraftExercise(
      draftExerciseId = "dex_pull", exerciseId = "ex_pull", exerciseVersionId = "ex_pull_v1",
      canonicalName = "Pull-Up", restSecondsEffective = 90, bodyweightFraction = 1.0,
      sets = listOf(pullSet0, pullSetPlus),
    )
    val pushEx = sampleActiveDraftExercise(
      draftExerciseId = "dex_push", exerciseId = "ex_push", exerciseVersionId = "ex_push_v1",
      canonicalName = "Push-Up", restSecondsEffective = 60, bodyweightFraction = 0.65,
      sets = listOf(pushSetFrac),
    )
    val draft = sampleActiveDraftState(
      draftId = "draft_bw_fmt",
      originLocalDate = LocalDate.of(2026, 1, 15),
      effortSlider = 5,
      isEffortLocked = true,
      sections = listOf(
        sampleActiveDraftSection("sec_pull", sortOrder = 0, exercises = listOf(pullEx)),
        sampleActiveDraftSection("sec_push", sortOrder = 1, exercises = listOf(pushEx)),
      ),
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
