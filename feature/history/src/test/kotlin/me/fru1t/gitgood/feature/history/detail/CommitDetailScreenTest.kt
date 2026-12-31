package me.fru1t.gitgood.feature.history.detail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import java.time.LocalDate
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CommitDetailScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun closedSeasonAndCopyConflictDialogAndZeroSetAmendGuardRenderProperly() {
    val events = mutableListOf<CommitDetailUiEvent>()
    val baseContent = CommitDetailContent(
      commitId = "c_1",
      localDate = LocalDate.of(2025, 11, 10),
      localDateLabel = "2025-11-10",
      zoneLabel = "UTC (UTC+0)",
      seasonIdLabel = "2025-Q4",
      isClosedSeason = true,
      totalDurationLabel = "45:00",
      totalXpLabel = "+65 XP",
      segments = listOf(
        CommitSegmentDisplayUi(
          segmentId = "seg_1",
          segmentNumber = 1,
          totalSegments = 1,
          originType = OriginType.TEMPLATE,
          effortSlider = 4,
          durationLabel = "45:00",
          templateCompletionStatus = me.fru1t.gitgood.core.model.TemplateCompletionStatus.COMPLETE,
          finalizationStatus = me.fru1t.gitgood.core.model.FinalizationStatus.FINALIZED,
          lootboxOpened = true,
          muscleLoadLabels = listOf("Chest: 40.0"),
          sections = listOf(
            CommitSectionDisplayUi(
              sectionId = "sec_1",
              isSupersetGroup = false,
              exercises = listOf(
                CommitExerciseDisplayUi(
                  commitExerciseId = "ce_1",
                  exerciseId = "ex_1",
                  displayName = "Synthetic Bench Press",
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
        ),
      ),
    )

    var state by mutableStateOf(CommitDetailUiState(loadState = UiLoadState.Success(baseContent)))
    composeRule.setContent {
      CommitDetailScreen(state = state, onEvent = { events.add(it) })
    }

    composeRule.onNodeWithTag("commit_closed_season_notice").assertIsDisplayed()
    composeRule.onNodeWithText("Effort Hard Push", substring = false, useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("commit_detail_replay_debrief_button").assertDoesNotExist()
    composeRule.onNodeWithTag("commit_segment_replay_seg_1").assertDoesNotExist()
    composeRule.onNodeWithTag("commit_detail_copy_to_today_button").performClick()
    assertTrue(events.contains(CommitDetailUiEvent.CopyToTodayClicked))
    composeRule.onNodeWithTag("commit_set_cs_1_e1rm_pr_badge", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("commit_set_cs_2_anchor_pr", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("commit_set_cs_2_reactive_pr", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("commit_set_cs_2_e1rm_pr_badge", useUnmergedTree = true).assertDoesNotExist()
    composeRule.onNodeWithTag("commit_detail_amend_button").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("commit_detail_delete_button").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("commit_detail_amend_button").performClick()
    assertTrue(events.contains(CommitDetailUiEvent.EnterAmendMode))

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
    composeRule.onNodeWithTag("amend_set_cs_1_overflow_trigger").performScrollTo().performClick()
    composeRule.onNodeWithTag("amend_set_cs_1_overflow_delete").performClick()
    assertTrue(events.contains(CommitDetailUiEvent.AmendDeleteSet("seg_1", "ce_1", "cs_1")))
  }
}
