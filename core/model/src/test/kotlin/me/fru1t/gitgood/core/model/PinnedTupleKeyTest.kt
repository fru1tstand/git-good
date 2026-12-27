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
  fun formatsSortedUnitLessKeysAndStripsTrailingZerosDeterministically() {
    val input = mapOf(
      MetricDimension.DURATION to 60.0,
      MetricDimension.DISTANCE to 4.572,
    )
    val key = PinnedTupleKey.format(input)
    assertEquals("distance=4.572|duration=60", key)

    val roundTripped = PinnedTupleKey.parse(key)
    assertEquals(input, roundTripped)
  }

  @Test
  fun parsesLegacyV1KeysAndCanonicalizesToUnitLessKeys() {
    val parsed = PinnedTupleKey.parse("distance_m=4.572|duration_s=60|incline_pct=5|level=8|load_kg=20|pressure_psi=30|speed_mps=3.5|tempo_s=3")
    assertEquals(
      mapOf(
        MetricDimension.DISTANCE to 4.572,
        MetricDimension.DURATION to 60.0,
        MetricDimension.INCLINE to 5.0,
        MetricDimension.INTENSITY to 8.0,
        MetricDimension.WEIGHT to 20.0,
        MetricDimension.PRESSURE to 30.0,
        MetricDimension.SPEED to 3.5,
        MetricDimension.TEMPO to 3.0,
      ),
      parsed,
    )
    assertEquals("duration=60|incline=5", PinnedTupleKey.canonicalize("incline_pct=5|duration_s=60"))
  }

  @Test
  fun handlesZeroAndNegativeZeroDeterministically() {
    val formatted = PinnedTupleKey.format(mapOf(MetricDimension.INCLINE to -0.0))
    assertEquals("incline=0", formatted)
    assertEquals(mapOf(MetricDimension.INCLINE to 0.0), PinnedTupleKey.parse(formatted))
  }

  @Test
  fun rejectsCorruptedDelimiterOrUnknownDimensionStrings() {
    val invalidInputs = listOf(
      "|",
      "=",
      "|duration=60",
      "duration=60|",
      "distance=4.572||duration=60",
      "duration=60=1",
      "duration=",
      "=60",
      "unknown_dim=10",
      "duration=60|duration=30",
      "duration=60|duration_s=30",
      "duration=NaN",
      "duration=Infinity",
      "duration=abc",
      " duration=60",
    )
    for (bad in invalidInputs) {
      assertThrows("Expected failure for '$bad'", IllegalArgumentException::class.java) {
        PinnedTupleKey.parse(bad)
      }
      assertNull("Expected parseOrNull to return null for '$bad'", PinnedTupleKey.parseOrNull(bad))
    }
  }
}
