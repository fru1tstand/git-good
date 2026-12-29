package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.ui.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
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
class GitGoodTopHeaderAndLabelsTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun screenHorizontalSpacing_equals8Dp() {
    assertEquals(8.dp, GitGoodSpacing.screenHorizontal)
  }

  @Test
  fun gitGoodTopHeader_rendersBackSubtitleActions_andOmitsBackWhenNull() {
    var backClicks = 0

    composeRule.setContent {
      GitGoodTheme {
        GitGoodTopHeader(
          title = "Import from FitNotes",
          subtitle = "Step 1 of 4 · Select File",
          onBackClick = { backClicks++ },
          backButtonTestTag = "header_back",
          titleTestTag = "header_title",
          subtitleTestTag = "header_subtitle",
          actions = { Text("Save") },
        )
      }
    }

    composeRule.onNodeWithTag("header_title").assertTextEquals("Import from FitNotes")
    composeRule.onNodeWithTag("header_subtitle").assertTextEquals("Step 1 of 4 · Select File")
    composeRule.onNodeWithText("Save").assertIsDisplayed()
    composeRule.onNodeWithTag("header_back").assertIsDisplayed().performClick()
    assertEquals(1, backClicks)
  }

  @Test
  fun gitGoodTopHeader_omitsBackButtonWhenOnBackClickIsNull() {
    composeRule.setContent {
      GitGoodTheme {
        GitGoodTopHeader(
          title = "Executing",
          onBackClick = null,
          backButtonTestTag = "header_back_absent",
          titleTestTag = "header_title_only",
        )
      }
    }

    composeRule.onNodeWithTag("header_title_only").assertIsDisplayed()
    composeRule.onNodeWithTag("header_back_absent").assertDoesNotExist()
  }

  @Test
  fun gitGoodTopHeader_titleClickInvokesCallback() {
    var titleClicks = 0
    composeRule.setContent {
      GitGoodTheme {
        GitGoodTopHeader(
          title = "Upper Push",
          titleTestTag = "header_clickable_title",
          onTitleClick = { titleClicks++ },
        )
      }
    }

    composeRule.onNodeWithTag("header_clickable_title").assertIsDisplayed().performClick()
    assertEquals(1, titleClicks)
  }

  @Test
  fun holographicBackdrop_andHudCornerReticles_renderWithoutBlockingWaitForIdle() {
    composeRule.setContent {
      GitGoodTheme {
        HolographicBackdrop(modifier = Modifier.size(280.dp, 320.dp))
        HudCornerReticles(
          color = GitGoodTheme.colors.xp,
          modifier = Modifier.size(280.dp, 320.dp),
        )
      }
    }

    composeRule.onNodeWithTag("holographic_backdrop").assertIsDisplayed()
    composeRule.mainClock.autoAdvance = false
    try {
      composeRule.mainClock.advanceTimeBy(15_000L)
      composeRule.onNodeWithTag("holographic_backdrop").assertIsDisplayed()
    } finally {
      composeRule.mainClock.autoAdvance = true
    }
  }

  @Test
  fun nonagonRadar_rendersCustomActualLegendLabel() {
    composeRule.setContent {
      GitGoodTheme {
        NonagonRadar(
          shares = MajorMuscleGroup.entries.associateWith { it.defaultNonagonShare.toFloat() },
          actualLegendLabel = "Projected",
        )
      }
    }

    composeRule.onNodeWithText("Projected").assertIsDisplayed()
    composeRule.onNodeWithText("Target").assertIsDisplayed()
    composeRule.onNodeWithText("Actual 42d").assertDoesNotExist()
  }

  @Test
  fun muscleSubRegion_displayName_coversAll31EntriesWithoutUnderscores() {
    assertEquals(31, MuscleSubRegion.entries.size)
    MuscleSubRegion.entries.forEach { subRegion ->
      val label = subRegion.displayName
      assertTrue("Expected non-blank displayName for $subRegion", label.isNotBlank())
      assertFalse("Expected no underscores in '$label'", label.contains('_'))
    }
    assertEquals("Zone 3–4", MuscleSubRegion.ZONE_3_4.displayName)
    assertEquals("Wrist Flexors", MuscleSubRegion.WRIST_FLEXORS_GRIP.displayName)
    assertEquals("Abductors", MuscleSubRegion.ABDUCTORS.displayName)
  }
}
