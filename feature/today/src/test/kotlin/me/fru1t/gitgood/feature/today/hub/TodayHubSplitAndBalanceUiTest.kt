package me.fru1t.gitgood.feature.today.hub

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.components.MuscleSetCount
import me.fru1t.gitgood.core.ui.components.defaultNonagonTargetShares
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class TodayHubSplitAndBalanceUiTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun activeBranchCard_rendersReadOnlyHeaderLaunchFooterAndDisablesWhenDraftActive() {
    var canDirectLaunch by mutableStateOf(true)
    val launchedIds = mutableListOf<String>()
    val activeBranch = ActiveBranchCardUi(
      branchId = "br_1",
      name = "Alpha Split",
      cycleId = "cy_1",
      sequenceIntact = true,
      completedCount = 1,
      totalCount = 2,
      templates = listOf(
        BranchTemplateChipUi("t1", "Upper A", CycleTemplateStatus.COMPLETE, 4, 35, false, listOf(MuscleSetCount(MajorMuscleGroup.CHEST, 6))),
        BranchTemplateChipUi("t2", "Lower A", CycleTemplateStatus.PENDING, 5, 42, false, listOf(MuscleSetCount(MajorMuscleGroup.LEGS, 10)), isTodayExpected = true),
      ),
      nextExpectedTemplateId = "t2",
      nextExpectedTemplateName = "Lower A",
    )

    composeRule.setContent {
      GitGoodTheme {
        TodaySplitCard(
          streakLabel = "4d streak",
          branch = activeBranch,
          pinnedCharts = emptyList(),
          canDirectLaunch = canDirectLaunch,
          onEvent = { if (it is TodayHubUiEvent.NextExpectedQuickLaunchClicked) launchedIds += it.templateId },
        )
      }
    }

    composeRule.onNodeWithTag("today_branch_name", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("today_branch_progress_pill", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("1/2 done", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("TODAY", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("Done ✓", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("today_branch_next_expected_button")
      .assertHeightIsEqualTo(36.dp)
      .assertIsEnabled()
      .performClick()
    assertEquals(listOf("t2"), launchedIds)

    canDirectLaunch = false
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("today_branch_next_expected_button").assertIsNotEnabled()
  }

  @Test
  fun muscleBalanceStrip_showsEarlyDataCaptionWhenUnderThreeMatureMuscles() {
    var early by mutableStateOf(true)
    val shares = defaultNonagonTargetShares()

    composeRule.setContent {
      GitGoodTheme {
        MuscleBalanceExpandableStrip(
          balancePercent = 42,
          shares = shares,
          targetShares = shares,
          readinessByMuscle = emptyMap(),
          neglectedMuscles = emptySet(),
          expanded = false,
          dimmedForSkill = false,
          onToggle = {},
          onAxisClick = {},
          isBalanceEarlyData = early,
        )
      }
    }

    composeRule.onNodeWithTag("today_muscle_balance_caption", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("EARLY DATA", useUnmergedTree = true).assertIsDisplayed()

    early = false
    composeRule.waitForIdle()
    composeRule.onNodeWithText("BALANCE", useUnmergedTree = true).assertIsDisplayed()
  }
}
