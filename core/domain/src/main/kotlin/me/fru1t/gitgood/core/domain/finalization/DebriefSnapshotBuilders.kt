package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.XpLedgerEngine
import me.fru1t.gitgood.core.contracts.character.XpTotalsSnapshot
import me.fru1t.gitgood.core.contracts.debrief.ExerciseDiffItem
import me.fru1t.gitgood.core.contracts.debrief.LevelUpEvent
import me.fru1t.gitgood.core.contracts.debrief.LootChestSummary
import me.fru1t.gitgood.core.contracts.debrief.LootItemCategory
import me.fru1t.gitgood.core.contracts.debrief.LootLineItem
import me.fru1t.gitgood.core.contracts.debrief.MuscleDiffItem
import me.fru1t.gitgood.core.contracts.debrief.TemplateCompletionResult
import me.fru1t.gitgood.core.contracts.debrief.WorkoutDiffSummary
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.XpBucket

/** Helpers constructing finalized workout diffs, template results, and Loot Chest summaries. */
internal object DebriefSnapshotBuilders {

  suspend fun buildTemplateResult(
    segAgg: CommitSegmentAggregate,
    templateName: String?,
    branchTemplateStore: BranchTemplateStore,
  ): TemplateCompletionResult? {
    val seg = segAgg.segment
    val tplId = seg.workoutTemplateId ?: return null
    val openCycle = seg.branchId?.let { branchTemplateStore.getOpenCycle(it) }
    val matchesCycle = openCycle?.cycle?.id == seg.cycleId
    return TemplateCompletionResult(
      templateId = tplId,
      templateName = templateName ?: tplId,
      status = seg.templateCompletionStatus,
      branchId = seg.branchId,
      cycleId = seg.cycleId,
      cycleSequenceIntact = if (matchesCycle) openCycle?.cycle?.sequenceIntact else null,
      cycleClosed = seg.cycleId != null && !matchesCycle,
      cycleCompletionBonusAwarded = false,
    )
  }

  suspend fun buildWorkoutDiff(
    commitAgg: CommitAggregate,
    segAgg: CommitSegmentAggregate,
    commitStore: CommitStore,
  ): WorkoutDiffSummary {
    val priorCommits = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))
      .filter { it.commit.localDate.isBefore(commitAgg.commit.localDate) }
      .sortedByDescending { it.commit.localDate }

    val exerciseDiffs = segAgg.sections.flatMap { it.exercises }.map { exAgg ->
      val working = exAgg.sets.filter { it.attributes.isWorkingSet }
      val currentVol = working.sumOf { it.effectiveLoadSi * effectiveReactive(it) }
      val priorVol = priorCommits
        .flatMap { it.segments }
        .filter { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
        .flatMap { it.sections }
        .flatMap { it.exercises }
        .firstOrNull { it.exercise.exerciseId == exAgg.exercise.exerciseId }
        ?.sets?.filter { it.attributes.isWorkingSet }
        ?.sumOf { it.effectiveLoadSi * effectiveReactive(it) }
      val deltaPct = priorVol?.takeIf { it > 0.0 }?.let { ((currentVol - it) / it) * 100.0 }
      val bestSet = working.maxByOrNull { it.effectiveLoadSi * effectiveReactive(it) }
      ExerciseDiffItem(
        exerciseId = exAgg.exercise.exerciseId,
        canonicalName = exAgg.exercise.canonicalNameSnapshot,
        currentVolumeSi = currentVol,
        baselineVolumeSi = priorVol,
        volumeDeltaPct = deltaPct,
        bestSetSummary = bestSet?.let { "${it.effectiveLoadSi} kg x ${effectiveReactive(it)}" },
        prTypes = working.flatMapTo(LinkedHashSet()) { it.prFlags.types },
      )
    }

    val muscleDiffs = segAgg.segment.frozenLoads?.muscleLoads.orEmpty().map { load ->
      val deltaPct = load.expectedLoad?.takeIf { it > 0.0 }?.let {
        ((load.sessionLoad - it) / it) * 100.0
      }
      MuscleDiffItem(
        muscleId = load.muscleId,
        currentLoad = load.sessionLoad,
        baselineLoad = load.expectedLoad,
        deltaPct = deltaPct,
      )
    }

    val allWorking = segAgg.sections.flatMap { it.exercises }.flatMap { it.sets }
      .filter { it.attributes.isWorkingSet }
    return WorkoutDiffSummary(
      exerciseDiffs = exerciseDiffs,
      muscleDiffs = muscleDiffs,
      totalEffectiveTonnageSi = allWorking.sumOf { it.effectiveLoadSi * effectiveReactive(it) },
      totalWorkingSets = allWorking.size,
      totalCardioDistanceSi = 0.0,
    )
  }

  suspend fun buildLootChest(
    commitAgg: CommitAggregate,
    segAgg: CommitSegmentAggregate,
    ledgerStore: LedgerStore,
    xpLedgerEngine: XpLedgerEngine,
  ): LootChestSummary {
    val entries = ledgerStore.getEntriesForCommit(commitAgg.commit.id)
      .filter { it.segmentId == segAgg.segment.id }
    val bucketA = entries.filter { it.bucket == XpBucket.A }.map { it.toLootItem() }
    val bucketB = entries.filter { it.bucket == XpBucket.B }.map { it.toLootItem() }
    val totalsAfter = ledgerStore.getTotalsByMuscleAndSeason(commitAgg.commit.seasonId)
    val levelUps = computeLevelUps(totalsAfter, entries, xpLedgerEngine)
    val deltaNote = if (commitAgg.segments.size > 1) {
      "Same-day delta XP (Segment ${segAgg.segment.segmentIndex + 1} of ${commitAgg.segments.size} on ${commitAgg.commit.localDate})."
    } else {
      null
    }

    return LootChestSummary(
      totalXpDelta = entries.sumOf { it.xpDelta },
      bucketA = bucketA,
      bucketB = bucketB,
      deltaNote = deltaNote,
      levelUps = levelUps,
    )
  }

  private fun computeLevelUps(
    totalsAfter: XpTotalsSnapshot,
    segmentEntries: List<LedgerEntry>,
    xpLedgerEngine: XpLedgerEngine,
  ): List<LevelUpEvent> {
    val events = mutableListOf<LevelUpEvent>()
    val athleteAll = segmentEntries.sumOf { it.xpDelta }
    val athleteSeasonal = segmentEntries.filter { it.countsTowardSeasonal }.sumOf { it.xpDelta }
    checkLevelUp(LevelTrack.SEASONAL_ATHLETE, null, totalsAfter.athleteSeasonalXp, athleteSeasonal, xpLedgerEngine, events)
    checkLevelUp(LevelTrack.LIFETIME_ATHLETE, null, totalsAfter.athleteLifetimeXp, athleteAll, xpLedgerEngine, events)
    for (muscle in MajorMuscleGroup.entries) {
      val mAll = segmentEntries.filter { it.bucket == XpBucket.A && it.muscleId == muscle }.sumOf { it.xpDelta }
      val mSeasonal = segmentEntries
        .filter { it.bucket == XpBucket.A && it.muscleId == muscle && it.countsTowardSeasonal }
        .sumOf { it.xpDelta }
      checkLevelUp(LevelTrack.SEASONAL_MUSCLE, muscle, totalsAfter.muscleSeasonalXp[muscle] ?: 0, mSeasonal, xpLedgerEngine, events)
      checkLevelUp(LevelTrack.LIFETIME_MUSCLE, muscle, totalsAfter.muscleLifetimeXp[muscle] ?: 0, mAll, xpLedgerEngine, events)
    }
    return events
  }

  private fun checkLevelUp(
    track: LevelTrack,
    muscleId: MajorMuscleGroup?,
    afterXp: Int,
    deltaXp: Int,
    xpLedgerEngine: XpLedgerEngine,
    out: MutableList<LevelUpEvent>,
  ) {
    if (deltaXp <= 0) return
    val beforeLevel = xpLedgerEngine.computeLevelFromXp((afterXp - deltaXp).coerceAtLeast(0), track).level
    val afterLevel = xpLedgerEngine.computeLevelFromXp(afterXp.coerceAtLeast(0), track).level
    if (afterLevel > beforeLevel) {
      out += LevelUpEvent(track = track, muscleId = muscleId, previousLevel = beforeLevel, newLevel = afterLevel)
    }
  }

  private fun LedgerEntry.toLootItem(): LootLineItem = LootLineItem(
    label = description,
    xpAmount = xpDelta,
    bucket = bucket,
    muscleId = muscleId,
    category = when (sourceType) {
      LedgerSourceType.ACHIEVEMENT -> LootItemCategory.ACHIEVEMENT
      else -> if (bucket == XpBucket.A) LootItemCategory.BASE_STIMULUS else LootItemCategory.OTHER
    },
  )

  fun effectiveReactive(set: CommitSet): Int =
    if (set.isUnilateralSplit && set.actualReactiveLeft != null && set.actualReactiveRight != null) {
      minOf(set.actualReactiveLeft!!, set.actualReactiveRight!!)
    } else {
      set.rawReactive
    }
}
