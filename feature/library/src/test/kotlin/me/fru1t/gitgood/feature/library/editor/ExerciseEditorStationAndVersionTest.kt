package me.fru1t.gitgood.feature.library.editor

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.usecase.FakeManageExerciseUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseEditorStationAndVersionTest {

  @Test
  fun speedUnitSelection_savesPreferredSpeedUnitAndIsNonStructural() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val famDur = SyntheticFixtures.exerciseFamily(
      id = "fam_cardio",
      name = "Cardio Conditioning",
      primaryMuscle = MajorMuscleGroup.CARDIO,
      reactiveDimension = ReactiveDimension.DURATION,
    )
    val (runEx, runVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_treadmill",
      canonicalName = "Synthetic Treadmill Run",
      familyId = "fam_cardio",
      ratios = MajorSubregionRatios(majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0)),
      profile = MeasurementProfile.P06,
    )
    val store = FakeExerciseStore(
      initialExercises = listOf(runEx),
      initialVersions = listOf(runVer),
      initialFamilies = listOf(famDur),
    ).apply { setCommitUsageCounts(byExerciseId = mapOf("ex_treadmill" to 3)) }
    val useCase = FakeManageExerciseUseCase()
    val vm = ExerciseEditorViewModel(
      exerciseStore = store,
      manageExerciseUseCase = useCase,
      savedStateHandle = SavedStateHandle(mapOf("exerciseId" to "ex_treadmill")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    val initial = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(AnchorDimension.SPEED, initial.anchorDimension)
    assertNull(initial.preferredSpeedUnit)

    vm.effects.test {
      vm.onEvent(ExerciseEditorUiEvent.PreferredSpeedUnitSelected(SpeedDisplayUnit.MPH))
      val edited = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(SpeedDisplayUnit.MPH, edited.preferredSpeedUnit)
      assertNull(edited.versionImpact)

      vm.onEvent(ExerciseEditorUiEvent.SaveClicked)
      advanceUntilIdle()

      assertTrue(awaitItem() is ExerciseEditorUiEffect.ExerciseSaved)
      assertEquals(SpeedDisplayUnit.MPH, useCase.recordedSaves.single().first.preferredSpeedUnit)
    }
  }

  @Test
  fun stationRemovedPrompt_clearsAfterPickingNewStation() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val fam = SyntheticFixtures.exerciseFamily(id = "fam_reps", primaryMuscle = MajorMuscleGroup.CHEST)
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion(id = "ex_1", familyId = "fam_reps")
    val store = FakeExerciseStore(
      initialExercises = listOf(ex.copy(needsStationDefaultPrompt = true, defaultStationPresetId = null)),
      initialVersions = listOf(ver),
      initialFamilies = listOf(fam),
      initialPresets = listOf(SyntheticFixtures.stationPreset(id = "st_1", name = "Barbell Standard")),
    )
    val savedState = SavedStateHandle(mapOf("exerciseId" to "ex_1"))
    val vm = ExerciseEditorViewModel(
      exerciseStore = store,
      manageExerciseUseCase = FakeManageExerciseUseCase(),
      savedStateHandle = savedState,
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    assertTrue((vm.uiState.value.loadState as UiLoadState.Success).data.needsStationDefaultPrompt)

    savedState[NavResultKeys.RESULT_SELECTED_STATION_SNAPSHOT] = Json.encodeToString(
      StationSnapshot.serializer(),
      SyntheticFixtures.stationSnapshot(presetId = "st_1", presetName = "Barbell Standard"),
    )
    advanceUntilIdle()

    val updated = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertFalse(updated.needsStationDefaultPrompt)
    assertEquals("st_1", updated.defaultStationPresetId)
    assertEquals("Barbell Standard", updated.defaultStationLabel)
  }
}
