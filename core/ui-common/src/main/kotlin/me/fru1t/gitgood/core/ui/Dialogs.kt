package me.fru1t.gitgood.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Obsidian Forge confirmation dialog for destructive or guarded actions. */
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
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = modifier.testTag(tagPrefix),
    shape = RoundedCornerShape(GitGoodRadii.lg),
    containerColor = colors.elevated,
    titleContentColor = colors.inkPrimary,
    textContentColor = colors.inkSecondary,
    title = {
      Text(
        text = title,
        style = typography.titleLg,
        color = colors.inkPrimary,
        modifier = Modifier.testTag("${tagPrefix}_title"),
      )
    },
    text = {
      Text(
        text = body,
        style = typography.bodyMd,
        color = colors.inkSecondary,
        modifier = Modifier.testTag("${tagPrefix}_body"),
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        shape = RoundedCornerShape(GitGoodRadii.sm),
        colors = ButtonDefaults.buttonColors(
          containerColor = if (isDestructive) colors.destructive else colors.commit,
          contentColor = if (isDestructive) colors.inkPrimary else colors.inkInverse,
        ),
        modifier = Modifier.testTag("${tagPrefix}_confirm"),
      ) {
        Text(text = confirmLabel, style = typography.labelSm)
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        colors = ButtonDefaults.textButtonColors(contentColor = colors.inkSecondary),
        modifier = Modifier.testTag("${tagPrefix}_dismiss"),
      ) {
        Text(text = dismissLabel, style = typography.labelSm)
      }
    },
  )
}

/**
 * Obsidian Forge rest/duration picker dialog supporting presets, `-15s`/`+15s` steppers,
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
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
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
    shape = RoundedCornerShape(GitGoodRadii.lg),
    containerColor = colors.elevated,
    titleContentColor = colors.inkPrimary,
    textContentColor = colors.inkSecondary,
    title = {
      Text(
        text = title,
        style = typography.titleLg,
        color = colors.inkPrimary,
        modifier = Modifier.testTag("${tagPrefix}_title"),
      )
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = parsedSeconds?.let { UnitFormatters.formatDuration(it.coerceAtLeast(0)) } ?: "—",
          style = typography.monoDisplayLg,
          color = colors.xp,
          modifier = Modifier.testTag("${tagPrefix}_preview"),
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          presetsSeconds.forEach { preset ->
            val selected = parsedSeconds == preset
            OutlinedButton(
              onClick = { secondsText = preset.coerceIn(minSeconds, maxSeconds).toString() },
              shape = RoundedCornerShape(GitGoodRadii.sm),
              border = BorderStroke(
                width = 1.dp,
                color = if (selected) colors.xp else colors.borderStrong,
              ),
              colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (selected) colors.xpSoftFill else colors.interactive,
                contentColor = if (selected) colors.xpHi else colors.inkPrimary,
              ),
              modifier = Modifier.testTag("${tagPrefix}_preset_$preset"),
            ) {
              Text(text = "${preset}s", style = typography.monoLabelSm)
            }
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = { stepBy(-stepSeconds) },
            shape = RoundedCornerShape(GitGoodRadii.sm),
            border = BorderStroke(1.dp, colors.xpSoftBorder),
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = colors.xpSoftFill,
              contentColor = colors.xpHi,
            ),
            modifier = Modifier.weight(1f).testTag("${tagPrefix}_step_minus"),
          ) { Text(text = "-${stepSeconds}s", style = typography.monoLabelSm) }
          OutlinedButton(
            onClick = { stepBy(stepSeconds) },
            shape = RoundedCornerShape(GitGoodRadii.sm),
            border = BorderStroke(1.dp, colors.xpSoftBorder),
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = colors.xpSoftFill,
              contentColor = colors.xpHi,
            ),
            modifier = Modifier.weight(1f).testTag("${tagPrefix}_step_plus"),
          ) { Text(text = "+${stepSeconds}s", style = typography.monoLabelSm) }
        }
        OutlinedTextField(
          value = secondsText,
          onValueChange = { secondsText = it },
          label = { Text(text = "Seconds ($minSeconds–$maxSeconds)", style = typography.labelSm) },
          textStyle = typography.monoBodyMd,
          singleLine = true,
          isError = !isValid,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.xp,
            unfocusedBorderColor = colors.borderStrong,
            errorBorderColor = colors.destructive,
            focusedTextColor = colors.inkPrimary,
            unfocusedTextColor = colors.inkPrimary,
            focusedLabelColor = colors.xpHi,
            unfocusedLabelColor = colors.inkSecondary,
            cursorColor = colors.xp,
          ),
          modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_input"),
        )
        if (!isValid) {
          Text(
            text = "Enter whole seconds between $minSeconds and $maxSeconds",
            style = typography.labelSm,
            color = colors.destructive,
            modifier = Modifier.testTag("${tagPrefix}_error"),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { if (parsedSeconds != null && isValid) onConfirm(parsedSeconds) },
        enabled = isValid,
        shape = RoundedCornerShape(GitGoodRadii.sm),
        colors = ButtonDefaults.buttonColors(
          containerColor = colors.commit,
          contentColor = colors.inkInverse,
          disabledContainerColor = colors.interactive,
          disabledContentColor = colors.inkMuted,
        ),
        modifier = Modifier.testTag("${tagPrefix}_confirm"),
      ) {
        Text(text = "Save", style = typography.labelSm)
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        colors = ButtonDefaults.textButtonColors(contentColor = colors.inkSecondary),
        modifier = Modifier.testTag("${tagPrefix}_dismiss"),
      ) {
        Text(text = "Cancel", style = typography.labelSm)
      }
    },
  )
}
