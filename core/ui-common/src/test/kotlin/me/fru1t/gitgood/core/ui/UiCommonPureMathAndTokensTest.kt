package me.fru1t.gitgood.core.ui

import me.fru1t.gitgood.core.ui.components.evaluatePaperSmack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class UiCommonPureMathAndTokensTest {

  @Test
  fun wormholeEvaluatePaperSmack_staysTransparentAtBoundsAndOpaqueMidWipe() {
    assertEquals(0f, evaluatePaperSmack(0f, 1000f).alpha, 0.001f)
    assertEquals(1f, evaluatePaperSmack(0.20f, 1000f).alpha, 0.001f)
    assertEquals(1f, evaluatePaperSmack(0.50f, 1000f).alpha, 0.001f)
    assertEquals(1f, evaluatePaperSmack(0.80f, 1000f).alpha, 0.001f)
    assertEquals(0f, evaluatePaperSmack(0.95f, 1000f).alpha, 0.001f)
    assertEquals(0f, evaluatePaperSmack(1f, 1000f).alpha, 0.001f)
  }

  @Test
  fun navSheetDialogProperties_enforcesEdgeToEdgeAndExplicitBackHandling() {
    assertFalse(NavSheetDialogProperties.dismissOnBackPress)
    assertFalse(NavSheetDialogProperties.dismissOnClickOutside)
    assertFalse(NavSheetDialogProperties.usePlatformDefaultWidth)
    assertFalse(NavSheetDialogProperties.decorFitsSystemWindows)
  }
}
