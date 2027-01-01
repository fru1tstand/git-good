package me.fru1t.gitgood.feature.workout.entry

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.PredictedSetTarget
import me.fru1t.gitgood.core.contracts.workout.ScrimCalibrationCard
import me.fru1t.gitgood.core.contracts.workout.SwapCandidate
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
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
import me.fru1t.gitgood.feature.workout.sampleActiveDraftExercise
import me.fru1t.gitgood.feature.workout.sampleActiveDraftSection
import me.fru1t.gitgood.feature.workout.sampleActiveDraftSet
import me.fru1t.gitgood.feature.workout.sampleActiveDraftState
import me.fru1t.gitgood.feature.workout.sampleExerciseScrimContext
import me.fru1t.gitgood.feature.workout.scrim.ExerciseScrimUiEvent
import me.fru1t.gitgood.feature.workout.scrim.ExerciseScrimUiMapper
import me.fru1t.gitgood.feature.workout.scrim.ExerciseScrimViewModel
import me.fru1t.gitgood.feature.workout.swap.SmartSwapUiMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpeedUnitPersistenceAndMapperTest {

  @Test
  fun saveMetricsAndSavePlannedTargetPersistPreferredSpeedUnitBeforeSetSaveInBothVms() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val station = SyntheticFixtures.stationSnapshot()
    val set = sampleActiveDraftSet(
      setId = "set_run",
      draftExerciseId = "dex_run",
      exerciseId = "ex_run",
      exerciseCanonicalName = "Treadmill Run",
      exerciseVersionId = "v1",
      plannedAnchor = 3.0,
      plannedReactive = 900,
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
    )
    val draft = sampleActiveDraftState(
      draftId = "d1",
      originType = OriginType.BLANK,
      effortSlider = 5,
      isEffortLocked = true,
      sections = listOf(sampleActiveDraftSection(exercises = listOf(ex))),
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
    val scrimCtx = sampleExerciseScrimContext(
      draftExerciseId = "dex_run",
      exerciseId = "ex_run",
      canonicalName = "Treadmill Run",
      draftRestSeconds = 60,
      activeVersion = speedVer,
      stationSnapshot = station,
      isEffortLocked = true,
      todaySets = listOf(set),
      calibrationCard = ScrimCalibrationCard(predictionTier = 1, sessionCount = 2),
      preferredSpeedUnit = SpeedDisplayUnit.MPH,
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
