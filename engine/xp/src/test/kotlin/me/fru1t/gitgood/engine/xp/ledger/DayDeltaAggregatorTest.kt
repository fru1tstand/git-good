package me.fru1t.gitgood.engine.xp.ledger

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.character.MultiplierInputs
import me.fru1t.gitgood.core.contracts.character.StreakState
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.engine.xp.bucketa.MCapCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DayDeltaAggregatorTest {

  private val date = LocalDate.of(2026, 2, 10)
  private val seasonId = SeasonId.of(2026, 1)
  private val engine = XpLedgerEngineImpl()
  private val zeroMult = MultiplierInputs(activeMuscleRatio = 0.0, consecutiveOverloadCommits = 0)

  @Test
  fun sameDaySplitSessions_equalCombinedSessionIncludingPerDayCritCaps() {
    val chestVer = LedgerTestFixtures.version("v-chest", "ex-bench", mapOf(MajorMuscleGroup.CHEST to 1.0))
    val backVer = LedgerTestFixtures.version("v-back", "ex-row", mapOf(MajorMuscleGroup.BACK to 1.0))

    val ex1 = LedgerTestFixtures.exercise("ce-1", "ex-bench", chestVer.id, sortOrder = 0)
    val ex2 = LedgerTestFixtures.exercise("ce-2", "ex-bench", chestVer.id, sortOrder = 0)
    val ex3 = LedgerTestFixtures.exercise("ce-3", "ex-row", backVer.id, sortOrder = 1)

    val seg1 = LedgerTestFixtures.segmentInput(
      segment = LedgerTestFixtures.segment("seg-1", commitId = "c-1", segmentIndex = 0, templateId = "tpl-push"),
      exercises = listOf(ex1),
      setsByExerciseId = mapOf(
        ex1.id to listOf(
          LedgerTestFixtures.commitSet(
            id = "s-1",
            commitExerciseId = ex1.id,
            versionId = chestVer.id,
            stimulus = 3.0,
            prFlags = PrFlags(setOf(PrType.ANCHOR_AT_REACTIVE)),
          ),
        ),
      ),
      versionsById = mapOf(chestVer.id to chestVer),
      muscleLoads = mapOf(MajorMuscleGroup.CHEST to 6.0),
      systemicLoad = 10.0,
      expectedSystemicLoad = 10.0,
      capacityHighMuscles = setOf(MajorMuscleGroup.CHEST),
    )

    // Seg 2 repeats ex-bench PR AND CHEST capacity high (both must be capped at 1/day),
    // and uses a distinct template so systemic baselines sum (10 + 10 = 20, r = 1.0).
    val seg2 = LedgerTestFixtures.segmentInput(
      segment = LedgerTestFixtures.segment("seg-2", commitId = "c-1", segmentIndex = 1, templateId = "tpl-pull"),
      exercises = listOf(ex2, ex3),
      setsByExerciseId = mapOf(
        ex2.id to listOf(
          LedgerTestFixtures.commitSet(
            id = "s-2",
            commitExerciseId = ex2.id,
            versionId = chestVer.id,
            stimulus = 1.5,
            prFlags = PrFlags(setOf(PrType.ESTIMATED_MAX)),
          ),
        ),
        ex3.id to listOf(
          LedgerTestFixtures.commitSet(
            id = "s-3",
            commitExerciseId = ex3.id,
            versionId = backVer.id,
            stimulus = 3.0,
            prFlags = PrFlags(setOf(PrType.ANCHOR_AT_REACTIVE)),
          ),
        ),
      ),
      versionsById = mapOf(chestVer.id to chestVer, backVer.id to backVer),
      muscleLoads = mapOf(MajorMuscleGroup.CHEST to 3.0, MajorMuscleGroup.BACK to 6.0),
      systemicLoad = 10.0,
      expectedSystemicLoad = 10.0,
      capacityHighMuscles = setOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.BACK),
    )

    val initialStreak = StreakState(effectiveStreak = 4.0, lastActiveLocalDate = date.minusDays(1))

    // Sequential split-session path
    val step1 = engine.computeDayAggregationDelta(
      localDate = date,
      seasonId = seasonId,
      countsTowardSeasonal = true,
      dayFinalizedSegments = listOf(seg1),
      priorDayLedger = emptyList(),
      streakState = initialStreak,
      multipliers = zeroMult,
      nowUtcMillis = 1_000L,
    )
    assertTrue(step1.newLedgerEntries.all { it.segmentId == "seg-1" && it.countsTowardSeasonal })
    assertEquals(5.0, step1.updatedStreakState.effectiveStreak, 1e-9)

    val step2 = engine.computeDayAggregationDelta(
      localDate = date,
      seasonId = seasonId,
      countsTowardSeasonal = true,
      dayFinalizedSegments = listOf(seg1, seg2),
      priorDayLedger = step1.newLedgerEntries,
      streakState = step1.updatedStreakState,
      multipliers = zeroMult,
      nowUtcMillis = 2_000L,
    )
    assertTrue(step2.newLedgerEntries.all { it.segmentId == "seg-2" && it.commitId == "c-1" })
    assertEquals(5.0, step2.updatedStreakState.effectiveStreak, 1e-9)

    // Combined single-pass path
    val combined = engine.computeDayAggregationDelta(
      localDate = date,
      seasonId = seasonId,
      countsTowardSeasonal = true,
      dayFinalizedSegments = listOf(seg1, seg2),
      priorDayLedger = emptyList(),
      streakState = initialStreak,
      multipliers = zeroMult,
      nowUtcMillis = 3_000L,
    )

    val sequentialAll = step1.newLedgerEntries + step2.newLedgerEntries
    assertEquals(combined.totalDeltaXp, sequentialAll.sumOf { it.xpDelta })
    assertEquals(combined.bucketADeltaXp, step1.bucketADeltaXp + step2.bucketADeltaXp)
    assertEquals(combined.bucketBDeltaXp, step1.bucketBDeltaXp + step2.bucketBDeltaXp)

    for (muscle in MajorMuscleGroup.entries) {
      val seqMuscle = sequentialAll.filter { it.bucket == XpBucket.A && it.muscleId == muscle }.sumOf { it.xpDelta }
      val combMuscle = combined.newLedgerEntries.filter { it.bucket == XpBucket.A && it.muscleId == muscle }.sumOf { it.xpDelta }
      assertEquals("Per-muscle XP mismatch for $muscle", combMuscle, seqMuscle)
    }

    // Verify CHEST did not get double PR Crit (45) or double Capacity High Crit (45)
    // CHEST: Base = (3.0+1.5)*18 = 81; Outcome = 20*1.0 + 20*0.5 = 30; PR Crit = 45 (capped); CapHigh = 45 (capped) => 201
    val chestTotal = sequentialAll.filter { it.muscleId == MajorMuscleGroup.CHEST }.sumOf { it.xpDelta }
    assertEquals(201, chestTotal)
  }

  @Test
  fun distinctVsRepeatedTemplateSystemicBaseline_usesSumVsMax() {
    val ver = LedgerTestFixtures.version("v-legs", "ex-squat", mapOf(MajorMuscleGroup.LEGS to 1.0))
    val ex = LedgerTestFixtures.exercise("ce-1", "ex-squat", ver.id)
    val baseSet = listOf(LedgerTestFixtures.commitSet("s-1", ex.id, ver.id, stimulus = 3.0))

    val segA = LedgerTestFixtures.segmentInput(
      segment = LedgerTestFixtures.segment("seg-a", templateId = "tpl-A"),
      exercises = listOf(ex),
      setsByExerciseId = mapOf(ex.id to baseSet),
      versionsById = mapOf(ver.id to ver),
      muscleLoads = mapOf(MajorMuscleGroup.LEGS to 10.0),
      systemicLoad = 10.0,
      expectedSystemicLoad = 10.0,
    )
    val segDistinct = segA.copy(segment = LedgerTestFixtures.segment("seg-b", templateId = "tpl-B"))
    val segRepeated = segA.copy(segment = LedgerTestFixtures.segment("seg-b", templateId = "tpl-A"))
    val segNullTemplate = segA.copy(segment = LedgerTestFixtures.segment("seg-c", templateId = null))

    // Distinct templates sum: (10 + 10) / (10 + 10) = 1.0
    assertEquals(1.0, MCapCalculator.computeDayCapacityRatio(listOf(segA, segDistinct)), 1e-9)
    // Repeated template takes max: (10 + 10) / max(10, 10) = 2.0 (triggers overtraining M_cap taper)
    assertEquals(2.0, MCapCalculator.computeDayCapacityRatio(listOf(segA, segRepeated)), 1e-9)
    // Null template falls back to segment expectedSystemicLoad: 10 / 10 = 1.0
    assertEquals(1.0, MCapCalculator.computeDayCapacityRatio(listOf(segNullTemplate)), 1e-9)

    val distinctRes = engine.computeDayAggregationDelta(
      date, seasonId, true, listOf(segA, segDistinct), emptyList(), StreakState(), zeroMult, 1_000L,
    )
    val repeatedRes = engine.computeDayAggregationDelta(
      date, seasonId, true, listOf(segA, segRepeated), emptyList(), StreakState(), zeroMult, 1_000L,
    )
    assertTrue(distinctRes.bucketADeltaXp > repeatedRes.bucketADeltaXp)
  }

  @Test
  fun priorNonWorkoutLedgerEntries_areNeverSubtracted_andHardDeleteReversesWorkoutOnly() {
    val ver = LedgerTestFixtures.version("v-1", "ex-1", mapOf(MajorMuscleGroup.CHEST to 1.0))
    val ex = LedgerTestFixtures.exercise("ce-1", "ex-1", ver.id)
    val seg = LedgerTestFixtures.segmentInput(
      segment = LedgerTestFixtures.segment("seg-1", commitId = "commit-del"),
      exercises = listOf(ex),
      setsByExerciseId = mapOf(ex.id to listOf(LedgerTestFixtures.commitSet("s-1", ex.id, ver.id, stimulus = 3.0))),
      versionsById = mapOf(ver.id to ver),
      muscleLoads = mapOf(MajorMuscleGroup.CHEST to 10.0),
    )

    val bwCheckin = LedgerTestFixtures.ledgerEntry(
      id = "bw-1",
      localDate = date,
      sourceType = LedgerSourceType.BODYWEIGHT_CHECKIN,
      bucket = XpBucket.B,
      xpDelta = 20,
    )
    val weeklyClose = LedgerTestFixtures.ledgerEntry(
      id = "wc-1",
      localDate = date,
      sourceType = LedgerSourceType.WEEKLY_CLOSE,
      bucket = XpBucket.B,
      xpDelta = 35,
    )
    val achievement = LedgerTestFixtures.ledgerEntry(
      id = "ach-1",
      localDate = date,
      sourceType = LedgerSourceType.ACHIEVEMENT,
      bucket = XpBucket.B,
      xpDelta = 25,
    )
    val independentEntries = listOf(bwCheckin, weeklyClose, achievement)

    val commitResult = engine.computeDayAggregationDelta(
      localDate = date,
      seasonId = seasonId,
      countsTowardSeasonal = true,
      dayFinalizedSegments = listOf(seg),
      priorDayLedger = independentEntries,
      streakState = StreakState(),
      multipliers = zeroMult,
      nowUtcMillis = 1_000L,
    )

    // Independent entries must not reduce commit XP
    val pureCommitResult = engine.computeDayAggregationDelta(
      localDate = date,
      seasonId = seasonId,
      countsTowardSeasonal = true,
      dayFinalizedSegments = listOf(seg),
      priorDayLedger = emptyList(),
      streakState = StreakState(),
      multipliers = zeroMult,
      nowUtcMillis = 1_000L,
    )
    assertEquals(pureCommitResult.bucketADeltaXp, commitResult.bucketADeltaXp)
    assertEquals(pureCommitResult.bucketBDeltaXp, commitResult.bucketBDeltaXp)

    // Hard delete reverses all workout XP via AMEND_DELTA while preserving independent 80 XP
    val allPrior = independentEntries + commitResult.newLedgerEntries
    val deleteResult = engine.computeAmendOrDeleteDelta(
      localDate = date,
      seasonId = seasonId,
      countsTowardSeasonal = false,
      remainingDayFinalizedSegments = emptyList(),
      priorDayLedger = allPrior,
      streakState = commitResult.updatedStreakState,
      multipliers = zeroMult,
      nowUtcMillis = 2_000L,
      attributedCommitId = "commit-del",
      attributedSegmentId = null,
    )
    assertTrue(deleteResult.newLedgerEntries.all {
      it.sourceType == LedgerSourceType.AMEND_DELTA &&
        it.xpDelta < 0 &&
        it.commitId == "commit-del" &&
        !it.countsTowardSeasonal
    })
    assertEquals(-commitResult.totalDeltaXp, deleteResult.totalDeltaXp)

    val finalLedger = allPrior + deleteResult.newLedgerEntries
    assertEquals(80, finalLedger.sumOf { it.xpDelta })
  }

  @Test
  fun soleZeroRepSegment_doesNotAdvanceStreakOrAwardStreakXpUntilQualifyingSegmentAppended() {
    val ver = LedgerTestFixtures.version("v-1", "ex-1", mapOf(MajorMuscleGroup.CORE to 1.0))
    val exZero = LedgerTestFixtures.exercise("ce-zero", "ex-1", ver.id, rir = null)
    val segZero = LedgerTestFixtures.segmentInput(
      segment = LedgerTestFixtures.segment("seg-zero", sentiment = null),
      exercises = listOf(exZero),
      setsByExerciseId = mapOf(
        exZero.id to listOf(
          LedgerTestFixtures.commitSet(
            id = "s-zero",
            commitExerciseId = exZero.id,
            versionId = ver.id,
            rawReactive = 0,
            stimulus = 0.0,
            attributes = SetAttributes(),
          ),
        ),
      ),
      versionsById = mapOf(ver.id to ver),
      muscleLoads = emptyMap(),
      systemicLoad = 0.0,
      expectedSystemicLoad = 10.0,
    )

    val initialStreak = StreakState(effectiveStreak = 2.0, lastActiveLocalDate = date.minusDays(1))
    val zeroRes = engine.computeDayAggregationDelta(
      date, seasonId, true, listOf(segZero), emptyList(), initialStreak, zeroMult, 1_000L,
    )
    assertEquals(0, zeroRes.totalDeltaXp)
    assertEquals(initialStreak, zeroRes.updatedStreakState)
  }
}
