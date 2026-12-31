package me.fru1t.gitgood.feature.today.bodyweight

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.ObsidianLineChartData

@Immutable
data class QuickBodyweightUiState(
  val loadState: UiLoadState<QuickBodyweightContent> = UiLoadState.Loading,
)

@Immutable
data class QuickBodyweightContent(
  val isEditMode: Boolean,
  val editRecordId: String? = null,
  val callerContext: BodyweightCallerContext,
  val weightInput: String,
  val selectedUnit: WeightUnit,
  val selectedDate: LocalDate,
  val dateInputText: String,
  val today: LocalDate,
  val dateSubtitle: String = "Today",
  val canStepDateForward: Boolean = false,
  val bwEffLabel: String?,
  val bwEffSourceLabel: String?,
  val bwEffExplanation: String = "Used for bodyweight exercises like pull-ups & dips",
  val trendChartData: ObsidianLineChartData? = null,
  val trendPointCount: Int = 0,
  val hasSmoothedTrendLine: Boolean = false,
  val hasPriorBodyweight: Boolean,
  val todayCheckinXpAvailable: Boolean,
  val callerContextNote: String,
  val weightError: String? = null,
  val dateError: String? = null,
  val saveError: String? = null,
  val isSaving: Boolean = false,
)

sealed interface QuickBodyweightUiEvent {
  data object RetryLoad : QuickBodyweightUiEvent
  data class WeightInputChanged(val input: String) : QuickBodyweightUiEvent
  data class StepWeight(val delta: Double) : QuickBodyweightUiEvent
  data class UnitChanged(val unit: WeightUnit) : QuickBodyweightUiEvent
  data class DateInputChanged(val isoDateText: String) : QuickBodyweightUiEvent
  data class DateSelected(val date: LocalDate) : QuickBodyweightUiEvent
  data object StepDateBack : QuickBodyweightUiEvent
  data object StepDateForward : QuickBodyweightUiEvent
  data object SaveClicked : QuickBodyweightUiEvent
  data object DismissClicked : QuickBodyweightUiEvent
}

sealed interface QuickBodyweightUiEffect {
  data class ShowCheckinXpToast(val xpAwarded: Int) : QuickBodyweightUiEffect
  data class SaveCompleted(
    val resultKey: String = NavResultKeys.RESULT_BODYWEIGHT_SAVED,
    val recordId: String,
    val awardedCheckinXp: Int = 0,
  ) : QuickBodyweightUiEffect

  data class Dismissed(val callerContext: BodyweightCallerContext) : QuickBodyweightUiEffect
}
