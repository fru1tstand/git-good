package me.fru1t.gitgood.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** Structural confirmation dialog for destructive or guarded actions. */
@Composable
fun ConfirmationDialog(
  title: String,
  body: String,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  confirmLabel: String = "Confirm",
  dismissLabel: String = "Cancel",
  isDestructive: Boolean = false,
  tagPrefix: String = "confirm_dialog",
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = modifier.testTag(tagPrefix),
    title = {
      Text(
        text = title,
        modifier = Modifier.testTag("${tagPrefix}_title"),
      )
    },
    text = {
      Text(
        text = body,
        modifier = Modifier.testTag("${tagPrefix}_body"),
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        modifier = Modifier.testTag("${tagPrefix}_confirm"),
      ) {
        Text(text = confirmLabel)
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("${tagPrefix}_dismiss"),
      ) {
        Text(text = dismissLabel)
      }
    },
  )
}

/**
 * Structural rest/duration picker dialog supporting presets, `-15s`/`+15s` steppers,
 * and direct seconds input.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DurationPickerDialog(
  initialSeconds: Int,
  onConfirm: (Int) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  title: String = "Rest Duration",
  presetsSeconds: List<Int> = listOf(30, 60, 90, 120, 180),
  stepSeconds: Int = 15,
  minSeconds: Int = 0,
  maxSeconds: Int = 3600,
  tagPrefix: String = "duration_dialog",
) {
  val clampedInitial = initialSeconds.coerceIn(minSeconds, maxSeconds)
  var secondsText by remember(clampedInitial) { mutableStateOf(clampedInitial.toString()) }
  val parsedSeconds = secondsText.trim().toIntOrNull()
  val isValid = parsedSeconds != null && parsedSeconds in minSeconds..maxSeconds

  fun stepBy(delta: Int) {
    val base = parsedSeconds ?: clampedInitial
    secondsText = (base + delta).coerceIn(minSeconds, maxSeconds).toString()
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = modifier.testTag(tagPrefix),
    title = {
      Text(
        text = title,
        modifier = Modifier.testTag("${tagPrefix}_title"),
      )
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = parsedSeconds?.let { UnitFormatters.formatDuration(it.coerceAtLeast(0)) } ?: "—",
          modifier = Modifier.testTag("${tagPrefix}_preview"),
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          presetsSeconds.forEach { preset ->
            OutlinedButton(
              onClick = { secondsText = preset.coerceIn(minSeconds, maxSeconds).toString() },
              modifier = Modifier.testTag("${tagPrefix}_preset_$preset"),
            ) {
              Text(text = "${preset}s")
            }
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = { stepBy(-stepSeconds) },
            modifier = Modifier.weight(1f).testTag("${tagPrefix}_step_minus"),
          ) { Text(text = "-${stepSeconds}s") }
          OutlinedButton(
            onClick = { stepBy(stepSeconds) },
            modifier = Modifier.weight(1f).testTag("${tagPrefix}_step_plus"),
          ) { Text(text = "+${stepSeconds}s") }
        }
        OutlinedTextField(
          value = secondsText,
          onValueChange = { secondsText = it },
          label = { Text(text = "Seconds ($minSeconds–$maxSeconds)") },
          singleLine = true,
          isError = !isValid,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_input"),
        )
        if (!isValid) {
          Text(
            text = "Enter whole seconds between $minSeconds and $maxSeconds",
            modifier = Modifier.testTag("${tagPrefix}_error"),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { if (parsedSeconds != null && isValid) onConfirm(parsedSeconds) },
        enabled = isValid,
        modifier = Modifier.testTag("${tagPrefix}_confirm"),
      ) {
        Text(text = "Save")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("${tagPrefix}_dismiss"),
      ) {
        Text(text = "Cancel")
      }
    },
  )
}
