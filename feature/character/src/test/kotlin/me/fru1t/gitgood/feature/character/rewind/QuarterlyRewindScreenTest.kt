package me.fru1t.gitgood.feature.character.rewind

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QuarterlyRewindScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun rendersLoadingEmptyErrorAndSuccessWithSeasonSwitcherAndClose() {
    val q4 = SeasonId.of(2025, 4)
    val q3 = SeasonId.of(2025, 3)
    var uiState by mutableStateOf(QuarterlyRewindUiState(loadState = UiLoadState.Loading))
    val events = mutableListOf<QuarterlyRewindUiEvent>()

    composeRule.setContent {
      QuarterlyRewindContentView(
        state = uiState,
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("state_loading").assertIsDisplayed()

    uiState = QuarterlyRewindUiState(
      loadState = UiLoadState.Empty(message = "No archived Quarterly Rewinds yet"),
    )
    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()
    composeRule.onNodeWithText("No archived Quarterly Rewinds yet").assertIsDisplayed()

    uiState = QuarterlyRewindUiState(
      loadState = UiLoadState.Error(message = "Snapshot missing", retryLabel = "Retry"),
    )
    composeRule.onNodeWithTag("state_error").assertIsDisplayed()
    composeRule.onNodeWithTag("state_error_retry").performClick()
    assertTrue(events.contains(QuarterlyRewindUiEvent.RetryObserve))

    uiState = QuarterlyRewindUiState(
      availableSeasons = listOf(q4, q3),
      selectedSeason = q4,
      loadState = UiLoadState.Success(
        QuarterlyRewindContent(
          seasonId = q4,
          dateRangeLabel = "2025-10-01 to 2025-12-31",
          finalSeasonalAthleteLevel = 14,
          totalSeasonalXp = 18_200,
          muscleLevels = listOf(
            RewindMuscleLevelUi(MajorMuscleGroup.CHEST, "Chest", 7),
          ),
          totalCommits = 40,
          totalWorkingSets = 300,
          tonnageLabel = "100k lb",
          cardioDistanceLabel = "6.2 mi",
          longestStreakLabel = "21 d",
          completedBranchCyclesCount = 4,
          topPrs = listOf("Synthetic Bench Press 225 lb x 5"),
          capacityHighLabels = listOf("Chest"),
          nonagonShareItems = listOf(RewindShareUi("Chest", "25%")),
          subRegionShareItems = listOf(RewindShareUi("Mid Chest", "50%")),
          unlockedAchievementTitles = listOf("First Commit"),
        ),
      ),
    )

    composeRule.onNodeWithTag("state_success").assertIsDisplayed()
    composeRule.onNodeWithTag("rewind_athlete_level")
      .assertTextContains("Lv. 14", substring = true)
    composeRule.onNodeWithTag("rewind_tonnage")
      .assertTextContains("100k lb", substring = true)
    composeRule.onNodeWithTag("rewind_cardio")
      .assertTextContains("6.2 mi", substring = true)

    composeRule.onNodeWithTag("rewind_season_2025-Q3").performClick()
    assertTrue(events.contains(QuarterlyRewindUiEvent.SeasonSelected(q3)))

    composeRule.onNodeWithTag("rewind_close_button").performClick()
    assertTrue(events.contains(QuarterlyRewindUiEvent.CloseClicked))
  }
}
