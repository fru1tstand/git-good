package me.fru1t.gitgood.core.domain.workout

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.SwapFilters
import me.fru1t.gitgood.core.contracts.workout.SwapScope
import me.fru1t.gitgood.core.domain.finalization.FinishWorkoutUseCaseImpl
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.UnitIncrementSteps
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.WorkoutTemplate
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DualLoadAndSwapSplitTest {

  @Test
  fun dualEffectiveLoadPersistsTotalAndPerSideOnCommitSet() = runTest {
    val h = WorkoutUseCaseTestHarness(testScheduler)
    h.preferencesStore.updatePreferences { it.copy(unitSystem = UnitSystem.METRIC) }

    val dbPairPreset = SyntheticFixtures.stationPreset(
      id = "preset_db_pair",
      name = "Dumbbell Pair",
      stepsByUnit = mapOf(InputUnit.KG to UnitIncrementSteps(fine = 2.0, large = 10.0)),
      equipmentCategory = StationEquipmentCategory.DUMBBELLS,
      supportedEquipmentTypes = setOf(EquipmentType.DUMBBELL),
    )
    h.exerciseStore.upsertStationPreset(dbPairPreset)
    val (symDbEx, symDbVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_sym_db_press",
      canonicalName = "Synthetic Symmetrical DB Press",
      familyId = "fam_press_1",
      equipmentType = EquipmentType.DUMBBELL,
      defaultLoadMode = LoadMode.SYMMETRIC_PER_SIDE,
      defaultImplementCount = 2,
    )
    h.exerciseStore.upsertExerciseAndVersion(symDbEx.copy(defaultStationPresetId = dbPairPreset.id), symDbVer)

    h.startBlankAndAddExercises("ex_sym_db_press")
    val dexId = h.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    val setId = (
      h.mutateDraftUseCase.addPlannedSets(
        dexId,
        AddSetsRequest.Manual(anchor = 20.0, reactive = 10, count = 1),
      ) as AppResult.Ok
      ).value.single()

    val draftState = h.observeActiveDraftUseCase.observe().first()!!
    val setItem = draftState.sections.single().plannedSets.single()
    // 2 implements * 20 kg = 40 kg total; SYMMETRIC_PER_SIDE divisor 2.0 -> 20 kg perSide
    assertEquals(40.0, setItem.effectiveLoadPreviewSi, 1e-6)
    assertEquals(20.0, setItem.perSideEffectiveLoadPreviewSi!!, 1e-6)

    assertTrue(h.completeSetUseCase.completeAsPlanned(setId) is AppResult.Ok)
    val finishUseCase = FinishWorkoutUseCaseImpl(
      h.draftStore, h.commitStore, h.exerciseStore, h.bodyweightStore, h.branchTemplateStore,
      h.finalizeSegmentUseCase, h.timerController, h.transactionRunner, h.clock,
    )
    val pending = (finishUseCase.finish() as AppResult.Ok).value
    val commitSet = h.commitStore.observeCommitDetail(pending.commitId).first()!!
      .segments.single().sections.single().exercises.single().sets.single()
    assertEquals(40.0, commitSet.effectiveLoadSi, 1e-6)
    assertEquals(20.0, commitSet.perSideEffectiveLoadSi, 1e-6)

    // Verify preset == null fallback still preserves exercise.defaultImplementCount = 2
    val noPresetStation = WorkoutAnalyticsHelpers.resolveStationSnapshot(
      exercise = symDbEx.copy(defaultStationPresetId = null),
      activeVersion = symDbVer,
      presetsById = emptyMap(),
      unitSystem = UnitSystem.METRIC,
    )
    assertEquals(2, noPresetStation.implementCount)
  }

  @Test
  fun bilateralToUnilateralSwapTogglesLrSplitAndBack() = runTest {
    val h = WorkoutUseCaseTestHarness(testScheduler)
    val (uniRow, uniRowVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_uni_row",
      canonicalName = "Synthetic One-Arm Row",
      familyId = "fam_row_1",
      movementVerb = MovementVerb.ROW,
      equipmentType = EquipmentType.DUMBBELL,
      defaultLoadMode = LoadMode.INDEPENDENT_PER_SIDE,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.BACK to 1.0, MajorMuscleGroup.BICEPS to 0.5)),
    )
    h.exerciseStore.upsertExerciseAndVersion(uniRow, uniRowVer)

    h.startBlankAndAddExercises("ex_row_1")
    val dexId = h.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    val setIds = (
      h.mutateDraftUseCase.addPlannedSets(
        dexId,
        AddSetsRequest.Manual(anchor = 100.0, reactive = 8, count = 2),
      ) as AppResult.Ok
      ).value

    val candidates = (h.applySwapUseCase.getRankedCandidates(setIds[0], SwapFilters()) as AppResult.Ok).value
    val uniCandidate = candidates.first { it.exerciseId == "ex_uni_row" }
    assertEquals(LoadMode.INDEPENDENT_PER_SIDE, uniCandidate.defaultLoadMode)
    assertEquals("fam_row_1", uniCandidate.familyId)
    assertEquals("Synthetic Row", uniCandidate.familyName)

    // THIS_SET_ONLY swap to INDEPENDENT_PER_SIDE enables L/R split on set 0 only
    assertTrue(h.applySwapUseCase.applySwap(setIds[0], "ex_uni_row", SwapScope.THIS_SET_ONLY) is AppResult.Ok)
    val afterSingle = h.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    assertTrue(afterSingle[0].isUnilateralSplit)
    assertEquals(afterSingle[0].plannedReactive, afterSingle[0].plannedReactiveLeft)
    assertEquals(afterSingle[0].plannedReactive, afterSingle[0].plannedReactiveRight)
    assertFalse(afterSingle[1].isUnilateralSplit)

    // REMAINING_SETS swap back to bilateral COMBINED_BILATERAL disables L/R split & clears L/R fields
    assertTrue(h.applySwapUseCase.applySwap(setIds[0], "ex_row_1", SwapScope.REMAINING_SETS) is AppResult.Ok)
    val afterBack = h.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    assertTrue(afterBack.none { it.isUnilateralSplit })
    assertTrue(afterBack.all { it.plannedReactiveLeft == null && it.plannedReactiveRight == null })
  }

  @Test
  fun startFromTemplateResolvesFamilySlotAndPropagatesTargetZone() = runTest {
    val h = WorkoutUseCaseTestHarness(testScheduler)
    val cardioFam = h.exerciseStore.createFamily(
      name = "Synthetic Steady Engine",
      primaryMuscle = MajorMuscleGroup.CARDIO,
      reactiveDimension = ReactiveDimension.DURATION,
    )
    val (bikeEx, bikeVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_bike_1",
      canonicalName = "Synthetic Stationary Bike",
      familyId = cardioFam.id,
      movementVerb = MovementVerb.CONDITIONING,
      equipmentType = EquipmentType.STATIONARY_BIKE,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.CARDIO to 1.0)),
      profile = MeasurementProfile.P07,
    )
    h.exerciseStore.upsertExerciseAndVersion(bikeEx, bikeVer)

    val tpl = WorkoutTemplateWithItems(
      template = WorkoutTemplate("tpl_family_cardio", "Engine Slot", 0L, 0L),
      items = listOf(
        TemplateItem(
          id = "ti_fam",
          templateId = "tpl_family_cardio",
          sortOrder = 0,
          itemType = TemplateItemType.FAMILY_SLOT,
          slotFamilyId = cardioFam.id,
          targetSetCount = 1,
          reactiveGoalMin = 720,
          reactiveGoalMax = 720,
          targetZone = CardioZone.ZONE_2,
        ),
      ),
    )
    h.branchTemplateStore.upsertTemplate(tpl)

    assertTrue(h.startDraftUseCase.start(LaunchSource.FromTemplate(tpl.template.id, null)) is AppResult.Ok)
    val draft = h.draftStore.getActiveDraft()!!
    val exAgg = draft.sections.single().exercises.single()
    assertEquals("ex_bike_1", exAgg.exercise.exerciseId)
    assertEquals(CardioZone.ZONE_2, exAgg.exercise.targetZone)
    assertEquals("ti_fam", exAgg.exercise.autoFilledFromMuscleSlotId)
    assertEquals(CardioZone.ZONE_2, exAgg.sets.single().targetZone)
    assertEquals(720, exAgg.sets.single().plannedReactive)
    assertNull(exAgg.sets.single().actualReactiveLeft)
  }
}
