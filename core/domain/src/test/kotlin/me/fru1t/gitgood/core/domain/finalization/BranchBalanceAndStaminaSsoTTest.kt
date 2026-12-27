package me.fru1t.gitgood.core.domain.finalization

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BranchBalanceAndStaminaSsoTTest {

  @Test
  fun balancePreviewResolvesFamilySlotsAerobicCurveMedianNonagonAndAbductorsBonus() = runTest {
    val h = FinalizationTestHarness(testScheduler)
    h.seedDefaultCatalog()

    val cardioFam = h.exerciseStore.createFamily(
      name = "Synthetic Aerobic",
      primaryMuscle = MajorMuscleGroup.CARDIO,
      reactiveDimension = ReactiveDimension.DURATION,
    )
    val gluteBonusFam = h.exerciseStore.createFamily(
      name = "Synthetic Hip Abduction",
      primaryMuscle = MajorMuscleGroup.LEGS,
      reactiveDimension = ReactiveDimension.REPS,
      defaultSubRegionShares = mapOf(MuscleSubRegion.ABDUCTORS to 1.0),
    )
    val (abductorEx, abductorVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_hip_abduction",
      canonicalName = "Synthetic Hip Abduction",
      familyId = gluteBonusFam.id,
      equipmentType = EquipmentType.PIN_STACK_MACHINE,
      ratios = MajorSubregionRatios(
        majorWeights = mapOf(MajorMuscleGroup.LEGS to 1.0),
        subRegionShares = mapOf(MajorMuscleGroup.LEGS to mapOf(MuscleSubRegion.ABDUCTORS to 1.0)),
      ),
    )
    h.exerciseStore.upsertExerciseAndVersion(abductorEx, abductorVer)

    val preview = h.manageBranchUseCase.computeBalancePreview(
      templates = listOf(
        TemplateDraft(
          name = "Mixed",
          items = listOf(
            TemplateItemDraft(
              itemType = TemplateItemType.EXACT_EXERCISE,
              exerciseId = "ex_squat_1",
              targetSetCount = 4,
              reactiveGoalMin = 6,
              reactiveGoalMax = 8,
            ),
            TemplateItemDraft(
              itemType = TemplateItemType.EXACT_EXERCISE,
              exerciseId = "ex_hip_abduction",
              targetSetCount = 2,
              reactiveGoalMin = 12,
              reactiveGoalMax = 15,
            ),
            TemplateItemDraft(
              itemType = TemplateItemType.FAMILY_SLOT,
              slotFamilyId = cardioFam.id,
              targetSetCount = 1,
              reactiveGoalMin = 720,
              reactiveGoalMax = 720,
              targetZone = CardioZone.ZONE_2,
            ),
          ),
        ),
      ),
    )

    // 720s (12m) at ZONE_2 (3.0 min/set-eq) = 4.0 cardio set-eq (NOT 1.0!)
    assertTrue(preview.projectedMuscleShares.getValue(MajorMuscleGroup.CARDIO) > 0.25)
    assertTrue(preview.nonagonProjectedScores.getValue(MajorMuscleGroup.CARDIO) > 0.0)
    // ZONE_2 override gave 100% of cardio sub-region work to ZONE_2
    val cardioSubs = preview.subRegionPreviews.getValue(MajorMuscleGroup.CARDIO).associateBy { it.subRegion }
    assertEquals(1.0, cardioSubs.getValue(MuscleSubRegion.ZONE_2).projectedShare, 1e-6)
    // ABDUCTORS (0% target) is tracked as bonus without zeroing out QUADS/GLUTES denominator
    val legSubs = preview.subRegionPreviews.getValue(MajorMuscleGroup.LEGS).associateBy { it.subRegion }
    assertEquals(0.0, legSubs.getValue(MuscleSubRegion.ABDUCTORS).targetShare, 1e-6)
    assertTrue(legSubs.getValue(MuscleSubRegion.ABDUCTORS).projectedShare > 0.0)
    assertEquals(1.0, legSubs.values.filter { it.targetShare > 0.0 }.sumOf { it.projectedShare }, 1e-6)
  }

  @Test
  fun estimateTemplateDurationHandlesTimedCardioAndMatchedSupersets() {
    val (bikeEx, bikeVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_bike",
      canonicalName = "Bike",
      movementVerb = MovementVerb.CONDITIONING,
      equipmentType = EquipmentType.STATIONARY_BIKE,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.CARDIO to 1.0)),
      profile = MeasurementProfile.P07,
    )
    val exById = mapOf(
      bikeEx.uuid to me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion(
        bikeEx,
        bikeVer,
        SyntheticFixtures.exerciseFamily(
          id = bikeVer.familyId,
          primaryMuscle = MajorMuscleGroup.CARDIO,
          reactiveDimension = ReactiveDimension.DURATION,
        ),
      ),
    )
    val minutes = BranchBalanceCalculator.estimateTemplateDurationMinutes(
      items = listOf(
        TemplateItem(
          id = "i_cardio",
          templateId = "t1",
          sortOrder = 0,
          itemType = TemplateItemType.EXACT_EXERCISE,
          exerciseId = "ex_bike",
          targetSetCount = 1,
          reactiveGoalMin = 900,
          reactiveGoalMax = 900,
        ),
      ),
      exercisesById = exById,
      defaultRestSeconds = 90,
    )
    // 900s work + 120s transition = 1020s = 17 min
    assertEquals(17, minutes)
  }

  @Test
  fun debriefStaminaCalculatorHonorsTargetZoneAndFamilyCardioShares() = runTest {
    val h = FinalizationTestHarness(testScheduler)
    h.seedDefaultCatalog()
    val cardioFam = h.exerciseStore.createFamily(
      name = "Synthetic Run",
      primaryMuscle = MajorMuscleGroup.CARDIO,
      reactiveDimension = ReactiveDimension.DURATION,
      defaultSubRegionShares = mapOf(
        MuscleSubRegion.ZONE_2 to 0.80,
        MuscleSubRegion.ZONE_3_4 to 0.20,
        MuscleSubRegion.ZONE_5 to 0.0,
      ),
    )
    val (runEx, runVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_run",
      canonicalName = "Synthetic Run",
      familyId = cardioFam.id,
      movementVerb = MovementVerb.CONDITIONING,
      equipmentType = EquipmentType.TREADMILL,
      ratios = MajorSubregionRatios(
        majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0),
        subRegionShares = mapOf(MajorMuscleGroup.CARDIO to cardioFam.defaultSubRegionShares),
      ),
      profile = MeasurementProfile.P06,
    )
    h.exerciseStore.upsertExerciseAndVersion(runEx, runVer)

    val draft = h.customDraft(
      originType = me.fru1t.gitgood.core.model.OriginType.BLANK,
      workoutTemplateId = null,
      branchId = null,
      exerciseId = "ex_run",
      exerciseVersionId = runVer.id,
      repsList = listOf(720),
      anchorKgOrLb = 3.0,
    )
    val withZoneDraft = draft.copy(
      sections = draft.sections.map { sec ->
        sec.copy(
          exercises = sec.exercises.map { exAgg ->
            exAgg.copy(
              exercise = exAgg.exercise.copy(targetZone = CardioZone.ZONE_2),
              sets = exAgg.sets.map { it.copy(targetZone = CardioZone.ZONE_2) },
            )
          },
        )
      },
    )
    h.draftStore.upsertDraft(withZoneDraft)
    val ref = (h.finishUseCase.finish() as AppResult.Ok).value
    assertTrue(h.finalizeUseCase.finalize(ref.segmentId) is AppResult.Ok)

    val debrief = h.observeDebriefUseCase.observe(ref.commitId, ref.segmentId).first()!!
    val cardioUsage = debrief.muscleStaminaUsage.first { it.muscleId == MajorMuscleGroup.CARDIO }
    assertEquals(listOf(MuscleSubRegion.ZONE_2), cardioUsage.subRegions.map { it.subRegion })
  }
}
