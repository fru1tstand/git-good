package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.debrief.UnansweredRirItem
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/** Debrief input phase (`finalizationStatus == PENDING_DEBRIEF`) with immediate per-answer persistence. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DebriefInputPhase(
  content: DebriefContent,
  onEvent: (DebriefUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("debrief_input_phase"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    ProvisionalWorkoutHeader(content = content)

    content.finalizeError?.let { errorMsg ->
      DebriefInlineErrorBanner(
        message = errorMsg,
        tag = "debrief_finalize_error_banner",
        onRetry = { onEvent(DebriefUiEvent.CloseDebriefAndFinalize) },
        onDismiss = { onEvent(DebriefUiEvent.DismissInlineError) },
      )
    }

    content.inputSaveError?.let { errorMsg ->
      DebriefInlineErrorBanner(
        message = errorMsg,
        tag = "debrief_input_save_error",
        onRetry = null,
        onDismiss = { onEvent(DebriefUiEvent.DismissInlineError) },
      )
    }

    if (content.unansweredRirExercises.isNotEmpty()) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("debrief_rir_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(text = "Effort / RIR Feedback (Optional)")
        content.unansweredRirExercises.forEach { item ->
          ExerciseRirRow(
            item = item,
            onSelectRir = { rir ->
              onEvent(DebriefUiEvent.SelectExerciseRir(item.commitExerciseId, rir))
            },
          )
        }
      }
      HorizontalDivider()
    }

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("debrief_sentiment_section"),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(text = "Overall Session Sentiment (Optional)")
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        WorkoutSentiment.entries.forEach { sentiment ->
          val isSelected = content.overallSentiment == sentiment
          SelectablePill(
            label = DebriefUiMapper.sentimentLabel(sentiment),
            selected = isSelected,
            testTag = "debrief_sentiment_${sentiment.name}",
            onClick = { onEvent(DebriefUiEvent.SelectSentiment(sentiment)) },
          )
        }
      }
    }

    OutlinedTextField(
      value = content.debriefNote,
      onValueChange = { onEvent(DebriefUiEvent.DebriefNoteChanged(it)) },
      label = { Text(text = "Debrief Note (Optional)") },
      modifier = Modifier
        .fillMaxWidth()
        .testTag("debrief_note_input")
        .onFocusChanged { focusState ->
          if (!focusState.isFocused) {
            onEvent(DebriefUiEvent.SaveDebriefNote)
          }
        },
      minLines = 2,
      maxLines = 4,
    )

    if (content.canUpdateTemplate) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("debrief_update_template_row"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Checkbox(
          checked = content.updateTemplateRequested,
          onCheckedChange = { checked ->
            onEvent(DebriefUiEvent.ToggleUpdateTemplate(checked))
          },
          modifier = Modifier.testTag("debrief_update_template_checkbox"),
        )
        Text(
          text = content.workoutTemplateName?.let {
            "Update Workout Template ($it)"
          } ?: "Update Workout Template",
        )
      }
    }

    Button(
      onClick = { onEvent(DebriefUiEvent.CloseDebriefAndFinalize) },
      enabled = !content.isFinalizing,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("debrief_close_finalize_button"),
    ) {
      if (content.isFinalizing) {
        CircularProgressIndicator(
          modifier = Modifier.testTag("debrief_finalizing_indicator"),
        )
      } else {
        Text(text = "Close Debrief / Continue")
      }
    }
  }
}

@Composable
private fun ProvisionalWorkoutHeader(content: DebriefContent) {
  Surface(
    tonalElevation = 1.dp,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_provisional_summary"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(text = "${content.localDateLabel} • ${DebriefUiMapper.originLabel(content.originType)}")
      content.workoutTemplateName?.let { Text(text = "Template: $it") }
      Text(
        text = "Duration: ${content.elapsedDurationLabel} • " +
          "Working sets: ${content.workingSetsCount} • Reps: ${content.totalCompletedReps}",
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseRirRow(
  item: UnansweredRirItem,
  onSelectRir: (RirFeedback) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_rir_row_${item.commitExerciseId}"),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    val title = item.customSectionTitle?.takeIf { it.isNotBlank() }
      ?.let { "${item.canonicalName} ($it)" }
      ?: item.canonicalName
    Text(text = "$title • ${item.workingSetsCount} working sets")
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      RirFeedback.entries.forEach { rir ->
        SelectablePill(
          label = DebriefUiMapper.rirLabel(rir),
          selected = item.selectedRir == rir,
          testTag = "debrief_rir_${item.commitExerciseId}_${rir.name}",
          onClick = { onSelectRir(rir) },
        )
      }
    }
  }
}

@Composable
private fun SelectablePill(
  label: String,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  val modifier = Modifier
    .testTag(testTag)
    .semantics { this.selected = selected }
  if (selected) {
    Button(onClick = onClick, modifier = modifier) {
      Text(text = "$label ✓")
    }
  } else {
    OutlinedButton(onClick = onClick, modifier = modifier) {
      Text(text = label)
    }
  }
}

@Composable
private fun DebriefInlineErrorBanner(
  message: String,
  tag: String,
  onRetry: (() -> Unit)?,
  onDismiss: () -> Unit,
) {
  Surface(
    tonalElevation = 2.dp,
    modifier = Modifier
      .fillMaxWidth()
      .testTag(tag),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(text = message)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onRetry != null) {
          Button(
            onClick = onRetry,
            modifier = Modifier.testTag("${tag}_retry"),
          ) {
            Text(text = "Retry Finalization")
          }
        }
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("${tag}_dismiss"),
        ) {
          Text(text = "Dismiss")
        }
      }
    }
  }
}
