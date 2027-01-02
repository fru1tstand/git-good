package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SharedWorkoutSummaryCardsTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun topHeaderLeadingContent_andExercisesTabIcon_renderCleanly() {
    composeRule.setContent {
      GitGoodTheme {
        Column(modifier = Modifier.width(344.dp)) {
          GitGoodTopHeader(
            title = "Start Workout",
            onBackClick = {},
            backIcon = GitGoodIconType.CLOSE,
            backContentDescription = "Close",
            backButtonTestTag = "header_close",
            leadingTitleContent = {
              GitGoodIcon(
                icon = GitGoodIconType.PLAY,
                contentDescription = "Launch cue",
                modifier = Modifier.testTag("header_launch_cue"),
              )
            },
          )
          GitGoodIcon(
            icon = GitGoodIconType.TAB_EXERCISES,
            contentDescription = "Exercises icon",
            modifier = Modifier.testTag("tab_exercises_icon"),
          )
        }
      }
    }

    composeRule.onNodeWithTag("header_close").assertIsDisplayed()
    composeRule.onNodeWithTag("header_launch_cue").assertIsDisplayed()
    composeRule.onNodeWithText("Start Workout").assertIsDisplayed()
    composeRule.onNodeWithTag("tab_exercises_icon").assertIsDisplayed()
  }

  @Test
  fun obsidianWorkoutSummaryCard_rendersSlotsChipsAndFooterAndHandlesClick() {
    var cardClicks = 0
    var actionClicks = 0
    val cardData = WorkoutSummaryCardData(
      templateId = "tpl_1",
      name = "Upper A",
      muscleSetCounts = listOf(MuscleSetCount(MajorMuscleGroup.CHEST, 8)),
      totalWorkingSets = 8,
      exerciseCount = 4,
      hasMuscleSlots = true,
      estimatedDurationMinutes = 40,
      isPreselected = true,
    )

    composeRule.setContent {
      GitGoodTheme {
        Column(modifier = Modifier.width(344.dp)) {
          ObsidianWorkoutSummaryCard(
            item = cardData,
            enabled = true,
            tagPrefix = "shared_card",
            onClick = { cardClicks++ },
            isHighlighted = true,
            trailingContent = {
              StatusPillBadge(
                label = "TODAY",
                containerColor = GitGoodTheme.colors.commit,
                borderColor = GitGoodTheme.colors.commitHi,
                textColor = GitGoodTheme.colors.inkInverse,
                modifier = Modifier.testTag("shared_card_badge"),
              )
              CompactIconActionButton(
                icon = GitGoodIconType.EDIT,
                contentDescription = "Edit Upper A",
                onClick = { actionClicks++ },
                tag = "shared_card_edit",
              )
            },
            footerContent = {
              Text("Launch bar", modifier = Modifier.testTag("shared_card_footer"))
            },
          )
          CompactIconActionButton(
            icon = GitGoodIconType.PLAY,
            contentDescription = "Disabled action",
            onClick = {},
            tag = "disabled_action",
            enabled = false,
          )
        }
      }
    }

    composeRule.onNodeWithTag("shared_card_name", useUnmergedTree = true).assertTextContains("Upper A (Selected)")
    composeRule.onNodeWithText("Slot", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("shared_card_chip_chest", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("shared_card_badge", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("shared_card_footer", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("shared_card").performClick()
    composeRule.onNodeWithTag("shared_card_edit").performClick()
    composeRule.onNodeWithTag("disabled_action").assertIsNotEnabled()
    composeRule.onNodeWithContentDescription("Edit Upper A").assertIsEnabled()

    assertEquals(1, cardClicks)
    assertEquals(1, actionClicks)
  }

  @Test
  fun rotationLabelsAndNoActiveRotationCard_renderExpectedCopy() {
    composeRule.setContent {
      GitGoodTheme {
        Column(modifier = Modifier.width(344.dp)) {
          PulsingActiveRotationLabel(dotTestTag = "test_active_dot")
          NoActiveRotationCard(
            hasAnyRotations = false,
            cardTestTag = "empty_none_card",
            bodyTestTag = "empty_none_body",
          )
          NoActiveRotationCard(
            hasAnyRotations = true,
            cardTestTag = "empty_some_card",
            bodyTestTag = "empty_some_body",
          )
        }
      }
    }

    composeRule.onNodeWithTag("test_active_dot").assertIsDisplayed()
    composeRule.onNodeWithText("ACTIVE ROTATION").assertIsDisplayed()
    composeRule.onNodeWithTag("empty_none_card").assertIsDisplayed()
    composeRule.onNodeWithText("No Rotations Yet").assertIsDisplayed()
    composeRule.onNodeWithTag("empty_some_card").assertIsDisplayed()
    composeRule.onNodeWithText("No Active Rotation").assertIsDisplayed()
  }

  @Test
  fun workoutsFilterDrawer_invokesSortAndSetRangeCallbacks() {
    val sortSelections = mutableListOf<WorkoutSortBy>()
    val rangeSelections = mutableListOf<WorkoutSetRange>()

    composeRule.setContent {
      GitGoodTheme {
        WorkoutsFilterDrawer(
          sortBy = WorkoutSortBy.NAME_AZ,
          sortDirection = WorkoutSortDirection.DESC,
          setRangeFilter = WorkoutSetRange.STANDARD_13_18,
          onSortSelect = { sortSelections += it },
          onSetRangeSelect = { rangeSelections += it },
          tagPrefix = "library_workouts",
        )
      }
    }

    composeRule.onNodeWithTag("library_workouts_filters_drawer").assertIsDisplayed()
    composeRule.onNodeWithTag("library_workouts_sort_NAME_AZ").assertTextContains("↓ A-Z").performClick()
    composeRule.onNodeWithTag("library_workouts_sort_SETS_DESC").assertTextContains("↓ Sets").performClick()
    composeRule.onNodeWithTag("library_workouts_sort_DURATION_ASC").assertTextContains("↑ Time").performClick()
    composeRule.onNodeWithTag("library_workouts_sets_HEAVY_19_PLUS").assertTextContains("19+").performClick()

    assertEquals(
      listOf(WorkoutSortBy.NAME_AZ, WorkoutSortBy.SETS_DESC, WorkoutSortBy.DURATION_ASC),
      sortSelections,
    )
    assertEquals(listOf(WorkoutSetRange.HEAVY_19_PLUS), rangeSelections)
  }

  @Test
  fun rotationLaunchChoiceSheet_invokesRotationStandaloneAndDismissCallbacks() {
    var rotationClicks = 0
    var standaloneClicks = 0
    var dismissClicks = 0

    composeRule.setContent {
      GitGoodTheme {
        RotationLaunchChoiceSheet(
          workoutName = "Push Day",
          rotationName = "PPL",
          onLaunchInRotation = { rotationClicks++ },
          onLaunchStandalone = { standaloneClicks++ },
          onDismiss = { dismissClicks++ },
          tagPrefix = "library",
        )
      }
    }

    composeRule.onNodeWithTag("library_rotation_choice_sheet").assertIsDisplayed()
    composeRule.onNodeWithTag("library_choice_rotation").performClick()
    composeRule.onNodeWithTag("library_choice_standalone").performClick()
    composeRule.onNodeWithTag("scrim_dismiss").performClick()
    composeRule.mainClock.advanceTimeBy(300L)
    composeRule.waitForIdle()

    assertEquals(1, rotationClicks)
    assertEquals(1, standaloneClicks)
    assertEquals(1, dismissClicks)
  }
}
