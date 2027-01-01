package me.fru1t.gitgood.feature.library.editor

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.library.ConsolidationAction
import me.fru1t.gitgood.core.contracts.library.ExerciseAssistResult
import me.fru1t.gitgood.core.contracts.library.ExerciseEditDraft
import me.fru1t.gitgood.core.contracts.library.ExerciseSaveReceipt
import me.fru1t.gitgood.core.contracts.library.ManageExerciseUseCase
import me.fru1t.gitgood.core.contracts.library.MergePreview
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.FixtureTag
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MuscleSubRegion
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseEditorViewModelTest {

  private fun createSampleStore(): FakeExerciseStore {
    val famReps = SyntheticFixtures.exerciseFamily(
      id = "fam_reps",
      name = "Horizontal Press",
      primaryMuscle = MajorMuscleGroup.CHEST,
      reactiveDimension = ReactiveDimension.REPS,
    )
    val famDur = SyntheticFixtures.exerciseFamily(
      id = "fam_dur",
      name = "Isometric Holds",
      primaryMuscle = MajorMuscleGroup.CORE,
      reactiveDimension = ReactiveDimension.DURATION,
    )
    val (ex1, v1) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_bench",
      canonicalName = "Synthetic Barbell Bench Press",
      familyId = "fam_reps",
      isHidden = false,
    )
    val (exHidden, vHidden) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_hidden_incline",
      canonicalName = "Synthetic Hidden Incline Press",
      synonyms = listOf("Incline Dumbbell"),
      familyId = "fam_reps",
      isHidden = true,
    )
    return FakeExerciseStore(
      initialExercises = listOf(ex1, exHidden),
      initialVersions = listOf(v1, vHidden),
      initialFamilies = listOf(famReps, famDur),
      initialPresets = listOf(SyntheticFixtures.stationPreset(id = "st_1", name = "Flat Bench")),
    ).apply {
      setCommitUsageCounts(byExerciseId = mapOf("ex_bench" to 4))
    }
  }

  private fun createVm(
    store: FakeExerciseStore = createSampleStore(),
    useCase: ManageExerciseUseCase = FakeManageExerciseUseCase(),
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
    dispatcher: TestDispatcher,
  ): ExerciseEditorViewModel = ExerciseEditorViewModel(
    exerciseStore = store,
    manageExerciseUseCase = useCase,
    savedStateHandle = savedStateHandle,
    dispatchers = FakeDispatcherProvider(dispatcher),
  )

  @Test
  fun createMode_appliesSsotDefaults_andSavesLoadModeBodyweightFixtures() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val useCase = FakeManageExerciseUseCase()
    val savedState = SavedStateHandle(
      mapOf(
        "seedName" to "Synthetic Cable Press",
        "seedMuscleId" to MajorMuscleGroup.CHEST.name,
        "isMidWorkout" to true,
      ),
    )
    val vm = createVm(useCase = useCase, savedStateHandle = savedState, dispatcher = dispatcher)
    advanceUntilIdle()

    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals("Synthetic Cable Press", content.canonicalName)
    assertEquals(1.0, content.muscleWeights[MajorMuscleGroup.CHEST]!!, 1e-6)
    assertEquals(MeasurementProfile.P01.id, content.selectedProfileId)
    assertEquals(LoadMode.COMBINED_BILATERAL, content.defaultLoadMode)
    assertEquals(0.0, content.bodyweightFraction, 1e-6)
    assertEquals(90, content.defaultRestSeconds)
    assertEquals(120, content.globalDefaultRestSeconds)
    assertTrue(content.isMidWorkout)

    vm.effects.test {
      vm.onEvent(ExerciseEditorUiEvent.LoadModeSelected(LoadMode.INDEPENDENT_PER_SIDE))
      vm.onEvent(ExerciseEditorUiEvent.BodyweightFractionSelected(0.65))
      vm.onEvent(ExerciseEditorUiEvent.FixtureToggled(FixtureTag.FLAT_BENCH))
      vm.onEvent(ExerciseEditorUiEvent.PickDefaultStationClicked)
      assertEquals(
        ExerciseEditorUiEffect.Navigate(NavRoute.StationPresetSheet(mode = StationSheetMode.DEFAULT_PICK)),
        awaitItem(),
      )

      val snapJson = Json.encodeToString(
        StationSnapshot.serializer(),
        SyntheticFixtures.stationSnapshot(presetId = "st_1", presetName = "Flat Bench"),
      )
      savedState[NavResultKeys.RESULT_SELECTED_STATION_SNAPSHOT] = snapJson
      advanceUntilIdle()

      val afterStation = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals("st_1", afterStation.defaultStationPresetId)
      assertEquals("Flat Bench", afterStation.defaultStationLabel)

      vm.onEvent(ExerciseEditorUiEvent.SaveClicked)
      advanceUntilIdle()

      val created = awaitItem() as ExerciseEditorUiEffect.ExerciseCreated
      assertTrue(created.exerciseId.isNotBlank())
      val savedDraft = useCase.recordedSaves.single().first
      assertEquals(LoadMode.INDEPENDENT_PER_SIDE, savedDraft.defaultLoadMode)
      assertEquals(0.65, savedDraft.bodyweightFraction, 1e-6)
      assertEquals(listOf(FixtureTag.FLAT_BENCH), savedDraft.fixtures)
    }
  }

  @Test
  fun muscleCredits_autoDemotePriorPrimaryAndCreateFamilyCapturesPrimaryAndSubRegions() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val store = createSampleStore()
    val vm = createVm(store = store, dispatcher = dispatcher)
    advanceUntilIdle()

    // Selecting PRIMARY on TRICEPS auto-demotes prior CHEST PRIMARY to 0.5 SYNERGIST
    vm.onEvent(ExerciseEditorUiEvent.MuscleRoleSelected(MajorMuscleGroup.TRICEPS, MuscleCreditRole.PRIMARY))
    vm.onEvent(ExerciseEditorUiEvent.MuscleRoleSelected(MajorMuscleGroup.SHOULDERS, MuscleCreditRole.STABILIZER))
    val afterCredits = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(1.0, afterCredits.muscleWeights[MajorMuscleGroup.TRICEPS]!!, 1e-6)
    assertEquals(0.5, afterCredits.muscleWeights[MajorMuscleGroup.CHEST]!!, 1e-6)
    assertEquals(0.25, afterCredits.muscleWeights[MajorMuscleGroup.SHOULDERS]!!, 1e-6)

    // Create a family with primaryMuscle = BACK and custom sub-region shares
    vm.onEvent(ExerciseEditorUiEvent.OpenCreateFamilyDialog)
    vm.onEvent(ExerciseEditorUiEvent.NewFamilyNameChanged("Horizontal Row"))
    vm.onEvent(ExerciseEditorUiEvent.NewFamilyPrimaryMuscleSelected(MajorMuscleGroup.BACK))
    vm.onEvent(ExerciseEditorUiEvent.ConfirmCreateFamily)
    advanceUntilIdle()

    val afterFam = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertFalse(afterFam.isCreateFamilyDialogVisible)
    assertEquals(1.0, afterFam.muscleWeights[MajorMuscleGroup.BACK]!!, 1e-6)
    assertEquals(0.5, afterFam.muscleWeights[MajorMuscleGroup.TRICEPS]!!, 1e-6)
  }

  @Test
  fun localDuplicateDetection_findsEnabledAndHiddenExercises_andUnhidesOnUse() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val store = createSampleStore()
    val vm = createVm(store = store, dispatcher = dispatcher)
    advanceUntilIdle()

    vm.onEvent(ExerciseEditorUiEvent.CanonicalNameChanged("incline press"))
    advanceUntilIdle()

    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(content.localDuplicates.any { it.exercise.uuid == "ex_hidden_incline" && it.exercise.isHidden })

    vm.effects.test {
      vm.onEvent(ExerciseEditorUiEvent.UseDuplicateClicked("ex_hidden_incline", isHidden = true))
      advanceUntilIdle()
      assertFalse(store.getExerciseWithVersions("ex_hidden_incline")!!.exercise.isHidden)
      assertEquals(ExerciseEditorUiEffect.ExerciseCreated("ex_hidden_incline"), awaitItem())
    }
  }

  @Test
  fun geminiAssist_degradesGracefullyOffline_andSupportsCancelAndPrefill() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val useCase = FakeManageExerciseUseCase().apply {
      nextAssistResult = AppResult.Err(AppError.Offline)
    }
    val vm = createVm(useCase = useCase, dispatcher = dispatcher)
    advanceUntilIdle()

    vm.onEvent(ExerciseEditorUiEvent.FreeformDescriptionChanged("Weighted dip"))
    vm.onEvent(ExerciseEditorUiEvent.AssistWithGeminiClicked)
    advanceUntilIdle()

    val offlineContent = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertNotNull(offlineContent.geminiError)
    assertFalse(offlineContent.isGeminiLoading)

    vm.onEvent(ExerciseEditorUiEvent.CanonicalNameChanged("Weighted Dip"))
    vm.onEvent(ExerciseEditorUiEvent.MuscleRoleSelected(MajorMuscleGroup.CHEST, MuscleCreditRole.PRIMARY))
    vm.effects.test {
      vm.onEvent(ExerciseEditorUiEvent.SaveClicked)
      advanceUntilIdle()
      assertTrue(awaitItem() is ExerciseEditorUiEffect.ExerciseCreated)
    }

    val gate = CompletableDeferred<AppResult<ExerciseAssistResult>>()
    val blockingUseCase = object : ManageExerciseUseCase {
      override fun observeConsolidationSuggestions() = useCase.observeConsolidationSuggestions()
      override suspend fun applyConsolidation(action: ConsolidationAction) = AppResult.Ok(Unit)
      override suspend fun previewMerge(sourceExerciseId: String, targetExerciseId: String): MergePreview =
        useCase.previewMerge(sourceExerciseId, targetExerciseId)
      override suspend fun mergeExercises(sourceExerciseId: String, targetExerciseId: String) = AppResult.Ok(Unit)
      override suspend fun deleteExercise(exerciseId: String, replacementForTemplatesId: String?) = AppResult.Ok(Unit)
      override suspend fun saveExercise(draft: ExerciseEditDraft, isMidWorkout: Boolean): AppResult<ExerciseSaveReceipt> =
        useCase.saveExercise(draft, isMidWorkout)
      override suspend fun assistExerciseWithGemini(
        seedFields: ExerciseEditDraft,
        freeformDescription: String,
      ): AppResult<ExerciseAssistResult> = gate.await()
    }
    val cancelVm = createVm(useCase = blockingUseCase, dispatcher = dispatcher)
    advanceUntilIdle()
    cancelVm.onEvent(ExerciseEditorUiEvent.AssistWithGeminiClicked)
    advanceUntilIdle()
    assertTrue((cancelVm.uiState.value.loadState as UiLoadState.Success).data.isGeminiLoading)

    cancelVm.onEvent(ExerciseEditorUiEvent.CancelGeminiClicked)
    advanceUntilIdle()
    assertFalse((cancelVm.uiState.value.loadState as UiLoadState.Success).data.isGeminiLoading)
  }

  @Test
  fun editExistingWithCommits_showsVersionImpactAndEnforcesSystemicBounds() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val vm = createVm(
      savedStateHandle = SavedStateHandle(mapOf("exerciseId" to "ex_bench", "isMidWorkout" to true)),
      dispatcher = dispatcher,
    )
    advanceUntilIdle()

    val initial = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertNull(initial.versionImpact)

    // Systemic cost bump -> creates v2 with calibration carry-over
    vm.onEvent(ExerciseEditorUiEvent.SystemicCostChanged("1.25"))
    val costImpact = (vm.uiState.value.loadState as UiLoadState.Success).data.versionImpact
    assertNotNull(costImpact)
    assertEquals(2, costImpact!!.nextVersionNum)
    assertFalse(costImpact.calibrationResets)
    assertTrue(costImpact.summaryText.contains("future/unlogged sets only"))

    // LoadMode divisor change -> calibration resets
    vm.onEvent(ExerciseEditorUiEvent.LoadModeSelected(LoadMode.INDEPENDENT_PER_SIDE))
    val resetImpact = (vm.uiState.value.loadState as UiLoadState.Success).data.versionImpact
    assertTrue(resetImpact!!.calibrationResets)

    // Anchor unit class change -> calibration resets
    vm.onEvent(ExerciseEditorUiEvent.AnchorUnitClassSelected(AnchorUnitClass.PRESSURE_PSI))
    assertTrue((vm.uiState.value.loadState as UiLoadState.Success).data.versionImpact!!.calibrationResets)

    // Invalid sub-region shares + duplicate Anchor/Reactive + out-of-bounds systemic cost -> blocked locally
    vm.onEvent(
      ExerciseEditorUiEvent.SubRegionPercentChanged(
        muscle = MajorMuscleGroup.CHEST,
        subRegion = MuscleSubRegion.MID_CHEST,
        text = "10",
      ),
    )
    vm.onEvent(ExerciseEditorUiEvent.AnchorDimensionSelected(AnchorDimension.REPS))
    vm.onEvent(ExerciseEditorUiEvent.SystemicCostChanged("2.5"))
    vm.onEvent(ExerciseEditorUiEvent.SaveClicked)
    advanceUntilIdle()

    val errs = (vm.uiState.value.loadState as UiLoadState.Success).data.validationErrors
    assertTrue(errs.hasErrors)
    assertNotNull(errs.subRegionErrors[MajorMuscleGroup.CHEST])
    assertNotNull(errs.profileError)
    assertNotNull(errs.systemicCostError)
  }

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
    val vm = createVm(
      store = store,
      useCase = useCase,
      savedStateHandle = SavedStateHandle(mapOf("exerciseId" to "ex_treadmill")),
      dispatcher = dispatcher,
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
}
