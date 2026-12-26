package me.fru1t.gitgood.feature.history.detail

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.horizontalEdgeFade

/** Inline `git commit --amend` editor UI (`View 22`). */
@Composable
internal fun CommitDetailAmendBody(
  content: CommitDetailContent,
  draft: AmendDraftState,
  onEvent: (CommitDetailUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("commit_amend_body"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(text = "Editing Commit (--amend)")

    OutlinedTextField(
      value = draft.commitNote,
      onValueChange = { onEvent(CommitDetailUiEvent.AmendCommitNoteChanged(it)) },
      label = { Text(text = "Commit Note") },
      modifier = Modifier
        .fillMaxWidth()
        .testTag("amend_commit_note_input"),
    )

    draft.segments.forEach { segment ->
      AmendSegmentCard(
        segment = segment,
        totalSegments = draft.segments.size,
        onEvent = onEvent,
      )
    }

    val validationErr = content.amendValidationError
    if (validationErr != null) {
      OutlinedCard(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("amend_validation_error_banner"),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(text = validationErr)
          if (draft.totalSetCount == 0) {
            OutlinedButton(
              onClick = { onEvent(CommitDetailUiEvent.RequestDeleteCommit) },
              modifier = Modifier.testTag("amend_zero_set_delete_button"),
            ) {
              Text(text = "Delete Commit Instead")
            }
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = { onEvent(CommitDetailUiEvent.CancelAmendMode) },
        enabled = !content.isSavingAmend,
        modifier = Modifier
          .weight(1f)
          .testTag("amend_cancel_button"),
      ) {
        Text(text = "Cancel Amend")
      }
      Button(
        onClick = { onEvent(CommitDetailUiEvent.SaveAmendClicked) },
        enabled = !content.isSavingAmend,
        modifier = Modifier
          .weight(1f)
          .testTag("amend_save_button"),
      ) {
        Text(text = if (content.isSavingAmend) "Saving..." else "Save Amend")
      }
    }
  }
}

@Composable
private fun AmendSegmentCard(
  segment: AmendSegmentEditUi,
  totalSegments: Int,
  onEvent: (CommitDetailUiEvent) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("amend_segment_${segment.segmentId}"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Segment ${segment.segmentNumber} of $totalSegments")

      val sentimentScrollState = rememberScrollState()
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalEdgeFade(sentimentScrollState)
          .horizontalScroll(sentimentScrollState),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        WorkoutSentiment.entries.forEach { sentiment ->
          val selected = segment.overallSentiment == sentiment
          FilterChip(
            selected = selected,
            onClick = {
              val next = if (selected) null else sentiment
              onEvent(CommitDetailUiEvent.AmendSegmentSentimentSelected(segment.segmentId, next))
            },
            label = { Text(text = sentiment.name) },
            modifier = Modifier.testTag("amend_sentiment_${segment.segmentId}_${sentiment.name}"),
          )
        }
      }

      OutlinedTextField(
        value = segment.debriefNote,
        onValueChange = {
          onEvent(CommitDetailUiEvent.AmendSegmentNoteChanged(segment.segmentId, it))
        },
        label = { Text(text = "Segment Debrief Note") },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("amend_segment_note_${segment.segmentId}"),
      )

      HorizontalDivider()

      segment.sections.forEach { section ->
        section.exercises.forEach { ex ->
          AmendExerciseEditorCard(
            segmentId = segment.segmentId,
            exercise = ex,
            onEvent = onEvent,
          )
        }
      }

      OutlinedButton(
        onClick = { onEvent(CommitDetailUiEvent.AmendRequestAddExercise(segment.segmentId)) },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("amend_add_exercise_${segment.segmentId}"),
      ) {
        Text(text = "+ Add Exercise")
      }
    }
  }
}

@Composable
private fun AmendExerciseEditorCard(
  segmentId: String,
  exercise: AmendExerciseEditUi,
  onEvent: (CommitDetailUiEvent) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp)
      .testTag("amend_exercise_${exercise.localKey}"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = exercise.canonicalName, modifier = Modifier.weight(1f))
      RowOverflowFallbackMenu(
        actions = listOf(
          OverflowMenuAction(id = "add_set", label = "+ Add Set"),
          OverflowMenuAction(id = "remove_ex", label = "Remove Exercise", isDestructive = true),
        ),
        onActionClick = { action ->
          when (action.id) {
            "add_set" -> onEvent(CommitDetailUiEvent.AmendAddSet(segmentId, exercise.localKey))
            "remove_ex" -> onEvent(
              CommitDetailUiEvent.AmendRemoveExercise(segmentId, exercise.localKey),
            )
          }
        },
        tagPrefix = "amend_ex_${exercise.localKey}",
      )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      RirFeedback.entries.forEach { rir ->
        val selected = exercise.rirFeedback == rir
        FilterChip(
          selected = selected,
          onClick = {
            onEvent(
              CommitDetailUiEvent.AmendExerciseRirSelected(
                segmentId = segmentId,
                exerciseKey = exercise.localKey,
                rir = if (selected) null else rir,
              ),
            )
          },
          label = { Text(text = "RIR ${rir.name}") },
          modifier = Modifier.testTag("amend_rir_${exercise.localKey}_${rir.name}"),
        )
      }
    }

    exercise.sets.forEachIndexed { idx, set ->
      AmendSetRowEditor(
        segmentId = segmentId,
        exerciseKey = exercise.localKey,
        setIndex = idx,
        totalSets = exercise.sets.size,
        set = set,
        onEvent = onEvent,
      )
    }

    TextButton(
      onClick = { onEvent(CommitDetailUiEvent.AmendAddSet(segmentId, exercise.localKey)) },
      modifier = Modifier.testTag("amend_add_set_${exercise.localKey}"),
    ) {
      Text(text = "+ Add Set")
    }
  }
}
