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
    val entries = daySegments.flatMap { seg ->
      seg.exercises.map { ex -> FeedbackEntry(ex, seg.setsByExerciseId[ex.id].orEmpty()) }
    }
    return computeFromEntries(
      entries = entries,
      allSentimentsPresent = daySegments.all { it.segment.overallSentiment != null },
      hasUnloggedSets = false,
      capacityRatio = dayCapacityRatio,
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

    var totalStimulus = 0.0
    var ratedStimulus = 0.0
    var allCompleted = !hasUnloggedSets

    for ((exercise, sets) in entries) {
      val workingSets = sets.filter { it.attributes.isEligibleForXp }
      val exStimulus = workingSets.sumOf { it.setStimulus.coerceAtLeast(0.0) }
      totalStimulus += exStimulus
      if (exercise.rirFeedback != null) {
        ratedStimulus += exStimulus
      }
      val hasWorkedSet = workingSets.any { it.rawReactive > 0 }
      if (exercise.isCutShort || !hasWorkedSet) {
        allCompleted = false
      }
    }

    val exercisePool = if (totalStimulus > 0.0) {
      config.feedbackExercisePoolMaxXp * (ratedStimulus / totalStimulus)
    } else {
      0.0
    }
    val sentimentXp = if (allSentimentsPresent) config.feedbackSentimentXp else 0.0
    val completedXp = if (allCompleted) config.feedbackAllCompletedXp else 0.0

    val rawTotal = min(config.feedbackMaxXp, exercisePool + sentimentXp + completedXp)
    return round(rawTotal * scale).toInt()
  }

  private data class FeedbackEntry(
    val exercise: CommitExercise,
    val sets: List<CommitSet>,
  )
}
