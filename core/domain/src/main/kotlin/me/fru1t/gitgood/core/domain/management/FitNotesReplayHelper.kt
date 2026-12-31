package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.XpLedgerEngine
import me.fru1t.gitgood.core.contracts.datalab.CalibrationEngine
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.history.FitNotesSupersetGroup
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutComment
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutTimeSession
import me.fru1t.gitgood.core.contracts.history.ImportExerciseMapping
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.domain.finalization.FinalizationEvaluators
import me.fru1t.gitgood.core.domain.finalization.FinalizeSegmentHelpers
import me.fru1t.gitgood.core.domain.finalization.FinalizeSegmentStimulusHelper
import me.fru1t.gitgood.core.model.BodyweightEff
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.XpEconomyConfig

internal data class DayReplayOutcome(
  val updatedCalibration: CalibrationSnapshot,
  val setsCount: Int,
  val commentsCount: Int,
  val hadTimedSession: Boolean,
)

/** Per-day atomic commit/stimulus/calibration/XP replay helper for [ImportFitNotesUseCaseImpl]. */
internal object FitNotesReplayHelper {

  private const val DEFAULT_IMPORT_DURATION_MS = 45L * 60_000L
  private const val DEFAULT_IMPORT_EFFORT = EffortLevelSpec.NEUTRAL

  suspend fun replayDay(
    date: LocalDate,
    dayRows: List<Pair<IndexedFitNotesRow, String>>,
    dayTime: FitNotesWorkoutTimeSession?,
    dayComments: List<FitNotesWorkoutComment>,
    daySupersets: List<FitNotesSupersetGroup>,
    warmupRowKeys: Set<String>,
    allBwRecords: List<BodyweightRecord>,
    existingCommits: MutableList<CommitAggregate>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    versionsById: Map<String, ExerciseVersion>,
    calibState: CalibrationSnapshot,
    currentSeason: SeasonId,
    offsetMin: Int,
    zoneId: String,
    zoneOffset: ZoneOffset,
    prefs: UserPreferences,
    commitStore: CommitStore,
    branchTemplateStore: BranchTemplateStore,
    recoveryStore: RecoveryStore,
    derivedCacheStore: DerivedCacheStore,
    ledgerStore: LedgerStore,
    capacityEngine: CapacityEngine,
    calibrationEngine: CalibrationEngine,
    xpLedgerEngine: XpLedgerEngine,
    config: XpEconomyConfig,
    presetsById: Map<String, StationPreset> = emptyMap(),
    exerciseMappings: Map<String, ImportExerciseMapping> = emptyMap(),
  ): DayReplayOutcome {
    val startedAtUtc = dayTime?.startedAtUtc
      ?: date.atTime(12, 0).toInstant(zoneOffset).toEpochMilli()
    val elapsedMs = dayTime?.elapsedDurationMs ?: DEFAULT_IMPORT_DURATION_MS
    val finishedAtUtc = dayTime?.endedAtUtc ?: (startedAtUtc + elapsedMs)

    val workoutComment = dayComments
      .map { it.comment.trim() }
      .filter { it.isNotEmpty() }
      .joinToString("\n")
      .takeIf { it.isNotEmpty() }

    val existingCommit = existingCommits.firstOrNull {
      it.commit.localDate == date &&
        it.commit.utcOffsetMinutes == offsetMin &&
        it.commit.ianaZoneId == zoneId
    }
    val commitId = existingCommit?.commit?.id
      ?: "commit_fn_${date}_${UUID.randomUUID().toString().take(8)}"
    val segmentIndex = existingCommit?.segments?.size ?: 0
    val segmentId = "${commitId}_seg_${segmentIndex}_${UUID.randomUUID().toString().take(6)}"

    val bwEffKg = BodyweightEff.compute(date, allBwRecords)?.bwEffKg
    val groupSets = daySupersets.map { grp ->
      grp.exerciseNamesInOrder.mapTo(HashSet()) { it.trim().lowercase() }
    }
    val sections = FitNotesSectionBuilder.buildSectionsForDay(
      dayRows = dayRows,
      segmentId = segmentId,
      exercisesById = exercisesById,
      supersetGroups = groupSets,
      warmupRowKeys = warmupRowKeys,
      bwEffKg = bwEffKg,
      defaultRestSeconds = XpEconomyConfig.Default.fallbackRestSeconds,
      completedAtUtc = finishedAtUtc,
      presetsById = presetsById,
      exerciseMappings = exerciseMappings,
      unitSystem = prefs.unitSystem,
    )

    val targetSeason = SeasonId.fromLocalDate(date)
    val countsTowardSeasonal = (targetSeason == currentSeason)
    val recovery = FinalizationEvaluators.resolveActiveRecovery(
      localDate = date,
      windows = recoveryStore.getWindowsOverlapping(date.minusDays(60), date),
    )
    val rawSeg = CommitSegmentAggregate(
      segment = CommitSegment(
        id = segmentId,
        commitId = commitId,
        segmentIndex = segmentIndex,
        originType = OriginType.IMPORT,
        effortSlider = DEFAULT_IMPORT_EFFORT,
        debriefNote = workoutComment,
        startedAtUtc = startedAtUtc,
        finishedAtUtc = finishedAtUtc,
        elapsedDurationMs = elapsedMs,
        templateCompletionStatus = TemplateCompletionStatus.NOT_APPLICABLE,
        finalizationStatus = FinalizationStatus.FINALIZED,
        lootboxOpened = true,
      ),
      sections = sections,
    )
    val recomputed = HistoryMutationHelpers.recomputeSegmentStimulusAndLoads(
      segAgg = rawSeg,
      localDate = date,
      allCommits = existingCommits,
      exercisesById = exercisesById,
      versionsById = versionsById,
      preFinalizationCalib = calibState,
      recovery = recovery,
      branchTemplateStore = branchTemplateStore,
      capacityEngine = capacityEngine,
      calibrationEngine = calibrationEngine,
      config = config,
    )
    val effectiveRirs = FinalizeSegmentStimulusHelper.resolveEffectiveRirs(
      recomputed.updatedSegment, calibrationEngine, config,
    )
    val calibInputs = FinalizeSegmentStimulusHelper.buildCalibrationInputs(
      updatedSections = recomputed.updatedSegment.sections,
      exercisesById = exercisesById,
      versionsById = versionsById,
      effectiveRirBySetId = effectiveRirs,
    )
    val contenders = FinalizationEvaluators.buildReferenceContenders13w(
      allCommits = existingCommits,
      currentSegment = recomputed.updatedSegment,
      localDate = date,
      exercisesById = exercisesById,
      priorCalib = calibState,
      config = config,
    )
    val calibUpdate = calibrationEngine.updateCalibration(
      workingSets = calibInputs,
      sentiment = null,
      priorState = calibState,
      refContenders13w = contenders,
      nowUtcMillis = finishedAtUtc,
      config = config,
    )
    val finalSeg = recomputed.updatedSegment.copy(
      segment = recomputed.updatedSegment.segment.copy(frozenCalibrationDiff = calibUpdate.diff),
    )
    val updatedCommit = if (existingCommit != null) {
      existingCommit.copy(segments = existingCommit.segments + finalSeg)
    } else {
      CommitAggregate(
        commit = Commit(
          id = commitId,
          localDate = date,
          timestampUtc = startedAtUtc,
          createdAtUtc = finishedAtUtc,
          utcOffsetMinutes = offsetMin,
          ianaZoneId = zoneId,
          seasonId = targetSeason,
          note = workoutComment,
        ),
        segments = listOf(finalSeg),
      )
    }
    commitStore.upsertCommitAggregate(updatedCommit)
    existingCommits.removeAll { it.commit.id == commitId }
    existingCommits.add(updatedCommit)

    val priorDayLedger = FinalizeSegmentHelpers.loadAllLedgerEntriesForDate(ledgerStore, date)
    val dayInputs = HistoryMutationHelpers.buildDaySegmentInputs(
      localDate = date,
      commits = existingCommits,
      versionsById = versionsById,
      branchTemplateStore = branchTemplateStore,
      bonusFlagsBySegmentId = emptyMap(),
      prefs = prefs,
    )
    val (streakState, multipliers) = FinalizeSegmentHelpers.buildStreakAndMultipliers(
      localDate = date,
      prefs = prefs,
      allCommits = existingCommits,
      derivedCacheStore = derivedCacheStore,
      injuredMuscles = recovery.injuredMuscles,
      config = config,
    )
    val xpResult = xpLedgerEngine.computeDayAggregationDelta(
      localDate = date,
      seasonId = targetSeason,
      countsTowardSeasonal = countsTowardSeasonal,
      dayFinalizedSegments = dayInputs,
      priorDayLedger = priorDayLedger,
      streakState = streakState,
      multipliers = multipliers,
      nowUtcMillis = finishedAtUtc,
      config = config,
    )
    ledgerStore.appendEntries(xpResult.newLedgerEntries)

    return DayReplayOutcome(
      updatedCalibration = calibUpdate.updatedSnapshot,
      setsCount = dayRows.size,
      commentsCount = if (workoutComment != null) 1 else 0,
      hadTimedSession = dayTime != null,
    )
  }
}
