package me.fru1t.gitgood.engine.xp.bucketa

import me.fru1t.gitgood.core.contracts.character.MultiplierInputs
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import org.junit.Assert.assertEquals
import org.junit.Test

class MultiplierCalculatorTest {

  @Test
  fun wellRoundedRequiresAllNonInjuredMusclesActiveAndRatioAbovePointFourZero() {
    val allActiveEven = MajorMuscleGroup.entries.associateWith { 1.0 }
    // lowest / median = 1.0 -> max +0.15 bonus
    assertEquals(0.15, MultiplierCalculator.computeWellRoundedBonus(allActiveEven), 1e-9)

    // One muscle below 0.15 -> 0.0 bonus
    val oneInactive = allActiveEven.toMutableMap().apply { put(MajorMuscleGroup.FOREARMS, 0.14) }
    assertEquals(0.0, MultiplierCalculator.computeWellRoundedBonus(oneInactive), 1e-9)

    // Injured muscle at 0.0 is excluded from the threshold & ratio check
    assertEquals(
      0.15,
      MultiplierCalculator.computeWellRoundedBonus(
        capacities = oneInactive,
        injuredMuscles = setOf(MajorMuscleGroup.FOREARMS),
      ),
      1e-9,
    )

    // Exactly 0.40 ratio -> 0.0 (must strictly exceed 0.40)
    val exactlyPointFour = allActiveEven.toMutableMap().apply { put(MajorMuscleGroup.FOREARMS, 0.40) }
    assertEquals(0.0, MultiplierCalculator.computeWellRoundedBonus(exactlyPointFour), 1e-9)

    // Midpoint (0.40 + 0.75) / 2 = 0.575 -> +0.10 bonus
    val midpoint = allActiveEven.toMutableMap().apply { put(MajorMuscleGroup.FOREARMS, 0.575) }
    assertEquals(0.10, MultiplierCalculator.computeWellRoundedBonus(midpoint), 1e-9)
  }

  @Test
  fun overloadMomentumAndCombinedCapStackAdditivelyUpToOnePointTwoZero() {
    assertEquals(0.0, MultiplierCalculator.computeOverloadMomentumBonus(0), 1e-9)
    assertEquals(0.0, MultiplierCalculator.computeOverloadMomentumBonus(1), 1e-9)
    assertEquals(0.05, MultiplierCalculator.computeOverloadMomentumBonus(2), 1e-9)
    assertEquals(0.05, MultiplierCalculator.computeOverloadMomentumBonus(5), 1e-9)

    val maxStacked = MultiplierCalculator.computeFromInputs(
      MultiplierInputs(activeMuscleRatio = 0.90, consecutiveOverloadCommits = 3),
    )
    assertEquals(0.15, maxStacked.wellRoundedBonus, 1e-9)
    assertEquals(0.05, maxStacked.overloadMomentumBonus, 1e-9)
    assertEquals(1.20, maxStacked.combinedMultiplier, 1e-9)

    val overloadOnly = MultiplierCalculator.computeFromInputs(
      MultiplierInputs(activeMuscleRatio = 0.30, consecutiveOverloadCommits = 2),
    )
    assertEquals(0.0, overloadOnly.wellRoundedBonus, 1e-9)
    assertEquals(0.05, overloadOnly.overloadMomentumBonus, 1e-9)
    assertEquals(1.05, overloadOnly.combinedMultiplier, 1e-9)
  }
}
