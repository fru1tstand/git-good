package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.XpLedgerEngine
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.debrief.DebriefSnapshot
import me.fru1t.gitgood.core.contracts.debrief.MuscleLoadPercentItem
import me.fru1t.gitgood.core.contracts.debrief.ObserveDebriefUseCase
import me.fru1t.gitgood.core.contracts.debrief.UnansweredRirItem
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.domain.analytics.AnalyticsSharedHelpers
import me.fru1t.gitgood.core.domain.workout.WorkoutAnalyticsHelpers
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.OriginType

/**
 * Streams the live `PENDING_DEBRIEF` or frozen `FINALIZED` [DebriefSnapshot] for a
 * `(commitId, segmentId)` pair (`View 12`).
 */
class ObserveDebriefUseCaseImpl @Inject constructor(
  private val commitStore: CommitStore,
  private val branchTemplateStore: BranchTemplateStore,
  private val ledgerStore: LedgerStore,
  private val xpLedgerEngine: XpLedgerEngine,
  private val exerciseStore: ExerciseStore,
  private val derivedCacheStore: DerivedCacheStore,
  private val preferencesStore: PreferencesStore,
  private val capacityEngine: CapacityEngine,
  private val calibrationStore: CalibrationStore,
  private val bodyweightStore: BodyweightStore,
  private val dispatchers: DispatcherProvider,
) : ObserveDebriefUseCase {

  override fun observe(commitId: String, segmentId: String): Flow<DebriefSnapshot?> =
    commitStore.observeCommitDetail(commitId)
      .map { commitAgg ->
        val segAgg = commitAgg?.segments?.firstOrNull { it.segment.id == segmentId }
          ?: return@map null
        buildSnapshot(commitAgg, segAgg)
      }
      .flowOn(dispatchers.default)

  private suspend fun buildSnapshot(
    commitAgg: CommitAggregate,
    segAgg: CommitSegmentAggregate,
  ): DebriefSnapshot {
    val seg = segAgg.segment
    val exercises = segAgg.sections.flatMap { it.exercises }
    val workingSets = exercises.flatMap { it.sets }.filter { it.attributes.isWorkingSet }
    val totalReps = workingSets.sumOf { DebriefSnapshotBuilders.effectiveReactive(it) }
    val isSoleZeroRep = workingSets.isNotEmpty() &&
      workingSets.all { DebriefSnapshotBuilders.effectiveReactive(it) <= 0 }

    val rirItems = exercises.mapNotNull { exAgg ->
      val exWorkingCount = exAgg.sets.count { it.attributes.isWorkingSet }
      if (exWorkingCount == 0) return@mapNotNull null
      UnansweredRirItem(
        commitExerciseId = exAgg.exercise.id,
        exerciseId = exAgg.exercise.exerciseId,
        canonicalName = exAgg.exercise.canonicalNameSnapshot,
        customSectionTitle = exAgg.exercise.customSectionTitle,
        workingSetsCount = exWorkingCount,
        selectedRir = exAgg.exercise.rirFeedback,
      )
    }

    val templateName = seg.workoutTemplateId?.let {
      branchTemplateStore.getTemplate(it)?.template?.name
    }
    val canUpdateTemplate = seg.originType == OriginType.TEMPLATE && seg.workoutTemplateId != null

    if (seg.finalizationStatus != FinalizationStatus.FINALIZED) {
      return DebriefSnapshot(
        commitId = commitAgg.commit.id,
        segmentId = seg.id,
        segmentIndex = seg.segmentIndex,
        totalSegmentsInCommit = commitAgg.segments.size,
        availableSegmentIds = commitAgg.segments.map { it.segment.id },
        localDate = commitAgg.commit.localDate,
        originType = seg.originType,
        finalizationStatus = seg.finalizationStatus,
        lootboxOpened = seg.lootboxOpened,
        unansweredRirExercises = rirItems,
        overallSentiment = seg.overallSentiment,
        debriefNote = seg.debriefNote,
        updateTemplateRequested = seg.updateTemplateRequested,
        canUpdateTemplate = canUpdateTemplate,
        workoutTemplateId = seg.workoutTemplateId,
        workoutTemplateName = templateName,
        elapsedDurationMs = seg.elapsedDurationMs,
        workingSetsCount = workingSets.size,
        totalCompletedReps = totalReps,
        isSoleZeroRepCommit = isSoleZeroRep,
        seasonId = commitAgg.commit.seasonId,
      )
    }

    val frozenLoads = seg.frozenLoads
    val musclePercents = frozenLoads?.muscleLoads.orEmpty().map { load ->
      val pct = load.expectedLoad?.takeIf { it > 0.0 }?.let { (load.sessionLoad / it) * 100.0 }
      MuscleLoadPercentItem(
        muscleId = load.muscleId,
        sessionLoad = load.sessionLoad,
        expectedLoad = load.expectedLoad,
        percentOfExpected = pct,
        isCapacityHigh = load.isCapacityHigh,
      )
    }
    val systemicRatio = frozenLoads?.expectedSystemicLoad?.takeIf { it > 0.0 }?.let {
      frozenLoads.systemicLoad / it
    }
    val capacityHighMuscles = frozenLoads?.muscleLoads.orEmpty()
      .filter { it.isCapacityHigh }
      .map { it.muscleId }

    val allCommits = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))
    val allExercises = exerciseStore.getAllExercises()
    val exercisesById = allExercises.associateBy { it.exercise.uuid }
    val versionsById = AnalyticsSharedHelpers.resolveVersionsById(
      exerciseStore = exerciseStore,
      allExercises = allExercises,
      commits = allCommits,
    )
    val templateResult = DebriefSnapshotBuilders.buildTemplateResult(
      segAgg = segAgg,
      templateName = templateName,
      branchTemplateStore = branchTemplateStore,
    )
    val (muscleStaminaUsage, subRegionShift) = DebriefStaminaCalculator.computeStaminaAndSubRegionShift(
      commitAgg = commitAgg,
      segAgg = segAgg,
      allCommits = allCommits,
      versionsById = versionsById,
      exercisesById = exercisesById,
      derivedCacheStore = derivedCacheStore,
      capacityEngine = capacityEngine,
    )
    val lootChest = DebriefSnapshotBuilders.buildLootChest(
      commitAgg = commitAgg,
      segAgg = segAgg,
      allCommits = allCommits,
      versionsById = versionsById,
      templateResult = templateResult,
      ledgerStore = ledgerStore,
      derivedCacheStore = derivedCacheStore,
      preferencesStore = preferencesStore,
      xpLedgerEngine = xpLedgerEngine,
    )
    val nonagonShares = DebriefNonagonShareHelper.computeShares(
      commitDate = commitAgg.commit.localDate,
      derivedCacheStore = derivedCacheStore,
      preferencesStore = preferencesStore,
      capacityEngine = capacityEngine,
    )

    val currentCalib = calibrationStore.getAllCalibrationState()
    val bwEffKg = WorkoutAnalyticsHelpers.computeBodyweightEffKg(
      bodyweightStore = bodyweightStore,
      targetDate = commitAgg.commit.localDate,
    )

    return DebriefSnapshot(
      commitId = commitAgg.commit.id,
      segmentId = seg.id,
      segmentIndex = seg.segmentIndex,
      totalSegmentsInCommit = commitAgg.segments.size,
      availableSegmentIds = commitAgg.segments.map { it.segment.id },
      localDate = commitAgg.commit.localDate,
      originType = seg.originType,
      finalizationStatus = seg.finalizationStatus,
      lootboxOpened = seg.lootboxOpened,
      unansweredRirExercises = rirItems,
      overallSentiment = seg.overallSentiment,
      debriefNote = seg.debriefNote,
      updateTemplateRequested = seg.updateTemplateRequested,
      canUpdateTemplate = canUpdateTemplate,
      workoutTemplateId = seg.workoutTemplateId,
      workoutTemplateName = templateName,
      elapsedDurationMs = seg.elapsedDurationMs,
      workingSetsCount = workingSets.size,
      totalCompletedReps = totalReps,
      isSoleZeroRepCommit = isSoleZeroRep,
      workoutDiff = DebriefSnapshotBuilders.buildWorkoutDiff(
        commitAgg = commitAgg,
        segAgg = segAgg,
        commitStore = commitStore,
        versionsById = versionsById,
        exercisesById = exercisesById,
        currentCalib = currentCalib,
        bwEffKg = bwEffKg,
      ),
      muscleLoadPercents = musclePercents,
      systemicRatio = systemicRatio,
      capacityHighMuscles = capacityHighMuscles,
      templateCompletionResult = templateResult,
      subRegionShift = subRegionShift,
      lootChestItems = lootChest,
      calibrationDiff = seg.frozenCalibrationDiff,
      seasonId = commitAgg.commit.seasonId,
      muscleStaminaUsage = muscleStaminaUsage,
      nonagonBeforeShares = nonagonShares.beforeShares,
      nonagonAfterShares = nonagonShares.afterShares,
      nonagonTargetShares = nonagonShares.targetShares,
    )
  }
}
