package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.debrief.DebriefInputPatch
import me.fru1t.gitgood.core.contracts.debrief.LootItemCategory
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitExerciseAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSectionAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSection
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.FrozenLoads
import me.fru1t.gitgood.core.model.FrozenMuscleLoad
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObserveDebriefEnrichmentTest {

  @Test
  fun decomposedLootItemsMaintainExactSumParityAndExposeTrackProgress() = runTest {
    val h = FinalizationTestHarness(testScheduler)
    h.seedDefaultCatalog()
    // Seed enough prior seasonal XP so this workout pushes Season Athlete past level 1 -> 2.
    h.ledgerStore.appendEntries(
      listOf(
        LedgerEntry(
          id = "seed_xp_1",
          localDate = h.clock.currentLocalDate().minusDays(2),
          createdAtUtc = h.clock.nowUtcMillis() - 100_000L,
          seasonId = SeasonId.fromLocalDate(h.clock.currentLocalDate()),
          countsTowardSeasonal = true,
          sourceType = LedgerSourceType.WEEKLY_CLOSE,
          bucket = XpBucket.B,
          xpDelta = 800,
          description = "Seed XP",
        ),
      ),
    )

    h.draftStore.upsertDraft(
      h.customDraft(
        originType = OriginType.BLANK,
        workoutTemplateId = null,
        branchId = null,
        repsList = listOf(10, 10, 10),
        anchorKgOrLb = 160.0,
      ),
    )
    val ref = (h.finishUseCase.finish() as AppResult.Ok).value
    val pendingSnap = h.observeDebriefUseCase.observe(ref.commitId, ref.segmentId).first()!!
    assertEquals(SeasonId.fromLocalDate(h.clock.currentLocalDate()), pendingSnap.seasonId)

    val commitExId = h.commitStore.observeCommitDetail(ref.commitId).first()!!
      .segments.single().sections.single().exercises.single().exercise.id
    h.saveDebriefUseCase.save(
      ref.segmentId,
      DebriefInputPatch(
        exerciseRirUpdates = mapOf(commitExId to RirFeedback.MODERATE),
        overallSentiment = WorkoutSentiment.GOOD,
      ),
    )
    assertTrue(h.finalizeUseCase.finalize(ref.segmentId) is AppResult.Ok)

    val snap = h.observeDebriefUseCase.observe(ref.commitId, ref.segmentId).first()!!
    val loot = snap.lootChestItems!!
    assertTrue(loot.totalXpDelta > 0)
    assertEquals(
      loot.totalXpDelta,
      loot.bucketA.sumOf { it.xpAmount } + loot.bucketB.sumOf { it.xpAmount },
    )
    assertTrue(loot.bucketA.any { it.category == LootItemCategory.BASE_STIMULUS && it.subtitle != null })
    assertTrue(loot.bucketA.all { it.xpAmount > 0 })
    assertTrue(loot.bucketB.all { it.xpAmount > 0 })

    val seasonTrack = loot.seasonAthleteProgress!!
    assertTrue(seasonTrack.leveledUp)
    assertTrue(seasonTrack.levelAfter > seasonTrack.levelBefore)
    assertNotNull(loot.lifetimeAthleteProgress)
    assertNotNull(loot.muscleSeasonalProgress[MajorMuscleGroup.CHEST])
    assertNotNull(loot.muscleLifetimeProgress[MajorMuscleGroup.CHEST])

    assertTrue(snap.muscleStaminaUsage.isNotEmpty())
    val chestStamina = snap.muscleStaminaUsage.first { it.muscleId == MajorMuscleGroup.CHEST }
    assertEquals(100f, chestStamina.beforeReadinessPct, 0.01f)
    assertTrue(chestStamina.afterReadinessPct < chestStamina.beforeReadinessPct)
    assertTrue(chestStamina.subRegions.isNotEmpty())
    assertNotNull(snap.subRegionShift)
  }

  @Test
  fun handlesZeroSmallAndNegativeXpDeltasWithExactLedgerParity() = runTest {
    val h = FinalizationTestHarness(testScheduler)
    h.seedDefaultCatalog()
    val date = LocalDate.of(2026, 2, 10)
    val season = SeasonId.fromLocalDate(date)

    // 1. Zero XP segment
    val zeroCommit = syntheticFinalizedCommit("c_zero", "s_zero", 0, date, season, chestLoad = 0.0)
    h.commitStore.upsertCommitAggregate(zeroCommit)
    val zeroLoot = h.observeDebriefUseCase.observe("c_zero", "s_zero").first()!!.lootChestItems!!
    assertEquals(0, zeroLoot.totalXpDelta)
    assertTrue(zeroLoot.bucketA.isEmpty())
    assertTrue(zeroLoot.bucketB.isEmpty())

    // 2. Small 2 XP segment (Hamilton apportionment must drop 0-XP remainders and sum to 2)
    val smallCommit = syntheticFinalizedCommit("c_small", "s_small", 0, date.plusDays(1), season, chestLoad = 1.5)
    h.commitStore.upsertCommitAggregate(smallCommit)
    h.ledgerStore.appendEntries(
      listOf(
        LedgerEntry("e_small_a", date.plusDays(1), 100L, season, true, LedgerSourceType.COMMIT, XpBucket.A, 2, MajorMuscleGroup.CHEST, "c_small", "s_small", "Small A"),
      ),
    )
    val smallLoot = h.observeDebriefUseCase.observe("c_small", "s_small").first()!!.lootChestItems!!
    assertEquals(2, smallLoot.totalXpDelta)
    assertEquals(2, smallLoot.bucketA.sumOf { it.xpAmount })
    assertTrue(smallLoot.bucketA.all { it.xpAmount > 0 })

    // 3. Negative amend delta fallback preserves exact negative sum
    val negCommit = syntheticFinalizedCommit("c_neg", "s_neg", 0, date.plusDays(2), season, chestLoad = 1.5)
    h.commitStore.upsertCommitAggregate(negCommit)
    h.ledgerStore.appendEntries(
      listOf(
        LedgerEntry("e_neg_a", date.plusDays(2), 200L, season, true, LedgerSourceType.AMEND_DELTA, XpBucket.A, -18, MajorMuscleGroup.CHEST, "c_neg", "s_neg", "Amend A"),
        LedgerEntry("e_neg_b", date.plusDays(2), 201L, season, true, LedgerSourceType.AMEND_DELTA, XpBucket.B, -5, null, "c_neg", "s_neg", "Amend B"),
      ),
    )
    val negLoot = h.observeDebriefUseCase.observe("c_neg", "s_neg").first()!!.lootChestItems!!
    assertEquals(-23, negLoot.totalXpDelta)
    assertEquals(-18, negLoot.bucketA.sumOf { it.xpAmount })
    assertEquals(-5, negLoot.bucketB.sumOf { it.xpAmount })
  }

  @Test
  fun rollsMultiSegmentSameDayStaminaAndGuardsSparseCatalogMissingVersion() = runTest {
    val h = FinalizationTestHarness(testScheduler)
    h.seedDefaultCatalog()
    val date = h.clock.currentLocalDate()

    // Segment 0 followed by Segment 1 on the same day: segment 1 beforePct == segment 0 afterPct
    h.draftStore.upsertDraft(
      h.customDraft(draftId = "d_s0", originType = OriginType.BLANK, workoutTemplateId = null, branchId = null, repsList = listOf(10, 10), anchorKgOrLb = 150.0),
    )
    val ref0 = (h.finishUseCase.finish() as AppResult.Ok).value
    assertTrue(h.finalizeUseCase.finalize(ref0.segmentId) is AppResult.Ok)

    h.clock.advanceMillis(3_600_000L)
    h.draftStore.upsertDraft(
      h.customDraft(draftId = "d_s1", originType = OriginType.BLANK, workoutTemplateId = null, branchId = null, repsList = listOf(10, 10), anchorKgOrLb = 150.0),
    )
    val ref1 = (h.finishUseCase.finish() as AppResult.Ok).value
    assertTrue(h.finalizeUseCase.finalize(ref1.segmentId) is AppResult.Ok)

    val snap0 = h.observeDebriefUseCase.observe(ref0.commitId, ref0.segmentId).first()!!
    val snap1 = h.observeDebriefUseCase.observe(ref1.commitId, ref1.segmentId).first()!!
    val chest0 = snap0.muscleStaminaUsage.first { it.muscleId == MajorMuscleGroup.CHEST }
    val chest1 = snap1.muscleStaminaUsage.first { it.muscleId == MajorMuscleGroup.CHEST }
    assertEquals(chest0.afterReadinessPct, chest1.beforeReadinessPct, 0.2f)
    assertTrue(chest1.afterReadinessPct < chest1.beforeReadinessPct)

    // Sparse segment referencing an unknown exercise/version outside the 42d window falls back cleanly
    val sparseDate = date.plusDays(60)
    val sparseCommit = syntheticFinalizedCommit(
      commitId = "c_sparse",
      segmentId = "s_sparse",
      segIdx = 0,
      date = sparseDate,
      season = SeasonId.fromLocalDate(sparseDate),
      chestLoad = 4.0,
      exerciseId = "ex_missing",
      versionId = "ex_missing_v99",
    )
    h.commitStore.upsertCommitAggregate(sparseCommit)
    val sparseSnap = h.observeDebriefUseCase.observe("c_sparse", "s_sparse").first()!!
    val sparseChest = sparseSnap.muscleStaminaUsage.single { it.muscleId == MajorMuscleGroup.CHEST }
    assertTrue(sparseChest.afterReadinessPct <= sparseChest.beforeReadinessPct)
    assertTrue(sparseChest.subRegions.any { it.subRegion == MuscleSubRegion.MID_CHEST })
    assertNull(sparseSnap.subRegionShift)
    assertFalse(sparseSnap.muscleStaminaUsage.isEmpty())
    assertEquals(0.22, sparseSnap.nonagonTargetShares[MajorMuscleGroup.LEGS] ?: 0.0, 1e-6)
    assertTrue(sparseSnap.nonagonBeforeShares.isEmpty())
    assertTrue(sparseSnap.nonagonAfterShares.isEmpty())
  }

  @Test
  fun populatesNonagonTargetAndBeforeAfterSharesWhenSnapshotsExist() = runTest {
    val h = FinalizationTestHarness(testScheduler)
    h.seedDefaultCatalog()
    val date = LocalDate.of(2026, 3, 15)
    val priorDay = date.minusDays(1)
    h.derivedCacheStore.replaceSnapshotsFrom(
      priorDay,
      listOf(
        DerivedDailySnapshot(priorDay, MajorMuscleGroup.LEGS, capacity42d = 6.0),
        DerivedDailySnapshot(priorDay, MajorMuscleGroup.CHEST, capacity42d = 4.0),
        DerivedDailySnapshot(date, MajorMuscleGroup.LEGS, capacity42d = 6.0),
        DerivedDailySnapshot(date, MajorMuscleGroup.CHEST, capacity42d = 6.0),
      ),
    )
    h.commitStore.upsertCommitAggregate(
      syntheticFinalizedCommit("c_nonagon", "s_nonagon", 0, date, SeasonId.fromLocalDate(date), chestLoad = 2.0),
    )
    val snap = h.observeDebriefUseCase.observe("c_nonagon", "s_nonagon").first()!!
    assertEquals(0.22, snap.nonagonTargetShares[MajorMuscleGroup.LEGS] ?: 0.0, 1e-6)
    assertEquals(0.6, snap.nonagonBeforeShares[MajorMuscleGroup.LEGS] ?: 0.0, 1e-6)
    assertEquals(0.5, snap.nonagonAfterShares[MajorMuscleGroup.LEGS] ?: 0.0, 1e-6)
    assertEquals(0.5, snap.nonagonAfterShares[MajorMuscleGroup.CHEST] ?: 0.0, 1e-6)
  }

  private fun syntheticFinalizedCommit(
    commitId: String,
    segmentId: String,
    segIdx: Int,
    date: LocalDate,
    season: SeasonId,
    chestLoad: Double,
    exerciseId: String = "ex_press_1",
    versionId: String = "ex_press_1_v1",
  ): CommitAggregate {
    val sets = if (chestLoad > 0.0) {
      listOf(
        CommitSet(
          id = "${segmentId}_set_0", commitExerciseId = "${segmentId}_ex_0", sequenceIndex = 0,
          exerciseVersionId = versionId, rawAnchor = 100.0, rawReactive = 8,
          stationSnapshot = SyntheticFixtures.stationSnapshot(), effectiveLoadSi = 100.0,
          completedAtUtc = 1000L, setStimulus = chestLoad,
        ),
      )
    } else emptyList()
    val frozen = if (chestLoad > 0.0) FrozenLoads(listOf(FrozenMuscleLoad(MajorMuscleGroup.CHEST, chestLoad))) else FrozenLoads()
    val exAgg = CommitExerciseAggregate(
      exercise = CommitExercise(
        id = "${segmentId}_ex_0", sectionId = "${segmentId}_sec_0", exerciseId = exerciseId,
        exerciseVersionId = versionId, canonicalNameSnapshot = "Synthetic Press",
        sortOrder = 0, restSecondsUsed = 90,
      ),
      sets = sets,
    )
    return CommitAggregate(
      commit = Commit(commitId, date, 1000L, 1000L, 0, "UTC", season),
      segments = listOf(
        CommitSegmentAggregate(
          segment = CommitSegment(
            id = segmentId, commitId = commitId, segmentIndex = segIdx, originType = OriginType.BLANK,
            effortSlider = 5, startedAtUtc = 500L, finishedAtUtc = 1000L, elapsedDurationMs = 500L,
            templateCompletionStatus = TemplateCompletionStatus.NOT_APPLICABLE,
            finalizationStatus = FinalizationStatus.FINALIZED, frozenLoads = frozen,
          ),
          sections = listOf(CommitSectionAggregate(CommitSection("${segmentId}_sec_0", segmentId, 0), listOf(exAgg))),
        ),
      ),
    )
  }
}
