package me.fru1t.gitgood.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MuscleTaxonomyTest {

  @Test
  fun majorMuscleGroupsHaveNineEntriesSummingToOne() {
    assertEquals(9, MajorMuscleGroup.entries.size)
    val sum = MajorMuscleGroup.entries.sumOf { it.defaultNonagonShare }
    assertEquals(1.0, sum, 1e-9)

    assertEquals(
      setOf(
        MajorMuscleGroup.LEGS,
        MajorMuscleGroup.BACK,
        MajorMuscleGroup.CHEST,
        MajorMuscleGroup.SHOULDERS,
        MajorMuscleGroup.CARDIO,
      ),
      MajorMuscleGroup.entries.filter { it.isLargeGroup }.toSet(),
    )
    assertEquals(
      setOf(
        MajorMuscleGroup.CORE,
        MajorMuscleGroup.TRICEPS,
        MajorMuscleGroup.BICEPS,
        MajorMuscleGroup.FOREARMS,
      ),
      MajorMuscleGroup.entries.filterNot { it.isLargeGroup }.toSet(),
    )
  }

  @Test
  fun subRegionsSumStrictlyToOnePerMajorGroup() {
    for (group in MajorMuscleGroup.entries) {
      val subRegions = MuscleSubRegion.forGroup(group)
      assertTrue("Expected sub-regions for $group", subRegions.isNotEmpty())
      val sum = subRegions.sumOf { it.defaultShare }
      assertEquals("Sub-region shares for $group must sum to 1.0", 1.0, sum, 1e-9)
    }
  }

  @Test
  fun majorSubregionRatiosValidationAndFallbacks() {
    val valid = MajorSubregionRatios(
      majorWeights = mapOf(
        MajorMuscleGroup.CHEST to 1.0,
        MajorMuscleGroup.TRICEPS to 0.5,
        MajorMuscleGroup.SHOULDERS to 0.35,
      ),
      subRegionShares = mapOf(
        MajorMuscleGroup.CHEST to mapOf(
          MuscleSubRegion.UPPER_CHEST to 0.70,
          MuscleSubRegion.MID_CHEST to 0.30,
        ),
      ),
    )
    assertTrue(valid.isValid())
    assertEquals(setOf(MajorMuscleGroup.CHEST), valid.primaryMuscles())
    assertEquals(
      setOf(MajorMuscleGroup.TRICEPS, MajorMuscleGroup.SHOULDERS),
      valid.secondaryMuscles(),
    )
    assertEquals(
      MuscleSubRegion.defaultSharesForGroup(MajorMuscleGroup.TRICEPS),
      valid.effectiveSubRegionShares(MajorMuscleGroup.TRICEPS),
    )

    val noPrimary = MajorSubregionRatios(
      majorWeights = mapOf(MajorMuscleGroup.CHEST to 0.5),
    )
    assertFalse(noPrimary.isValid())

    val mismatchedSubRegion = MajorSubregionRatios(
      majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0),
      subRegionShares = mapOf(
        MajorMuscleGroup.CHEST to mapOf(MuscleSubRegion.LATS to 1.0),
      ),
    )
    assertFalse(mismatchedSubRegion.isValid())

    val nonSummingSubRegions = MajorSubregionRatios(
      majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0),
      subRegionShares = mapOf(
        MajorMuscleGroup.CHEST to mapOf(MuscleSubRegion.MID_CHEST to 0.8),
      ),
    )
    assertFalse(nonSummingSubRegions.isValid())
  }
}
