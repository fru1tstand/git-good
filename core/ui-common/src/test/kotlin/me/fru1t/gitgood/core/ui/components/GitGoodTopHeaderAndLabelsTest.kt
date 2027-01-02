package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.OverflowMenuTone
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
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
  fun gitGoodTopHeader_enableTitleMarqueeRendersTitleAndNewIcons() {
    composeRule.setContent {
      GitGoodTheme {
        GitGoodTopHeader(
          title = "Edit Workout: Extremely Long Upper Body Push Hypertrophy Rotation Session",
          enableTitleMarquee = true,
          titleTestTag = "header_marquee_title",
          leadingTitleContent = {
            GitGoodIcon(icon = GitGoodIconType.EQUIP_DUMBBELL, contentDescription = "Dumbbell")
          },
        )
      }
    }

    composeRule.onNodeWithTag("header_marquee_title").assertIsDisplayed()
  }

  @Test
  fun gitGoodTopHeader_at344dpWithMarqueeTitleAndAction_doesNotOverlapLeadingOrTrailingSlots() {
    composeRule.setContent {
      GitGoodTheme {
        GitGoodTopHeader(
          title = "Edit Workout: Push + Back",
          enableTitleMarquee = true,
          onBackClick = {},
          onTitleClick = {},
          backButtonTestTag = "header_back_344",
          titleTestTag = "header_title_344",
          modifier = Modifier.size(344.dp, 64.dp),
          actions = {
            Text(
              text = "Save",
              modifier = Modifier.testTag("header_save_344"),
            )
          },
        )
      }
    }

    val backBounds = composeRule.onNodeWithTag("header_back_344").fetchSemanticsNode().boundsInRoot
    val titleBounds = composeRule.onNodeWithTag("header_title_344").fetchSemanticsNode().boundsInRoot
    val saveBounds = composeRule.onNodeWithTag("header_save_344").fetchSemanticsNode().boundsInRoot
    assertTrue("Title left (${titleBounds.left}) must not overlap back right (${backBounds.right})", titleBounds.left >= backBounds.right)
    assertTrue("Title right (${titleBounds.right}) must leave a gap before save left (${saveBounds.left})", titleBounds.right < saveBounds.left)
  }

  @Test
  fun rowOverflowFallbackMenu_supportsPositiveAndDestructiveTones() {
    val clicked = mutableListOf<String>()
    val actions = listOf(
      OverflowMenuAction(id = "default", label = "Skip"),
      OverflowMenuAction(id = "activate", label = "Activate", tone = OverflowMenuTone.POSITIVE),
      OverflowMenuAction(id = "reset", label = "Reset", isDestructive = true),
    )
    assertEquals(OverflowMenuTone.DEFAULT, actions[0].tone)
    assertEquals(OverflowMenuTone.POSITIVE, actions[1].tone)
    assertEquals(OverflowMenuTone.DESTRUCTIVE, actions[2].tone)

    composeRule.setContent {
      GitGoodTheme {
        RowOverflowFallbackMenu(
          actions = actions,
          onActionClick = { clicked += it.id },
          tagPrefix = "rot",
        )
      }
    }

    composeRule.onNodeWithTag("rot_overflow_trigger").performClick()
    composeRule.onNodeWithTag("rot_overflow_activate").assertIsDisplayed().performClick()
    assertEquals(listOf("activate"), clicked)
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
}
