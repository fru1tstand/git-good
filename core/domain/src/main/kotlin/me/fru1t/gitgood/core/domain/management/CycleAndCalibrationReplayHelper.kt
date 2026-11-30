package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import java.util.UUID
import me.fru1t.gitgood.core.contracts.branches.BranchCycleWithStates
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.datalab.CalibrationEngine
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.domain.finalization.BranchCycleStateMachine
import me.fru1t.gitgood.core.domain.finalization.FinalizationEvaluators
import me.fru1t.gitgood.core.domain.finalization.FinalizeSegmentStimulusHelper
import me.fru1t.gitgood.core.model.CycleTemplateState
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.XpEconomyConfig

internal data class SegmentCycleBonusFlags(
  val sequentialTemplateEarned: Boolean = false,
  val branchCompletionBalanceScore: Double? = null,
  val sequentialBranchEarned: Boolean = false,
)

internal data class CycleRecalcOutcome(
  val cycleChanged: Boolean,
  val bonusFlagsBySegmentId: Map<String, SegmentCycleBonusFlags> = emptyMap(),
)

/** Recomputes open [BranchCycle] state and replays historical calibration deterministically. */
internal object CycleAndCalibrationReplayHelper {

  suspend fun recalculateOpenCycleForBranch(
    branchId: String,
    mutationDate: LocalDate,
    allCommits: List<CommitAggregate>,
    branchTemplateStore: BranchTemplateStore,
    prefs: UserPreferences,
    injuredMuscles: Set<MajorMuscleGroup>,
    nowUtc: Long,
  ): CycleRecalcOutcome {
    val openCycle = branchTemplateStore.getOpenCycle(branchId) ?: return CycleRecalcOutcome(false)
    if (mutationDate.isBefore(openCycle.cycle.startedLocalDate)) {
      return CycleRecalcOutcome(false)
    }
    val branch = branchTemplateStore.getBranch(branchId) ?: return CycleRecalcOutcome(false)
    val orderedTemplateIds = branch.templates.map { it.template.id }
    val skippedTemplateIds = openCycle.templateStates
      .filter { it.status == CycleTemplateStatus.SKIPPED }
      .mapTo(LinkedHashSet()) { it.templateId }

    val eligibleSegments = allCommits
      .filter { !it.commit.localDate.isBefore(openCycle.cycle.startedLocalDate) }
      .flatMap { agg ->
        agg.segments
          .filter { segAgg ->
            val seg = segAgg.segment
            seg.finalizationStatus == FinalizationStatus.FINALIZED &&
              seg.branchId == branchId &&
              (seg.cycleId == null || seg.cycleId == openCycle.cycle.id) &&
              seg.templateCompletionStatus == TemplateCompletionStatus.COMPLETE &&
              seg.workoutTemplateId != null &&
              seg.workoutTemplateId in orderedTemplateIds
          }
          .map { agg.commit.localDate to it }
      }
      .sortedWith(
        compareBy<Pair<LocalDate, CommitSegmentAggregate>> { it.first }
          .thenBy { it.second.segment.finishedAtUtc }
          .thenBy { it.second.segment.segmentIndex },
      )

    var workingCycle = BranchCycleWithStates(
      cycle = openCycle.cycle.copy(sequenceIntact = skippedTemplateIds.isEmpty()),
      templateStates = orderedTemplateIds.map { templateId ->
        CycleTemplateState(
          cycleId = openCycle.cycle.id,
          templateId = templateId,
          status = if (templateId in skippedTemplateIds) {
            CycleTemplateStatus.SKIPPED
          } else {
            CycleTemplateStatus.PENDING
          },
          completedSegmentId = null,
        )
      },
    )

    val bonusFlags = LinkedHashMap<String, SegmentCycleBonusFlags>()
    val cycleStimulusByMuscle = LinkedHashMap<MajorMuscleGroup, Double>()
    var closedTransitioned = false

    for ((commitDate, segAgg) in eligibleSegments) {
      if (closedTransitioned) break
      val tplId = segAgg.segment.workoutTemplateId ?: continue
      for (ml in segAgg.segment.frozenLoads?.muscleLoads.orEmpty()) {
        cycleStimulusByMuscle[ml.muscleId] = (cycleStimulusByMuscle[ml.muscleId] ?: 0.0) + ml.sessionLoad
      }
      val transition = BranchCycleStateMachine.onTemplateCompleted(
        openCycle = workingCycle,
        orderedTemplateIds = orderedTemplateIds,
        templateId = tplId,
        segmentId = segAgg.segment.id,
        commitLocalDate = commitDate,
        cycleStimulusByMuscle = cycleStimulusByMuscle,
        targetNonagonShares = prefs.nonagonTargetSharesMap,
        injuredMuscles = injuredMuscles,
        newOpenCycleId = "cycle_${branchId}_${nowUtc}_${UUID.randomUUID().toString().take(6)}",
      )
      bonusFlags[segAgg.segment.id] = SegmentCycleBonusFlags(
        sequentialTemplateEarned = transition.sequentialTemplateEarned,
        branchCompletionBalanceScore = transition.branchCompletionBalanceScore,
        sequentialBranchEarned = transition.sequentialBranchEarned,
      )
      if (transition.closedCycle != null && transition.newOpenCycle != null) {
        branchTemplateStore.upsertCycle(transition.closedCycle)
        branchTemplateStore.upsertCycle(transition.newOpenCycle)
        workingCycle = transition.closedCycle
        closedTransitioned = true
      } else if (transition.updatedOpenCycle != null) {
        workingCycle = transition.updatedOpenCycle
      }
    }

    if (!closedTransitioned) {
      branchTemplateStore.upsertCycle(workingCycle)
    }
    return CycleRecalcOutcome(
      cycleChanged = workingCycle != openCycle || closedTransitioned,
      bonusFlagsBySegmentId = bonusFlags,
    )
  }

  suspend fun replayCalibrationAcrossHistory(
    allCommits: List<CommitAggregate>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    versionsById: Map<String, ExerciseVersion>,
    existingCalibration: CalibrationSnapshot,
    calibrationEngine: CalibrationEngine,
    calibrationStore: CalibrationStore,
    nowUtc: Long,
    config: XpEconomyConfig,
  ) {
    val manualMsis = existingCalibration.muscleStrengthIndices.filter { it.isManualOverride }
    var state = CalibrationSnapshot(muscleStrengthIndices = manualMsis)
    val orderedSegments = allCommits
      .flatMap { agg ->
        agg.segments
          .filter { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
          .map { agg.commit.localDate to it }
      }
      .sortedWith(
        compareBy<Pair<LocalDate, CommitSegmentAggregate>> { it.first }
          .thenBy { it.second.segment.finishedAtUtc }
          .thenBy { it.second.segment.segmentIndex },
      )

    for ((date, segAgg) in orderedSegments) {
      val effectiveRirs = FinalizeSegmentStimulusHelper.resolveEffectiveRirs(segAgg, calibrationEngine, config)
      val calibInputs = FinalizeSegmentStimulusHelper.buildCalibrationInputs(
        updatedSections = segAgg.sections,
        exercisesById = exercisesById,
        versionsById = versionsById,
        effectiveRirBySetId = effectiveRirs,
      )
      if (calibInputs.isEmpty()) continue
      val contenders = FinalizationEvaluators.buildReferenceContenders13w(
        allCommits = allCommits,
        currentSegment = segAgg,
        localDate = date,
        exercisesById = exercisesById,
        priorCalib = state,
        config = config,
      )
      state = calibrationEngine.updateCalibration(
        workingSets = calibInputs,
        sentiment = segAgg.segment.overallSentiment,
        priorState = state,
        refContenders13w = contenders,
        nowUtcMillis = nowUtc,
        config = config,
      ).updatedSnapshot
    }
    calibrationStore.upsertCalibrationState(state)
  }
}
