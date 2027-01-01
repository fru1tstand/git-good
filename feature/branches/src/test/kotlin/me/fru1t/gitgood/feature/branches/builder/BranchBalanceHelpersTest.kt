package me.fru1t.gitgood.feature.branches.builder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BranchBalanceHelpersTest {

  @Test
  fun balanceBarHelpers_enforceToleranceAndScaleMaxEdges() {
    assertEquals(0.01f, computeScaleMax(listOf(0f, 0f), listOf(0f)), 1e-6f)
    assertEquals(0.25f, computeScaleMax(listOf(0.10f, 0.25f), listOf(0.22f)), 1e-6f)

    assertTrue(isWithinTargetTolerance(actual = 0.08f, target = 0.10f))
    assertTrue(isWithinTargetTolerance(actual = 0.12f, target = 0.10f))
    assertFalse(isWithinTargetTolerance(actual = 0.079f, target = 0.10f))
    assertFalse(isWithinTargetTolerance(actual = 0.121f, target = 0.10f))
    assertFalse(isWithinTargetTolerance(actual = 0.08f, target = 0f))
  }
}
