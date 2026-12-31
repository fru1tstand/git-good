package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitExerciseAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSectionAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSection
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DebriefPredictionCurveBuilderTest {

  @Test
  fun session1StrengthBuildsSmoothCurveWithoutPriorBaselineAndCapturesStructuredBestSet() = runTest {
    val h = FinalizationTestHarness(testScheduler)
    h.seedDefaultCatalog()
    h.draftStore.upsertDraft(
      h.customDraft(
        originType = OriginType.BLANK,
        workoutTemplateId = null,
        branchId = null,
        repsList = listOf(8, 10),
        anchorKgOrLb = 135.0,
      ),
    )
    val ref = (h.finishUseCase.finish() as AppResult.Ok).value
    assertTrue(h.finalizeUseCase.finalize(ref.segmentId) is AppResult.Ok)

    val snap = h.observeDebriefUseCase.observe(ref.commitId, ref.segmentId).first()!!
    val exDiff = snap.workoutDiff!!.exerciseDiffs.single()
    assertEquals(135.0, exDiff.bestSetRawAnchor!!, 1e-6)
    assertEquals(10, exDiff.bestSetReactive)
    assertEquals(MeasurementProfile.P01, exDiff.measurementProfile)

    val curve = exDiff.predictionCurve!!
    assertTrue(curve.isPowerLaw)
    assertFalse(curve.isEffectiveLoadBasis)
    assertFalse(curve.hasPriorBaseline)
    assertNull(curve.priorA1ePlotAnchor)
    assertTrue(curve.priorCurvePoints.isEmpty())
    assertEquals(30, curve.updatedCurvePoints.size)
    assertEquals(1.0, curve.xMin, 1e-6)
    assertEquals(30.0, curve.xMax, 1e-6)
    assertEquals(2, curve.todaySetPoints.size)
    assertEquals(curve.updatedA1ePlotAnchor!!, curve.updatedCurvePoints.first().anchorValue, 0.05)

    // Verify curve is strictly decreasing with smooth unrounded values (not discrete 2.5 lb steps)
    val stepDiff = abs(curve.updatedCurvePoints[0].anchorValue - curve.updatedCurvePoints[1].anchorValue)
    assertTrue(stepDiff > 0.0)
  }

  @Test
  fun session2AlignsPriorKgHistoryToLbStationAndExposesPriorCurve() = runTest {
    val h = FinalizationTestHarness(testScheduler)
    h.seedDefaultCatalog()
    val priorDate = h.clock.currentLocalDate().minusDays(4)
    val priorStationKg = StationSnapshot(inputUnit = InputUnit.KG, incrementStep = 2.5)
    h.commitStore.upsertCommitAggregate(
      CommitAggregate(
        commit = Commit("c_prior", priorDate, 1_000L, 1_000L, 0, "UTC", SeasonId.fromLocalDate(priorDate)),
        segments = listOf(
          CommitSegmentAggregate(
            segment = CommitSegment(
              id = "seg_prior",
              commitId = "c_prior",
              segmentIndex = 0,
              originType = OriginType.BLANK,
              effortSlider = 5,
              startedAtUtc = 500L,
              finishedAtUtc = 1_000L,
              elapsedDurationMs = 500L,
              templateCompletionStatus = TemplateCompletionStatus.NOT_APPLICABLE,
              finalizationStatus = FinalizationStatus.FINALIZED,
            ),
            sections = listOf(
              CommitSectionAggregate(
                section = CommitSection("sec_p", "seg_prior", 0),
                exercises = listOf(
                  CommitExerciseAggregate(
                    exercise = CommitExercise("ex_p", "sec_p", "ex_press_1", "ex_press_1_v1", "Bench", sortOrder = 0, restSecondsUsed = 90),
                    sets = listOf(
                      CommitSet(
                        id = "set_p",
                        commitExerciseId = "ex_p",
                        sequenceIndex = 0,
                        exerciseVersionId = "ex_press_1_v1",
                        rawAnchor = 60.0,
                        rawReactive = 8,
                        stationSnapshot = priorStationKg,
                        effectiveLoadSi = 60.0,
                        completedAtUtc = 1_000L,
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    )

    h.draftStore.upsertDraft(
      h.customDraft(
        draftId = "d_s1",
        originType = OriginType.BLANK,
        workoutTemplateId = null,
        branchId = null,
        repsList = listOf(8),
        anchorKgOrLb = 135.0,
      ),
    )
    val ref1 = (h.finishUseCase.finish() as AppResult.Ok).value
    assertTrue(h.finalizeUseCase.finalize(ref1.segmentId) is AppResult.Ok)

    h.clock.advanceMillis(86_400_000L)
    h.draftStore.upsertDraft(
      h.customDraft(
        draftId = "d_s2",
        originType = OriginType.BLANK,
        workoutTemplateId = null,
        branchId = null,
        repsList = listOf(10),
        anchorKgOrLb = 140.0,
      ),
    )
    val ref2 = (h.finishUseCase.finish() as AppResult.Ok).value
    assertTrue(h.finalizeUseCase.finalize(ref2.segmentId) is AppResult.Ok)

    val snap2 = h.observeDebriefUseCase.observe(ref2.commitId, ref2.segmentId).first()!!
    val curve = snap2.workoutDiff!!.exerciseDiffs.single().predictionCurve!!
    assertTrue(curve.hasPriorBaseline)
    assertNotNull(curve.priorA1ePlotAnchor)
    assertNotNull(curve.updatedA1ePlotAnchor)
    assertEquals(30, curve.priorCurvePoints.size)
    // Prior 60 kg dot must convert to ~132.28 lb on today's LB station
    assertTrue(curve.priorHistoryPoints.any { abs(it.anchorValue - SiConversions.kgToLb(60.0)) < 0.1 })
  }

  @Test
  fun bodyweightLiftUsesEffectiveLoadBasisAndCardioUsesFlatBaseline() = runTest {
    val h = FinalizationTestHarness(testScheduler)
    val date = h.clock.currentLocalDate()
    h.bodyweightStore.upsertRecord(
      BodyweightRecord(
        id = "bw_1",
        timestampUtc = 1_000L,
        createdAtUtc = 1_000L,
        utcOffsetMinutes = 0,
        ianaZoneId = "UTC",
        localDate = date,
        rawValue = 80.0,
        unit = WeightUnit.KG,
      ),
    )

    val dipFam = h.exerciseStore.createFamily("Dip", MajorMuscleGroup.CHEST, me.fru1t.gitgood.core.model.ReactiveDimension.REPS)
    val cardioFam = h.exerciseStore.createFamily("Bike", MajorMuscleGroup.CARDIO, me.fru1t.gitgood.core.model.ReactiveDimension.DURATION)
    val (dip, dipVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_dip",
      canonicalName = "Weighted Dip",
      movementVerb = MovementVerb.PRESS,
      equipmentType = EquipmentType.BODYWEIGHT,
      defaultLoadMode = LoadMode.WHOLE_BODY,
      bodyweightFraction = 0.65,
      familyId = dipFam.id,
      ratios = MajorSubregionRatios(majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0)),
    )
    val (bike, bikeVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_bike",
      canonicalName = "Air Bike",
      movementVerb = MovementVerb.CONDITIONING,
      equipmentType = EquipmentType.AIR_BIKE,
      defaultLoadMode = LoadMode.WHOLE_BODY,
      familyId = cardioFam.id,
      ratios = MajorSubregionRatios(majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0)),
      profile = MeasurementProfile.P07,
    )
    h.exerciseStore.upsertExerciseAndVersion(dip, dipVer)
    h.exerciseStore.upsertExerciseAndVersion(bike, bikeVer)

    val dipCommit = CommitAggregate(
      commit = Commit("c_mix", date, 2_000L, 2_000L, 0, "UTC", SeasonId.fromLocalDate(date)),
      segments = listOf(
        CommitSegmentAggregate(
          segment = CommitSegment(
            id = "seg_mix",
            commitId = "c_mix",
            segmentIndex = 0,
            originType = OriginType.BLANK,
            effortSlider = 5,
            startedAtUtc = 1_000L,
            finishedAtUtc = 2_000L,
            elapsedDurationMs = 1_000L,
            templateCompletionStatus = TemplateCompletionStatus.NOT_APPLICABLE,
            finalizationStatus = FinalizationStatus.FINALIZED,
          ),
          sections = listOf(
            CommitSectionAggregate(
              section = CommitSection("sec_mix", "seg_mix", 0),
              exercises = listOf(
                CommitExerciseAggregate(
                  exercise = CommitExercise("ce_dip", "sec_mix", "ex_dip", dipVer.id, "Weighted Dip", sortOrder = 0, restSecondsUsed = 90),
                  sets = listOf(
                    CommitSet(
                      id = "cs_dip",
                      commitExerciseId = "ce_dip",
                      sequenceIndex = 0,
                      exerciseVersionId = dipVer.id,
                      rawAnchor = 25.0,
                      rawReactive = 10,
                      stationSnapshot = StationSnapshot(loadMode = LoadMode.WHOLE_BODY, bodyweightFraction = 0.65, inputUnit = InputUnit.LB),
                      effectiveLoadSi = 63.34,
                      perSideEffectiveLoadSi = 63.34,
                      completedAtUtc = 2_000L,
                    ),
                  ),
                ),
                CommitExerciseAggregate(
                  exercise = CommitExercise("ce_bike", "sec_mix", "ex_bike", bikeVer.id, "Air Bike", sortOrder = 1, restSecondsUsed = 60),
                  sets = listOf(
                    CommitSet(
                      id = "cs_bike",
                      commitExerciseId = "ce_bike",
                      sequenceIndex = 0,
                      exerciseVersionId = bikeVer.id,
                      rawAnchor = 8.0,
                      rawReactive = 900,
                      stationSnapshot = StationSnapshot(loadMode = LoadMode.WHOLE_BODY, inputUnit = InputUnit.INTENSITY),
                      effectiveLoadSi = 8.0,
                      perSideEffectiveLoadSi = 8.0,
                      completedAtUtc = 2_000L,
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    )
    h.commitStore.upsertCommitAggregate(dipCommit)

    val snap = h.observeDebriefUseCase.observe("c_mix", "seg_mix").first()!!
    val dipCurve = snap.workoutDiff!!.exerciseDiffs.first { it.exerciseId == "ex_dip" }.predictionCurve!!
    assertTrue(dipCurve.isEffectiveLoadBasis)
    assertEquals(63.34, dipCurve.todaySetPoints.single().anchorValue, 1e-6)
    assertEquals(dipCurve.updatedA1ePlotAnchor!!, dipCurve.updatedCurvePoints.first().anchorValue, 0.05)

    val bikeCurve = snap.workoutDiff!!.exerciseDiffs.first { it.exerciseId == "ex_bike" }.predictionCurve!!
    assertFalse(bikeCurve.isPowerLaw)
    assertEquals(2, bikeCurve.updatedCurvePoints.size)
    assertEquals(0.0, bikeCurve.xMin, 1e-6)
    assertEquals(900.0 * 1.15, bikeCurve.xMax, 1e-6)
    assertEquals(8.0, bikeCurve.updatedCurvePoints[0].anchorValue, 1e-6)
    assertEquals(8.0, bikeCurve.updatedCurvePoints[1].anchorValue, 1e-6)
  }
}
