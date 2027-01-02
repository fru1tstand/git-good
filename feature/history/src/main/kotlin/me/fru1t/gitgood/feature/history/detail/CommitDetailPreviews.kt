package me.fru1t.gitgood.feature.history.detail

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import java.time.LocalDate
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.FrozenMuscleLoad
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.MuscleSetCount
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val CANVAS_BG = 0xFF0B0E14

internal class CommitDetailPreviewProvider : PreviewParameterProvider<CommitDetailUiState> {
  override val values: Sequence<CommitDetailUiState> = sequenceOf(
    commitDetailReadState(),
    commitDetailAmendState(),
    CommitDetailUiState(loadState = UiLoadState.Empty("Commit not found.", "Back")),
  )
}

@Preview(name = "Commit Detail States (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun CommitDetailPhonePreview(
  @PreviewParameter(CommitDetailPreviewProvider::class) state: CommitDetailUiState,
) {
  GitGoodTheme { CommitDetailScreen(state = state, onEvent = {}) }
}

@Preview(name = "Commit Detail Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun CommitDetailFoldedPreview() {
  GitGoodTheme { CommitDetailScreen(state = commitDetailReadState(), onEvent = {}) }
}

@Preview(name = "Commit Detail Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun CommitDetailUnfoldedPreview() {
  GitGoodTheme { CommitDetailScreen(state = commitDetailReadState(), onEvent = {}) }
}

private fun commitDetailReadState(): CommitDetailUiState = CommitDetailUiState(
  loadState = UiLoadState.Success(sampleReadContent()),
)

private fun commitDetailAmendState(): CommitDetailUiState {
  val base = sampleReadContent()
  return CommitDetailUiState(
    loadState = UiLoadState.Success(
      base.copy(
        isAmendMode = true,
        amendDraft = AmendDraftState(
          commitNote = "Felt strong on top press sets",
          segments = listOf(
            AmendSegmentEditUi(
              segmentId = "seg_1",
              segmentNumber = 1,
              overallSentiment = WorkoutSentiment.GREAT,
              debriefNote = "Paused last rep cleanly",
              sections = listOf(
                AmendSectionEditUi(
                  localKey = "sec_1",
                  exercises = listOf(
                    AmendExerciseEditUi(
                      localKey = "ce_1",
                      exerciseId = "ex_bench",
                      exerciseVersionId = "ex_bench_v1",
                      canonicalName = "Barbell Bench Press",
                      rirFeedback = RirFeedback.MODERATE,
                      sets = listOf(
                        AmendSetEditUi(
                          localKey = "cs_1",
                          exerciseVersionId = "ex_bench_v1",
                          rawAnchorText = "185",
                          rawReactiveText = "8",
                          stationSnapshot = StationSnapshot(),
                          attributes = SetAttributes(failure = true),
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    ),
  )
}

private fun sampleReadContent(): CommitDetailContent = CommitDetailContent(
  commitId = "commit_preview",
  localDate = LocalDate.of(2026, 3, 18),
  localDateLabel = "2026-03-18",
  headerTitleLabel = "Mar 18, 2026 @ 6:42 PM",
  amendHeaderTitleLabel = "Amend · Mar 18, 2026",
  zoneLabel = "America/Los_Angeles (UTC-7)",
  seasonIdLabel = "2026-Q1",
  isClosedSeason = false,
  totalDurationLabel = "48:20",
  totalXpLabel = "+265 XP",
  commitNote = "Felt strong on top press sets.",
  segments = listOf(
    CommitSegmentDisplayUi(
      segmentId = "seg_1",
      segmentNumber = 1,
      totalSegments = 1,
      originType = OriginType.TEMPLATE,
      templateName = "Upper A",
      branchName = "Push/Pull Hypertrophy",
      effortSlider = 4,
      sentiment = WorkoutSentiment.GREAT,
      debriefNote = "Consistent tempo across all working sets.",
      durationLabel = "48:20",
      templateCompletionStatus = TemplateCompletionStatus.COMPLETE,
      finalizationStatus = FinalizationStatus.FINALIZED,
      lootboxOpened = true,
      muscleLoadLabels = listOf("Chest: 48.0 (Cap High)", "Triceps: 21.5"),
      systemicLoadLabel = "1.08",
      muscleLoads = listOf(
        FrozenMuscleLoad(MajorMuscleGroup.CHEST, 48.0, 40.0, isCapacityHigh = true),
        FrozenMuscleLoad(MajorMuscleGroup.TRICEPS, 21.5, 22.0, isCapacityHigh = false),
      ),
      muscleSetCounts = listOf(
        MuscleSetCount(MajorMuscleGroup.CHEST, 4),
        MuscleSetCount(MajorMuscleGroup.TRICEPS, 3),
      ),
      prMuscles = setOf(MajorMuscleGroup.CHEST),
      peakMuscles = setOf(MajorMuscleGroup.CHEST),
      sections = listOf(
        CommitSectionDisplayUi(
          sectionId = "sec_1",
          isSupersetGroup = true,
          exercises = listOf(
            CommitExerciseDisplayUi(
              commitExerciseId = "ce_1",
              exerciseId = "ex_bench",
              displayName = "Barbell Bench Press",
              rirFeedback = RirFeedback.MODERATE,
              stationPresetName = "Competition Bench",
              restSecondsUsed = 120,
              primaryMuscles = listOf(MajorMuscleGroup.CHEST),
              sets = listOf(
                CommitSetDisplayUi(
                  setId = "cs_1",
                  setNumber = 1,
                  rawLabel = "135 lb",
                  effectiveLoadLabel = "135 lb",
                  reactiveLabel = "10",
                  attributeTags = listOf("W"),
                  prTypes = emptySet(),
                  stimulusLabel = "8.4",
                  attributes = SetAttributes(warmup = true),
                  anchorValueLabel = "135",
                  anchorUnitLabel = "lb",
                  reactiveValueLabel = "10",
                  reactiveUnitLabel = "reps",
                  achievedBoxLabel = "✓ 10",
                ),
                CommitSetDisplayUi(
                  setId = "cs_2",
                  setNumber = 2,
                  rawLabel = "185 lb",
                  effectiveLoadLabel = "185 lb",
                  reactiveLabel = "8",
                  attributeTags = listOf("F"),
                  prTypes = setOf(PrType.ESTIMATED_MAX),
                  stimulusLabel = "15.2",
                  attributes = SetAttributes(failure = true),
                  anchorValueLabel = "185",
                  anchorUnitLabel = "lb",
                  reactiveValueLabel = "8",
                  reactiveUnitLabel = "reps",
                  achievedBoxLabel = "✓ 8",
                ),
              ),
            ),
          ),
        ),
      ),
    ),
  ),
  netXpSummaries = listOf(
    NetXpSummaryRow("a_CHEST", "Chest XP", MajorMuscleGroup.CHEST, 120, "+120 XP"),
    NetXpSummaryRow("a_TRICEPS", "Triceps XP", MajorMuscleGroup.TRICEPS, 45, "+45 XP"),
    NetXpSummaryRow("b_bonuses", "Session & Consistency", null, 50, "+50 XP", isBucketB = true),
    NetXpSummaryRow("b_cycle_bonus", "Rotation Cycle Bonus", null, 50, "+50 XP", isBucketB = true),
  ),
  ledgerEntries = listOf(
    LedgerEntryUi("le_1", "Chest Stimulus + Overload", "+120 XP", true),
    LedgerEntryUi("le_2", "Triceps Stimulus", "+45 XP", true),
    LedgerEntryUi("le_3", "Template Complete & Streak", "+50 XP", true),
    LedgerEntryUi("le_4", "Rotation Cycle Completion", "+50 XP", true),
  ),
)
