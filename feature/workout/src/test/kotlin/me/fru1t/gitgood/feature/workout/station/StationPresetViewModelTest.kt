package me.fru1t.gitgood.feature.workout.station

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitIncrementSteps
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeBodyweightStore
import me.fru1t.gitgood.core.testing.store.FakeDraftStore
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeMutateDraftUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StationPresetViewModelTest {

  private fun createViewModel(
    mode: StationSheetMode,
    draftExerciseId: String? = null,
    exerciseStore: FakeExerciseStore = FakeExerciseStore(),
    draftStore: FakeDraftStore = FakeDraftStore(),
    bodyweightStore: FakeBodyweightStore = FakeBodyweightStore(),
    mutateDraft: FakeMutateDraftUseCase = FakeMutateDraftUseCase(),
    dispatcher: TestDispatcher,
  ): StationPresetViewModel = StationPresetViewModel(
    exerciseStore = exerciseStore,
    draftStore = draftStore,
    bodyweightStore = bodyweightStore,
    preferencesStore = FakePreferencesStore(),
    mutateDraftUseCase = mutateDraft,
    clockProvider = FakeClockProvider(),
    savedStateHandle = SavedStateHandle(
      buildMap {
        put("mode", mode.name)
        if (draftExerciseId != null) put("draftExerciseId", draftExerciseId)
      },
    ),
    dispatchers = FakeDispatcherProvider(dispatcher),
  )

  @Test
  fun draftApplyMode_appliesStationToDraftAndEmitsResultSnapshot() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion()
    val exStore = FakeExerciseStore(
      initialExercises = listOf(ex),
      initialVersions = listOf(ver),
      initialFamilies = listOf(SyntheticFixtures.exerciseFamily()),
    )
    val draftAgg = SyntheticFixtures.draftAggregate()
    val draftExId = draftAgg.sections.first().exercises.first().exercise.id
    val draftStore = FakeDraftStore(draftAgg)
    val mutateDraft = FakeMutateDraftUseCase()

    val vm = createViewModel(
      mode = StationSheetMode.DRAFT_APPLY,
      draftExerciseId = draftExId,
      exerciseStore = exStore,
      draftStore = draftStore,
      mutateDraft = mutateDraft,
      dispatcher = dispatcher,
    )

    vm.effects.test {
      advanceUntilIdle()
      vm.onEvent(StationPresetUiEvent.ImplementCountSelected(2))
      vm.onEvent(StationPresetUiEvent.PulleyRatioChanged("0.5"))
      vm.onEvent(StationPresetUiEvent.BaseWeightChanged("10"))
      vm.onEvent(StationPresetUiEvent.IncrementStepChanged("2.5"))
      vm.onEvent(StationPresetUiEvent.InputUnitSelected(InputUnit.KG))
      vm.onEvent(StationPresetUiEvent.ApplyOrDoneClicked)
      advanceUntilIdle()

      assertTrue(mutateDraft.recordedCalls.any { it.startsWith("applyStationToDraft($draftExId") })
      val effect = awaitItem() as StationPresetUiEffect.CompletedWithSnapshot
      assertEquals(NavResultKeys.RESULT_SELECTED_STATION_SNAPSHOT, effect.resultKey)
      val decoded = Json.decodeFromString(StationSnapshot.serializer(), effect.snapshotJson)
      assertEquals(2, decoded.implementCount)
      assertEquals(LoadMode.COMBINED_BILATERAL, decoded.loadMode)
      assertEquals(0.5, decoded.pulleyRatio, 0.001)
      assertEquals(10.0, decoded.baseWeightSi, 0.001)
      assertEquals(2.5, decoded.incrementStep, 0.001)
      assertEquals(InputUnit.KG, decoded.inputUnit)
    }
  }

  @Test
  fun libraryManageMode_supportsPresetCrudAndDismissesOnDone() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val exStore = FakeExerciseStore()
    val vm = createViewModel(
      mode = StationSheetMode.LIBRARY_MANAGE,
      exerciseStore = exStore,
      dispatcher = dispatcher,
    )

    vm.effects.test {
      advanceUntilIdle()
      // Blank name triggers validation error
      vm.onEvent(StationPresetUiEvent.PresetNameChanged("  "))
      vm.onEvent(StationPresetUiEvent.SavePresetClicked)
      val nameErrState = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertNotNull(nameErrState.presetNameError)

      // Save new preset
      vm.onEvent(StationPresetUiEvent.PresetNameChanged("Cable Stack B"))
      vm.onEvent(StationPresetUiEvent.PulleyRatioChanged("0.5"))
      vm.onEvent(StationPresetUiEvent.SavePresetClicked)
      advanceUntilIdle()
      val msg1 = awaitItem() as StationPresetUiEffect.ShowMessage
      assertTrue(msg1.message.contains("Cable Stack B"))
      val savedPresets = exStore.observeStationPresets().first()
      assertEquals(1, savedPresets.size)
      val savedId = savedPresets.single().id

      // Edit and update existing preset
      vm.onEvent(StationPresetUiEvent.EditPresetClicked(savedId))
      vm.onEvent(StationPresetUiEvent.PresetNameChanged("Cable Stack B Updated"))
      vm.onEvent(StationPresetUiEvent.SavePresetClicked)
      advanceUntilIdle()
      awaitItem()
      assertEquals("Cable Stack B Updated", exStore.observeStationPresets().first().single().name)

      // Delete preset
      vm.onEvent(StationPresetUiEvent.DeletePresetClicked(savedId))
      advanceUntilIdle()
      awaitItem()
      assertTrue(exStore.observeStationPresets().first().isEmpty())

      // Done dismisses
      vm.onEvent(StationPresetUiEvent.ApplyOrDoneClicked)
      assertEquals(StationPresetUiEffect.Dismissed, awaitItem())
    }
  }

  @Test
  fun defaultPickMode_returnsSnapshotWithoutMutatingDraft() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val preset = SyntheticFixtures.stationPreset(
      id = "st_pick",
      name = "Keiser Pulley",
      stepsByUnit = mapOf(InputUnit.PSI to UnitIncrementSteps(fine = 1.0, large = 5.0)),
    )
    val exStore = FakeExerciseStore(initialPresets = listOf(preset))
    val mutateDraft = FakeMutateDraftUseCase()
    val vm = createViewModel(
      mode = StationSheetMode.DEFAULT_PICK,
      exerciseStore = exStore,
      mutateDraft = mutateDraft,
      dispatcher = dispatcher,
    )

    vm.effects.test {
      advanceUntilIdle()
      vm.onEvent(StationPresetUiEvent.SelectPresetClicked("st_pick"))
      vm.onEvent(StationPresetUiEvent.ApplyOrDoneClicked)
      advanceUntilIdle()

      assertTrue(mutateDraft.recordedCalls.isEmpty())
      val effect = awaitItem() as StationPresetUiEffect.CompletedWithSnapshot
      assertEquals(NavResultKeys.RESULT_SELECTED_STATION_SNAPSHOT, effect.resultKey)
      assertEquals("st_pick", effect.presetId)
    }
  }

  @Test
  fun validationErrorsAndEffectiveLoadClampToZeroNoticeAndPlateBreakdown() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion(bodyweightFraction = 1.0)
    val exStore = FakeExerciseStore(
      initialExercises = listOf(ex),
      initialVersions = listOf(ver),
      initialFamilies = listOf(SyntheticFixtures.exerciseFamily()),
    )
    val draftAgg = SyntheticFixtures.draftAggregate(exerciseId = ex.uuid, exerciseVersionId = ver.id)
    val draftExId = draftAgg.sections.first().exercises.first().exercise.id
    val bwStore = FakeBodyweightStore(
      initialRecords = listOf(SyntheticFixtures.bodyweightRecord(rawValue = 80.0, unit = WeightUnit.KG)),
    )
    val vm = createViewModel(
      mode = StationSheetMode.DRAFT_APPLY,
      draftExerciseId = draftExId,
      exerciseStore = exStore,
      draftStore = FakeDraftStore(draftAgg),
      bodyweightStore = bwStore,
      dispatcher = dispatcher,
    )
    advanceUntilIdle()

    // Validation errors
    vm.onEvent(StationPresetUiEvent.PulleyRatioChanged("0"))
    vm.onEvent(StationPresetUiEvent.BaseWeightChanged("-5"))
    vm.onEvent(StationPresetUiEvent.IncrementStepChanged("-1"))
    val errState = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertNotNull(errState.pulleyRatioError)
    assertNotNull(errState.baseWeightError)
    assertNotNull(errState.incrementStepError)

    // Restore valid parameters, set KG and negative bodyweight assistance exceeding 80kg -> clamp to 0
    vm.onEvent(StationPresetUiEvent.PulleyRatioChanged("1.0"))
    vm.onEvent(StationPresetUiEvent.BaseWeightChanged("0"))
    vm.onEvent(StationPresetUiEvent.IncrementStepChanged("2.5"))
    vm.onEvent(StationPresetUiEvent.InputUnitSelected(InputUnit.KG))
    vm.onEvent(StationPresetUiEvent.PreviewRawInputChanged("-100"))
    val clampedState = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertNull(clampedState.pulleyRatioError)
    assertTrue(clampedState.isClampedToZero)
    assertEquals(0.0, clampedState.effectiveLoadSi, 0.001)

    // Positive load plate breakdown with explicit 45 lb bar selector (135 lb - 45 lb bar = 45 lb/side)
    vm.onEvent(StationPresetUiEvent.InputUnitSelected(InputUnit.LB))
    vm.onEvent(StationPresetUiEvent.BaseWeightChanged("0"))
    vm.onEvent(StationPresetUiEvent.BarWeightSelected(45.0))
    vm.onEvent(StationPresetUiEvent.PreviewRawInputChanged("135"))
    val plateState = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertFalse(plateState.isClampedToZero)
    assertEquals("45 lb / side", plateState.plateBreakdown.perSideTotalLabel)
    assertEquals(listOf("45" to 1), plateState.plateBreakdown.perSidePlates)

    // Switch bar weight to 0 (Sled/Machine) -> 67.5 lb / side
    vm.onEvent(StationPresetUiEvent.BarWeightSelected(0.0))
    val sledState = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals("67.5 lb / side", sledState.plateBreakdown.perSideTotalLabel)
  }
}
