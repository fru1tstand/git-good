package me.fru1t.gitgood.core.ui

import me.fru1t.gitgood.core.model.InputUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BodyweightAnchorFormattersTest {

  @Test
  fun formatBodyweightAnchorValue_formatsFullAndFractionalBodyweightWithoutParens() {
    assertNull(UnitFormatters.formatBodyweightAnchorValue(135.0, 0.0))
    assertNull(UnitFormatters.formatBodyweightAnchorValue(135.0, -0.5))
    assertNull(UnitFormatters.formatBodyweightAnchorValue(Double.NaN, 1.0))

    assertEquals("BW", UnitFormatters.formatBodyweightAnchorValue(0.0, 1.0))
    assertEquals("BW", UnitFormatters.formatBodyweightAnchorValue(0.001, 1.0))
    assertEquals("BW + 25", UnitFormatters.formatBodyweightAnchorValue(25.0, 1.0))
    assertEquals("BW - 30", UnitFormatters.formatBodyweightAnchorValue(-30.0, 1.0))
    assertEquals("BW + 12.5", UnitFormatters.formatBodyweightAnchorValue(12.5, 1.0))

    assertEquals("65% BW", UnitFormatters.formatBodyweightAnchorValue(0.0, 0.65))
    assertEquals("65% BW + 25", UnitFormatters.formatBodyweightAnchorValue(25.0, 0.65))
    assertEquals("65% BW - 30", UnitFormatters.formatBodyweightAnchorValue(-30.0, 0.65))
    assertEquals("30% BW", UnitFormatters.formatBodyweightAnchorValue(0.0, 0.30))
  }

  @Test
  fun formatBodyweightAnchorFull_appendsUnitOnlyWhenAddedOrAssistedIsNonZero() {
    assertNull(UnitFormatters.formatBodyweightAnchorFull(135.0, 0.0, InputUnit.LB))
    assertEquals("BW", UnitFormatters.formatBodyweightAnchorFull(0.0, 1.0, InputUnit.LB))
    assertEquals("65% BW", UnitFormatters.formatBodyweightAnchorFull(0.0, 0.65, InputUnit.KG))
    assertEquals("BW + 25 lb", UnitFormatters.formatBodyweightAnchorFull(25.0, 1.0, InputUnit.LB))
    assertEquals("BW - 30 lb", UnitFormatters.formatBodyweightAnchorFull(-30.0, 1.0, InputUnit.LB))
    assertEquals("65% BW + 20 kg", UnitFormatters.formatBodyweightAnchorFull(20.0, 0.65, InputUnit.KG))
  }
}
