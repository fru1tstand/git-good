package me.fru1t.gitgood.feature.today.bodyweight

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneOffset
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.rememberResponsiveSquareStepperSize
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateControlCard(
  content: QuickBodyweightContent,
  onEvent: (QuickBodyweightUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val buttonSize = rememberResponsiveSquareStepperSize()
  val isCompact = buttonSize < 44.dp
  var showDatePicker by remember { mutableStateOf(false) }

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("bodyweight_date_card"),
    containerColor = colors.card,
    borderColor = if (content.dateError != null) colors.destructive else colors.border,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        text = "DATE",
        style = typography.monoMicro,
        color = colors.inkSecondary,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        BodyweightStepperSquareButton(
          label = "−1d",
          enabled = !content.isSaving,
          buttonSize = buttonSize,
          compact = isCompact,
          tag = "bodyweight_date_prev",
          onClick = { onEvent(QuickBodyweightUiEvent.StepDateBack) },
        )

        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
          Surface(
            onClick = { showDatePicker = true },
            enabled = !content.isSaving,
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = colors.canvas,
            border = BorderStroke(
              1.dp,
              if (content.dateError != null) colors.destructive else colors.border,
            ),
            modifier = Modifier
              .weight(1f)
              .defaultMinSize(minHeight = if (isCompact) 46.dp else 48.dp)
              .testTag("bodyweight_date_input"),
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(1.dp),
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
              Text(
                text = content.dateInputText,
                style = typography.monoTitleMd,
                color = colors.inkPrimary,
                maxLines = 1,
                softWrap = false,
              )
              Text(
                text = content.dateSubtitle,
                style = typography.monoMicro,
                color = colors.inkMuted,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.testTag("bodyweight_date_subtitle"),
              )
            }
          }
        }

        BodyweightStepperSquareButton(
          label = "+1d",
          enabled = !content.isSaving && content.canStepDateForward,
          buttonSize = buttonSize,
          compact = isCompact,
          tag = "bodyweight_date_next",
          onClick = { onEvent(QuickBodyweightUiEvent.StepDateForward) },
        )
      }
    }
  }

  if (showDatePicker) {
    val initialMillis = remember(content.selectedDate) {
      content.selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val maxMillis = remember(content.today) {
      content.today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val datePickerState = rememberDatePickerState(
      initialSelectedDateMillis = initialMillis,
      selectableDates = object : SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= maxMillis
        override fun isSelectableYear(year: Int): Boolean = year <= content.today.year
      },
    )
    DatePickerDialog(
      onDismissRequest = { showDatePicker = false },
      colors = DatePickerDefaults.colors(containerColor = colors.elevated),
      confirmButton = {
        TextButton(
          onClick = {
            datePickerState.selectedDateMillis?.let { millis ->
              val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
              onEvent(QuickBodyweightUiEvent.DateSelected(picked))
            }
            showDatePicker = false
          },
          modifier = Modifier.testTag("bodyweight_date_picker_confirm"),
        ) {
          Text(text = "OK", color = colors.commitHi)
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showDatePicker = false },
          modifier = Modifier.testTag("bodyweight_date_picker_dismiss"),
        ) {
          Text(text = "Cancel", color = colors.inkSecondary)
        }
      },
    ) {
      DatePicker(
        state = datePickerState,
        colors = DatePickerDefaults.colors(containerColor = colors.elevated),
      )
    }
  }
}
