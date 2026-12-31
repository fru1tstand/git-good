package me.fru1t.gitgood.feature.debrief.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import kotlin.math.pow
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.CurveAxisTick
import me.fru1t.gitgood.core.ui.components.CurvePlotPoint
import me.fru1t.gitgood.core.ui.components.CurveScatterPoint
import me.fru1t.gitgood.core.ui.components.CurveScatterStyle
import me.fru1t.gitgood.core.ui.components.PredictionCurveChartData
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.DebriefTestFixtures.uiFinalizedContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiState
import me.fru1t.gitgood.feature.debrief.contract.ExercisePredictionCurveUi
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DebriefFinalizedScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun finalizedPhase_rendersZeroRepReceiptAndLootChestAndCalibrationDrawer() {
    val events = mutableListOf<DebriefUiEvent>()
    var state by mutableStateOf(
      DebriefUiState(
        loadState = UiLoadState.Success(
          uiFinalizedContent(
            launchMode = DebriefLaunchMode.LIVE,
            lootboxOpened = false,
            isSoleZeroRep = true,
            totalSegments = 2,
          ),
        ),
      ),
    )

    composeRule.setContent {
      DebriefScreen(state = state, onEvent = { events.add(it) })
    }

    // Wait for intro choreography to unfold the Loot Chest portal hatch, then verify zero pre-open chrome
    composeRule.mainClock.advanceTimeBy(2_500L)
    composeRule.onNodeWithTag("debrief_loot_skip_button").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_loot_pending_label").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_loot_total_xp").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_loot_reveal_button")
      .performScrollTo()
      .performSemanticsAction(SemanticsActions.OnClick)
    composeRule.onNodeWithTag("debrief_loot_reveal_button")
      .performSemanticsAction(SemanticsActions.OnLongClick)
    assertTrue(events.count { it == DebriefUiEvent.RevealLootChest } == 2)

    composeRule.onNodeWithTag("debrief_appended_segment_badge").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_segment_switcher").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_zero_rep_receipt").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("debrief_amend_commit_button").assertDoesNotExist()

    composeRule.onNodeWithTag("debrief_view_calibration_diff_button").performScrollTo().performClick()
    assertTrue(events.contains(DebriefUiEvent.OpenCalibrationDiffDrawer))

    state = DebriefUiState(
      loadState = UiLoadState.Success(
        uiFinalizedContent(
          launchMode = DebriefLaunchMode.LIVE,
          lootboxOpened = true,
          isSoleZeroRep = false,
          totalSegments = 2,
          drawerOpen = true,
        ),
      ),
    )
    composeRule.onNodeWithTag("debrief_calibration_diff_drawer").assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_calib_exercise_ex_press_1").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_calib_clamp_ex_press_1").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_calib_sem_ex_press_1_CHEST").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("se,Chest", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onAllNodes(hasText("k_e", substring = true) or hasText("s_{", substring = true)).assertCountEquals(0)
    composeRule.onNodeWithTag("debrief_calib_reanchor_section").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("scrim_dismiss").performClick()
    composeRule.runOnIdle {
      assertTrue(events.contains(DebriefUiEvent.CloseCalibrationDiffDrawer))
    }

    state = DebriefUiState(
      loadState = UiLoadState.Success(
        uiFinalizedContent(
          launchMode = DebriefLaunchMode.LIVE,
          lootboxOpened = true,
          isSoleZeroRep = false,
          totalSegments = 2,
          drawerOpen = false,
        ),
      ),
    )
    composeRule.onNodeWithTag("debrief_loot_items_container").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_loot_bucket_a").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_loot_bucket_b").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_loot_level_ups").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_amend_commit_button").assertDoesNotExist()
  }

  @Test
  fun finalizedPhase_rendersBodyNonagonSkillBadgesLootBarsPredictionCurveAndStaminaCard() {
    val events = mutableListOf<DebriefUiEvent>()
    var state by mutableStateOf(
      DebriefUiState(
        loadState = UiLoadState.Success(
          uiFinalizedContent(
            launchMode = DebriefLaunchMode.LIVE,
            lootboxOpened = false,
            isSoleZeroRep = false,
            totalSegments = 1,
          ),
        ),
      ),
    )

    composeRule.setContent {
      DebriefScreen(state = state, onEvent = { events.add(it) })
    }
    composeRule.onNodeWithTag("debrief_intro_skip_button").performClick()

    // Body section: NonagonRadar + FloatingGeometricBackdrop + SkillBadge + Capacity High + Sub-region summary
    composeRule.onNodeWithTag("debrief_body_section").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("floating_geometric_backdrop").assertExists()
    composeRule.onNodeWithTag("debrief_nonagon_radar").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_capacity_high_badge_CHEST").performScrollTo().assertIsDisplayed()
    val capPillBounds = composeRule.onNodeWithTag("debrief_capacity_high_badge_CHEST").fetchSemanticsNode().boundsInRoot
    val maxCompactCapPillPx = with(composeRule.density) { 47.dp.toPx() }
    assertTrue(
      "Expected Capacity High pill height (${capPillBounds.height}) < M3 48dp minimum ($maxCompactCapPillPx)",
      capPillBounds.height < maxCompactCapPillPx,
    )
    composeRule.onNodeWithTag("debrief_skill_badge_chest").performScrollTo().performClick()
    assertTrue(events.contains(DebriefUiEvent.TapMuscleRow(MajorMuscleGroup.CHEST)))
    composeRule.onNodeWithTag("debrief_body_subregion_summary").assertDoesNotExist()

    // Unopened portal has zero pre-open chrome; HoldFillButton semantics long-press reveals XP Loot Chest
    composeRule.onNodeWithTag("debrief_loot_skip_button").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_loot_pending_label").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_loot_total_xp").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_loot_reveal_button")
      .performScrollTo()
      .performSemanticsAction(SemanticsActions.OnLongClick)
    assertTrue(events.contains(DebriefUiEvent.RevealLootChest))

    // Opened state shows itemized rewards + bold Season/muted Lifetime XP bars without repeated +XP text
    state = DebriefUiState(
      loadState = UiLoadState.Success(
        uiFinalizedContent(
          launchMode = DebriefLaunchMode.LIVE,
          lootboxOpened = true,
          isSoleZeroRep = false,
          totalSegments = 1,
        ),
      ),
    )
    composeRule.onNodeWithTag("debrief_loot_xp_bars").performScrollTo().assertIsDisplayed()
    composeRule.onNode(
      hasTestTag("debrief_loot_xp_bars") and hasAnyDescendant(hasText("Season: S2026Q4")),
    ).assertExists()
    composeRule.onNode(
      hasTestTag("debrief_loot_xp_bars") and hasAnyDescendant(hasText("+", substring = true)),
    ).assertDoesNotExist()

    // Prediction Engine card + curve canvas
    composeRule.onNodeWithTag("debrief_prediction_engine_card").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_exercise_diff_row_ex_press_1").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_prediction_curve_ex_press_1", useUnmergedTree = true).assertIsDisplayed()

    // Muscle Stamina Used card + % readouts + inline sub-region bar; no duplicate diff/footer sections
    composeRule.onNodeWithTag("debrief_muscle_stamina_card").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_cycle_badge").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_muscle_load_row_CHEST").performScrollTo().assertIsDisplayed()
    composeRule.onNode(
      hasTestTag("debrief_muscle_load_row_CHEST") and hasAnyDescendant(hasText("%", substring = true)),
      useUnmergedTree = true,
    ).assertExists()
    composeRule.onNodeWithTag("debrief_stamina_subregion_MID_CHEST", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_subregion_shift_section").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_muscle_diff_row_CHEST").assertDoesNotExist()

    // Primary Done CTA
    composeRule.onNodeWithText("Done · Return to Today Hub").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_done_button").performScrollTo().performClick()
    assertTrue(events.contains(DebriefUiEvent.DoneClicked))
  }

  @Test
  @Config(qualifiers = "w344dp-h760dp")
  fun finalizedPhase_predictionCurveRendersAtLeast120DpWithMathTableAt344dp() {
    val curve = ExercisePredictionCurveUi(
      chartData = PredictionCurveChartData(
        xMin = 1f,
        xMax = 30f,
        xUnitLabel = "reps",
        yUnitLabel = "lb",
        xTicks = listOf(1, 5, 10, 15, 20, 30).map { CurveAxisTick(it.toFloat(), it.toString()) },
        updatedCurve = (1..30).map { r -> CurvePlotPoint(r.toFloat(), (245.0 * r.toDouble().pow(-0.18)).toFloat()) },
        priorCurve = (1..30).map { r -> CurvePlotPoint(r.toFloat(), (238.0 * r.toDouble().pow(-0.185)).toFloat()) },
        scatterPoints = listOf(CurveScatterPoint(8f, 185f, CurveScatterStyle.TODAY_HIGHLIGHT)),
      ),
      hasPriorBaseline = true,
      isPowerLaw = true,
    )
    val base = uiFinalizedContent(launchMode = DebriefLaunchMode.LIVE, lootboxOpened = true)
    val richContent = base.copy(
      workoutDiff = base.workoutDiff!!.copy(
        exerciseDiffs = base.workoutDiff!!.exerciseDiffs.map { it.copy(predictionCurve = curve) },
      ),
      calibrationDiffItems = base.calibrationDiffItems.map {
        it.copy(
          previousA1eLabel = "238 lb",
          newA1eLabel = "245 lb",
          a1eDeltaLabel = "+2.9%",
          primarySemBeforeLabel = "1.000",
          primarySemAfterLabel = "1.050",
          primarySemMuscleLabel = "Chest",
          showSemRow = true,
        )
      },
    )

    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(344.dp)) {
          DebriefScreen(state = DebriefUiState(loadState = UiLoadState.Success(richContent)), onEvent = {})
        }
      }
    }

    val curveNode = composeRule.onNodeWithTag("debrief_prediction_curve_ex_press_1", useUnmergedTree = true)
    curveNode.performScrollTo().assertIsDisplayed()
    val curveBounds = curveNode.fetchSemanticsNode().boundsInRoot
    val minCurveHeightPx = with(composeRule.density) { 120.dp.toPx() }
    val maxWidthPx = with(composeRule.density) { 344.dp.toPx() }
    assertTrue("Expected curve height >= 120dp", curveBounds.height >= minCurveHeightPx)
    assertTrue("Expected curve width <= 344dp", curveBounds.right <= maxWidthPx + 0.5f)

    composeRule.onNodeWithTag("debrief_prediction_calib_row_ex_press_1").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("A1 (Est. 1RM)", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("ke (Slope)", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("se,Chest", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onAllNodes(hasText("A_1", substring = true) or hasText("k_e", substring = true)).assertCountEquals(0)
  }
}
