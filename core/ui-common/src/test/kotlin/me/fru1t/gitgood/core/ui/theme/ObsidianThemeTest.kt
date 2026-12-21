package me.fru1t.gitgood.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ObsidianThemeTest {

  @get:Rule
  val composeRule = createComposeRule()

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
  fun gitGoodColors_exposesTokensSoftHelpersAndSupersetWrapping() {
    val colors = ObsidianForgeColors
    assertEquals(Color(0xFF0B0E14), colors.canvas)
    assertEquals(Color(0xFF121721), colors.card)
    assertEquals(Color(0xFF1A2130), colors.elevated)
    assertEquals(Color(0xFF222B3E), colors.interactive)
    assertEquals(Color(0xFF0E131B), colors.completed)
    assertEquals(Color(0xBD05080D), colors.scrim)
    assertEquals(Color(0xFF22C55E), colors.commit)
    assertEquals(Color(0xFF38BDF8), colors.xp)
    assertEquals(Color(0xFFF59E0B), colors.legendary)
    assertEquals(Color(0xFFFB7185), colors.cardio)
    assertEquals(Color(0xFFF97316), colors.resume)
    assertEquals(Color(0xFFC084FC), colors.failure)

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

  @Test
  fun gitGoodTheme_providesObsidianTokensAndTabularMonospace() {
    var resolvedBg: Color? = null
    var resolvedCanvas: Color? = null
    var resolvedMonoFeatures: String? = null

    composeRule.setContent {
      GitGoodTheme {
        resolvedBg = MaterialTheme.colorScheme.background
        resolvedCanvas = GitGoodTheme.colors.canvas
        resolvedMonoFeatures = GitGoodTheme.typography.monoTitleMd.fontFeatureSettings
      }
    }

    composeRule.waitForIdle()
    assertEquals(ObsidianForgeColors.canvas, resolvedBg)
    assertEquals(ObsidianForgeColors.canvas, resolvedCanvas)
    assertEquals("tnum", resolvedMonoFeatures)
  }
}
