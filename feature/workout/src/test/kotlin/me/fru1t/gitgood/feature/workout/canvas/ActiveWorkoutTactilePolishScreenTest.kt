package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.workout.footer.ActiveSessionFooterDrawer
import me.fru1t.gitgood.feature.workout.footer.FooterUiState
import me.fru1t.gitgood.feature.workout.footer.PinnedWorkoutFooterBar
import me.fru1t.gitgood.feature.workout.sampleActiveDraftExercise
import me.fru1t.gitgood.feature.workout.sampleActiveDraftSection
import me.fru1t.gitgood.feature.workout.sampleActiveDraftSet
import me.fru1t.gitgood.feature.workout.sampleActiveDraftState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ActiveWorkoutTactilePolishScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val sampleExercise = sampleActiveDraftExercise()

  private fun buildSet(
    id: String,
    index: Int,
    completed: Boolean,
    isPr: Boolean,
    prTypes: Set<PrType> = if (isPr) setOf(PrType.ANCHOR_AT_REACTIVE) else emptySet(),
  ): ActiveDraftSetItem = sampleActiveDraftSet(
    setId = id,
    sequenceIndex = index,
    isCompleted = completed,
    completedAtUtc = if (completed) (index + 1) * 1_000L else null,
    plannedAnchor = 135.0,
    plannedReactive = 6,
    prTypes = prTypes,
    isPrFlagged = prTypes.isNotEmpty() || isPr,
  )

  private fun buildUiState(sets: List<ActiveDraftSetItem>): ActiveWorkoutUiState {
    val completed = sets.filter { it.isCompleted }
    val draft = sampleActiveDraftState(
      draftId = "draft_polish",
      state = if (completed.isNotEmpty()) DraftState.ACTIVE else DraftState.DRAFT,
      originLocalDate = LocalDate.of(2026, 2, 10),
      copiedFromTemplateName = "Push Day",
      effortSlider = 6,
      sections = listOf(sampleActiveDraftSection(exercises = listOf(sampleExercise.copy(sets = sets)))),
    )
    return ActiveWorkoutUiMapper.map(
      draft = draft,
      timer = TimerSnapshot(elapsedWorkoutMs = 30_000L),
      unitSystem = UnitSystem.IMPERIAL,
      flags = CanvasInteractionFlags(),
    )
  }

  @Test
  fun coldOpenHistoricalPrDoesNotBurstAndLivePrCompletionBurstsThenClears() {
    composeRule.mainClock.autoAdvance = false
    val initialSets = listOf(
      buildSet(id = "set_hist", index = 0, completed = true, isPr = true),
      buildSet(id = "set_live", index = 1, completed = false, isPr = true),
    )
    var uiState by mutableStateOf(buildUiState(initialSets))

    composeRule.setContent {
      GitGoodTheme {
        ActiveWorkoutContent(state = uiState, onEvent = {})
      }
    }
    composeRule.mainClock.advanceTimeBy(300L)
    composeRule.waitForIdle()

    // Historical PR on cold open must NOT trigger burst overlay
    composeRule.onNodeWithTag("workout_set_set_hist_pr_burst", useUnmergedTree = true)
      .assertDoesNotExist()
    composeRule.onNodeWithTag("workout_eyebrow_status_dot", useUnmergedTree = true)
      .assertIsDisplayed()
    composeRule.onNodeWithTag("workout_footer_status_dot", useUnmergedTree = true)
      .assertIsDisplayed()

    // Planned PR set displays diagonal anchor PR corner pill (no "GET READY — PR!") and tilted CURRENT ribbon
    composeRule.onNodeWithTag("workout_set_set_live_anchor_pr", useUnmergedTree = true)
      .assertIsDisplayed()
    composeRule.onNodeWithTag("workout_set_set_live_pr_badge", useUnmergedTree = true)
      .assertDoesNotExist()
    composeRule.onNodeWithTag("workout_set_set_live_current_ribbon", useUnmergedTree = true)
      .assertIsDisplayed()

    // Complete set_live -> PR burst pill appears mid-animation and clears after 1.25s cycle
    uiState = buildUiState(
      listOf(
        buildSet(id = "set_hist", index = 0, completed = true, isPr = true),
        buildSet(id = "set_live", index = 1, completed = true, isPr = true),
      ),
    )
    composeRule.mainClock.advanceTimeBy(350L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_set_set_live_pr_burst", useUnmergedTree = true)
      .assertIsDisplayed()
    composeRule.onNodeWithText("PR!", useUnmergedTree = true)
      .assertIsDisplayed()

    composeRule.mainClock.advanceTimeBy(1_200L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_set_set_live_pr_burst", useUnmergedTree = true)
      .assertDoesNotExist()

    // Uncomplete then re-complete set_live -> PR burst fires again
    uiState = buildUiState(
      listOf(
        buildSet(id = "set_hist", index = 0, completed = true, isPr = true),
        buildSet(id = "set_live", index = 1, completed = false, isPr = true),
      ),
    )
    composeRule.mainClock.advanceTimeBy(100L)
    composeRule.waitForIdle()
    uiState = buildUiState(
      listOf(
        buildSet(id = "set_hist", index = 0, completed = true, isPr = true),
        buildSet(id = "set_live", index = 1, completed = true, isPr = true),
      ),
    )
    composeRule.mainClock.advanceTimeBy(350L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_set_set_live_pr_burst", useUnmergedTree = true)
      .assertIsDisplayed()
    composeRule.mainClock.advanceTimeBy(1_200L)
    composeRule.waitForIdle()
  }

  @Test
  fun standaloneSetRowCompletingPrTriggersBurstThenClearsAndHidesCurrentRibbon() {
    composeRule.mainClock.autoAdvance = false
    var set by mutableStateOf(buildSet(id = "set_solo", index = 0, completed = false, isPr = true))

    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.padding(top = 80.dp, start = 16.dp, end = 16.dp)) {
          ActiveWorkoutSetRow(
            sectionId = "sec_1",
            set = set,
            exercise = sampleExercise,
            isSupersetGroup = false,
            supersetSlotIndex = 0,
            isCurrentSet = true,
            canMoveUp = false,
            canMoveDown = false,
            callbacks = activeWorkoutSetRowCallbacks {},
          )
        }
      }
    }
    composeRule.mainClock.advanceTimeBy(100L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_set_set_solo_current_ribbon", useUnmergedTree = true)
      .assertIsDisplayed()

    set = set.copy(isCompleted = true, actualAnchor = 135.0, actualReactive = 6)
    composeRule.mainClock.advanceTimeBy(350L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_set_set_solo_current_ribbon", useUnmergedTree = true)
      .assertDoesNotExist()
    composeRule.onNodeWithTag("workout_set_set_solo_pr_burst", useUnmergedTree = true)
      .assertIsDisplayed()

    composeRule.mainClock.advanceTimeBy(1_200L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_set_set_solo_pr_burst", useUnmergedTree = true)
      .assertDoesNotExist()
  }

  @Test
  fun footerStatusDotAndDrawerSlideContainerRenderAcrossStates() {
    composeRule.mainClock.autoAdvance = false
    var footerState by mutableStateOf(
      FooterUiState(completedSets = 0, totalSets = 3, isPaused = false, isDrawerOpen = false),
    )

    composeRule.setContent {
      GitGoodTheme {
        PinnedWorkoutFooterBar(state = footerState, onEvent = {})
        if (footerState.isDrawerOpen) {
          ActiveSessionFooterDrawer(state = footerState, onEvent = {})
        }
      }
    }
    composeRule.mainClock.advanceTimeBy(100L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_footer_status_dot", useUnmergedTree = true).assertIsDisplayed()

    footerState = footerState.copy(completedSets = 1, isPaused = false)
    composeRule.mainClock.advanceTimeBy(300L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_footer_status_dot", useUnmergedTree = true).assertIsDisplayed()

    footerState = footerState.copy(isPaused = true, isDrawerOpen = true)
    composeRule.mainClock.advanceTimeBy(350L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_footer_drawer").assertIsDisplayed()
    composeRule.onNodeWithTag("footer_drawer_content").assertIsDisplayed()
  }

  @Test
  fun completingEarlySetsAnimatesSlideUpWithoutCurrentDrift() {
    composeRule.mainClock.autoAdvance = false
    fun multiExState(completedIds: Set<String>): ActiveWorkoutUiState {
      val sections = (0 until 4).map { exIdx ->
        val exSets = (1..3).map { s ->
          val num = exIdx * 3 + s
          buildSet("s$num", s - 1, completed = "s$num" in completedIds, isPr = false)
            .copy(draftExerciseId = "dex_${exIdx + 1}")
        }
        val ex = sampleExercise.copy(
          draftExerciseId = "dex_${exIdx + 1}",
          canonicalName = "Exercise ${exIdx + 1}",
          sets = exSets,
        )
        sampleActiveDraftSection(sectionId = "sec_${exIdx + 1}", sortOrder = exIdx, exercises = listOf(ex))
      }
      val draft = sampleActiveDraftState(
        draftId = "draft_slide_drift",
        state = if (completedIds.isEmpty()) DraftState.DRAFT else DraftState.ACTIVE,
        originLocalDate = LocalDate.of(2026, 2, 10),
        copiedFromTemplateName = "Push Day",
        effortSlider = 3,
        isEffortLocked = false,
        sections = sections,
      )
      return ActiveWorkoutUiMapper.map(draft, TimerSnapshot(elapsedWorkoutMs = 25_000L), UnitSystem.IMPERIAL, CanvasInteractionFlags())
    }

    val completed = linkedSetOf<String>()
    var uiState by mutableStateOf(multiExState(completed))
    composeRule.setContent {
      GitGoodTheme { ActiveWorkoutContent(state = uiState, onEvent = {}) }
    }
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.mainClock.advanceTimeBy(120L)
    composeRule.mainClock.advanceTimeByFrame()

    val anchorTolerancePx = with(composeRule.density) { 32.dp.toPx() }
    val initialSet1Top = composeRule.onNodeWithTag("workout_set_s1", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top

    fun completeAndVerify(setId: String, nextSetId: String, checkMidSlide: Boolean) {
      val preTop = composeRule.onNodeWithTag("workout_set_$setId", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
      completed += setId
      uiState = multiExState(completed.toSet())
      composeRule.mainClock.advanceTimeByFrame()
      composeRule.mainClock.advanceTimeBy(80L)
      composeRule.mainClock.advanceTimeByFrame()
      composeRule.onNodeWithTag("workout_set_$setId", useUnmergedTree = true).assertIsDisplayed()
      val midTop = composeRule.onNodeWithTag("workout_set_$setId", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
      composeRule.mainClock.advanceTimeBy(360L)
      composeRule.mainClock.advanceTimeByFrame()
      val settledNode = composeRule.onAllNodesWithTag("workout_set_$setId", useUnmergedTree = true)
        .fetchSemanticsNodes().firstOrNull()
      if (checkMidSlide) {
        assertTrue(
          "$setId must slide up smoothly at 80ms (mid=$midTop < pre=$preTop)",
          midTop < preTop - 1f,
        )
        if (settledNode != null) {
          assertTrue(
            "$setId must continue upward after 80ms (settled=${settledNode.boundsInRoot.top} < mid=$midTop)",
            midTop > settledNode.boundsInRoot.top + 1f,
          )
        } else {
          assertTrue("$setId settled off top only when crossing multiple headers ($setId)", setId == "s4")
        }
      }
      composeRule.onNodeWithTag("workout_set_${nextSetId}_current_ribbon", useUnmergedTree = true).assertIsDisplayed()
      val nextTop = composeRule.onNodeWithTag("workout_set_$nextSetId", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
      assertTrue(
        "Next current set $nextSetId drifted: top=$nextTop vs initialSet1Top=$initialSet1Top",
        kotlin.math.abs(nextTop - initialSet1Top) <= anchorTolerancePx,
      )
    }

    completeAndVerify("s1", "s2", checkMidSlide = false)
    completeAndVerify("s2", "s3", checkMidSlide = true)
    completeAndVerify("s3", "s4", checkMidSlide = false)
    completeAndVerify("s4", "s5", checkMidSlide = true)
  }
}
