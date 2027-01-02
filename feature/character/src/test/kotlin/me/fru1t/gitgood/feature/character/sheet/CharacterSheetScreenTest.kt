package me.fru1t.gitgood.feature.character.sheet

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.AchievementCadence
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.usecase.FakeObserveCharacterUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CharacterSheetScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun baseSuccessContent(): CharacterSheetContent {
    val sheet = FakeObserveCharacterUseCase.defaultSheetState()
    return CharacterSheetContent(
      athleteHero = CharacterSheetUiMapper.mapHero(sheet.athleteHero, sheet.muscleSkillGrid),
      muscleSkillGrid = sheet.muscleSkillGrid.map(CharacterSheetUiMapper::mapMuscleCard),
      bodyweightEffLabel = "175 lb",
      bodyweightEffSourceLabel = "Last Reading",
      todayCheckinLogged = true,
      bodyweightItems = listOf(
        CharacterSheetUiMapper.mapBodyweightRow(
          SyntheticFixtures.bodyweightRecord(id = "bw_1", rawValue = 175.0),
          UnitSystem.IMPERIAL,
        ),
      ),
      bodyweightHasMore = false,
      achievements = listOf(
        AchievementRowUi(
          id = AchievementId.HEAVY_HAULER,
          title = "Heavy Hauler",
          description = "Move 100k lb of quarterly effective tonnage.",
          progressLabel = "50k lb / 100k lb",
          progressFraction = 0.5f,
          cadence = AchievementCadence.RECURRING,
          isUnlocked = false,
          completionCount = 0,
          xpReward = 25,
        ),
      ),
      ledgerItems = listOf(
        LedgerRowUi(
          id = "led_deleted",
          dateLabel = "2026-01-15",
          sourceLabel = "Commit",
          bucketLabel = "Bucket A",
          xpDeltaLabel = "+45 XP",
          muscleLabel = "Chest",
          description = "Deleted Workout (Audit Retained)",
          commitId = "commit_gone",
          isCommitDeleted = true,
          isClickableCommit = false,
        ),
      ),
      ledgerHasMore = false,
      archivedRewinds = emptyList(),
      emptyRewindsMessage = "Your first Quarterly Rewind unlocks at the end of 2026-Q1",
    )
  }

  @Test
  fun rendersLoadingErrorRetryAndSheetInteractionsWithDeleteDialog() {
    val content = baseSuccessContent()
    val pendingRow = content.bodyweightItems.first()
    var uiState by mutableStateOf(CharacterSheetUiState(loadState = UiLoadState.Loading))
    val events = mutableListOf<CharacterSheetUiEvent>()

    composeRule.setContent {
      CharacterSheetContentView(
        state = uiState,
        onEvent = { events += it },
        onNavigateBack = {},
      )
    }

    composeRule.onNodeWithTag("state_loading").assertIsDisplayed()

    uiState = CharacterSheetUiState(
      loadState = UiLoadState.Error(message = "Failed to load", retryLabel = "Retry"),
    )
    composeRule.onNodeWithTag("state_error").assertIsDisplayed()
    composeRule.onNodeWithTag("state_error_retry").performClick()
    assertTrue(events.contains(CharacterSheetUiEvent.RetryObserve))

    uiState = CharacterSheetUiState(loadState = UiLoadState.Success(content))
    composeRule.onNodeWithTag("state_success").assertIsDisplayed()
    composeRule.onNodeWithTag("character_hero_card").assertIsDisplayed()

    composeRule.onNodeWithTag("character_sheet_list")
      .performScrollToNode(hasTestTag("character_muscle_card_${MajorMuscleGroup.CHEST.name}"))
    composeRule.onNodeWithTag("character_muscle_card_${MajorMuscleGroup.CHEST.name}").performClick()
    assertTrue(events.contains(CharacterSheetUiEvent.MuscleCardClicked(MajorMuscleGroup.CHEST)))

    composeRule.onNodeWithTag("character_sheet_list")
      .performScrollToNode(hasTestTag("character_bw_row_bw_1"))
    composeRule.onNodeWithTag("character_bw_bw_1_overflow_trigger").performClick()
    composeRule.onNodeWithTag("character_bw_bw_1_overflow_delete").performClick()
    assertTrue(events.contains(CharacterSheetUiEvent.RequestDeleteBodyweight(pendingRow)))

    // Show delete confirmation dialog and confirm
    uiState = uiState.copy(pendingDeleteBodyweight = pendingRow)
    composeRule.onNodeWithTag("character_bw_delete_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("character_bw_delete_dialog_body")
      .assertTextContains("+20 XP", substring = true)
    composeRule.onNodeWithTag("character_bw_delete_dialog_confirm").performClick()
    assertTrue(events.contains(CharacterSheetUiEvent.ConfirmDeleteBodyweight))

    uiState = uiState.copy(pendingDeleteBodyweight = null)
    composeRule.onNodeWithTag("character_sheet_list")
      .performScrollToNode(hasTestTag("character_ach_row_HEAVY_HAULER"))
    composeRule.onNodeWithTag("character_ach_desc_HEAVY_HAULER")
      .assertTextContains("100k lb", substring = true)

    composeRule.onNodeWithTag("character_sheet_list")
      .performScrollToNode(hasTestTag("character_ledger_row_led_deleted"))
    composeRule.onNodeWithTag("character_ledger_deleted_led_deleted")
      .assertTextContains("Deleted Workout (Audit Retained)", substring = true)

    composeRule.onNodeWithTag("character_sheet_list")
      .performScrollToNode(hasTestTag("character_rewinds_empty"))
    composeRule.onNodeWithText("Your first Quarterly Rewind unlocks at the end of 2026-Q1")
      .assertIsDisplayed()
  }

  @Test
  fun recoveryHeaderButton_triggersEventAndFitsFoldedWidthWithoutClipping() {
    val content = baseSuccessContent()
    val events = mutableListOf<CharacterSheetUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(344.dp)) {
          CharacterSheetContentView(
            state = CharacterSheetUiState(loadState = UiLoadState.Success(content)),
            onEvent = { events += it },
            onNavigateBack = {},
          )
        }
      }
    }

    val titleBounds = composeRule.onNodeWithTag("character_sheet_title").assertIsDisplayed().getBoundsInRoot()
    val recoveryNode = composeRule.onNodeWithTag("character_recovery_button").assertIsDisplayed()
    val recoveryBounds = recoveryNode.getBoundsInRoot()
    assertTrue("Expected title right (${titleBounds.right}) <= recovery left (${recoveryBounds.left})", titleBounds.right <= recoveryBounds.left)
    assertTrue("Expected recovery right (${recoveryBounds.right}) <= 344.dp", recoveryBounds.right <= 344.dp)

    recoveryNode.performClick()
    assertTrue(events.contains(CharacterSheetUiEvent.RecoveryWindowsClicked))
  }
}
