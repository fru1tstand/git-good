package me.fru1t.gitgood.core.domain.analytics

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.model.WorkoutSentiment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecomputeAndInsightsMinerTest {

  @Test
  fun insightsMinerStrictlyGatesAtTenCommitsPerBucket() {
    val base = LocalDate.of(2026, 1, 1)
    val h = AnalyticsTestHarness()

    // 9 commits in Bucket A (effort >= 7) + 9 commits in Bucket B (effort < 7) => empty
    val nineEach = (0 until 9).flatMap { i ->
      listOf(
        h.buildCommit("hi_$i", base.plusDays(i.toLong()), effortSlider = 5, stimulus = 2.5, sentiment = WorkoutSentiment.GREAT),
        h.buildCommit("lo_$i", base.plusDays((i + 20).toLong()), effortSlider = 2, stimulus = 1.0, sentiment = WorkoutSentiment.NEUTRAL),
      )
    }
    val gatedEmpty = InsightsMiner.mine(nineEach, nowUtcMillis = 1000L)
    assertTrue(gatedEmpty.isEmpty())

    // 10 commits in Bucket A + 10 commits in Bucket B => insight surfaced
    val tenEach = nineEach + listOf(
      h.buildCommit("hi_9", base.plusDays(9), effortSlider = 5, stimulus = 2.5, sentiment = WorkoutSentiment.GREAT),
      h.buildCommit("lo_9", base.plusDays(29), effortSlider = 2, stimulus = 1.0, sentiment = WorkoutSentiment.NEUTRAL),
    )
    val surfaced = InsightsMiner.mine(tenEach, nowUtcMillis = 2000L)
    assertTrue(surfaced.isNotEmpty())
    assertTrue(surfaced.all { it.bucketAN >= 10 && it.bucketBN >= 10 })
    assertTrue(surfaced.any { it.ruleId == "effort_vs_stimulus" && it.metricDelta > 0.0 })
  }

  @Test
  fun recomputeDerivedCacheRollsForwardAndPreservesDismissedInsights() = runTest {
    val h = AnalyticsTestHarness(testScheduler)
    h.seedCatalog()

    val start = LocalDate.of(2026, 1, 1)
    h.clock.setDateTime(start.plusDays(25))

    for (i in 0 until 10) {
      h.commitStore.upsertCommitAggregate(
        h.buildCommit("hi_$i", start.plusDays(i.toLong()), effortSlider = 6, stimulus = 2.2),
      )
      h.commitStore.upsertCommitAggregate(
        h.buildCommit("lo_$i", start.plusDays((i + 12).toLong()), effortSlider = 2, stimulus = 1.0),
      )
    }

    h.recomputeUseCase.recomputeFrom(start)
    val snaps = h.derivedCacheStore.observeDailySnapshots(start, start.plusDays(25)).first()
    assertTrue(snaps.isNotEmpty())
    assertTrue(snaps.any { it.muscleId == me.fru1t.gitgood.core.model.MajorMuscleGroup.CHEST && it.capacity42d > 0.0 })

    val initialInsights = h.derivedCacheStore.observeInsights().first()
    assertTrue(initialInsights.isNotEmpty())
    val firstId = initialInsights.first().id

    h.observeDataLabUseCase.dismissInsight(firstId)
    h.recomputeUseCase.recomputeFrom(start.plusDays(20))

    val afterInsights = h.derivedCacheStore.observeInsights().first()
    assertTrue(afterInsights.first { it.id == firstId }.dismissed)
  }
}
