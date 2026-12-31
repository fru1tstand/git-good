package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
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
class SharedWorkoutAndHoloPrimitivesTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun pinnedThreeColumnFooterBar_rendersColumnsDispatchesClickAndTrailing() {
    var barClicks = 0
    var trailingClicks = 0

    composeRule.setContent {
      GitGoodTheme {
        PinnedThreeColumnFooterBar(
          onBarClick = { barClicks++ },
          barModifier = Modifier.testTag("shared_footer_bar"),
          leftColumn = { Text("EST. TIME") },
          middleColumn = { Text("TOTAL REST") },
          rightColumn = { Text("SETTINGS") },
          matchTrailingHeight = true,
          trailingContent = {
            androidx.compose.material3.Button(
              onClick = { trailingClicks++ },
              modifier = Modifier.testTag("shared_footer_trailing"),
            ) {
              Text("DONE!")
            }
          },
        )
      }
    }

    composeRule.onNodeWithText("EST. TIME", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("TOTAL REST", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("SETTINGS", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("shared_footer_bar").performClick()
    composeRule.onNodeWithTag("shared_footer_trailing").performClick()

    assertEquals(1, barClicks)
    assertEquals(1, trailingClicks)
  }

  @Test
  fun holoDeckTabBar_switchesTabsInCompactAndBadgedModes() {
    var compactSelected by mutableStateOf("workout")
    var fullSelected by mutableStateOf("rotations")

    composeRule.setContent {
      val colors = GitGoodTheme.colors
      GitGoodTheme {
        androidx.compose.foundation.layout.Column {
          HoloDeckTabBar(
            tabs = listOf(
              HoloDeckTabItem("workout", "Workout", colors.xp, "compact_workout"),
              HoloDeckTabItem("rotation", "Rotation", colors.commit, "compact_rotation"),
            ),
            selectedTabId = compactSelected,
            onSelectTab = { compactSelected = it },
            compact = true,
          )
          HoloDeckTabBar(
            tabs = listOf(
              HoloDeckTabItem("rotations", "Rotations", colors.commit, "full_rotations", GitGoodIconType.TAB_ROTATIONS, 2),
              HoloDeckTabItem("workouts", "Workouts", colors.xp, "full_workouts", GitGoodIconType.TAB_WORKOUTS, 4),
              HoloDeckTabItem("vibes", "Vibes", colors.failure, "full_vibes", GitGoodIconType.TAB_VIBES, 1),
            ),
            selectedTabId = fullSelected,
            onSelectTab = { fullSelected = it },
            compact = false,
          )
        }
      }
    }

    composeRule.onNodeWithTag("compact_rotation").performClick()
    composeRule.onNodeWithTag("full_vibes").performClick()
    composeRule.waitForIdle()

    assertEquals("rotation", compactSelected)
    assertEquals("vibes", fullSelected)
  }

  @Test
  fun holoDeckTabBar_denseModeRetapAndDisabledIgnoresClicks() {
    val selectedCalls = mutableListOf<String>()
    val disabledCalls = mutableListOf<String>()

    composeRule.setContent {
      val colors = GitGoodTheme.colors
      GitGoodTheme {
        Column(modifier = Modifier.width(344.dp)) {
          HoloDeckTabBar(
            tabs = listOf(
              HoloDeckTabItem("default", "Default", colors.xp, "dense_default"),
              HoloDeckTabItem("bell", "Bell", colors.xp, "dense_bell"),
              HoloDeckTabItem("beep", "Beep", colors.xp, "dense_beep"),
              HoloDeckTabItem("soft", "Soft", colors.xp, "dense_soft"),
              HoloDeckTabItem("none", "None", colors.inkMuted, "dense_none"),
            ),
            selectedTabId = "bell",
            onSelectTab = { selectedCalls.add(it) },
            dense = true,
          )
          HoloDeckTabBar(
            tabs = listOf(
              HoloDeckTabItem("light", "Light", colors.xp, "disabled_light"),
              HoloDeckTabItem("medium", "Medium", colors.xp, "disabled_medium"),
              HoloDeckTabItem("strong", "Strong", colors.xp, "disabled_strong"),
            ),
            selectedTabId = "medium",
            onSelectTab = { disabledCalls.add(it) },
            dense = true,
            enabled = false,
          )
        }
      }
    }

    // Re-tapping already-selected tab still fires onSelectTab (needed for audio/haptic preview re-tap).
    composeRule.onNodeWithTag("dense_bell").performClick()
    composeRule.onNodeWithTag("dense_none").performClick()
    // Disabled bar ignores clicks completely.
    composeRule.onNodeWithTag("disabled_strong").performClick()
    composeRule.waitForIdle()

    assertEquals(listOf("bell", "none"), selectedCalls)
    assertTrue(disabledCalls.isEmpty())
  }

  @Test
  fun swipeRevealDeleteBox_revealsDeleteAndDismissScrim() {
    var revealed by mutableStateOf(true)
    var deleted = 0

    composeRule.setContent {
      GitGoodTheme {
        SwipeRevealDeleteBox(
          itemKey = "set_1",
          enabled = true,
          isRevealed = revealed,
          onRevealChanged = { revealed = it },
          onDeleteClick = { deleted++ },
          shape = RoundedCornerShape(GitGoodRadii.md),
          deleteButtonTestTag = "swipe_delete_btn",
          dismissScrimTestTag = "swipe_dismiss_scrim",
        ) {
          Text("Set 1")
        }
      }
    }

    composeRule.onNodeWithContentDescription("Delete").assertIsDisplayed()
    composeRule.onNodeWithText("Delete").assertDoesNotExist()
    composeRule.onNodeWithTag("swipe_delete_btn").assertIsDisplayed().performClick()
    assertEquals(1, deleted)
    assertEquals(false, revealed)

    revealed = true
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("swipe_dismiss_scrim").assertIsDisplayed().performClick()
    assertEquals(false, revealed)
  }

  @Test
  fun plannedSetCardShell_and_muscleSlotCardWithoutAutoFill_renderAndInvokeCallbacks() {
    var headerClicks = 0
    var pickClicks = 0
    var removeClicks = 0

    composeRule.setContent {
      GitGoodTheme {
        androidx.compose.foundation.layout.Column {
          PlannedSetCardShell(
            isSupersetGroup = true,
            supersetAccent = GitGoodTheme.colors.supersetSlotB,
            modifier = Modifier.testTag("superset_shell"),
          ) {
            Text("Set 1 · 8–12 reps")
          }
          PlannedSetCardShell(
            isSupersetGroup = false,
            modifier = Modifier.testTag("standard_shell"),
          ) {
            Text("Set 2 · 10 reps")
          }
          MuscleSlotCard(
            muscle = MajorMuscleGroup.BACK,
            targetWorkingSets = 4,
            onPickExercise = { pickClicks++ },
            onAutoFill = {},
            onRemove = { removeClicks++ },
            tagPrefix = "builder_slot",
            showAutoFill = false,
            onCardClick = { headerClicks++ },
          )
        }
      }
    }

    composeRule.onNodeWithTag("superset_shell").assertIsDisplayed()
    composeRule.onNodeWithTag("standard_shell").assertIsDisplayed()
    composeRule.onNodeWithTag("builder_slot_autofill").assertDoesNotExist()
    composeRule.onNodeWithTag("builder_slot_header", useUnmergedTree = true).performClick()
    composeRule.onNodeWithTag("builder_slot_pick").performClick()
    composeRule.onNodeWithTag("builder_slot_remove").performClick()

    assertEquals(1, headerClicks)
    assertEquals(1, pickClicks)
    assertEquals(1, removeClicks)
  }

  @Test
  fun muscleSlotCardOuterClick_andAddExerciseMuscleCard_fitFoldedWidthAndIsolateButtons() {
    var cardClicks = 0
    var pickClicks = 0
    var autoFillClicks = 0
    var removeClicks = 0

    composeRule.setContent {
      GitGoodTheme {
        Column(
          modifier = Modifier.width(344.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          MuscleSlotCard(
            muscle = MajorMuscleGroup.LEGS,
            targetWorkingSets = 4,
            onPickExercise = { pickClicks++ },
            onAutoFill = { autoFillClicks++ },
            onRemove = { removeClicks++ },
            tagPrefix = "outer_slot",
            onCardClick = { cardClicks++ },
          )
          AddExerciseMuscleCard(
            onMuscleClick = {},
            onSearchAllClick = {},
            tagPrefix = "folded_add_card",
          )
        }
      }
    }

    val slotBounds = composeRule.onNodeWithTag("outer_slot").assertIsDisplayed().getUnclippedBoundsInRoot()
    assertTrue("Expected slot width <= 344.dp, got ${slotBounds.right}", slotBounds.right <= 344.dp)
    val autoFillBounds = composeRule.onNodeWithTag("outer_slot_autofill").assertIsDisplayed().getUnclippedBoundsInRoot()
    assertTrue("Expected autofill <= 344.dp, got ${autoFillBounds.right}", autoFillBounds.right <= 344.dp)
    val addCardBounds = composeRule.onNodeWithTag("folded_add_card").assertIsDisplayed().getUnclippedBoundsInRoot()
    assertTrue("Expected add card <= 344.dp, got ${addCardBounds.right}", addCardBounds.right <= 344.dp)

    composeRule.onNodeWithTag("outer_slot").performClick()
    assertEquals(1, cardClicks)

    composeRule.onNodeWithTag("outer_slot_pick").performClick()
    composeRule.onNodeWithTag("outer_slot_autofill").performClick()
    composeRule.onNodeWithTag("outer_slot_remove").performClick()
    assertEquals(1, cardClicks)
    assertEquals(1, pickClicks)
    assertEquals(1, autoFillClicks)
    assertEquals(1, removeClicks)
  }

  @Test
  fun muscleSlotCardBottomContent_checkIcon_andCompactOverflowMenu_renderAndInvokeActions() {
    val clickedActions = mutableListOf<String>()

    composeRule.setContent {
      GitGoodTheme {
        androidx.compose.foundation.layout.Column {
          MuscleSlotCard(
            muscle = MajorMuscleGroup.CHEST,
            targetWorkingSets = 3,
            onPickExercise = {},
            onAutoFill = {},
            onRemove = {},
            tagPrefix = "slot_with_bottom",
            bottomContent = {
              Text(
                text = "Placeholder set outlines",
                modifier = Modifier.testTag("slot_bottom_content"),
              )
            },
          )
          GitGoodIcon(
            icon = GitGoodIconType.CHECK,
            contentDescription = "Logged check",
            modifier = Modifier.testTag("check_icon"),
          )
          RowOverflowFallbackMenu(
            actions = listOf(OverflowMenuAction(id = "edit", label = "Edit Variant")),
            onActionClick = { clickedActions += it.id },
            tagPrefix = "compact_menu",
            compact = true,
          )
        }
      }
    }

    composeRule.onNodeWithTag("slot_bottom_content").assertIsDisplayed()
    composeRule.onNodeWithContentDescription("Logged check").assertIsDisplayed()
    val triggerNode = composeRule.onNodeWithTag("compact_menu_overflow_trigger").assertIsDisplayed()
    assertTrue(triggerNode.getUnclippedBoundsInRoot().width < 48.dp)
    triggerNode.performClick()
    composeRule.onNodeWithTag("compact_menu_overflow_edit").assertIsDisplayed().performClick()
    assertEquals(listOf("edit"), clickedActions)
  }
}
