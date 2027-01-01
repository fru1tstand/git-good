package me.fru1t.gitgood.core.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ObsidianThemeTest {

  @Test
  fun readinessStyle_coversAllBandsAndNeglectedState() {
    val fresh = ReadinessStyle.from(92f, isNeglected = false)
    val recovering = ReadinessStyle.from(60f, isNeglected = false)
    val fatigued = ReadinessStyle.from(32f, isNeglected = false)
    val gone = ReadinessStyle.from(8f, isNeglected = false)
    val neglected = ReadinessStyle.from(95f, isNeglected = true)

    assertEquals("Fresh", fresh.bandLabel)
    assertEquals(ReadinessStyle.FreshColor, fresh.stroke)

    assertEquals("Recovering", recovering.bandLabel)
    assertEquals(ReadinessStyle.RecoveringColor, recovering.stroke)

    assertEquals("Fatigued", fatigued.bandLabel)
    assertEquals(ReadinessStyle.FatiguedColor, fatigued.stroke)

    assertEquals("Gone", gone.bandLabel)
    assertEquals(ReadinessStyle.GoneColor, gone.stroke)

    assertEquals("Neglected", neglected.bandLabel)
    assertEquals(Color(0xFF131720), neglected.fill)
    assertEquals(Color(0xFF334155), neglected.stroke)
    assertEquals(Color(0xFF64748B), neglected.ink)
  }

  @Test
  fun readinessStyle_interpolatesSmoothlyAndClampsOutOfRange() {
    val midHigh = ReadinessStyle.from(75f, isNeglected = false)
    assertEquals("Fresh", midHigh.bandLabel)
    assertNotEquals(ReadinessStyle.FreshColor, midHigh.stroke)
    assertNotEquals(ReadinessStyle.RecoveringColor, midHigh.stroke)

    val belowZero = ReadinessStyle.from(-25f, isNeglected = false)
    assertEquals("Gone", belowZero.bandLabel)
    assertEquals(ReadinessStyle.GoneColor, belowZero.stroke)

    val aboveHundred = ReadinessStyle.from(140f, isNeglected = false)
    assertEquals("Fresh", aboveHundred.bandLabel)
    assertEquals(ReadinessStyle.FreshColor, aboveHundred.stroke)
  }

  @Test
  fun gitGoodColors_exposesSoftHelpersAndSupersetWrapping() {
    val colors = ObsidianForgeColors
    assertEquals(colors.supersetSlotA, colors.supersetColor(0))
    assertEquals(colors.supersetSlotB, colors.supersetColor(1))
    assertEquals(colors.supersetSlotC, colors.supersetColor(2))
    assertEquals(colors.supersetSlotD, colors.supersetColor(3))
    assertEquals(colors.supersetSlotA, colors.supersetColor(4))
    assertEquals(colors.supersetSlotD, colors.supersetColor(-1))

    assertTrue(colors.commitSoftFill.alpha in 0.13f..0.17f)
    assertTrue(colors.commitSoftBorder.alpha in 0.37f..0.46f)
    assertTrue(colors.softFill(colors.xp).alpha in 0.13f..0.17f)
    assertTrue(colors.softBorder(colors.xp).alpha in 0.37f..0.46f)
  }
}
