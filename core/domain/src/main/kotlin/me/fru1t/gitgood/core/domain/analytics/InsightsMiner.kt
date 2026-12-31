package me.fru1t.gitgood.core.domain.analytics

import kotlin.math.abs
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.model.CachedInsight
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.WorkoutSentiment

/**
 * Pure deterministic correlation miner generating [CachedInsight] findings strictly gated by
 * `bucketAN >= 10 && bucketBN >= 10` (`DATA_MODEL.md` §2F, `STRUCTURAL_UI_SPEC.md` View 18).
 */
object InsightsMiner {

  const val MIN_BUCKET_N: Int = 10
  private const val DELTA_EPSILON: Double = 1e-6
  private const val HIGH_EFFORT_THRESHOLD: Int = 4
  private const val MILLIS_PER_MINUTE: Double = 60_000.0
  private const val DENSITY_PRE_SET_MIN: Double = 0.75

  fun mine(
    commits: List<CommitAggregate>,
    nowUtcMillis: Long,
    existingInsights: List<CachedInsight> = emptyList(),
  ): List<CachedInsight> {
    val finalized = commits.filter { agg ->
      agg.segments.any { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
    }
    if (finalized.size < MIN_BUCKET_N * 2) return emptyList()

    val dismissedIds = existingInsights.filter { it.dismissed }.mapTo(HashSet()) { it.id }
    val dismissedRules = existingInsights.filter { it.dismissed }.mapTo(HashSet()) { it.ruleId }
    val summaries = finalized.map { summarizeCommit(it) }

    val candidates = listOfNotNull(
      evaluateEffortVsStimulus(summaries, nowUtcMillis),
      evaluateSentimentVsDensity(summaries, nowUtcMillis),
      evaluateSupersetVsStraightDensity(summaries, nowUtcMillis),
      evaluatePrVsSystemicLoad(summaries, nowUtcMillis),
    )

    return candidates
      .filter { it.bucketAN >= MIN_BUCKET_N && it.bucketBN >= MIN_BUCKET_N }
      .map { insight ->
        val wasDismissed = insight.id in dismissedIds || insight.ruleId in dismissedRules
        insight.copy(dismissed = wasDismissed)
      }
  }

  private fun evaluateEffortVsStimulus(
    commits: List<CommitMetricSummary>,
    nowUtcMillis: Long,
  ): CachedInsight? {
    val highEffort = commits.filter { it.maxEffort >= HIGH_EFFORT_THRESHOLD }
    val modEffort = commits.filter { it.maxEffort < HIGH_EFFORT_THRESHOLD }
    if (highEffort.size < MIN_BUCKET_N || modEffort.size < MIN_BUCKET_N) return null

    val meanA = highEffort.map { it.totalStimulus }.average()
    val meanB = modEffort.map { it.totalStimulus }.average()
    val delta = meanA - meanB
    if (abs(delta) <= DELTA_EPSILON) return null

    val ruleId = "effort_vs_stimulus"
    return CachedInsight(
      id = "insight_$ruleId",
      ruleId = ruleId,
      title = "High-Effort Session Stimulus",
      summary = "Sessions at effort >= 7 average ${formatDelta(delta)} stimulus delta vs. < 7.",
      bucketAN = highEffort.size,
      bucketBN = modEffort.size,
      metricDelta = delta,
      dismissed = false,
      computedAtUtc = nowUtcMillis,
    )
  }

  private fun evaluateSentimentVsDensity(
    commits: List<CommitMetricSummary>,
    nowUtcMillis: Long,
  ): CachedInsight? {
    val withSentiment = commits.filter { it.sentiment != null && it.density > 0.0 }
    val positive = withSentiment.filter {
      it.sentiment == WorkoutSentiment.GOOD || it.sentiment == WorkoutSentiment.GREAT
    }
    val lower = withSentiment.filter {
      it.sentiment != WorkoutSentiment.GOOD && it.sentiment != WorkoutSentiment.GREAT
    }
    if (positive.size < MIN_BUCKET_N || lower.size < MIN_BUCKET_N) return null

    val meanA = positive.map { it.density }.average()
    val meanB = lower.map { it.density }.average()
    val delta = meanA - meanB
    if (abs(delta) <= DELTA_EPSILON) return null

    val ruleId = "sentiment_vs_density"
    return CachedInsight(
      id = "insight_$ruleId",
      ruleId = ruleId,
      title = "Positive Sentiment & Workout Density",
      summary = "Good/Great sessions average ${formatDelta(delta)} kg/min density vs. lower ratings.",
      bucketAN = positive.size,
      bucketBN = lower.size,
      metricDelta = delta,
      dismissed = false,
      computedAtUtc = nowUtcMillis,
    )
  }

  private fun evaluateSupersetVsStraightDensity(
    commits: List<CommitMetricSummary>,
    nowUtcMillis: Long,
  ): CachedInsight? {
    val withDensity = commits.filter { it.density > 0.0 }
    val superset = withDensity.filter { it.hasSuperset }
    val straight = withDensity.filter { !it.hasSuperset }
    if (superset.size < MIN_BUCKET_N || straight.size < MIN_BUCKET_N) return null

    val meanA = superset.map { it.density }.average()
    val meanB = straight.map { it.density }.average()
    val delta = meanA - meanB
    if (abs(delta) <= DELTA_EPSILON) return null

    val ruleId = "superset_vs_straight_density"
    return CachedInsight(
      id = "insight_$ruleId",
      ruleId = ruleId,
      title = "Superset Density Efficiency",
      summary = "Superset sessions average ${formatDelta(delta)} kg/min density vs. straight sets.",
      bucketAN = superset.size,
      bucketBN = straight.size,
      metricDelta = delta,
      dismissed = false,
      computedAtUtc = nowUtcMillis,
    )
  }

  private fun evaluatePrVsSystemicLoad(
    commits: List<CommitMetricSummary>,
    nowUtcMillis: Long,
  ): CachedInsight? {
    val withPr = commits.filter { it.hasAnyPr }
    val withoutPr = commits.filter { !it.hasAnyPr }
    if (withPr.size < MIN_BUCKET_N || withoutPr.size < MIN_BUCKET_N) return null

    val meanA = withPr.map { it.systemicLoad }.average()
    val meanB = withoutPr.map { it.systemicLoad }.average()
    val delta = meanA - meanB
    if (abs(delta) <= DELTA_EPSILON) return null

    val ruleId = "pr_vs_systemic_load"
    return CachedInsight(
      id = "insight_$ruleId",
      ruleId = ruleId,
      title = "PR Sessions & Systemic Load",
      summary = "Sessions with a PR average ${formatDelta(delta)} systemic load vs. non-PR sessions.",
      bucketAN = withPr.size,
      bucketBN = withoutPr.size,
      metricDelta = delta,
      dismissed = false,
      computedAtUtc = nowUtcMillis,
    )
  }

  private fun summarizeCommit(agg: CommitAggregate): CommitMetricSummary {
    val finalizedSegs = agg.segments.filter {
      it.segment.finalizationStatus == FinalizationStatus.FINALIZED
    }
    var totalStimulus = 0.0
    var systemicLoad = 0.0
    var totalTonnage = 0.0
    var totalElapsedMs = 0L
    var hasSuperset = false
    var hasPr = false
    var maxEffort = 0
    var sentiment: WorkoutSentiment? = null

    for (segAgg in finalizedSegs) {
      val seg = segAgg.segment
      maxEffort = maxOf(maxEffort, seg.effortSlider)
      if (seg.overallSentiment != null) sentiment = seg.overallSentiment
      totalElapsedMs += seg.elapsedDurationMs.coerceAtLeast(0L)
      systemicLoad += seg.frozenLoads?.systemicLoad ?: 0.0

      for (secAgg in segAgg.sections) {
        if (secAgg.section.isSupersetGroup && secAgg.exercises.size > 1) {
          hasSuperset = true
        }
        for (exAgg in secAgg.exercises) {
          for (set in exAgg.sets) {
            if (!set.attributes.isWorkingSet) continue
            totalStimulus += set.setStimulus
            if (set.prFlags.hasAnyPr) hasPr = true
            totalTonnage += set.effectiveLoadSi.coerceAtLeast(0.0) * set.rawReactive.coerceAtLeast(0)
          }
        }
      }
    }

    val density = if (totalTonnage > 0.0) {
      val elapsedMin = totalElapsedMs / MILLIS_PER_MINUTE
      totalTonnage / (elapsedMin + DENSITY_PRE_SET_MIN)
    } else {
      0.0
    }

    return CommitMetricSummary(
      maxEffort = maxEffort,
      sentiment = sentiment,
      totalStimulus = totalStimulus,
      systemicLoad = systemicLoad,
      density = density,
      hasSuperset = hasSuperset,
      hasAnyPr = hasPr,
    )
  }

  private fun formatDelta(delta: Double): String {
    val prefix = if (delta >= 0.0) "+" else ""
    return "$prefix%.2f".format(delta)
  }

  private data class CommitMetricSummary(
    val maxEffort: Int,
    val sentiment: WorkoutSentiment?,
    val totalStimulus: Double,
    val systemicLoad: Double,
    val density: Double,
    val hasSuperset: Boolean,
    val hasAnyPr: Boolean,
  )
}
