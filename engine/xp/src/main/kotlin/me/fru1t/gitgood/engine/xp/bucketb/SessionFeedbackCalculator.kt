package me.fru1t.gitgood.engine.xp.bucketb

import kotlin.math.min
import kotlin.math.round
import me.fru1t.gitgood.core.contracts.character.DaySegmentXpInput
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Pure calculator for the Effort-Scaled Session Feedback bonus (`XP_ECONOMY.md` §4 & §6):
 * `round((exerciseFeedbackPool + sentimentXp + allCompletedXp) * min(r, 1.0))` (max `32 XP * min(r, 1)`).
 */
object SessionFeedbackCalculator {

  fun computeSessionFeedbackXp(
    exercises: List<CommitExercise>,
    setsByExerciseId: Map<String, List<CommitSet>>,
    overallSentiment: WorkoutSentiment?,
    capacityRatio: Double,
    hasUnloggedSets: Boolean = false,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Int = computeFromEntries(
    entries = exercises.map { ex ->
      FeedbackEntry(ex, setsByExerciseId[ex.id].orEmpty())
    },
    allSentimentsPresent = overallSentiment != null,
    hasUnloggedSets = hasUnloggedSets,
    capacityRatio = capacityRatio,
    config = config,
  )

  fun computeDayFeedbackXp(
    daySegments: List<DaySegmentXpInput>,
    dayCapacityRatio: Double,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Int {
    if (daySegments.isEmpty()) return 0
    val scale = min(dayCapacityRatio.coerceAtLeast(0.0), 1.0)
    if (scale <= 0.0) return 0

    var combinedTotal = 0.0
    var combinedRated = 0.0
    var bestSegRatio = 0.0
    var anyCleanCompleted = false

    for (seg in daySegments) {
      if (seg.exercises.isEmpty()) continue
      val segEntries = seg.exercises.map { ex -> FeedbackEntry(ex, seg.setsByExerciseId[ex.id].orEmpty()) }
      val stats = evaluateEntries(segEntries)
      combinedTotal += stats.totalStimulus
      combinedRated += stats.ratedStimulus
      if (stats.totalStimulus > 0.0) {
        bestSegRatio = maxOf(bestSegRatio, stats.ratedStimulus / stats.totalStimulus)
      }
      if (stats.allCompleted) {
        anyCleanCompleted = true
      }
    }
    if (daySegments.all { it.exercises.isEmpty() }) return 0

    val combinedRatio = if (combinedTotal > 0.0) combinedRated / combinedTotal else 0.0
    return finishFeedbackCalculation(
      ratedRatio = maxOf(combinedRatio, bestSegRatio),
      allSentimentsPresent = daySegments.any { it.segment.overallSentiment != null },
      allCompleted = anyCleanCompleted,
      scale = scale,
      config = config,
    )
  }

  private fun computeFromEntries(
    entries: List<FeedbackEntry>,
    allSentimentsPresent: Boolean,
    hasUnloggedSets: Boolean,
    capacityRatio: Double,
    config: XpEconomyConfig,
  ): Int {
    val scale = min(capacityRatio.coerceAtLeast(0.0), 1.0)
    if (scale <= 0.0 || entries.isEmpty()) return 0

    val stats = evaluateEntries(entries)
    val ratedRatio = if (stats.totalStimulus > 0.0) stats.ratedStimulus / stats.totalStimulus else 0.0
    return finishFeedbackCalculation(
      ratedRatio = ratedRatio,
      allSentimentsPresent = allSentimentsPresent,
      allCompleted = !hasUnloggedSets && stats.allCompleted,
      scale = scale,
      config = config,
    )
  }

  private fun evaluateEntries(entries: List<FeedbackEntry>): EntryFeedbackStats {
    var totalStimulus = 0.0
    var ratedStimulus = 0.0
    var allCompleted = entries.isNotEmpty()
    for ((exercise, sets) in entries) {
      val workingSets = sets.filter { it.attributes.isEligibleForXp }
      val exStimulus = workingSets.sumOf { it.setStimulus.coerceAtLeast(0.0) }
      totalStimulus += exStimulus
      if (exercise.rirFeedback != null) {
        ratedStimulus += exStimulus
      }
      if (exercise.isCutShort || workingSets.none { it.rawReactive > 0 }) {
        allCompleted = false
      }
    }
    return EntryFeedbackStats(totalStimulus, ratedStimulus, allCompleted)
  }

  private fun finishFeedbackCalculation(
    ratedRatio: Double,
    allSentimentsPresent: Boolean,
    allCompleted: Boolean,
    scale: Double,
    config: XpEconomyConfig,
  ): Int {
    val exercisePool = config.feedbackExercisePoolMaxXp * ratedRatio
    val sentimentXp = if (allSentimentsPresent) config.feedbackSentimentXp else 0.0
    val completedXp = if (allCompleted) config.feedbackAllCompletedXp else 0.0
    val rawTotal = min(config.feedbackMaxXp, exercisePool + sentimentXp + completedXp)
    return round(rawTotal * scale).toInt()
  }

  private data class EntryFeedbackStats(
    val totalStimulus: Double,
    val ratedStimulus: Double,
    val allCompleted: Boolean,
  )

  private data class FeedbackEntry(
    val exercise: CommitExercise,
    val sets: List<CommitSet>,
  )
}
