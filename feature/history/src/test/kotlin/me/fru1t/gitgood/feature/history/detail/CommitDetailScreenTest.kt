package me.fru1t.gitgood.feature.history.detail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.MuscleSetCount
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w344dp-h760dp")
class CommitDetailScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun closedSeasonHeaderMenuPlainReceiptAndAmendModeRenderProperly() {
    val events = mutableListOf<CommitDetailUiEvent>()
    val baseSegment = CommitSegmentDisplayUi(
      segmentId = "seg_1",
      segmentNumber = 1,
      totalSegments = 1,
      originType = OriginType.TEMPLATE,
      templateName = "Upper A",
      branchName = "Push/Pull",
      effortSlider = 4,
      sentiment = WorkoutSentiment.GREAT,
      durationLabel = "45:00",
      templateCompletionStatus = TemplateCompletionStatus.COMPLETE,
      finalizationStatus = FinalizationStatus.FINALIZED,
      lootboxOpened = true,
      muscleLoadLabels = listOf("Chest: 40.0"),
      systemicLoadLabel = "1.2",
      muscleSetCounts = listOf(MuscleSetCount(MajorMuscleGroup.CHEST, 2)),
      prMuscles = setOf(MajorMuscleGroup.CHEST),
      peakMuscles = setOf(MajorMuscleGroup.CHEST),
      sections = listOf(
        CommitSectionDisplayUi(
          sectionId = "sec_1",
          isSupersetGroup = true,
          exercises = listOf(
            CommitExerciseDisplayUi(
              commitExerciseId = "ce_1",
              exerciseId = "ex_1",
              displayName = "Synthetic Bench Press",
              rirFeedback = RirFeedback.MODERATE,
              stationPresetName = "Competition Bench",
              sets = listOf(
                CommitSetDisplayUi(
                  setId = "cs_1",
                  setNumber = 1,
                  rawLabel = "135 lb",
                  effectiveLoadLabel = "135 lb",
                  reactiveLabel = "8",
                  attributeTags = emptyList(),
                  prTypes = setOf(PrType.ESTIMATED_MAX),
                  stimulusLabel = "12.5",
                ),
                CommitSetDisplayUi(
                  setId = "cs_2",
                  setNumber = 2,
                  rawLabel = "145 lb",
                  effectiveLoadLabel = "145 lb",
                  reactiveLabel = "6:6",
                  attributeTags = emptyList(),
                  prTypes = setOf(PrType.ANCHOR_AT_REACTIVE, PrType.REACTIVE_AT_ANCHOR),
                  stimulusLabel = "14.0",
                  anchorValueLabel = "145",
                  anchorUnitLabel = "lb",
                  reactiveValueLabel = "6:6",
                  reactiveUnitLabel = "L:R",
                  achievedBoxLabel = "✓ 6:6",
                  isUnilateralSplit = true,
                ),
              ),
            ),
          ),
        ),
      ),
    )

    val baseContent = CommitDetailContent(
      commitId = "c_1",
      localDate = LocalDate.of(2025, 11, 10),
      localDateLabel = "2025-11-10",
      headerTitleLabel = "Nov 10, 2025 @ 7:05 PM",
      amendHeaderTitleLabel = "Amend · Nov 10, 2025",
      zoneLabel = "America/Los_Angeles (UTC-8)",
      seasonIdLabel = "2025-Q4",
      isClosedSeason = true,
      totalDurationLabel = "45:00",
      totalXpLabel = "+65 XP",
      segments = listOf(baseSegment),
      netXpSummaries = listOf(
        NetXpSummaryRow("a_CHEST", "Chest XP", MajorMuscleGroup.CHEST, 40, "+40 XP"),
        NetXpSummaryRow("b_bonuses", "Session & Consistency", null, 15, "+15 XP", isBucketB = true),
        NetXpSummaryRow("b_cycle_bonus", "Rotation Cycle Bonus", null, 10, "+10 XP", isBucketB = true),
      ),
      ledgerEntries = listOf(
        LedgerEntryUi("le_1", "Chest Stimulus", "+40 XP", countsTowardSeasonal = false),
      ),
      hasAmendDeltas = true,
      hasLifetimeOnlyEntries = true,
    )

    var state by mutableStateOf(CommitDetailUiState(loadState = UiLoadState.Success(baseContent)))
    composeRule.setContent {
      CommitDetailScreen(state = state, onEvent = { events.add(it) })
    }

    composeRule.onNodeWithTag("commit_detail_header_title").assertIsDisplayed()
    assertTrue(composeRule.onNodeWithTag("commit_detail_header_title").getUnclippedBoundsInRoot().right <= 344.dp)
    composeRule.onNodeWithTag("commit_detail_date").assertDoesNotExist()
    composeRule.onNodeWithTag("commit_closed_season_notice").assertIsDisplayed()

    // Single-workout commit hides "Workout 1 of 1"; plain-English receipt removes raw telemetry
    composeRule.onNodeWithText("Workout 1 of 1", substring = true, useUnmergedTree = true).assertDoesNotExist()
    composeRule.onNodeWithText("Target: Hard Push", substring = false, useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("Felt: Dialed", substring = false, useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("Template Complete", substring = false, useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("Moderate (~2 RIR)", substring = false, useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("Competition Bench · Superset", substring = false, useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("SUPERSET", substring = false, useUnmergedTree = true).assertDoesNotExist()
    composeRule.onNodeWithText("Stim", substring = true, useUnmergedTree = true).assertDoesNotExist()
    composeRule.onNodeWithText("Systemic", substring = true, useUnmergedTree = true).assertDoesNotExist()
    composeRule.onNodeWithText("Cap High", substring = true, useUnmergedTree = true).assertDoesNotExist()
    composeRule.onNodeWithText("LEDGER HISTORY", substring = true, useUnmergedTree = true).assertDoesNotExist()

    // Footer & hero buttons moved to header overflow menu
    composeRule.onNodeWithTag("commit_detail_copy_to_today_button").assertDoesNotExist()
    composeRule.onNodeWithTag("commit_detail_amend_button").assertDoesNotExist()
    composeRule.onNodeWithTag("commit_detail_delete_button").assertDoesNotExist()

    composeRule.onNodeWithTag("commit_detail_header_overflow_trigger").performClick()
    composeRule.onNodeWithTag("commit_detail_menu_delete").assertIsDisplayed()
    composeRule.onNodeWithTag("commit_detail_menu_copy_to_today").performClick()
    assertTrue(events.contains(CommitDetailUiEvent.CopyToTodayClicked))

    composeRule.onNodeWithTag("commit_detail_header_overflow_trigger").performClick()
    composeRule.onNodeWithTag("commit_detail_menu_amend").performClick()
    assertTrue(events.contains(CommitDetailUiEvent.EnterAmendMode))

    composeRule.onNodeWithTag("commit_set_cs_1_e1rm_pr_badge", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("commit_set_cs_2_anchor_pr", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("commit_set_cs_2_reactive_pr", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("commit_set_cs_2_e1rm_pr_badge", useUnmergedTree = true).assertDoesNotExist()

    composeRule.onNodeWithText("Rotation Cycle Bonus", substring = false, useUnmergedTree = true)
      .performScrollTo()
      .assertIsDisplayed()
    composeRule.onNodeWithTag("commit_xp_amended_pill", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("commit_xp_lifetime_only_pill", useUnmergedTree = true).assertIsDisplayed()

    // Multi-workout commits show "Workout 1 of 2"
    state = CommitDetailUiState(
      loadState = UiLoadState.Success(
        baseContent.copy(
          segments = listOf(
            baseSegment.copy(totalSegments = 2),
            baseSegment.copy(segmentId = "seg_2", segmentNumber = 2, totalSegments = 2),
          ),
        ),
      ),
    )
    composeRule.onNodeWithText("Workout 1 of 2", substring = false, useUnmergedTree = true)
      .performScrollTo()
      .assertIsDisplayed()

    state = CommitDetailUiState(
      loadState = UiLoadState.Success(baseContent.copy(showCopyConflictDialog = true)),
    )
    composeRule.onNodeWithTag("commit_copy_conflict_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("commit_copy_conflict_discard_and_copy").performClick()
    assertTrue(events.contains(CommitDetailUiEvent.ConfirmDiscardAndCopy))

    state = CommitDetailUiState(
      loadState = UiLoadState.Success(
        baseContent.copy(
          isAmendMode = true,
          amendDraft = AmendDraftState(
            segments = listOf(
              AmendSegmentEditUi(
                segmentId = "seg_1",
                segmentNumber = 1,
                sections = listOf(
                  AmendSectionEditUi(
                    localKey = "sec_1",
                    exercises = listOf(
                      AmendExerciseEditUi(
                        localKey = "ce_1",
                        exerciseId = "ex_1",
                        exerciseVersionId = "ex_1_v1",
                        canonicalName = "Synthetic Bench Press",
                        sets = listOf(
                          AmendSetEditUi(
                            localKey = "cs_1",
                            exerciseVersionId = "ex_1_v1",
                            rawAnchorText = "135",
                            rawReactiveText = "8",
                            stationSnapshot = StationSnapshot(),
                          ),
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
          amendValidationError = "A Commit must contain at least 1 set — use Delete Commit instead.",
        ),
      ),
    )
    composeRule.onNodeWithTag("commit_detail_header_overflow_trigger").assertDoesNotExist()
    composeRule.onNodeWithTag("amend_set_cs_1_overflow_trigger").performScrollTo().performClick()
    composeRule.onNodeWithTag("amend_set_cs_1_overflow_delete").performClick()
    assertTrue(events.contains(CommitDetailUiEvent.AmendDeleteSet("seg_1", "ce_1", "cs_1")))
  }
}
