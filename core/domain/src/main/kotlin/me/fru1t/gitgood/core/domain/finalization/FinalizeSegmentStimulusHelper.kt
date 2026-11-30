package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.datalab.CalibrationEngine
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSetInput
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.debrief.FinalizedReceipt
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSectionAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Stimulus/PR computation, calibration-input assembly, and lookup helpers for [FinalizeSegmentUseCaseImpl]. */
internal object FinalizeSegmentStimulusHelper {

  fun resolveEffectiveRirs(
    segAgg: CommitSegmentAggregate,
    calibrationEngine: CalibrationEngine,
    config: XpEconomyConfig,
  ): Map<String, Double> {
    val result = LinkedHashMap<String, Double>()
    for (secAgg in segAgg.sections) {
      for (exAgg in secAgg.exercises) {
        result += calibrationEngine.inferSetRirs(
          sets = exAgg.sets,
          explicitRirFeedback = exAgg.exercise.rirFeedback,
          effortSlider = segAgg.segment.effortSlider,
          config = config,
        )
      }
    }
    return result
  }

  fun computeStimulusAndPrs(
    segAgg: CommitSegmentAggregate,
    isSoleZeroRep: Boolean,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    allCommits: List<CommitAggregate>,
    localDate: LocalDate,
    preFinalizationCalib: CalibrationSnapshot,
    effectiveRirBySetId: Map<String, Double>,
    capacityEngine: CapacityEngine,
    config: XpEconomyConfig,
  ): List<CommitSectionAggregate> = segAgg.sections.map { secAgg ->
    val updatedExercises = secAgg.exercises.map { exAgg ->
      val version = versionsById[exAgg.exercise.exerciseVersionId]
        ?: exercisesById[exAgg.exercise.exerciseId]?.activeVersion
      val prMap = if (!isSoleZeroRep && version != null) {
        FinalizationEvaluators.evaluateSetPrFlags(
          exerciseId = exAgg.exercise.exerciseId,
          version = version,
          sets = exAgg.sets,
          allCommits = allCommits,
          targetSegmentId = segAgg.segment.id,
          targetLocalDate = localDate,
          targetFinishedAtUtc = segAgg.segment.finishedAtUtc,
          preFinalizationCalib = preFinalizationCalib,
          config = config,
        )
      } else {
        emptyMap()
      }
      val updatedSets = exAgg.sets.map { set ->
        val stimulus = if (!isSoleZeroRep && version != null) {
          capacityEngine.computeSetStimulus(
            set = set,
            version = version,
            preFinalizationCalib = preFinalizationCalib,
            effectiveRir = effectiveRirBySetId[set.id] ?: config.fallbackRir,
            config = config,
          )
        } else {
          0.0
        }
        set.copy(setStimulus = stimulus, prFlags = prMap[set.id] ?: PrFlags())
      }
      exAgg.copy(sets = updatedSets)
    }
    secAgg.copy(exercises = updatedExercises)
  }

  fun buildCalibrationInputs(
    updatedSections: List<CommitSectionAggregate>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    versionsById: Map<String, ExerciseVersion>,
    effectiveRirBySetId: Map<String, Double>,
  ): List<CalibrationSetInput> = updatedSections.flatMap { it.exercises }.flatMap { exAgg ->
    val catalog = exercisesById[exAgg.exercise.exerciseId] ?: return@flatMap emptyList()
    val version = versionsById[exAgg.exercise.exerciseVersionId] ?: catalog.activeVersion
    exAgg.sets.filter { it.attributes.isWorkingSet }.map { set ->
      CalibrationSetInput(
        set = set,
        exercise = catalog.exercise,
        version = version,
        explicitRir = exAgg.exercise.rirFeedback,
        inferredRir = effectiveRirBySetId[set.id],
        isCutShort = exAgg.exercise.isCutShort,
      )
    }
  }

  suspend fun findCommitAndSegment(
    commitStore: CommitStore,
    segmentId: String,
  ): Pair<CommitAggregate, CommitSegmentAggregate>? {
    val pendingRef = commitStore.getPendingDebriefSegments().firstOrNull { it.segmentId == segmentId }
    if (pendingRef != null) {
      val agg = commitStore.getCommitsByDate(pendingRef.localDate)
        .firstOrNull { it.commit.id == pendingRef.commitId }
      val seg = agg?.segments?.firstOrNull { it.segment.id == segmentId }
      if (agg != null && seg != null) return agg to seg
    }
    for (agg in commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))) {
      val seg = agg.segments.firstOrNull { it.segment.id == segmentId }
      if (seg != null) return agg to seg
    }
    return null
  }

  fun buildIdempotentReceipt(
    commitAgg: CommitAggregate,
    segAgg: CommitSegmentAggregate,
    isClosedSeason: Boolean,
  ): FinalizedReceipt {
    val seg = segAgg.segment
    return FinalizedReceipt(
      commitId = commitAgg.commit.id,
      segmentId = seg.id,
      localDate = commitAgg.commit.localDate,
      seasonId = commitAgg.commit.seasonId,
      isClosedSeason = isClosedSeason,
      xpDeltaTotal = 0,
      lootboxOpened = seg.lootboxOpened,
      templateCompletionStatus = seg.templateCompletionStatus,
      levelUps = emptyList(),
      prCount = segAgg.sections.flatMap { it.exercises }.flatMap { it.sets }
        .count { it.prFlags.hasAnyPr },
      capacityHighMuscles = seg.frozenLoads?.muscleLoads.orEmpty()
        .filter { it.isCapacityHigh }
        .map { it.muscleId },
    )
  }
}
