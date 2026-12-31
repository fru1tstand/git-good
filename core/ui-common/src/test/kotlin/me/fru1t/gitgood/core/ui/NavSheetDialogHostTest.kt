package me.fru1t.gitgood.core.ui

import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NavSheetDialogHostTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun navSheetDialogProperties_enforcesEdgeToEdgeAndExplicitBackHandling() {
    assertFalse(NavSheetDialogProperties.dismissOnBackPress)
    assertFalse(NavSheetDialogProperties.dismissOnClickOutside)
    assertFalse(NavSheetDialogProperties.usePlatformDefaultWidth)
    assertFalse(NavSheetDialogProperties.decorFitsSystemWindows)
  }

  @Test
  fun navSheetDialogHost_appliesDesignReviewModifierAndClearsWindowDimInsideDialog() {
    var observedView: View? = null
    var observedWindow: Window? = null

    composeRule.setContent {
      GitGoodTheme {
        CompositionLocalProvider(
          LocalDesignReviewDialogModifier provides Modifier.testTag("dialog_design_review_root"),
        ) {
          Dialog(
            onDismissRequest = {},
            properties = NavSheetDialogProperties,
          ) {
            NavSheetDialogHost {
              val view = LocalView.current
              observedView = view
              observedWindow = (view.parent as? DialogWindowProvider)?.window
              Text(
                text = "Modal Sheet Body",
                modifier = Modifier.testTag("dialog_sheet_content"),
              )
            }
          }
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("dialog_design_review_root").assertIsDisplayed()
    composeRule.onNodeWithTag("dialog_sheet_content").assertIsDisplayed()

    val window = requireNotNull(observedWindow) { "Expected DialogWindowProvider window inside Dialog" }
    val view = requireNotNull(observedView) { "Expected dialog Compose view" }
    assertFalse(
      "Expected FLAG_DIM_BEHIND to be cleared",
      (window.attributes.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0,
    )
    assertEquals(0f, window.attributes.dimAmount, 0.001f)
    assertEquals(WindowManager.LayoutParams.MATCH_PARENT, window.attributes.width)
    assertEquals(WindowManager.LayoutParams.MATCH_PARENT, window.attributes.height)
    assertTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      assertFalse(
        "Expected navigation bar contrast enforcement to be disabled",
        window.isNavigationBarContrastEnforced,
      )
    }
    val insetsController = WindowCompat.getInsetsController(window, view)
    assertFalse(insetsController.isAppearanceLightStatusBars)
    assertFalse(insetsController.isAppearanceLightNavigationBars)
  }
}
