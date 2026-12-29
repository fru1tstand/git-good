package me.fru1t.gitgood.feature.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import me.fru1t.gitgood.core.contracts.settings.DataFilePortabilityGateway
import me.fru1t.gitgood.core.ui.ConfirmationDialog
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.feature.settings.contract.GeminiModalState
import me.fru1t.gitgood.feature.settings.contract.PendingRestorePreview
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEvent
import me.fru1t.gitgood.feature.settings.mapper.SettingsUiMapper

@Composable
internal fun GeminiApiKeyModal(
  modal: GeminiModalState,
  isGeminiKeyConfigured: Boolean,
  onEvent: (SettingsUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  ModalScrimScaffold(
    title = "Gemini API Key",
    onDismiss = { onEvent(SettingsUiEvent.DismissGeminiModal) },
    dismissBehavior = ScrimDismissBehavior.CANCEL,
    modifier = modifier.testTag("settings_gemini_modal"),
  ) {
    Text(
      text = "API-key-only. Only anonymized structured summaries are sent. Raw workout logs, notes, and PII are never transmitted.",
      modifier = Modifier.testTag("settings_gemini_privacy_note"),
    )
    Text(
      text = if (isGeminiKeyConfigured) {
        "Status: Configured (saved key is encrypted and never displayed)"
      } else {
        "Status: Not configured — Local Planner remains active"
      },
      modifier = Modifier.testTag("settings_gemini_modal_status"),
    )

    OutlinedTextField(
      value = modal.apiKeyDraft,
      onValueChange = { onEvent(SettingsUiEvent.GeminiApiKeyDraftChanged(it)) },
      label = { Text(text = if (isGeminiKeyConfigured) "Replace API Key" else "Enter Gemini API Key") },
      singleLine = true,
      isError = modal.keyInputError != null,
      visualTransformation = PasswordVisualTransformation(),
      modifier = Modifier.fillMaxWidth().testTag("settings_gemini_key_input"),
    )
    val keyError = modal.keyInputError
    if (keyError != null) {
      Text(
        text = keyError,
        modifier = Modifier.testTag("settings_gemini_key_error"),
      )
    }

    Button(
      onClick = { onEvent(SettingsUiEvent.SaveGeminiApiKeyClicked) },
      enabled = !modal.isSavingKey && !modal.isTestingConnection,
      modifier = Modifier.fillMaxWidth().testTag("settings_gemini_save_button"),
    ) {
      Text(text = if (modal.isSavingKey) "Saving..." else "Save API Key")
    }

    OutlinedButton(
      onClick = { onEvent(SettingsUiEvent.TestGeminiConnectionClicked) },
      enabled = !modal.isSavingKey && !modal.isTestingConnection,
      modifier = Modifier.fillMaxWidth().testTag("settings_gemini_test_button"),
    ) {
      Text(text = if (modal.isTestingConnection) "Testing Connection..." else "Test Connection")
    }

    if (modal.isTestingConnection) {
      Row(
        modifier = Modifier.fillMaxWidth().testTag("settings_gemini_test_loading"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CircularProgressIndicator()
        Text(text = "Validating key with Gemini...")
      }
    }

    val feedback = modal.testFeedback
    if (feedback != null) {
      Text(
        text = feedback.message,
        modifier = Modifier.testTag("settings_gemini_test_feedback"),
      )
    }

    if (isGeminiKeyConfigured) {
      TextButton(
        onClick = { onEvent(SettingsUiEvent.RequestRemoveGeminiApiKey) },
        enabled = !modal.isSavingKey && !modal.isTestingConnection,
        modifier = Modifier.fillMaxWidth().testTag("settings_gemini_remove_button"),
      ) {
        Text(text = "Remove API Key")
      }
    }
  }

  if (modal.showRemoveConfirmation) {
    ConfirmationDialog(
      title = "Remove Gemini API Key?",
      body = "This deletes the stored key from Android Keystore. Local deterministic planning will remain active.",
      confirmLabel = "Remove Key",
      dismissLabel = "Cancel",
      isDestructive = true,
      tagPrefix = "settings_gemini_remove_dialog",
      onConfirm = { onEvent(SettingsUiEvent.ConfirmRemoveGeminiApiKey) },
      onDismiss = { onEvent(SettingsUiEvent.DismissRemoveGeminiConfirmation) },
    )
  }
}

@Composable
internal fun WeekStartDayPickerDialog(
  selectedDay: DayOfWeek,
  onSelect: (DayOfWeek) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("settings_week_start_dialog"),
    title = { Text(text = "Week-Start Day") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        DayOfWeek.entries.forEach { day ->
          val label = SettingsUiMapper.dayOfWeekLabel(day)
          val selected = day == selectedDay
          if (selected) {
            Button(
              onClick = { onSelect(day) },
              modifier = Modifier.fillMaxWidth().testTag("settings_week_start_option_${day.name}"),
            ) {
              Text(text = "$label (Selected)")
            }
          } else {
            OutlinedButton(
              onClick = { onSelect(day) },
              modifier = Modifier.fillMaxWidth().testTag("settings_week_start_option_${day.name}"),
            ) {
              Text(text = label)
            }
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("settings_week_start_dismiss"),
      ) {
        Text(text = "Cancel")
      }
    },
  )
}

@Composable
internal fun RestoreOverwriteConfirmationDialog(
  pending: PendingRestorePreview,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("settings_restore_confirm_dialog"),
    title = { Text(text = "Overwrite All Local Data?") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "Backup exported: ${pending.exportedAtFormatted}\n" +
            "Schema v${pending.meta.schemaVersion} • App ${pending.meta.appVersion}\n" +
            "Workouts: ${pending.meta.commitCount} • Exercises: ${pending.meta.exerciseCount} • Templates: ${pending.meta.templateCount}",
          modifier = Modifier.testTag("settings_restore_confirm_meta"),
        )
        if (pending.meta.migrationRequired) {
          Text(
            text = "Forward migration required: schema v${pending.meta.schemaVersion} will be migrated to v${DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION}.",
            modifier = Modifier.testTag("settings_restore_migration_notice"),
          )
        }
        Text(
          text = "Warning: All current local workouts, exercises, branches, history, and preferences will be permanently overwritten. Safe Merge is not available in v1.",
          modifier = Modifier.testTag("settings_restore_overwrite_warning"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        modifier = Modifier.testTag("settings_restore_confirm_button"),
      ) {
        Text(text = "Overwrite & Restore")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("settings_restore_cancel_button"),
      ) {
        Text(text = "Cancel")
      }
    },
  )
}

@Composable
internal fun BlockingRestoreProgressDialog() {
  AlertDialog(
    onDismissRequest = {},
    modifier = Modifier.testTag("settings_restore_progress_dialog"),
    title = { Text(text = "Restoring Backup") },
    text = {
      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CircularProgressIndicator()
        Text(text = "Replacing local database and rebuilding derived caches...")
      }
    },
    confirmButton = {},
  )
}
