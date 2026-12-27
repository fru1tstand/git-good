package me.fru1t.gitgood.core.domain.finalization

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.character.DaySegmentXpInput
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.MultiplierInputs
import me.fru1t.gitgood.core.contracts.character.StreakState
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.TemplateMuscleBaseline
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.xp.bucketb.StreakCalculator

/** Helper functions supporting [FinalizeSegmentUseCaseImpl] to keep files concise and modular. */
internal object FinalizeSegmentHelpers {

  private const val BASELINE_EMA_ALPHA = 0.20

  suspend fun writeBackTemplateStructure(
    templateId: String,
    segAgg: CommitSegmentAggregate,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    branchTemplateStore: BranchTemplateStore,
    nowUtcMillis: Long,
  ) {
    val existing = branchTemplateStore.getTemplate(templateId) ?: return
    val oldItemsByExerciseId = existing.items
      .filter { it.exerciseId != null }
      .associateBy { it.exerciseId!! }

    var sortOrder = 0
    val newItems = mutableListOf<TemplateItem>()
    for (secAgg in segAgg.sections) {
      val supersetId = if (secAgg.section.isSupersetGroup && secAgg.exercises.size > 1) {
        "ss_${secAgg.section.id}"
      } else {
        null
      }
      for (exAgg in secAgg.exercises) {
        val ex = exAgg.exercise
        val oldItem = oldItemsByExerciseId[ex.exerciseId]
        val workingSets = exAgg.sets.filter { it.attributes.isWorkingSet }
        val warmupCount = exAgg.sets.count { it.attributes.warmup }
        val warmupFlags = exAgg.sets.map { it.attributes.warmup }
        val targetWorkingCount = workingSets.size.coerceAtLeast(1)

        newItems += TemplateItem(
          id = oldItem?.id ?: "${templateId}_item_${sortOrder}_$nowUtcMillis",
          templateId = templateId,
          sortOrder = sortOrder++,
          itemType = TemplateItemType.EXACT_EXERCISE,
          exerciseId = ex.exerciseId,
          customSectionTitle = ex.customSectionTitle,
          targetSetCount = targetWorkingCount,
          reactiveGoalMin = oldItem?.reactiveGoalMin ?: 8,
          reactiveGoalMax = oldItem?.reactiveGoalMax ?: 12,
          warmupSetCount = warmupCount,
          warmupFlags = warmupFlags,
          restSecondsOverride = ex.restSecondsUsed,
          supersetGroupId = supersetId,
          targetZone = exAgg.sets.firstOrNull { it.targetZone != null }?.targetZone ?: oldItem?.targetZone,
        )
      }
    }
    if (newItems.isEmpty()) return

    val updatedTemplate = WorkoutTemplateWithItems(
      template = existing.template.copy(updatedAtUtc = nowUtcMillis),
      items = newItems,
    )
    branchTemplateStore.upsertTemplate(updatedTemplate)

    // Preserve retained (Template, muscle) baselines; drop baselines for removed muscles.
    val retainedMuscles = BranchBalanceCalculator.deriveTargetedMuscles(newItems, exercisesById).toSet()
    val existingBaselines = branchTemplateStore.getTemplateMuscleBaselines(templateId)
    val retainedBaselines = existingBaselines.filter { it.muscleId in retainedMuscles }
    if (retainedBaselines.size != existingBaselines.size) {
      branchTemplateStore.upsertTemplateMuscleBaselines(templateId, retainedBaselines)
    }
  }

  suspend fun updateTemplateBaselines(
    templateId: String,
    targetedMuscles: Set<MajorMuscleGroup>,
    sessionMuscleLoads: Map<MajorMuscleGroup, Double>,
    existingBaselines: List<TemplateMuscleBaseline>,
    isDeloadActive: Boolean,
    isSoleZeroRep: Boolean,
    branchTemplateStore: BranchTemplateStore,
    nowUtcMillis: Long,
  ) {
    if (isSoleZeroRep || sessionMuscleLoads.values.sum() <= 0.0) return
    val byMuscle = existingBaselines.associateBy { it.muscleId }.toMutableMap()
    val allMuscles = (targetedMuscles + byMuscle.keys)
    var changed = false

    for (muscle in allMuscles) {
      val actual = sessionMuscleLoads[muscle] ?: 0.0
      val prior = byMuscle[muscle]
      if (prior == null && muscle in targetedMuscles && actual > 0.0) {
        byMuscle[muscle] = TemplateMuscleBaseline(
          templateId = templateId,
          muscleId = muscle,
          expectedLoad = actual,
          qualifyingSessionCount = 1,
          updatedAtUtc = nowUtcMillis,
        )
        changed = true
      } else if (prior != null && !isDeloadActive && actual > 0.0) {
        val nextLoad = (1.0 - BASELINE_EMA_ALPHA) * prior.expectedLoad + BASELINE_EMA_ALPHA * actual
        byMuscle[muscle] = prior.copy(
          expectedLoad = nextLoad,
          qualifyingSessionCount = prior.qualifyingSessionCount + 1,
          updatedAtUtc = nowUtcMillis,
        )
        changed = true
      }
    }
    if (changed) {
      branchTemplateStore.upsertTemplateMuscleBaselines(templateId, byMuscle.values.toList())
    }
  }

  suspend fun loadAllLedgerEntriesForDate(
    ledgerStore: LedgerStore,
    localDate: LocalDate,
  ): List<LedgerEntry> {
    val result = mutableListOf<LedgerEntry>()
    var cursor: PageCursor? = null
    while (true) {
      val page = ledgerStore.getLedgerPage(cursor = cursor, limit = 50)
      for (entry in page.items) {
        if (entry.localDate == localDate) result += entry
      }
      if (!page.hasMore || page.nextCursor == null) break
      cursor = page.nextCursor
    }
    return result
  }

  suspend fun buildStreakAndMultipliers(
    localDate: LocalDate,
    prefs: UserPreferences,
    allCommits: List<CommitAggregate>,
    derivedCacheStore: DerivedCacheStore,
    injuredMuscles: Set<MajorMuscleGroup>,
    config: XpEconomyConfig,
  ): Pair<StreakState, MultiplierInputs> {
    val windowStart = localDate.minusDays(42)
    val qualifyingDays42d = allCommits
      .filter { agg ->
        !agg.commit.localDate.isBefore(windowStart) &&
          agg.commit.localDate.isBefore(localDate) &&
          agg.segments.any { seg ->
            seg.segment.finalizationStatus == FinalizationStatus.FINALIZED &&
              StreakCalculator.isQualifyingStreakDay(
                seg.sections.flatMap { it.exercises }.flatMap { it.sets },
              )
          }
      }
      .map { it.commit.localDate }
      .distinct()

    val lastActiveDate = allCommits
      .filter { agg ->
        !agg.commit.localDate.isAfter(localDate) &&
          agg.segments.any { seg ->
            seg.segment.finalizationStatus == FinalizationStatus.FINALIZED &&
              StreakCalculator.isQualifyingStreakDay(
                seg.sections.flatMap { it.exercises }.flatMap { it.sets },
              )
          }
      }
      .maxOfOrNull { it.commit.localDate }

    val freeRestAllowed = StreakCalculator.deriveFreeRestAllowed(qualifyingDays42d.size, config)
    val streakState = StreakState(
      effectiveStreak = prefs.effectiveStreakRaw,
      consecutiveMissedDays = prefs.consecutiveMissedDays,
      freeRestAllowed = freeRestAllowed,
      freeRestRemaining = freeRestAllowed,
      lastActiveLocalDate = lastActiveDate,
    )

    val latestSnaps = derivedCacheStore.getLatestSnapshots()
    val caps = latestSnaps.associate { it.muscleId to it.capacity42d }
    val activeMuscles = MajorMuscleGroup.entries.filter { it !in injuredMuscles }
    val activeMuscleRatio = if (activeMuscles.isNotEmpty() &&
      activeMuscles.all { (caps[it] ?: 0.0) >= config.activeMuscleCapacityThreshold }
    ) {
      val sorted = activeMuscles.map { (caps[it] ?: 0.0).coerceAtLeast(0.0) }.sorted()
      val median = if (sorted.size % 2 == 1) {
        sorted[sorted.size / 2]
      } else {
        (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2.0
      }
      if (median > 0.0) sorted.first() / median else 0.0
    } else {
      0.0
    }

    val consecutiveOverload = allCommits
      .filter { it.commit.localDate.isBefore(localDate) }
      .sortedByDescending { it.commit.localDate }
      .takeWhile { agg ->
        agg.segments.any { seg ->
          seg.segment.finalizationStatus == FinalizationStatus.FINALIZED &&
            seg.sections.flatMap { it.exercises }.flatMap { it.sets }.any { it.prFlags.hasAnyPr }
        }
      }
      .size

    return streakState to MultiplierInputs(
      activeMuscleRatio = activeMuscleRatio,
      consecutiveOverloadCommits = consecutiveOverload,
    )
  }

  fun isFirstCommitOfWeek(
    commitDate: LocalDate,
    weekStartDay: DayOfWeek,
    allCommits: List<CommitAggregate>,
    targetSegmentId: String,
    hasQualifyingWorkingSet: Boolean,
  ): Boolean {
    if (!hasQualifyingWorkingSet) return false
    val weekStart = commitDate.with(TemporalAdjusters.previousOrSame(weekStartDay))
    return allCommits.none { agg ->
      val d = agg.commit.localDate
      !d.isBefore(weekStart) && d.isBefore(commitDate) &&
        agg.segments.any { seg ->
          seg.segment.id != targetSegmentId &&
            seg.segment.finalizationStatus == FinalizationStatus.FINALIZED &&
            StreakCalculator.isQualifyingStreakDay(
              seg.sections.flatMap { it.exercises }.flatMap { it.sets },
            )
        }
    }
  }

  fun toDaySegmentXpInput(
    segAgg: CommitSegmentAggregate,
    versionsById: Map<String, ExerciseVersion>,
    expectedMuscleLoads: Map<MajorMuscleGroup, Double>,
    expectedSystemicLoad: Double?,
    sequentialTemplateEarned: Boolean = false,
    branchCompletionBalanceScore: Double? = null,
    sequentialBranchEarned: Boolean = false,
    isFirstCommitOfWeek: Boolean = false,
  ): DaySegmentXpInput {
    val exercises = segAgg.sections.flatMap { it.exercises }.map { it.exercise }
    val setsByExerciseId = segAgg.sections
      .flatMap { it.exercises }
      .associate { it.exercise.id to it.sets }
    val muscleLoads = segAgg.segment.frozenLoads?.muscleLoads
      ?.associate { it.muscleId to it.sessionLoad }
      .orEmpty()
    val capacityHighs = segAgg.segment.frozenLoads?.muscleLoads
      ?.filter { it.isCapacityHigh }
      ?.mapTo(LinkedHashSet()) { it.muscleId }
      .orEmpty()

    return DaySegmentXpInput(
      segment = segAgg.segment,
      exercises = exercises,
      setsByExerciseId = setsByExerciseId,
      versionsById = versionsById,
      muscleLoads = muscleLoads,
      expectedMuscleLoads = expectedMuscleLoads,
      systemicLoad = segAgg.segment.frozenLoads?.systemicLoad ?: 0.0,
      expectedSystemicLoad = expectedSystemicLoad,
      capacityHighMuscles = capacityHighs,
      sequentialTemplateEarned = sequentialTemplateEarned,
      branchCompletionBalanceScore = branchCompletionBalanceScore,
      sequentialBranchEarned = sequentialBranchEarned,
      isFirstCommitOfWeek = isFirstCommitOfWeek,
    )
  }
}
