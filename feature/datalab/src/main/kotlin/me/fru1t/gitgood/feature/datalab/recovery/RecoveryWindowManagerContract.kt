package me.fru1t.gitgood.feature.datalab.recovery

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.ui.UiLoadState

@Immutable
data class RecoveryExerciseOptionUi(
  val exerciseId: String,
  val name: String,
)

@Immutable
data class LayoffReentryCardUi(
  val isActive: Boolean,
  val qualifyingIdleDays: Int,
  val reentryRampDaysRemaining: Int,
  val startDateLabel: String?,
  val summary: String,
)

@Immutable
data class RecoveryWindowItemUi(
  val id: String,
  val type: RecoveryWindowType,
  val typeLabel: String,
  val dateRangeLabel: String,
  val scopeSummary: String,
  val ruleSummary: String,
  val note: String?,
  val isActive: Boolean,
  val hasPendingCheckin: Boolean,
  val isFocusedCheckin: Boolean,
)

@Immutable
data class RecoveryWindowFormUi(
  val editingId: String? = null,
  val type: RecoveryWindowType = RecoveryWindowType.DELOAD,
  val startDateText: String = "",
  val endDateText: String = "",
  val selectedMuscleIds: Set<MajorMuscleGroup> = emptySet(),
  val selectedExerciseIds: Set<String> = emptySet(),
  val checkin14dEnabled: Boolean = true,
  val note: String = "",
  val startDateError: String? = null,
  val endDateError: String? = null,
  val targetError: String? = null,
  val vacationClampedToMinDate: LocalDate? = null,
  val layoffWarningDays: Int? = null,
  val canSave: Boolean = true,
)

@Immutable
data class RecoveryManagerContentUi(
  val layoffReentry: LayoffReentryCardUi,
  val focusedCheckinWindow: RecoveryWindowItemUi? = null,
  val pendingCheckinWindows: List<RecoveryWindowItemUi> = emptyList(),
  val activeWindows: List<RecoveryWindowItemUi> = emptyList(),
  val pastWindows: List<RecoveryWindowItemUi> = emptyList(),
  val editorForm: RecoveryWindowFormUi? = null,
  val availableExercises: List<RecoveryExerciseOptionUi> = emptyList(),
  val minVacationStartDate: LocalDate,
)

@Immutable
data class RecoveryWindowManagerUiState(
  val loadState: UiLoadState<RecoveryManagerContentUi> = UiLoadState.Loading,
  val emptyContent: RecoveryManagerContentUi? = null,
  val actionErrorMessage: String? = null,
  val isSubmitting: Boolean = false,
  val pendingDeleteWindowId: String? = null,
)

sealed interface RecoveryWindowManagerUiEvent {
  data object RetryObserve : RecoveryWindowManagerUiEvent
  data object BackClicked : RecoveryWindowManagerUiEvent
  data object DismissActionError : RecoveryWindowManagerUiEvent

  data class OpenCreateForm(val type: RecoveryWindowType) : RecoveryWindowManagerUiEvent
  data class OpenEditForm(val windowId: String) : RecoveryWindowManagerUiEvent
  data object CloseForm : RecoveryWindowManagerUiEvent

  data class FormStartDateChanged(val text: String) : RecoveryWindowManagerUiEvent
  data class FormEndDateChanged(val text: String) : RecoveryWindowManagerUiEvent
  data class FormStepStartDate(val deltaDays: Long) : RecoveryWindowManagerUiEvent
  data class FormStepEndDate(val deltaDays: Long) : RecoveryWindowManagerUiEvent
  data class FormToggleMuscle(val muscleId: MajorMuscleGroup) : RecoveryWindowManagerUiEvent
  data class FormToggleExercise(val exerciseId: String) : RecoveryWindowManagerUiEvent
  data class FormToggleCheckin14d(val enabled: Boolean) : RecoveryWindowManagerUiEvent
  data class FormNoteChanged(val note: String) : RecoveryWindowManagerUiEvent
  data object FormClampVacationStartToEarliest : RecoveryWindowManagerUiEvent
  data object FormSaveClicked : RecoveryWindowManagerUiEvent

  data class EndWindowNowClicked(val windowId: String) : RecoveryWindowManagerUiEvent
  data class RequestDeleteWindow(val windowId: String) : RecoveryWindowManagerUiEvent
  data object ConfirmDeleteWindow : RecoveryWindowManagerUiEvent
  data object CancelDeleteWindow : RecoveryWindowManagerUiEvent

  data class SnoozeInjuryCheckin14d(val windowId: String) : RecoveryWindowManagerUiEvent
  data class ResolveInjuryCheckin(val windowId: String) : RecoveryWindowManagerUiEvent
}

sealed interface RecoveryWindowManagerUiEffect {
  data object NavigateBack : RecoveryWindowManagerUiEffect
}
