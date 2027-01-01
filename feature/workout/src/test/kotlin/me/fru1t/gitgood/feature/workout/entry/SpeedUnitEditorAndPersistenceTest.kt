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
import androidx.lifecycle.SavedStateHandle
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.ExerciseScrimContext
import me.fru1t.gitgood.core.contracts.workout.PredictedSetTarget
import me.fru1t.gitgood.core.contracts.workout.ScrimCalibrationCard
import me.fru1t.gitgood.core.contracts.workout.SwapCandidate
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeCompleteSetUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeFinishWorkoutUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeMutateDraftUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveActiveDraftUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveExerciseScrimUseCase
import me.fru1t.gitgood.feature.workout.canvas.ActiveWorkoutUiEvent
import me.fru1t.gitgood.feature.workout.canvas.ActiveWorkoutViewModel
import me.fru1t.gitgood.feature.workout.scrim.ExerciseScrimUiEvent
import me.fru1t.gitgood.feature.workout.scrim.ExerciseScrimUiMapper
import me.fru1t.gitgood.feature.workout.scrim.ExerciseScrimViewModel
import me.fru1t.gitgood.feature.workout.swap.SmartSwapUiMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpeedUnitEditorAndPersistenceTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun metricEditorSupportsFourSpeedUnitsLiveConversionSteppersAndEmitsSelectedUnit() {
    val station = StationSnapshot(incrementStep = 1.0)
    val speedMps8MinMi = SpeedDisplayUnit.MIN_PER_MILE.toSpeedMps(480.0) // 8:00 /mi = 7.5 mph
    val set = ActiveDraftSetItem(
      setId = "set_run", draftExerciseId = "dex_run", exerciseId = "ex_run",
      exerciseCanonicalName = "Treadmill Run", exerciseVersionId = "v1",
      sequenceIndex = 0, isCompleted = false,
      plannedAnchor = speedMps8MinMi, plannedReactive = 1200, stationSnapshot = station,
    )
    val ex = ActiveDraftExerciseItem(
      draftExerciseId = "dex_run", exerciseId = "ex_run", exerciseVersionId = "v1",
      canonicalName = "Treadmill Run", restSecondsEffective = 60,
      stationSnapshot = station, measurementProfile = MeasurementProfile.P06,
      sets = listOf(set), preferredSpeedUnit = null,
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

  @Test
  fun saveMetricsAndSavePlannedTargetPersistPreferredSpeedUnitBeforeSetSaveInBothVms() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val station = StationSnapshot()
    val set = ActiveDraftSetItem(
      setId = "set_run", draftExerciseId = "dex_run", exerciseId = "ex_run",
      exerciseCanonicalName = "Treadmill Run", exerciseVersionId = "v1",
      sequenceIndex = 0, isCompleted = false,
      plannedAnchor = 3.0, plannedReactive = 900, stationSnapshot = station,
    )
    val ex = ActiveDraftExerciseItem(
      draftExerciseId = "dex_run", exerciseId = "ex_run", exerciseVersionId = "v1",
      canonicalName = "Treadmill Run", restSecondsEffective = 60,
      stationSnapshot = station, measurementProfile = MeasurementProfile.P06,
      sets = listOf(set),
    )
    val draft = ActiveDraftState(
      draftId = "d1", state = DraftState.ACTIVE, originType = OriginType.BLANK,
      originLocalDate = LocalDate.of(2026, 3, 1), effortSlider = 5, isEffortLocked = true,
      completedSetRowsCount = 0, totalSetRowsCount = 1, totalCompletedExercises = 0,
      totalCompletedReps = 0,
      sections = listOf(
        ActiveDraftSectionItem("sec_1", 0, false, listOf(ex), emptyList(), listOf(set)),
      ),
    )
    val mutate = FakeMutateDraftUseCase()
    val complete = FakeCompleteSetUseCase()
    val canvasVm = ActiveWorkoutViewModel(
      observeActiveDraftUseCase = FakeObserveActiveDraftUseCase(draft),
      completeSetUseCase = complete,
      mutateDraftUseCase = mutate,
      finishWorkoutUseCase = FakeFinishWorkoutUseCase(),
      timerServiceController = FakeTimerServiceController(),
      preferencesStore = FakePreferencesStore(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    canvasVm.onEvent(
      ActiveWorkoutUiEvent.Entry(
        SetEntryUiEvent.SavePlannedTarget(
          setId = "set_run", anchorValue = 3.5, reactiveValue = 900,
          leftReactive = null, rightReactive = null, pinAnchor = true, pinReactive = false,
          selectedSpeedUnit = SpeedDisplayUnit.KMH,
        ),
      ),
    )
    advanceUntilIdle()
    val prefIdx = mutate.recordedCalls.indexOf("setExercisePreferredSpeedUnit(ex_run, KMH)")
    val targetIdx = mutate.recordedCalls.indexOfFirst { it.startsWith("savePlannedSetTarget(set_run") }
    assertTrue("Expected setExercisePreferredSpeedUnit before savePlannedSetTarget", prefIdx in 0 until targetIdx)

    // Scrim VM: SaveMetrics persists preferredSpeedUnit before completeWithCustom
    val (_, ver) = SyntheticFixtures.exerciseWithVersion()
    val speedVer = ver.copy(measurementProfile = MeasurementProfile.P06)
    val scrimCtx = ExerciseScrimContext(
      draftExerciseId = "dex_run", exerciseId = "ex_run", canonicalName = "Treadmill Run",
      draftRestSeconds = 60, activeVersion = speedVer, stationSnapshot = station,
      isEffortLocked = true, todaySets = listOf(set), quickAddPills = emptyList(),
      availablePinnedTuples = listOf(""), selectedPinnedTupleKey = "",
      projectionCurvePoints = emptyList(), multiDayHistory = emptyList(),
      prTable = emptyList(), est1RmTrend = emptyList(), volumeTrend = emptyList(),
      calibrationCard = ScrimCalibrationCard(predictionTier = 1, sessionCount = 2),
      versionHistory = emptyList(), preferredSpeedUnit = SpeedDisplayUnit.MPH,
    )
    val mappedScrim = ExerciseScrimUiMapper.mapToContent(
      context = scrimCtx, unitSystem = UnitSystem.IMPERIAL, priorContent = null, ghostPreview = null,
    )
    assertEquals("Speed (mph)", mappedScrim.anchorInputLabel)

    val scrimMutate = FakeMutateDraftUseCase()
    val scrimComplete = FakeCompleteSetUseCase()
    val scrimVm = ExerciseScrimViewModel(
      observeExerciseScrimUseCase = FakeObserveExerciseScrimUseCase(scrimCtx),
      mutateDraftUseCase = scrimMutate,
      completeSetUseCase = scrimComplete,
      exerciseStore = FakeExerciseStore(),
      preferencesStore = FakePreferencesStore(),
      timerServiceController = FakeTimerServiceController(),
      savedStateHandle = SavedStateHandle(mapOf("draftExerciseId" to "dex_run")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()
    scrimVm.onEvent(
      ExerciseScrimUiEvent.SetEntry(
        SetEntryUiEvent.SaveMetrics(
          setId = "set_run", isCustomAchievedCompletion = true,
          anchorValue = 3.5, reactiveValue = 900, leftReactive = null, rightReactive = null,
          pinnedValues = null, selectedSpeedUnit = SpeedDisplayUnit.MPH,
        ),
      ),
    )
    advanceUntilIdle()
    assertTrue(scrimMutate.recordedCalls.contains("setExercisePreferredSpeedUnit(ex_run, MPH)"))
    assertTrue(scrimComplete.recordedCustom.any { it.setId == "set_run" })
  }

  @Test
  fun smartSwapUiMapperFormatsSpeedCandidatesWithPreferredSpeedUnit() {
    val (baseEx, baseVer) = SyntheticFixtures.exerciseWithVersion()
    val mphEx = baseEx.copy(
      uuid = "ex_run", canonicalName = "Treadmill Run", preferredSpeedUnit = SpeedDisplayUnit.MPH,
    )
    val speedVer = baseVer.copy(measurementProfile = MeasurementProfile.P06)
    val fam = SyntheticFixtures.exerciseFamily()
    val catalog = mapOf("ex_run" to ExerciseWithActiveVersion(mphEx, speedVer, fam))
    val candidate = SwapCandidate(
      exerciseId = "ex_run", canonicalName = "Treadmill Run", familyId = fam.id, familyName = fam.name,
      equipmentType = EquipmentType.TREADMILL, defaultLoadMode = LoadMode.WHOLE_BODY,
      isHidden = false,
      overlapScorePct = 95.0, sameFamily = true, sameSubRegion = true,
      predictedTarget = PredictedSetTarget(
        predictionTier = 1, predictedAnchor = SpeedDisplayUnit.MPH.toSpeedMps(6.5), predictedReactive = 1200,
      ),
    )
    val rows = SmartSwapUiMapper.mapCandidates(listOf(candidate), catalog, UnitSystem.IMPERIAL)
    assertEquals("Tier 1 · 6.5 mph × 1200", rows.single().targetPreviewLabel)
  }
}
