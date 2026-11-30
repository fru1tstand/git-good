package me.fru1t.gitgood.engine.xp.bucketb

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.character.AchievementEvalContext
import me.fru1t.gitgood.core.model.AchievementCatalog
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SiConversions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AchievementEvaluatorTest {

  private val today = LocalDate.of(2026, 3, 15)
  private val season = SeasonId.of(2026, 1)

  @Test
  fun oneOffAchievements_unlockAllSixOnceAndNeverDoubleAward() {
    val context = AchievementEvalContext(
      totalCommits = 1,
      totalPrCount = 1,
      completedBranchCycles = 1,
      wellRoundedWeeksCount = 1,
      supersetEfficiencyCount = 1,
      totalBodyweightLogs = 1,
      totalCardioDistanceMeters = 0.0,
      quarterlyEffectiveTonnageKg = 0.0,
      nowUtcMillis = 10_000L,
    )

    val first = AchievementEvaluator.evaluateAchievements(
      localDate = today,
      seasonId = season,
      countsTowardSeasonal = true,
      priorProgress = emptyList(),
      context = context,
    )

    val expectedOneOffs = listOf(
      AchievementId.FIRST_COMMIT,
      AchievementId.FIRST_PR,
      AchievementId.FIRST_BRANCH_CYCLE,
      AchievementId.WELL_ROUNDED_DEBUT,
      AchievementId.SUPERSET_STRATEGIST,
      AchievementId.FIRST_BODYWEIGHT_LOG,
    )
    assertEquals(expectedOneOffs, first.newlyUnlockedIds)
    assertEquals(6, first.ledgerEntries.size)
    assertEquals(150, first.ledgerEntries.sumOf { it.xpDelta })

    // Re-evaluating with higher counts must never re-award any one-off
    val second = AchievementEvaluator.evaluateAchievements(
      localDate = today.plusDays(1),
      seasonId = season,
      countsTowardSeasonal = true,
      priorProgress = first.updatedProgress,
      context = context.copy(
        totalCommits = 10,
        totalPrCount = 10,
        completedBranchCycles = 3,
        wellRoundedWeeksCount = 4,
        supersetEfficiencyCount = 5,
        totalBodyweightLogs = 20,
      ),
    )
    assertTrue(second.newlyUnlockedIds.isEmpty())
    assertTrue(second.ledgerEntries.isEmpty())
  }

  @Test
  fun siAchievements_areUnitToggleInvariant_andHandleMultiStepJumps() {
    // User logs 500 miles in Imperial -> converted to canonical 804,672.0 m
    val fiveHundredMilesInMeters = SiConversions.milesToMeters(500.0)
    assertEquals(AchievementCatalog.IM_GONNA_BE_TARGET_M, fiveHundredMilesInMeters, 1e-6)

    // User moves 100,000 lb -> converted to canonical ~45,359.237 kg
    val hundredKiloPoundsInKg = SiConversions.lbToKg(100_000.0)
    assertTrue(hundredKiloPoundsInKg >= AchievementCatalog.HEAVY_HAULER_TARGET_KG)

    val firstEval = AchievementEvaluator.evaluateAchievements(
      localDate = today,
      seasonId = season,
      countsTowardSeasonal = true,
      priorProgress = emptyList(),
      context = AchievementEvalContext(
        totalCommits = 0,
        totalPrCount = 0,
        completedBranchCycles = 0,
        totalCardioDistanceMeters = fiveHundredMilesInMeters,
        quarterlyEffectiveTonnageKg = hundredKiloPoundsInKg,
        nowUtcMillis = 20_000L,
      ),
    )
    assertEquals(
      listOf(AchievementId.IM_GONNA_BE, AchievementId.HEAVY_HAULER),
      firstEval.newlyUnlockedIds,
    )
    assertEquals(50, firstEval.ledgerEntries.sumOf { it.xpDelta })

    // User toggles IMPERIAL <-> METRIC: SI totals converted back from km/kg must NOT double-award
    val sameDistanceViaKm = SiConversions.kmToMeters(SiConversions.metersToKm(fiveHundredMilesInMeters))
    val sameMassViaKg = SiConversions.weightToKg(hundredKiloPoundsInKg, me.fru1t.gitgood.core.model.WeightUnit.KG)
    val toggleEval = AchievementEvaluator.evaluateAchievements(
      localDate = today,
      seasonId = season,
      countsTowardSeasonal = true,
      priorProgress = firstEval.updatedProgress,
      context = AchievementEvalContext(
        totalCommits = 0,
        totalPrCount = 0,
        completedBranchCycles = 0,
        totalCardioDistanceMeters = sameDistanceViaKm,
        quarterlyEffectiveTonnageKg = sameMassViaKg,
        nowUtcMillis = 21_000L,
      ),
    )
    assertTrue(toggleEval.newlyUnlockedIds.isEmpty())
    assertTrue(toggleEval.ledgerEntries.isEmpty())

    // Multi-step jump: 250 commits (2x CENTURY_CLUB + FIRST_COMMIT), 55 PRs (2x PR_HUNTER + FIRST_PR), 10 cycles
    val jumpEval = AchievementEvaluator.evaluateAchievements(
      localDate = today.plusDays(5),
      seasonId = season,
      countsTowardSeasonal = false,
      priorProgress = toggleEval.updatedProgress,
      context = AchievementEvalContext(
        totalCommits = 250,
        totalPrCount = 55,
        completedBranchCycles = 10,
        totalCardioDistanceMeters = fiveHundredMilesInMeters,
        quarterlyEffectiveTonnageKg = hundredKiloPoundsInKg,
        nowUtcMillis = 30_000L,
      ),
    )

    assertEquals(2, jumpEval.newlyUnlockedIds.count { it == AchievementId.CENTURY_CLUB })
    assertEquals(2, jumpEval.newlyUnlockedIds.count { it == AchievementId.PR_HUNTER })
    assertEquals(2, jumpEval.newlyUnlockedIds.count { it == AchievementId.CYCLE_MASTER })
    assertTrue(jumpEval.ledgerEntries.all { !it.countsTowardSeasonal })
  }

  @Test
  fun resetQuarterlyAchievements_resetsHeavyHaulerTargetForNewQuarter() {
    val q1Eval = AchievementEvaluator.evaluateAchievements(
      localDate = today,
      seasonId = season,
      countsTowardSeasonal = true,
      priorProgress = emptyList(),
      context = AchievementEvalContext(
        totalCommits = 0,
        totalPrCount = 0,
        completedBranchCycles = 0,
        quarterlyEffectiveTonnageKg = 92_000.0, // crosses 45,359 * 2
        nowUtcMillis = 10_000L,
      ),
    )
    val heavyQ1 = q1Eval.updatedProgress.first { it.achievementId == AchievementId.HEAVY_HAULER }
    assertEquals(2, heavyQ1.completionCount)

    val q2Reset = AchievementEvaluator.resetQuarterlyAchievements(q1Eval.updatedProgress)
    val heavyQ2Start = q2Reset.first { it.achievementId == AchievementId.HEAVY_HAULER }
    assertEquals(2, heavyQ2Start.completionCount)
    assertEquals(0.0, heavyQ2Start.currentSiProgress, 1e-9)
    assertEquals(AchievementCatalog.HEAVY_HAULER_TARGET_KG, heavyQ2Start.nextSiTarget, 1e-9)

    val q2Eval = AchievementEvaluator.evaluateAchievements(
      localDate = LocalDate.of(2026, 4, 20),
      seasonId = SeasonId.of(2026, 2),
      countsTowardSeasonal = true,
      priorProgress = q2Reset,
      context = AchievementEvalContext(
        totalCommits = 0,
        totalPrCount = 0,
        completedBranchCycles = 0,
        quarterlyEffectiveTonnageKg = 46_000.0,
        nowUtcMillis = 50_000L,
      ),
    )
    val heavyQ2After = q2Eval.updatedProgress.first { it.achievementId == AchievementId.HEAVY_HAULER }
    assertEquals(3, heavyQ2After.completionCount)
    assertEquals(listOf(AchievementId.HEAVY_HAULER), q2Eval.newlyUnlockedIds)
  }
}
