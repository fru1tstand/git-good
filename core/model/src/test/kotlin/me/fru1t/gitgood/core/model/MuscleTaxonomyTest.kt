package me.fru1t.gitgood.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MuscleTaxonomyTest {

  @Test
  fun majorMuscleGroupsHaveNineEntriesSummingToOne() {
    assertEquals(9, MajorMuscleGroup.entries.size)
    assertEquals(0.22, MajorMuscleGroup.LEGS.defaultNonagonShare, 1e-9)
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
  fun majorSubregionRatiosEnforcesSinglePrimaryAndThreeCreditTiers() {
    val valid = MajorSubregionRatios(
      majorWeights = mapOf(
        MajorMuscleGroup.CHEST to 1.0,
        MajorMuscleGroup.TRICEPS to 0.5,
        MajorMuscleGroup.SHOULDERS to 0.25,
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
    assertEquals(MajorMuscleGroup.CHEST, valid.primaryMuscleOrNull())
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
    assertNull(noPrimary.primaryMuscleOrNull())

    val multiPrimary = MajorSubregionRatios(
      majorWeights = mapOf(
        MajorMuscleGroup.CHEST to 1.0,
        MajorMuscleGroup.TRICEPS to 1.0,
      ),
    )
    assertFalse(multiPrimary.isValid())
    assertNull(multiPrimary.primaryMuscleOrNull())

    val nonTierCredit = MajorSubregionRatios(
      majorWeights = mapOf(
        MajorMuscleGroup.CHEST to 1.0,
        MajorMuscleGroup.SHOULDERS to 0.35,
      ),
    )
    assertFalse(nonTierCredit.isValid())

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

  @Test
  fun muscleCreditTierAndCardioZoneMappings() {
    assertEquals(MuscleCreditTier.PRIMARY, MuscleCreditTier.fromWeight(1.0))
    assertEquals(MuscleCreditTier.SYNERGIST, MuscleCreditTier.fromWeight(0.5))
    assertEquals(MuscleCreditTier.STABILIZER, MuscleCreditTier.fromWeight(0.25))
    assertNull(MuscleCreditTier.fromWeight(0.35))

    assertEquals(CardioZone.ZONE_2, CardioZone.fromSubRegion(MuscleSubRegion.ZONE_2))
    assertEquals(CardioZone.ZONE_3_4, CardioZone.fromSubRegion(MuscleSubRegion.ZONE_3_4))
    assertEquals(CardioZone.ZONE_5, CardioZone.fromSubRegion(MuscleSubRegion.ZONE_5))
    assertNull(CardioZone.fromSubRegion(MuscleSubRegion.QUADS))
  }
}
