package me.fru1t.gitgood.feature.datalab.recovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindowType

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecoveryWindowEditorCard(
  form: RecoveryWindowFormUi,
  availableExercises: List<RecoveryExerciseOptionUi>,
  minVacationStartDate: LocalDate,
  isSubmitting: Boolean,
  onEvent: (RecoveryWindowManagerUiEvent) -> Unit,
) {
  val title = when (form.type) {
    RecoveryWindowType.DELOAD -> if (form.editingId == null) "Start Deload (7d default)" else "Edit Deload"
    RecoveryWindowType.INJURY -> if (form.editingId == null) "Flag Injury / Tweak" else "Edit Injury"
    RecoveryWindowType.VACATION -> if (form.editingId == null) "Log Vacation" else "Edit Vacation"
  }

  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("recovery_form_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = title)

      if (form.type == RecoveryWindowType.DELOAD) {
        Text(
          text = "Holds baselines flat, reduces targets -40% sets / -10% load, " +
            "lowers completion threshold to 50%, preserves streak.",
          modifier = Modifier.testTag("recovery_deload_summary"),
        )
      }

      if (form.type == RecoveryWindowType.VACATION) {
        Text(
          text = "Retroactive start clamped to >= $minVacationStartDate (max 7 days prior).",
          modifier = Modifier.testTag("recovery_vacation_clamp_hint"),
        )
      }

      DateFieldWithSteppers(
        label = "Start Date (YYYY-MM-DD)",
        value = form.startDateText,
        error = form.startDateError,
        tagPrefix = "recovery_form_start",
        onValueChange = { onEvent(RecoveryWindowManagerUiEvent.FormStartDateChanged(it)) },
        onStepDays = { onEvent(RecoveryWindowManagerUiEvent.FormStepStartDate(it)) },
      )

      if (form.vacationClampedToMinDate != null) {
        OutlinedButton(
          onClick = { onEvent(RecoveryWindowManagerUiEvent.FormClampVacationStartToEarliest) },
          modifier = Modifier.testTag("recovery_clamp_vacation_start"),
        ) {
          Text(text = "Clamp to earliest allowed (${form.vacationClampedToMinDate})")
        }
      }

      val endLabel = if (form.type == RecoveryWindowType.INJURY) {
        "End Date (optional YYYY-MM-DD)"
      } else {
        "End Date (YYYY-MM-DD)"
      }
      DateFieldWithSteppers(
        label = endLabel,
        value = form.endDateText,
        error = form.endDateError,
        tagPrefix = "recovery_form_end",
        onValueChange = { onEvent(RecoveryWindowManagerUiEvent.FormEndDateChanged(it)) },
        onStepDays = { onEvent(RecoveryWindowManagerUiEvent.FormStepEndDate(it)) },
      )

      form.layoffWarningDays?.let { days ->
        OutlinedCard(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("recovery_vacation_layoff_warning"),
        ) {
          Text(
            text = "Warning: Vacation duration is $days days (>= 42d). This triggers automatic biological Layoff Re-Entry ramp.",
            modifier = Modifier.padding(8.dp),
          )
        }
      }

      if (form.type == RecoveryWindowType.INJURY) {
        Text(text = "Affected Muscle Groups (select >= 1 muscle or exercise)")
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          MajorMuscleGroup.entries.forEach { muscle ->
            val selected = muscle in form.selectedMuscleIds
            if (selected) {
              Button(
                onClick = { onEvent(RecoveryWindowManagerUiEvent.FormToggleMuscle(muscle)) },
                modifier = Modifier.testTag("recovery_injury_muscle_${muscle.name}"),
              ) {
                Text(text = muscle.name)
              }
            } else {
              OutlinedButton(
                onClick = { onEvent(RecoveryWindowManagerUiEvent.FormToggleMuscle(muscle)) },
                modifier = Modifier.testTag("recovery_injury_muscle_${muscle.name}"),
              ) {
                Text(text = muscle.name)
              }
            }
          }
        }

        if (availableExercises.isNotEmpty()) {
          Text(text = "Affected Exercises (optional)")
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            availableExercises.forEach { ex ->
              val selected = ex.exerciseId in form.selectedExerciseIds
              if (selected) {
                Button(
                  onClick = { onEvent(RecoveryWindowManagerUiEvent.FormToggleExercise(ex.exerciseId)) },
                  modifier = Modifier.testTag("recovery_injury_exercise_${ex.exerciseId}"),
                ) {
                  Text(text = ex.name)
                }
              } else {
                OutlinedButton(
                  onClick = { onEvent(RecoveryWindowManagerUiEvent.FormToggleExercise(ex.exerciseId)) },
                  modifier = Modifier.testTag("recovery_injury_exercise_${ex.exerciseId}"),
                ) {
                  Text(text = ex.name)
                }
              }
            }
          }
        }

        form.targetError?.let { err ->
          Text(
            text = err,
            modifier = Modifier.testTag("recovery_injury_target_error"),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = "14-day check-in prompt")
          Switch(
            checked = form.checkin14dEnabled,
            onCheckedChange = { onEvent(RecoveryWindowManagerUiEvent.FormToggleCheckin14d(it)) },
            modifier = Modifier.testTag("recovery_injury_checkin_toggle"),
          )
        }
      }

      OutlinedTextField(
        value = form.note,
        onValueChange = { onEvent(RecoveryWindowManagerUiEvent.FormNoteChanged(it)) },
        label = { Text(text = "Note (optional)") },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("recovery_form_note"),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        TextButton(
          onClick = { onEvent(RecoveryWindowManagerUiEvent.CloseForm) },
          modifier = Modifier
            .weight(1f)
            .testTag("recovery_form_cancel"),
        ) {
          Text(text = "Cancel")
        }
        Button(
          onClick = { onEvent(RecoveryWindowManagerUiEvent.FormSaveClicked) },
          enabled = form.canSave && !isSubmitting,
          modifier = Modifier
            .weight(1f)
            .testTag("recovery_form_save"),
        ) {
          Text(text = "Save")
        }
      }
    }
  }
}

@Composable
private fun DateFieldWithSteppers(
  label: String,
  value: String,
  error: String?,
  tagPrefix: String,
  onValueChange: (String) -> Unit,
  onStepDays: (Long) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      label = { Text(text = label) },
      isError = error != null,
      singleLine = true,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("${tagPrefix}_input"),
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = { onStepDays(-1L) },
        modifier = Modifier.testTag("${tagPrefix}_minus_1d"),
      ) {
        Text(text = "-1d")
      }
      OutlinedButton(
        onClick = { onStepDays(1L) },
        modifier = Modifier.testTag("${tagPrefix}_plus_1d"),
      ) {
        Text(text = "+1d")
      }
    }
    error?.let {
      Text(
        text = it,
        modifier = Modifier.testTag("${tagPrefix}_error"),
      )
    }
  }
}
