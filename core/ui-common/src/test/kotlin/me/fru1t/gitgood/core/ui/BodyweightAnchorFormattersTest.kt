package me.fru1t.gitgood.core.ui

import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.model.InputUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

  @Test
  fun formatBodyweightAnchorAnnotated_usesHalvedOperatorSpaceSpansWithAsciiParity() {
    val added = UnitFormatters.formatBodyweightAnchorAnnotated(25.0, 1.0)!!
    assertEquals("BW + 25", added.text)
    assertEquals(2, added.spanStyles.size)
    assertTrue(added.spanStyles.all { it.item.fontSize == 5.sp })
    assertEquals(" ", added.text.substring(added.spanStyles[0].start, added.spanStyles[0].end))
    assertEquals(" ", added.text.substring(added.spanStyles[1].start, added.spanStyles[1].end))

    val assisted = UnitFormatters.formatBodyweightAnchorAnnotated(-30.0, 0.65)!!
    assertEquals("65% BW - 30", assisted.text)
    assertEquals(2, assisted.spanStyles.size)

    val pureBw = UnitFormatters.formatBodyweightAnchorAnnotated(0.0, 1.0)!!
    assertEquals("BW", pureBw.text)
    assertTrue(pureBw.spanStyles.isEmpty())

    assertNull(UnitFormatters.formatBodyweightAnchorAnnotated(135.0, 0.0))
  }
}
