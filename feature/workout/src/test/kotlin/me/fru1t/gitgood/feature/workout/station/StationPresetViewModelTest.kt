package me.fru1t.gitgood.feature.workout.station

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.library.SaveStationPresetOutcome
import me.fru1t.gitgood.core.contracts.library.SaveStationPresetResult
import me.fru1t.gitgood.core.contracts.library.StationPresetUsage
import me.fru1t.gitgood.core.contracts.library.StationTemplateRef
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.StationEquipmentCategory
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
import me.fru1t.gitgood.core.testing.usecase.FakeManageStationPresetUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeMutateDraftUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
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
    manageStationPreset: FakeManageStationPresetUseCase = FakeManageStationPresetUseCase(),
    dispatcher: TestDispatcher,
  ): StationPresetViewModel = StationPresetViewModel(
    exerciseStore = exerciseStore,
    draftStore = draftStore,
    bodyweightStore = bodyweightStore,
    preferencesStore = FakePreferencesStore(),
    mutateDraftUseCase = mutateDraft,
    manageStationPresetUseCase = manageStationPreset,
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
  fun draftApplyMode_filtersByEquipment_appliesSnapshot_andClearsDefaultPrompt() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion(
      equipmentType = EquipmentType.CABLE,
      defaultLoadMode = LoadMode.SYMMETRIC_PER_SIDE,
      defaultImplementCount = 2,
    )
    val flaggedEx = ex.copy(needsStationDefaultPrompt = true, defaultStationPresetId = null)
    val cablePreset = SyntheticFixtures.stationPreset(
      id = "preset_cable_2to1",
      name = "Cable (2:1 Pulley)",
      pulleyRatio = 0.5,
      equipmentCategory = StationEquipmentCategory.CABLES,
      supportedEquipmentTypes = setOf(EquipmentType.CABLE),
    )
    val barbellPreset = SyntheticFixtures.stationPreset(
      id = "preset_barbell_standard",
      name = "Barbell Standard",
      equipmentCategory = StationEquipmentCategory.BARBELLS,
      supportedEquipmentTypes = setOf(EquipmentType.BARBELL),
    )
    val hiddenCable = cablePreset.copy(id = "preset_hidden_cable", name = "Old Cable", isHidden = true)
    val exStore = FakeExerciseStore(
      initialExercises = listOf(flaggedEx),
      initialVersions = listOf(ver),
      initialFamilies = listOf(SyntheticFixtures.exerciseFamily()),
      initialPresets = listOf(cablePreset, barbellPreset, hiddenCable),
    )
    val draftAgg = SyntheticFixtures.draftAggregate(exerciseId = ex.uuid, exerciseVersionId = ver.id)
    val draftExId = draftAgg.sections.first().exercises.first().exercise.id
    val mutateDraft = FakeMutateDraftUseCase()
    val manageStation = FakeManageStationPresetUseCase()

    val vm = createViewModel(
      mode = StationSheetMode.DRAFT_APPLY,
      draftExerciseId = draftExId,
      exerciseStore = exStore,
      draftStore = FakeDraftStore(draftAgg),
      mutateDraft = mutateDraft,
      manageStationPreset = manageStation,
      dispatcher = dispatcher,
    )

    vm.effects.test {
      advanceUntilIdle()
      val content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(StationSheetView.PICKER, content.activeView)
      assertEquals(1, content.equipmentGroups.size)
      assertEquals(StationEquipmentCategory.CABLES, content.equipmentGroups.single().category)
      assertEquals(listOf("preset_cable_2to1"), content.equipmentGroups.single().presets.map { it.id })
      assertEquals(2, content.variantSetup?.implementCount)

      vm.onEvent(StationPresetUiEvent.SelectPresetClicked("preset_cable_2to1"))
      vm.onEvent(StationPresetUiEvent.ApplyOrDoneClicked)
      advanceUntilIdle()

      assertTrue(mutateDraft.recordedCalls.any { it.startsWith("applyStationToDraft($draftExId") })
      assertEquals(listOf(ex.uuid to "preset_cable_2to1"), manageStation.recordedAssignments)
      val effect = awaitItem() as StationPresetUiEffect.CompletedWithSnapshot
      assertEquals(NavResultKeys.RESULT_SELECTED_STATION_SNAPSHOT, effect.resultKey)
      assertEquals("preset_cable_2to1", effect.presetId)
      val decoded = Json.decodeFromString(StationSnapshot.serializer(), effect.snapshotJson)
      assertEquals(2, decoded.implementCount)
      assertEquals(LoadMode.SYMMETRIC_PER_SIDE, decoded.loadMode)
      assertEquals(0.5, decoded.pulleyRatio, 0.001)
    }
  }

  @Test
  fun libraryManageMode_supportsCreateDeduplicateForceHideDeleteAndUnhide() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val existing = SyntheticFixtures.stationPreset(id = "st_1", name = "Cable Stack")
    val hidden = SyntheticFixtures.stationPreset(id = "st_hidden", name = "Hidden Cable", isHidden = true)
    val exStore = FakeExerciseStore(initialPresets = listOf(existing, hidden))
    val manageStation = FakeManageStationPresetUseCase()

    val vm = createViewModel(
      mode = StationSheetMode.LIBRARY_MANAGE,
      exerciseStore = exStore,
      manageStationPreset = manageStation,
      dispatcher = dispatcher,
    )

    vm.effects.test {
      advanceUntilIdle()
      val initial = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(StationSheetView.MANAGE, initial.activeView)
      assertEquals(1, initial.hiddenPresetsCount)

      // Open editor & verify blank name error
      vm.onEvent(StationPresetUiEvent.NewStationClicked)
      vm.onEvent(StationPresetUiEvent.PresetNameChanged("  "))
      vm.onEvent(StationPresetUiEvent.SavePresetClicked)
      assertNotNull((vm.uiState.value.loadState as UiLoadState.Success).data.presetNameError)

      // Save preset -> RESTORED_HIDDEN outcome message & returns to MANAGE
      manageStation.nextSaveResult = AppResult.Ok(
        SaveStationPresetResult(existing.copy(id = "st_hidden", name = "Hidden Cable", isHidden = false), SaveStationPresetOutcome.RESTORED_HIDDEN),
      )
      vm.onEvent(StationPresetUiEvent.PresetNameChanged("Cable Stack B"))
      vm.onEvent(StationPresetUiEvent.PulleyRatioChanged("0.5"))
      vm.onEvent(StationPresetUiEvent.SavePresetClicked)
      advanceUntilIdle()
      val msg = awaitItem() as StationPresetUiEffect.ShowMessage
      assertTrue(msg.message.contains("Restored hidden"))
      assertEquals(StationSheetView.MANAGE, (vm.uiState.value.loadState as UiLoadState.Success).data.activeView)

      // Delete requested when loggedSetCount > 0 -> Force Hide confirm dialog
      manageStation.nextUsage = StationPresetUsage(
        presetId = "st_1",
        loggedSetCount = 5,
        defaultExerciseIds = listOf("ex_1"),
        defaultExerciseNames = listOf("Cable Fly"),
        templateOverrideRefs = listOf(StationTemplateRef("tpl_1", "Upper A")),
      )
      vm.onEvent(StationPresetUiEvent.RequestDeletePresetClicked("st_1"))
      advanceUntilIdle()
      val forceHideDialog = (vm.uiState.value.loadState as UiLoadState.Success).data.pendingUsageConfirm!!
      assertEquals(false, forceHideDialog.isDeleteAction)
      assertEquals(listOf("Cable Fly"), forceHideDialog.affectedExerciseNames)
      vm.onEvent(StationPresetUiEvent.ConfirmUsageActionClicked)
      advanceUntilIdle()
      assertEquals(listOf("st_1"), manageStation.recordedHides)
      awaitItem()

      // Delete requested when loggedSetCount == 0 -> Delete confirm dialog
      manageStation.nextUsage = StationPresetUsage("st_1", 0, emptyList(), emptyList(), emptyList())
      vm.onEvent(StationPresetUiEvent.RequestDeletePresetClicked("st_1"))
      advanceUntilIdle()
      assertTrue((vm.uiState.value.loadState as UiLoadState.Success).data.pendingUsageConfirm!!.isDeleteAction)
      vm.onEvent(StationPresetUiEvent.ConfirmUsageActionClicked)
      advanceUntilIdle()
      assertEquals(listOf("st_1"), manageStation.recordedDeletes)
      awaitItem()

      // Unhide & Done
      vm.onEvent(StationPresetUiEvent.UnhidePresetClicked("st_hidden"))
      advanceUntilIdle()
      assertEquals(listOf("st_hidden"), manageStation.recordedUnhides)
      awaitItem()

      vm.onEvent(StationPresetUiEvent.ApplyOrDoneClicked)
      assertEquals(StationPresetUiEffect.Dismissed, awaitItem())
    }
  }

  @Test
  fun defaultPickMode_switchesBetweenPickerAndManage_andEmitsSnapshot() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val preset = SyntheticFixtures.stationPreset(
      id = "st_pick",
      name = "Keiser Pulley",
      equipmentCategory = StationEquipmentCategory.PNEUMATIC,
      supportedEquipmentTypes = setOf(EquipmentType.PNEUMATIC_MACHINE),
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
      vm.onEvent(StationPresetUiEvent.OpenManageClicked)
      assertEquals(StationSheetView.MANAGE, (vm.uiState.value.loadState as UiLoadState.Success).data.activeView)
      vm.onEvent(StationPresetUiEvent.BackToPickerClicked)
      assertEquals(StationSheetView.PICKER, (vm.uiState.value.loadState as UiLoadState.Success).data.activeView)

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
  fun editorValidationAndEffectiveLoadClampToZeroNotice() = runTest {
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

    vm.onEvent(StationPresetUiEvent.NewStationClicked)
    vm.onEvent(StationPresetUiEvent.PulleyRatioChanged("0"))
    vm.onEvent(StationPresetUiEvent.BaseWeightChanged("-5"))
    vm.onEvent(StationPresetUiEvent.IncrementStepChanged("-1"))
    val errState = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertNotNull(errState.pulleyRatioError)
    assertNotNull(errState.baseWeightError)
    assertNotNull(errState.incrementStepError)

    vm.onEvent(StationPresetUiEvent.PulleyRatioChanged("1.0"))
    vm.onEvent(StationPresetUiEvent.BaseWeightChanged("0"))
    vm.onEvent(StationPresetUiEvent.IncrementStepChanged("2.5"))
    vm.onEvent(StationPresetUiEvent.InputUnitSelected(InputUnit.KG))
    vm.onEvent(StationPresetUiEvent.PreviewRawInputChanged("-100"))
    val clampedState = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertNull(clampedState.pulleyRatioError)
    assertTrue(clampedState.isClampedToZero)
    assertEquals(0.0, clampedState.effectiveLoadSi, 0.001)
  }
}
