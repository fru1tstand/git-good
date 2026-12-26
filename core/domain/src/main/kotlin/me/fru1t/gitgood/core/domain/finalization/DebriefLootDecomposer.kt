package me.fru1t.gitgood.core.domain.finalization

import kotlin.math.floor
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.debrief.LootItemCategory
import me.fru1t.gitgood.core.contracts.debrief.LootLineItem
import me.fru1t.gitgood.core.contracts.debrief.TemplateCompletionResult
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitExerciseAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.xp.bucketa.BucketACalculationResult
import me.fru1t.gitgood.engine.xp.bucketa.BucketACalculator
import me.fru1t.gitgood.engine.xp.bucketa.BucketAMuscleBreakdown
import me.fru1t.gitgood.engine.xp.bucketb.BucketBBonusCalculator
import me.fru1t.gitgood.engine.xp.bucketb.DayBucketBBreakdown
import me.fru1t.gitgood.engine.xp.bucketb.StreakCalculator

/**
 * View-time decomposer splitting persisted Bucket A & B [LedgerEntry] rows into itemized
 * [LootLineItem] cards while enforcing exact Hamilton integer sum parity (`totalXpDelta`).
 */
internal object DebriefLootDecomposer {

  private data class RawLootItem(
    val label: String,
    val subtitle: String,
    val bucket: XpBucket,
    val muscleId: MajorMuscleGroup?,
    val category: LootItemCategory,
    val rawXp: Double,
  )

  suspend fun decompose(
    commitAgg: CommitAggregate,
    segAgg: CommitSegmentAggregate,
    segmentEntries: List<LedgerEntry>,
    allCommits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    prefs: UserPreferences,
    derivedCacheStore: DerivedCacheStore,
    templateResult: TemplateCompletionResult?,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Pair<List<LootLineItem>, List<LootLineItem>> {
    if (segmentEntries.sumOf { it.xpDelta } == 0) return emptyList<LootLineItem>() to emptyList()

    val bucketAEntries = segmentEntries.filter { it.bucket == XpBucket.A }
    val achievementEntries = segmentEntries.filter { it.bucket == XpBucket.B && it.sourceType == LedgerSourceType.ACHIEVEMENT }
    val nonAchBEntries = segmentEntries.filter { it.bucket == XpBucket.B && it.sourceType != LedgerSourceType.ACHIEVEMENT }
    val bucketATarget = bucketAEntries.sumOf { it.xpDelta }
    val bucketBTarget = nonAchBEntries.sumOf { it.xpDelta }

    if (bucketATarget < 0 || bucketBTarget < 0) {
      return bucketAEntries.map { it.toRawFallbackItem() } to
        (nonAchBEntries.map { it.toRawFallbackItem() } + achievementEntries.map { it.toAchItem() })
    }

    val localDate = commitAgg.commit.localDate
    val expectedMuscleLoads = segAgg.segment.frozenLoads?.muscleLoads
      ?.mapNotNull { ml -> ml.expectedLoad?.let { ml.muscleId to it } }?.toMap().orEmpty()
    val isQualifyingStreak = StreakCalculator.isQualifyingStreakDay(segAgg.sections.flatMap { it.exercises }.flatMap { it.sets })
    val daySegInput = FinalizeSegmentHelpers.toDaySegmentXpInput(
      segAgg = segAgg,
      versionsById = versionsById,
      expectedMuscleLoads = expectedMuscleLoads,
      expectedSystemicLoad = segAgg.segment.frozenLoads?.expectedSystemicLoad,
      sequentialTemplateEarned = templateResult?.status == TemplateCompletionStatus.COMPLETE && templateResult.cycleSequenceIntact == true,
      isFirstCommitOfWeek = FinalizeSegmentHelpers.isFirstCommitOfWeek(localDate, prefs.weekStartDay, allCommits, segAgg.segment.id, isQualifyingStreak),
    )
    val (streakState, multipliers) = FinalizeSegmentHelpers.buildStreakAndMultipliers(localDate, prefs, allCommits, derivedCacheStore, emptySet(), config)
    val bucketAResult = BucketACalculator.computeDayBucketA(listOf(daySegInput), multipliers, config = config)
    val streakXp = if (isQualifyingStreak) StreakCalculator.computeDailyStreakXp(maxOf(1.0, streakState.effectiveStreak), true, config) else 0
    val bucketBResult = BucketBBonusCalculator.computeDayBucketB(listOf(daySegInput), streakXp, bucketAResult.capacityRatioR, config)

    return decomposeBucketA(segAgg, bucketAEntries, bucketATarget, bucketAResult, versionsById) to
      (decomposeBucketB(bucketBTarget, bucketBResult, templateResult) + achievementEntries.map { it.toAchItem() })
  }

  private fun decomposeBucketA(
    segAgg: CommitSegmentAggregate,
    bucketAEntries: List<LedgerEntry>,
    targetXp: Int,
    result: BucketACalculationResult,
    versionsById: Map<String, ExerciseVersion>,
  ): List<LootLineItem> {
    if (targetXp <= 0) return emptyList()
    val exercises = segAgg.sections.flatMap { it.exercises }
    val mCap = result.mCapFactor
    val rawItems = mutableListOf<RawLootItem>()

    rawItems += result.muscleBreakdowns.entries
      .filter { it.value.baseSetXpRaw > 0.0 }
      .sortedByDescending { it.value.baseSetXpRaw }
      .map { (muscle, bd) ->
        val matching = exercises.filter { muscle in musclesFor(it, versionsById) }
        val sets = matching.sumOf { workingSetsOf(it).size }.takeIf { it > 0 }
          ?: exercises.sumOf { workingSetsOf(it).size }.coerceAtLeast(1)
        val topNames = matching
          .sortedByDescending { workingSetsOf(it).sumOf { s -> s.setStimulus.coerceAtLeast(0.1) } }
          .map { it.exercise.canonicalNameSnapshot }.distinct().take(2)
        val sub = "$sets working ${if (sets == 1) "set" else "sets"}" +
          if (topNames.isNotEmpty()) " · ${topNames.joinToString(", ")}" else ""
        RawLootItem("${muscle.displayLabel()} Base Stimulus", sub, XpBucket.A, muscle, LootItemCategory.BASE_STIMULUS, bd.baseSetXpRaw * mCap)
      }

    rawItems += attributePerExercise(
      exercises = exercises,
      result = result,
      rawAmountSelector = { it.outcomeBonusXpRaw * mCap },
      predicate = { ex, muscle ->
        muscle in musclesFor(ex, versionsById) && workingSetsOf(ex).isNotEmpty() &&
          (workingSetsOf(ex).any { it.attributes.failure } || !ex.exercise.isCutShort)
      },
      fallbackPredicate = { workingSetsOf(it).isNotEmpty() },
    ) { ex, rawXp ->
      val hasFailure = workingSetsOf(ex).any { it.attributes.failure }
      RawLootItem(
        label = if (hasFailure) "${ex.exercise.canonicalNameSnapshot} Failure Push" else "${ex.exercise.canonicalNameSnapshot} Beat Target",
        subtitle = if (hasFailure) "Failure Effort Outcome" else "Exercise Success Outcome",
        bucket = XpBucket.A,
        muscleId = primaryMuscleOf(ex, versionsById),
        category = LootItemCategory.EXERCISE_BONUS,
        rawXp = rawXp,
      )
    }

    rawItems += attributePerExercise(
      exercises = exercises,
      result = result,
      rawAmountSelector = { it.prCritXpRaw },
      predicate = { ex, muscle ->
        muscle in musclesFor(ex, versionsById) && (ex.exercise.exerciseId in result.prCritExercisesAwarded || ex.sets.any { it.attributes.isEligibleForPr && it.prFlags.hasAnyPr })
      },
      fallbackPredicate = { ex -> ex.exercise.exerciseId in result.prCritExercisesAwarded || ex.sets.any { it.prFlags.hasAnyPr } },
    ) { ex, rawXp ->
      val prTypes = ex.sets.flatMapTo(LinkedHashSet()) { it.prFlags.types }
      val prTag = when {
        PrType.ESTIMATED_MAX in prTypes -> "Est. 1RM PR!"
        PrType.ANCHOR_AT_REACTIVE in prTypes -> "Weight PR!"
        PrType.REACTIVE_AT_ANCHOR in prTypes -> "Rep PR!"
        else -> "PR!"
      }
      RawLootItem("${ex.exercise.canonicalNameSnapshot} $prTag", "Overload & PR Crit", XpBucket.A, primaryMuscleOf(ex, versionsById), LootItemCategory.CRIT_PR, rawXp)
    }

    result.muscleBreakdowns.forEach { (muscle, bd) ->
      if (bd.capacityHighCritXpRaw > 0.0) {
        rawItems += RawLootItem("${muscle.displayLabel()} Capacity High", "Overload & PR Crit", XpBucket.A, muscle, LootItemCategory.CRIT_CAPACITY_HIGH, bd.capacityHighCritXpRaw)
      }
    }

    val mult = result.multiplierBreakdown
    val preMultSum = rawItems.sumOf { it.rawXp }
    val totalBonusRate = mult.combinedMultiplier - 1.0
    val rawBonusSum = mult.wellRoundedBonus + mult.overloadMomentumBonus
    if (preMultSum > 0.0 && totalBonusRate > 0.0 && rawBonusSum > 0.0) {
      val scale = totalBonusRate / rawBonusSum
      if (mult.wellRoundedBonus > 0.0) {
        val eff = mult.wellRoundedBonus * scale
        rawItems += RawLootItem("Well-Rounded (+${(eff * 100.0).roundToInt()}%)", "Session Multiplier", XpBucket.A, null, LootItemCategory.MULTIPLIER, preMultSum * eff)
      }
      if (mult.overloadMomentumBonus > 0.0) {
        val eff = mult.overloadMomentumBonus * scale
        rawItems += RawLootItem("Overload Momentum (+${(eff * 100.0).roundToInt()}%)", "Session Multiplier", XpBucket.A, null, LootItemCategory.MULTIPLIER, preMultSum * eff)
      }
    }

    if (rawItems.isEmpty() || rawItems.sumOf { it.rawXp } <= 0.0) {
      val fallback = bucketAEntries.filter { it.xpDelta > 0 }.map { entry ->
        val label = entry.muscleId?.let { "${it.displayLabel()} Base Stimulus" } ?: entry.description
        RawLootItem(label, "Working Set Effort", XpBucket.A, entry.muscleId, LootItemCategory.BASE_STIMULUS, entry.xpDelta.toDouble())
      }
      return apportionHamilton(fallback, targetXp)
    }
    return apportionHamilton(rawItems, targetXp)
  }

  private fun attributePerExercise(
    exercises: List<CommitExerciseAggregate>,
    result: BucketACalculationResult,
    rawAmountSelector: (BucketAMuscleBreakdown) -> Double,
    predicate: (CommitExerciseAggregate, MajorMuscleGroup) -> Boolean,
    fallbackPredicate: (CommitExerciseAggregate) -> Boolean,
    builder: (CommitExerciseAggregate, Double) -> RawLootItem,
  ): List<RawLootItem> {
    val acc = LinkedHashMap<String, Pair<CommitExerciseAggregate, Double>>()
    for ((muscle, bd) in result.muscleBreakdowns) {
      val raw = rawAmountSelector(bd)
      if (raw <= 0.0) continue
      val matches = exercises.filter { predicate(it, muscle) }.ifEmpty { exercises.filter(fallbackPredicate) }
      if (matches.isEmpty()) continue
      val share = raw / matches.size.toDouble()
      matches.forEach { ex -> acc[ex.exercise.exerciseId] = ex to ((acc[ex.exercise.exerciseId]?.second ?: 0.0) + share) }
    }
    return acc.values.map { (ex, rawXp) -> builder(ex, rawXp) }
  }

  private fun decomposeBucketB(
    targetXp: Int,
    b: DayBucketBBreakdown,
    templateResult: TemplateCompletionResult?,
  ): List<LootLineItem> {
    if (targetXp <= 0) return emptyList()
    val raw = buildList {
      fun addIf(xp: Int, label: String, sub: String, cat: LootItemCategory) {
        if (xp > 0) add(RawLootItem(label, sub, XpBucket.B, null, cat, xp.toDouble()))
      }
      addIf(b.streakXp, "Daily Streak Bonus", "Streak & Consistency", LootItemCategory.STREAK)
      addIf(b.firstCommitOfWeekXp, "First Commit of Week", "Weekly Consistency", LootItemCategory.STREAK)
      addIf(b.sessionFeedbackXp, "Debrief Check-In", "Session Feedback Bonus", LootItemCategory.CONSISTENCY)
      addIf(b.multiMuscleXp, "Multi-Muscle Session", "Session Consistency", LootItemCategory.CONSISTENCY)
      addIf(b.sequentialTemplateXp, "Sequential Template", "Template Progression", LootItemCategory.TEMPLATE_COMPLETION)
      addIf(b.branchCompletionXp, "Branch Cycle Complete", "Cycle Completion", LootItemCategory.CYCLE_COMPLETION)
      addIf(b.sequentialBranchXp, "Sequential Branch Bonus", "Cycle Completion", LootItemCategory.CYCLE_COMPLETION)
      addIf(b.subRegionBalanceXp, "Sub-Region Balance", "42d Balance Bonus", LootItemCategory.MULTIPLIER)
      addIf(b.shakeOffRustXp, "Shake Off the Rust", "Comeback Bonus", LootItemCategory.CONSISTENCY)
      addIf(b.highDensitySupersetXp, "High-Density Superset", "Superset Efficiency", LootItemCategory.EXERCISE_BONUS)
      addIf(b.smartImproviserXp, "Smart Improviser", "Adaptive Swap Bonus", LootItemCategory.EXERCISE_BONUS)
      if (templateResult?.cycleClosed == true && b.branchCompletionXp == 0 && targetXp > b.totalXp + 30) {
        add(RawLootItem("Branch Cycle Complete", "Cycle Completion", XpBucket.B, null, LootItemCategory.CYCLE_COMPLETION, (targetXp - b.totalXp).toDouble()))
      }
    }
    if (raw.isEmpty()) {
      return listOf(LootLineItem("Streak & Nominal Bonuses", targetXp, XpBucket.B, category = LootItemCategory.CONSISTENCY, subtitle = "Session Consistency"))
    }
    return apportionHamilton(raw, targetXp)
  }

  private fun apportionHamilton(items: List<RawLootItem>, targetTotal: Int): List<LootLineItem> {
    if (targetTotal <= 0 || items.isEmpty()) return emptyList()
    val rawSum = items.sumOf { it.rawXp }
    if (rawSum <= 0.0) return emptyList()
    val scale = targetTotal.toDouble() / rawSum
    val exacts = items.map { it.rawXp * scale }
    val floors = exacts.map { floor(it).toInt() }.toMutableList()
    val rem = targetTotal - floors.sum()
    if (rem > 0) {
      val order = items.indices.sortedWith(
        compareByDescending<Int> { exacts[it] - floors[it] }.thenByDescending { exacts[it] }.thenBy { it },
      )
      for (i in 0 until minOf(rem, order.size)) floors[order[i]] += 1
    }
    return items.mapIndexedNotNull { i, item ->
      val xp = floors[i]
      if (xp <= 0) null else LootLineItem(item.label, xp, item.bucket, item.muscleId, item.category, item.subtitle)
    }
  }

  private fun workingSetsOf(exAgg: CommitExerciseAggregate) = exAgg.sets.filter { !it.attributes.warmup && it.rawReactive > 0 }
  private fun musclesFor(exAgg: CommitExerciseAggregate, versionsById: Map<String, ExerciseVersion>) =
    versionsById[exAgg.exercise.exerciseVersionId]?.majorSubregionRatios?.majorWeights?.keys.orEmpty()

  private fun primaryMuscleOf(exAgg: CommitExerciseAggregate, versionsById: Map<String, ExerciseVersion>): MajorMuscleGroup? =
    versionsById[exAgg.exercise.exerciseVersionId]?.majorSubregionRatios?.let {
      it.primaryMuscles().firstOrNull() ?: it.majorWeights.keys.firstOrNull()
    }

  private fun LedgerEntry.toRawFallbackItem() = LootLineItem(
    label = muscleId?.let { "${it.displayLabel()} Adjustment" } ?: description,
    xpAmount = xpDelta,
    bucket = bucket,
    muscleId = muscleId,
    category = if (bucket == XpBucket.A) LootItemCategory.BASE_STIMULUS else LootItemCategory.CONSISTENCY,
    subtitle = if (xpDelta < 0) "Ledger Delta Adjustment" else "Workout Effort",
  )

  private fun LedgerEntry.toAchItem() = LootLineItem(
    label = description,
    xpAmount = xpDelta,
    bucket = XpBucket.B,
    muscleId = muscleId,
    category = LootItemCategory.ACHIEVEMENT,
    subtitle = "Milestone Unlocked",
  )

  private fun MajorMuscleGroup.displayLabel() = name.lowercase().replaceFirstChar { it.uppercase() }
}
