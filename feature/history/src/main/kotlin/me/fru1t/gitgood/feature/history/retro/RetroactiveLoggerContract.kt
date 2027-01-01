package me.fru1t.gitgood.feature.history.retro

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.ui.UiLoadState

/** Editable set row inside the Retroactive Workout Logger (`View 23`). */
@Immutable
data class RetroSetUi(
  val localKey: String,
  val rawAnchorText: String,
  val rawReactiveText: String,
  val isUnilateralSplit: Boolean = false,
  val leftText: String = "",
  val rightText: String = "",
  val stationSnapshot: StationSnapshot,
  val attributes: SetAttributes = SetAttributes(),
)

/** Editable exercise block inside the Retroactive Workout Logger (`View 23`). */
@Immutable
data class RetroExerciseUi(
  val localKey: String,
  val exerciseId: String,
  val canonicalName: String,
  val isBodyweightRelative: Boolean = false,
  val defaultLoadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
  val anchorDimension: AnchorDimension = AnchorDimension.WEIGHT,
  val reactiveDimension: ReactiveDimension = ReactiveDimension.REPS,
  val equipmentType: EquipmentType? = null,
  val preferredSpeedUnit: SpeedDisplayUnit? = null,
  val restSecondsUsed: Int = 120,
  val rirFeedback: RirFeedback? = null,
  val sets: List<RetroSetUi>,
)

/** Template option surfaced in the optional Template loader dialog. */
@Immutable
data class RetroTemplateOptionUi(
  val templateId: String,
  val templateName: String,
  val branchId: String? = null,
  val branchName: String? = null,
  val itemCount: Int = 0,
)

/** Set attribute flags toggleable in View 23. */
enum class RetroSetAttribute {
  WARMUP,
  DROP_SET,
  FAILURE,
  FINISHER,
  REST_PAUSE,
}

/** Success payload rendered by [RetroactiveLoggerScreen] (`View 23`). */
@Immutable
data class RetroactiveLoggerContent(
  val selectedDate: LocalDate?,
  val dateInputText: String,
  val todayLocalDate: LocalDate,
  val dateValidationError: String? = null,
  val targetSeasonId: SeasonId? = null,
  val isClosedSeason: Boolean = false,
  val durationMinutesText: String = "",
  val effortSlider: Int = EffortLevelSpec.DEFAULT,
  val overallSentiment: WorkoutSentiment? = null,
  val note: String = "",
  val workoutTemplateId: String? = null,
  val branchId: String? = null,
  val selectedTemplateName: String? = null,
  val exercises: List<RetroExerciseUi> = emptyList(),
  val availableTemplates: List<RetroTemplateOptionUi> = emptyList(),
  val showTemplatePicker: Boolean = false,
  val showDiscardDialog: Boolean = false,
  val isSaving: Boolean = false,
  val saveError: String? = null,
  val unitSystem: UnitSystem = UnitSystem.IMPERIAL,
) {
  val totalSetCount: Int get() = exercises.sumOf { it.sets.size }
  val isFutureDate: Boolean get() = selectedDate != null && selectedDate.isAfter(todayLocalDate)
  val hasUnsavedChanges: Boolean
    get() = exercises.isNotEmpty() || note.isNotBlank() || durationMinutesText.isNotBlank()
  val canSave: Boolean
    get() = selectedDate != null &&
      !isFutureDate &&
      dateValidationError == null &&
      totalSetCount >= 1 &&
      !isSaving
}

/** Top-level UI state for [RetroactiveLoggerScreen] (`View 23`). */
@Immutable
data class RetroactiveLoggerUiState(
  val loadState: UiLoadState<RetroactiveLoggerContent>,
)

/** User intents handled by [RetroactiveLoggerViewModel]. */
sealed interface RetroactiveLoggerUiEvent {
  data class DateTextChanged(val text: String) : RetroactiveLoggerUiEvent
  data class StepDateDays(val deltaDays: Long) : RetroactiveLoggerUiEvent
  data object SelectYesterday : RetroactiveLoggerUiEvent
  data object SelectToday : RetroactiveLoggerUiEvent
  data class DurationMinutesChanged(val text: String) : RetroactiveLoggerUiEvent
  data class EffortSliderChanged(val value: Int) : RetroactiveLoggerUiEvent
  data class SentimentSelected(val sentiment: WorkoutSentiment?) : RetroactiveLoggerUiEvent
  data class NoteChanged(val note: String) : RetroactiveLoggerUiEvent

  data object OpenTemplatePicker : RetroactiveLoggerUiEvent
  data object DismissTemplatePicker : RetroactiveLoggerUiEvent
  data class TemplateSelected(val templateId: String, val branchId: String?) : RetroactiveLoggerUiEvent

  data object AddExerciseClicked : RetroactiveLoggerUiEvent
  data class OnExerciseSelected(val exerciseId: String) : RetroactiveLoggerUiEvent
  data class RemoveExercise(val exerciseKey: String) : RetroactiveLoggerUiEvent
  data class MoveExercise(val exerciseKey: String, val delta: Int) : RetroactiveLoggerUiEvent
  data class ExerciseRirSelected(val exerciseKey: String, val rir: RirFeedback?) : RetroactiveLoggerUiEvent

  data class AddSet(val exerciseKey: String) : RetroactiveLoggerUiEvent
  data class DeleteSet(val exerciseKey: String, val setKey: String) : RetroactiveLoggerUiEvent
  data class DuplicateSet(val exerciseKey: String, val setKey: String) : RetroactiveLoggerUiEvent
  data class SetAnchorChanged(
    val exerciseKey: String,
    val setKey: String,
    val value: String,
  ) : RetroactiveLoggerUiEvent
  data class SetReactiveChanged(
    val exerciseKey: String,
    val setKey: String,
    val value: String,
  ) : RetroactiveLoggerUiEvent
  data class SetUnilateralSplitToggled(
    val exerciseKey: String,
    val setKey: String,
  ) : RetroactiveLoggerUiEvent
  data class SetLeftChanged(
    val exerciseKey: String,
    val setKey: String,
    val value: String,
  ) : RetroactiveLoggerUiEvent
  data class SetRightChanged(
    val exerciseKey: String,
    val setKey: String,
    val value: String,
  ) : RetroactiveLoggerUiEvent
  data class SetAttributeToggled(
    val exerciseKey: String,
    val setKey: String,
    val attribute: RetroSetAttribute,
  ) : RetroactiveLoggerUiEvent

  data object SaveClicked : RetroactiveLoggerUiEvent
  data object CancelClicked : RetroactiveLoggerUiEvent
  data object ConfirmDiscard : RetroactiveLoggerUiEvent
  data object DismissDiscardDialog : RetroactiveLoggerUiEvent
  data object DismissError : RetroactiveLoggerUiEvent
}

/** One-shot navigation effects emitted by [RetroactiveLoggerViewModel]. */
sealed interface RetroactiveLoggerUiEffect {
  data class Navigate(val route: NavRoute) : RetroactiveLoggerUiEffect
  data object NavigateBack : RetroactiveLoggerUiEffect
}
