package me.fru1t.gitgood.engine.xp.ledger

import java.time.LocalDate
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.model.XpEconomyConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class LevelCurveCalculatorTest {

  private val engine = XpLedgerEngineImpl()
  private val config = XpEconomyConfig.Default

  @Test
  fun xpToNextLevel_matchesAllFourTracksFormula() {
    assertEquals(120, LevelCurveCalculator.xpToAdvanceFromLevel(1, LevelTrack.SEASONAL_MUSCLE, config))
    assertEquals(276, LevelCurveCalculator.xpToAdvanceFromLevel(2, LevelTrack.SEASONAL_MUSCLE, config))
    assertEquals(150, LevelCurveCalculator.xpToAdvanceFromLevel(1, LevelTrack.LIFETIME_MUSCLE, config))
    assertEquals(1200, LevelCurveCalculator.xpToAdvanceFromLevel(1, LevelTrack.LIFETIME_ATHLETE, config))
    assertEquals(900, LevelCurveCalculator.xpToAdvanceFromLevel(1, LevelTrack.SEASONAL_ATHLETE, config))
  }

  @Test
  fun zeroAndNegativeXp_clampToLevelOneWithZeroIntoCurrentLevel() {
    for (track in LevelTrack.entries) {
      val expectedToNext = LevelCurveCalculator.xpToAdvanceFromLevel(1, track, config)
      val atZero = engine.computeLevelFromXp(0, track, config)
      assertEquals(1, atZero.level)
      assertEquals(0, atZero.xpIntoCurrentLevel)
      assertEquals(expectedToNext, atZero.xpToNextLevel)

      val atNegative = engine.computeLevelFromXp(-75, track, config)
      assertEquals(1, atNegative.level)
      assertEquals(0, atNegative.xpIntoCurrentLevel)
      assertEquals(expectedToNext, atNegative.xpToNextLevel)
    }
  }

  @Test
  fun downwardLevelSync_dropsAcrossMultipleLevelsWhenNegativeAmendEntriesReduceTotalXp() {
    val date = LocalDate.of(2026, 1, 15)
    val season = SeasonId.of(2026, 1)
    // Seasonal Muscle: L1->L2 = 120, L2->L3 = 276 (cum 396), L3->L4 = 448 (cum 844)
    val initialEntries = listOf(
      LedgerTestFixtures.ledgerEntry(
        id = "e1",
        localDate = date,
        seasonId = season,
        bucket = XpBucket.A,
        xpDelta = 500,
        muscleId = MajorMuscleGroup.CHEST,
      ),
    )

    val beforeDrop = engine.computeLevelFromXp(initialEntries.sumOf { it.xpDelta }, LevelTrack.SEASONAL_MUSCLE)
    assertEquals(3, beforeDrop.level)
    assertEquals(104, beforeDrop.xpIntoCurrentLevel)
    assertEquals(448, beforeDrop.xpToNextLevel)

    // Negative AMEND_DELTA drops total XP from 500 to 150 -> Level 2 (30 / 276)
    val afterFirstDrop = initialEntries + LedgerTestFixtures.ledgerEntry(
      id = "e2",
      localDate = date,
      seasonId = season,
      bucket = XpBucket.A,
      xpDelta = -350,
      muscleId = MajorMuscleGroup.CHEST,
    )
    val levelAfterFirstDrop = engine.computeLevelFromXp(
      afterFirstDrop.sumOf { it.xpDelta },
      LevelTrack.SEASONAL_MUSCLE,
    )
    assertEquals(2, levelAfterFirstDrop.level)
    assertEquals(30, levelAfterFirstDrop.xpIntoCurrentLevel)
    assertEquals(276, levelAfterFirstDrop.xpToNextLevel)

    // Second negative AMEND_DELTA drops total XP from 150 to 80 -> Level 1 (80 / 120)
    val afterSecondDrop = afterFirstDrop + LedgerTestFixtures.ledgerEntry(
      id = "e3",
      localDate = date,
      seasonId = season,
      bucket = XpBucket.A,
      xpDelta = -70,
      muscleId = MajorMuscleGroup.CHEST,
    )
    val levelAfterSecondDrop = engine.computeLevelFromXp(
      afterSecondDrop.sumOf { it.xpDelta },
      LevelTrack.SEASONAL_MUSCLE,
    )
    assertEquals(1, levelAfterSecondDrop.level)
    assertEquals(80, levelAfterSecondDrop.xpIntoCurrentLevel)
    assertEquals(120, levelAfterSecondDrop.xpToNextLevel)
  }
}
