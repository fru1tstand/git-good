package me.fru1t.gitgood.feature.library.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import me.fru1t.gitgood.core.ui.displayLabel


@Composable
internal fun GeminiAssistSection(
  content: ExerciseEditorContent,
  onEvent: (ExerciseEditorUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    OutlinedCard(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("editor_gemini_section"),
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(text = "Gemini AI Assist (Optional)")
        OutlinedTextField(
          value = content.freeformDescription,
          onValueChange = { onEvent(ExerciseEditorUiEvent.FreeformDescriptionChanged(it)) },
          label = { Text(text = "Describe the exercise or equipment") },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("editor_gemini_description"),
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Button(
            onClick = { onEvent(ExerciseEditorUiEvent.AssistWithGeminiClicked) },
            enabled = !content.isGeminiLoading,
            modifier = Modifier.testTag("editor_gemini_autofill_button"),
          ) {
            Text(text = "Auto-Fill with Gemini AI")
          }
          if (content.isGeminiLoading) {
            CircularProgressIndicator(modifier = Modifier.testTag("editor_gemini_loading"))
            OutlinedButton(
              onClick = { onEvent(ExerciseEditorUiEvent.CancelGeminiClicked) },
              modifier = Modifier.testTag("editor_gemini_cancel_button"),
            ) {
              Text(text = "Cancel")
            }
          }
        }
        if (content.geminiRationale != null) {
          Text(
            text = content.geminiRationale,
            modifier = Modifier.testTag("editor_gemini_rationale"),
          )
        }
        if (content.geminiError != null) {
          OutlinedCard(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("editor_gemini_error_banner"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(text = content.geminiError, modifier = Modifier.weight(1f))
              TextButton(
                onClick = { onEvent(ExerciseEditorUiEvent.RetryGeminiClicked) },
                modifier = Modifier.testTag("editor_gemini_retry_button"),
              ) {
                Text(text = "Retry")
              }
            }
          }
        }
      }
    }

    if (content.localDuplicates.isNotEmpty()) {
      OutlinedCard(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("editor_duplicates_card"),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(text = "Matching Local Exercises (${content.localDuplicates.size})")
          content.localDuplicates.forEach { dup ->
            val hiddenSuffix = if (dup.exercise.isHidden) " [Hidden]" else ""
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("editor_duplicate_row_${dup.exercise.uuid}"),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "${dup.exercise.canonicalName}$hiddenSuffix",
                  modifier = Modifier.testTag("editor_duplicate_name_${dup.exercise.uuid}"),
                )
                Text(text = "${dup.familyName} · ${dup.exercise.equipmentType.displayLabel()}")
              }
              OutlinedButton(
                onClick = {
                  onEvent(
                    ExerciseEditorUiEvent.UseDuplicateClicked(
                      exerciseId = dup.exercise.uuid,
                      isHidden = dup.exercise.isHidden,
                    ),
                  )
                },
                modifier = Modifier.testTag("editor_duplicate_use_${dup.exercise.uuid}"),
              ) {
                Text(text = if (dup.exercise.isHidden) "Unhide & Use" else "Use Existing")
              }
            }
          }
        }
      }
    }
  }
}
