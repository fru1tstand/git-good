package me.fru1t.gitgood.feature.history.retro

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.ui.ConfirmationDialog
import me.fru1t.gitgood.core.ui.components.horizontalEdgeFade

/** Date selector, closed-season badge, and future-date error banner (`View 23`). */
@Composable
internal fun RetroDateAndSeasonSection(
  content: RetroactiveLoggerContent,
  onEvent: (RetroactiveLoggerUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("retro_date_card"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Workout Date (Past or Today)")

      OutlinedTextField(
        value = content.dateInputText,
        onValueChange = { onEvent(RetroactiveLoggerUiEvent.DateTextChanged(it)) },
        label = { Text(text = "Local Date (YYYY-MM-DD)") },
        singleLine = true,
        isError = content.dateValidationError != null,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("retro_date_input"),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        OutlinedButton(
          onClick = { onEvent(RetroactiveLoggerUiEvent.StepDateDays(-1)) },
          modifier = Modifier
            .weight(1f)
            .testTag("retro_date_minus_1d"),
        ) { Text(text = "-1d") }
        OutlinedButton(
          onClick = { onEvent(RetroactiveLoggerUiEvent.StepDateDays(1)) },
          modifier = Modifier
            .weight(1f)
            .testTag("retro_date_plus_1d"),
        ) { Text(text = "+1d") }
        OutlinedButton(
          onClick = { onEvent(RetroactiveLoggerUiEvent.SelectYesterday) },
          modifier = Modifier
            .weight(1f)
            .testTag("retro_date_yesterday"),
        ) { Text(text = "Yesterday") }
        OutlinedButton(
          onClick = { onEvent(RetroactiveLoggerUiEvent.SelectToday) },
          modifier = Modifier
            .weight(1f)
            .testTag("retro_date_today"),
        ) { Text(text = "Today") }
      }

      val dateError = content.dateValidationError
      if (dateError != null) {
        Text(
          text = dateError,
          modifier = Modifier.testTag("retro_date_error"),
        )
      }

      if (content.isClosedSeason && content.targetSeasonId != null && dateError == null) {
        OutlinedCard(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("retro_closed_season_badge"),
        ) {
          Text(
            text = "Closed Season (${content.targetSeasonId.value}) — Credits Lifetime XP only.",
            modifier = Modifier.padding(10.dp),
          )
        }
      }
    }
  }
}

/** Optional duration, effort slider, sentiment, and commit note controls (`View 23`). */
@Composable
internal fun RetroMetadataSection(
  content: RetroactiveLoggerContent,
  onEvent: (RetroactiveLoggerUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("retro_metadata_card"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = content.durationMinutesText,
        onValueChange = { onEvent(RetroactiveLoggerUiEvent.DurationMinutesChanged(it)) },
        label = { Text(text = "Duration Minutes (Optional)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("retro_duration_input"),
      )

      val clampedEffort = EffortLevelSpec.clamp(content.effortSlider)
      val effortSpec = EffortLevelSpec.resolve(clampedEffort)
      Text(
        text = "Effort: ${effortSpec.label} ($clampedEffort/${EffortLevelSpec.MAX})",
        modifier = Modifier.testTag("retro_effort_label"),
      )
      Slider(
        value = clampedEffort.toFloat(),
        onValueChange = { onEvent(RetroactiveLoggerUiEvent.EffortSliderChanged(it.roundToInt())) },
        valueRange = EffortLevelSpec.MIN.toFloat()..EffortLevelSpec.MAX.toFloat(),
        steps = 5,
        modifier = Modifier.testTag("retro_effort_slider"),
      )

      Text(text = "Overall Sentiment")
      val sentimentScrollState = rememberScrollState()
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalEdgeFade(sentimentScrollState)
          .horizontalScroll(sentimentScrollState),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        WorkoutSentiment.entries.forEach { sentiment ->
          val selected = content.overallSentiment == sentiment
          FilterChip(
            selected = selected,
            onClick = {
              onEvent(RetroactiveLoggerUiEvent.SentimentSelected(if (selected) null else sentiment))
            },
            label = { Text(text = sentiment.name) },
            modifier = Modifier.testTag("retro_sentiment_${sentiment.name}"),
          )
        }
      }

      OutlinedTextField(
        value = content.note,
        onValueChange = { onEvent(RetroactiveLoggerUiEvent.NoteChanged(it)) },
        label = { Text(text = "Workout Note") },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("retro_note_input"),
      )
    }
  }
}

@Composable
internal fun RetroTemplatePickerDialog(
  templates: List<RetroTemplateOptionUi>,
  onSelect: (templateId: String, branchId: String?) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("retro_template_picker_dialog"),
    title = { Text(text = "Load from Template") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (templates.isEmpty()) {
          Text(text = "No templates available.")
        } else {
          templates.forEach { tpl ->
            OutlinedCard(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("retro_template_option_${tpl.templateId}")
                .clickable { onSelect(tpl.templateId, tpl.branchId) },
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text(text = tpl.templateName)
                val branchPrefix = tpl.branchName?.let { "$it · " }.orEmpty()
                Text(text = "${branchPrefix}${tpl.itemCount} items")
              }
            }
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("retro_template_picker_close"),
      ) {
        Text(text = "Close")
      }
    },
  )
}

@Composable
internal fun RetroDiscardConfirmationDialog(
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  ConfirmationDialog(
    title = "Discard Past Workout?",
    body = "You have unsaved exercises or notes. Discard this retroactive entry?",
    confirmLabel = "Discard",
    dismissLabel = "Keep Editing",
    isDestructive = true,
    onConfirm = onConfirm,
    onDismiss = onDismiss,
    tagPrefix = "retro_discard_dialog",
  )
}
