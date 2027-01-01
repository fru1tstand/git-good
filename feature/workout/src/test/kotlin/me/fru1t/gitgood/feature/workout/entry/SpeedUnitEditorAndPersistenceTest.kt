package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.feature.workout.sampleActiveDraftExercise
import me.fru1t.gitgood.feature.workout.sampleActiveDraftSet
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpeedUnitEditorAndPersistenceTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun metricEditorSupportsFourSpeedUnitsLiveConversionSteppersAndEmitsSelectedUnit() {
    val station = StationSnapshot(incrementStep = 1.0)
    val speedMps8MinMi = SpeedDisplayUnit.MIN_PER_MILE.toSpeedMps(480.0) // 8:00 /mi = 7.5 mph
    val set = sampleActiveDraftSet(
      setId = "set_run",
      draftExerciseId = "dex_run",
      exerciseId = "ex_run",
      exerciseCanonicalName = "Treadmill Run",
      exerciseVersionId = "v1",
      plannedAnchor = speedMps8MinMi,
      plannedReactive = 1200,
      stationSnapshot = station,
    )
    val ex = sampleActiveDraftExercise(
      draftExerciseId = "dex_run",
      exerciseId = "ex_run",
      exerciseVersionId = "v1",
      canonicalName = "Treadmill Run",
      restSecondsEffective = 60,
      stationSnapshot = station,
      measurementProfile = MeasurementProfile.P06,
      sets = listOf(set),
      preferredSpeedUnit = null,
    )
    val state = SetEntryUiMapper.buildMetricEditor(
      set = set, exercise = ex, isCustomAchievedCompletion = false,
      initialField = MetricTargetField.ANCHOR, isEffortLocked = true,
    )
    val events = mutableListOf<SetEntryUiEvent>()

    composeRule.setContent { SetMetricEditorModal(state = state, onEvent = { events += it }) }

    SpeedDisplayUnit.entries.forEach { unit ->
      composeRule.onNodeWithTag("entry_speed_unit_${unit.name}").performScrollTo().assertIsDisplayed()
    }
    composeRule.onNodeWithTag("entry_field_anchor").assertTextContains("8:00")

    // Switch min/mi -> mph: 8:00 /mi converts live to 7.5 mph and exposes ±0.1 / ±1 steppers
    composeRule.onNodeWithTag("entry_speed_unit_MPH").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_field_anchor").assertTextContains("7.5")
    composeRule.onNodeWithText("+0.1", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("+1", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("entry_load_plus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_field_anchor").assertTextContains("7.6")
    composeRule.onNodeWithTag("entry_load_large_plus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_field_anchor").assertTextContains("8.6")

    composeRule.onNodeWithTag("entry_metric_hold_to_log").performTouchInput { longClick() }
    val saved = events.last() as SetEntryUiEvent.SaveMetrics
    assertEquals(SpeedDisplayUnit.MPH, saved.selectedSpeedUnit)
    assertEquals(SpeedDisplayUnit.MPH.toSpeedMps(8.6), saved.anchorValue!!, 0.01)
  }
}
