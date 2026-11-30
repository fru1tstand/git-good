package me.fru1t.gitgood.core.domain.finalization

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.datalab.CalibrationEngine
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSetInput
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CalibrationUpdateResult
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.ReferenceContender
import me.fru1t.gitgood.core.contracts.datalab.SessionExerciseLoadInput
import me.fru1t.gitgood.core.contracts.datalab.SessionLoadsResult
import me.fru1t.gitgood.core.contracts.debrief.DebriefInputPatch
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.TemplateMuscleBaseline
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinalizeSegmentOrderAndEdgeCasesTest {

  @Test
  fun setStimulusIsComputedStrictlyWithPreFinalizationCalibrationBeforeCalibrationUpdates() = runTest {
    val h = FinalizationTestHarness()
    h.seedDefaultCatalog()

    val preSnapshot = CalibrationSnapshot(
      exerciseCalibrations = listOf(
        ExerciseCalibration("ex_press_1", "", ke = 0.08, sessionCount = 3, updatedAtUtc = 100L),
      ),
      muscleScales = listOf(
        ExerciseMuscleScale("ex_press_1", "", MajorMuscleGroup.CHEST, sem = 1.0, updatedAtUtc = 100L),
      ),
      muscleStrengthIndices = listOf(
        MuscleStrengthIndex(MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG, "ex_press_1", msi = 120.0, updatedAtUtc = 100L),
      ),
    )
    h.calibrationStore.upsertCalibrationState(preSnapshot)

    val callOrder = mutableListOf<String>()
    val seenCalibSnapshotsInStimulus = mutableListOf<CalibrationSnapshot>()

    val spyCapacity = object : CapacityEngine by h.capacityEngine {
      override fun computeSetStimulus(
        set: CommitSet,
        version: ExerciseVersion,
        preFinalizationCalib: CalibrationSnapshot,
        effectiveRir: Double,
        config: XpEconomyConfig,
      ): Double {
        callOrder += "computeSetStimulus"
        seenCalibSnapshotsInStimulus += preFinalizationCalib
        return h.capacityEngine.computeSetStimulus(set, version, preFinalizationCalib, effectiveRir, config)
      }

      override fun computeSessionLoads(
        segment: CommitSegment,
        exercises: List<SessionExerciseLoadInput>,
        preFinalizationCalib: CalibrationSnapshot,
        effectiveRirBySetId: Map<String, Double>,
        config: XpEconomyConfig,
      ): SessionLoadsResult {
        callOrder += "computeSessionLoads"
        return h.capacityEngine.computeSessionLoads(segment, exercises, preFinalizationCalib, effectiveRirBySetId, config)
      }
    }
    val spyCalibration = object : CalibrationEngine by h.calibrationEngine {
      override fun updateCalibration(
        workingSets: List<CalibrationSetInput>,
        sentiment: WorkoutSentiment?,
        priorState: CalibrationSnapshot,
        refContenders13w: List<ReferenceContender>,
        nowUtcMillis: Long,
        config: XpEconomyConfig,
      ): CalibrationUpdateResult {
        callOrder += "updateCalibration"
        return h.calibrationEngine.updateCalibration(workingSets, sentiment, priorState, refContenders13w, nowUtcMillis, config)
      }
    }

    val spyFinalize = FinalizeSegmentUseCaseImpl(
      commitStore = h.commitStore,
      exerciseStore = h.exerciseStore,
      branchTemplateStore = h.branchTemplateStore,
      calibrationStore = h.calibrationStore,
      ledgerStore = h.ledgerStore,
      bodyweightStore = h.bodyweightStore,
      recoveryStore = h.recoveryStore,
      derivedCacheStore = h.derivedCacheStore,
      preferencesStore = h.preferencesStore,
      capacityEngine = spyCapacity,
      calibrationEngine = spyCalibration,
      xpLedgerEngine = h.xpLedgerEngine,
      recomputeDerivedCacheUseCase = h.recomputeUseCase,
      transactionRunner = h.transactionRunner,
      clockProvider = h.clock,
    )

    h.draftStore.upsertDraft(
      h.customDraft(originType = OriginType.BLANK, workoutTemplateId = null, branchId = null, repsList = listOf(8, 5), anchorKgOrLb = 200.0),
    )
    val ref = (h.finishUseCase.finish() as AppResult.Ok).value
    val receipt = (spyFinalize.finalize(ref.segmentId) as AppResult.Ok).value

    val firstUpdateIdx = callOrder.indexOf("updateCalibration")
    val lastStimulusIdx = callOrder.lastIndexOf("computeSetStimulus")
    assertTrue(firstUpdateIdx > lastStimulusIdx)
    assertTrue(callOrder.indexOf("computeSessionLoads") < firstUpdateIdx)
    assertTrue(seenCalibSnapshotsInStimulus.all { it == preSnapshot })

    // Calibration store IS updated afterwards, and derived cache recompute was triggered
    val postSnapshot = h.calibrationStore.getAllCalibrationState()
    assertEquals(4, postSnapshot.exerciseCalibrations.single().sessionCount)
    assertEquals(listOf(h.clock.currentLocalDate()), h.recomputeUseCase.recordedFromDates)
    assertTrue(receipt.xpDeltaTotal > 0)

    // Idempotent second call awards 0 extra XP and keeps ledger untouched
    val entriesCount = h.ledgerStore.allEntries.size
    val secondReceipt = (spyFinalize.finalize(ref.segmentId) as AppResult.Ok).value
    assertEquals(0, secondReceipt.xpDeltaTotal)
    assertEquals(entriesCount, h.ledgerStore.allEntries.size)
  }

  @Test
  fun soleZeroRepWorkingSetProducesZeroStimulusZeroXpNoStreakAndIncompleteTemplate() = runTest {
    val h = FinalizationTestHarness()
    h.seedDefaultCatalog()

    val tpl = SyntheticFixtures.workoutTemplate(
      id = "tpl_upper_1",
      items = listOf(
        TemplateItem(
          id = "item_1",
          templateId = "tpl_upper_1",
          sortOrder = 0,
          itemType = TemplateItemType.EXACT_EXERCISE,
          exerciseId = "ex_press_1",
          targetSetCount = 1,
          reactiveGoalMin = 5,
          reactiveGoalMax = 8,
        ),
      ),
    )
    val branch = SyntheticFixtures.branchWithTemplates(
      branchId = "branch_1",
      templates = listOf(tpl, SyntheticFixtures.workoutTemplate(id = "tpl_lower_1")),
    )
    h.branchTemplateStore.upsertTemplate(tpl)
    h.branchTemplateStore.upsertTemplate(branch.templates[1])
    h.branchTemplateStore.upsertBranch(branch.branch, branch.templates.map { it.template.id })
    h.branchTemplateStore.upsertCycle(SyntheticFixtures.branchCycle(branchId = "branch_1"))

    h.draftStore.upsertDraft(
      h.customDraft(
        originType = OriginType.TEMPLATE,
        workoutTemplateId = "tpl_upper_1",
        branchId = "branch_1",
        repsList = listOf(0),
        anchorKgOrLb = 225.0,
        failureFlags = listOf(true),
      ),
    )
    val ref = (h.finishUseCase.finish() as AppResult.Ok).value
    val receipt = (h.finalizeUseCase.finalize(ref.segmentId) as AppResult.Ok).value

    assertEquals(0, receipt.xpDeltaTotal)
    assertEquals(TemplateCompletionStatus.INCOMPLETE, receipt.templateCompletionStatus)
    assertEquals(0.0, h.preferencesStore.getPreferences().effectiveStreakRaw, 1e-9)
    assertTrue(h.branchTemplateStore.getTemplateMuscleBaselines("tpl_upper_1").isEmpty())

    val seg = h.commitStore.observeCommitDetail(ref.commitId).first()!!.segments.single()
    assertEquals(FinalizationStatus.FINALIZED, seg.segment.finalizationStatus)
    assertEquals(0.0, seg.sections.single().exercises.single().sets.single().setStimulus, 1e-9)
  }

  @Test
  fun updateTemplateWritesStructureWithoutWeightsAndPreservesRetainedBaselines() = runTest {
    val h = FinalizationTestHarness()
    h.seedDefaultCatalog()

    val tpl = SyntheticFixtures.workoutTemplate(
      id = "tpl_upper_1",
      items = listOf(
        TemplateItem(
          id = "item_old_bench",
          templateId = "tpl_upper_1",
          sortOrder = 0,
          itemType = TemplateItemType.EXACT_EXERCISE,
          exerciseId = "ex_press_1",
          targetSetCount = 3,
          reactiveGoalMin = 6,
          reactiveGoalMax = 10,
          restSecondsOverride = 90,
        ),
        TemplateItem(
          id = "item_old_row",
          templateId = "tpl_upper_1",
          sortOrder = 1,
          itemType = TemplateItemType.EXACT_EXERCISE,
          exerciseId = "ex_row_1",
          targetSetCount = 3,
          reactiveGoalMin = 8,
          reactiveGoalMax = 12,
        ),
      ),
    )
    h.branchTemplateStore.upsertTemplate(tpl)
    h.branchTemplateStore.upsertTemplateMuscleBaselines(
      "tpl_upper_1",
      listOf(
        TemplateMuscleBaseline("tpl_upper_1", MajorMuscleGroup.CHEST, expectedLoad = 5.0, qualifyingSessionCount = 2, updatedAtUtc = 100L),
        TemplateMuscleBaseline("tpl_upper_1", MajorMuscleGroup.BACK, expectedLoad = 4.0, qualifyingSessionCount = 2, updatedAtUtc = 100L),
      ),
    )

    // Workout only logs ex_press_1 with 2 sets (dropping ex_row_1) and requests template update
    h.draftStore.upsertDraft(
      h.customDraft(
        originType = OriginType.TEMPLATE,
        workoutTemplateId = "tpl_upper_1",
        branchId = null,
        repsList = listOf(8, 8),
        anchorKgOrLb = 315.0,
      ),
    )
    val ref = (h.finishUseCase.finish() as AppResult.Ok).value
    h.saveDebriefUseCase.save(ref.segmentId, DebriefInputPatch(updateTemplateRequested = true))
    assertTrue(h.finalizeUseCase.finalize(ref.segmentId) is AppResult.Ok)

    val updatedTpl = h.branchTemplateStore.getTemplate("tpl_upper_1")!!
    assertEquals(1, updatedTpl.items.size)
    assertEquals("ex_press_1", updatedTpl.items.single().exerciseId)
    assertEquals(2, updatedTpl.items.single().targetSetCount)
    assertEquals(6, updatedTpl.items.single().reactiveGoalMin)
    assertEquals(10, updatedTpl.items.single().reactiveGoalMax)

    // Retained CHEST baseline kept/updated, removed BACK baseline pruned
    val baselines = h.branchTemplateStore.getTemplateMuscleBaselines("tpl_upper_1")
    assertEquals(1, baselines.size)
    assertEquals(MajorMuscleGroup.CHEST, baselines.single().muscleId)
  }

  @Test
  fun closedSeasonFinalizationMarksLedgerEntriesCountsTowardSeasonalFalse() = runTest {
    val h = FinalizationTestHarness()
    h.seedDefaultCatalog()

    val pastSeasonDate = h.clock.currentLocalDate().minusMonths(6)
    h.draftStore.upsertDraft(
      h.customDraft(
        originType = OriginType.BLANK,
        originLocalDate = pastSeasonDate,
        workoutTemplateId = null,
        branchId = null,
      ),
    )
    val ref = (h.finishUseCase.finish() as AppResult.Ok).value
    val receipt = (h.finalizeUseCase.finalize(ref.segmentId) as AppResult.Ok).value

    assertTrue(receipt.isClosedSeason)
    assertTrue(h.ledgerStore.allEntries.isNotEmpty())
    assertFalse(h.ledgerStore.allEntries.any { it.countsTowardSeasonal })
  }
}
