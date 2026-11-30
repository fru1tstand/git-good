package me.fru1t.gitgood.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PinnedTupleKeyTest {

  @Test
  fun emptyMapFormatsToEmptyStringAndRoundTrips() {
    assertEquals("", PinnedTupleKey.format(emptyMap()))
    assertEquals(emptyMap<MetricDimension, Double>(), PinnedTupleKey.parse(""))
  }

  @Test
  fun formatsSortedAndStripsTrailingZerosDeterministically() {
    val input = mapOf(
      MetricDimension.DURATION_S to 60.0,
      MetricDimension.DISTANCE_M to 4.572,
    )
    val key = PinnedTupleKey.format(input)
    assertEquals("distance_m=4.572|duration_s=60", key)

    val roundTripped = PinnedTupleKey.parse(key)
    assertEquals(input, roundTripped)
  }

  @Test
  fun handlesZeroAndNegativeZeroDeterministically() {
    val formatted = PinnedTupleKey.format(mapOf(MetricDimension.INCLINE_PCT to -0.0))
    assertEquals("incline_pct=0", formatted)
    assertEquals(mapOf(MetricDimension.INCLINE_PCT to 0.0), PinnedTupleKey.parse(formatted))
  }

  @Test
  fun rejectsCorruptedDelimiterOrUnknownDimensionStrings() {
    val invalidInputs = listOf(
      "|",
      "=",
      "|duration_s=60",
      "duration_s=60|",
      "distance_m=4.572||duration_s=60",
      "duration_s=60=1",
      "duration_s=",
      "=60",
      "unknown_dim=10",
      "duration_s=60|duration_s=30",
      "duration_s=NaN",
      "duration_s=Infinity",
      "duration_s=abc",
      " duration_s=60",
    )
    for (bad in invalidInputs) {
      assertThrows("Expected failure for '$bad'", IllegalArgumentException::class.java) {
        PinnedTupleKey.parse(bad)
      }
      assertNull("Expected parseOrNull to return null for '$bad'", PinnedTupleKey.parseOrNull(bad))
    }
  }
}
