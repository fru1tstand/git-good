package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.workout.footer.ActiveSessionFooterDrawer
import me.fru1t.gitgood.feature.workout.footer.FooterUiState
import me.fru1t.gitgood.feature.workout.footer.PinnedWorkoutFooterBar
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

  private val sampleExercise = ActiveDraftExerciseItem(
    draftExerciseId = "dex_1",
    exerciseId = "ex_1",
    exerciseVersionId = "ex_1_v1",
    canonicalName = "Bench Press",
    restSecondsEffective = 120,
    stationSnapshot = StationSnapshot(),
    measurementProfile = MeasurementProfile.P01,
    sets = emptyList(),
  )

  private fun buildSet(
    id: String,
    index: Int,
    completed: Boolean,
    isPr: Boolean,
    prTypes: Set<PrType> = if (isPr) setOf(PrType.ANCHOR_AT_REACTIVE) else emptySet(),
  ): ActiveDraftSetItem = ActiveDraftSetItem(
    setId = id,
    draftExerciseId = "dex_1",
    exerciseId = "ex_1",
    exerciseCanonicalName = "Bench Press",
    exerciseVersionId = "ex_1_v1",
    sequenceIndex = index,
    isCompleted = completed,
    completedAtUtc = if (completed) (index + 1) * 1_000L else null,
    plannedAnchor = 135.0,
    plannedReactive = 6,
    actualAnchor = if (completed) 135.0 else null,
    actualReactive = if (completed) 6 else null,
    stationSnapshot = StationSnapshot(),
    prTypes = prTypes,
    isPrFlagged = prTypes.isNotEmpty() || isPr,
  )

  private fun buildUiState(sets: List<ActiveDraftSetItem>): ActiveWorkoutUiState {
    val completed = sets.filter { it.isCompleted }
    val planned = sets.filterNot { it.isCompleted }
    val ex = sampleExercise.copy(sets = sets)
    val draft = ActiveDraftState(
      draftId = "draft_polish",
      state = if (completed.isNotEmpty()) DraftState.ACTIVE else DraftState.DRAFT,
      originType = OriginType.TEMPLATE,
      originLocalDate = LocalDate.of(2026, 2, 10),
      copiedFromTemplateName = "Push Day",
      effortSlider = 6,
      completedSetRowsCount = completed.size,
      totalSetRowsCount = sets.size,
      totalCompletedExercises = 0,
      totalCompletedReps = completed.size * 6,
      sections = listOf(
        ActiveDraftSectionItem(
          sectionId = "sec_1",
          sortOrder = 0,
          isSupersetGroup = false,
          exercises = listOf(ex),
          completedSets = completed,
          plannedSets = planned,
        ),
      ),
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
}
