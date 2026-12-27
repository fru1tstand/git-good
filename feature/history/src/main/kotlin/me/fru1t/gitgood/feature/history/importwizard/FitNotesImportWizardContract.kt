package me.fru1t.gitgood.feature.history.importwizard

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.contracts.history.ImportDisambiguationKind
import me.fru1t.gitgood.core.contracts.history.ImportPreview
import me.fru1t.gitgood.core.contracts.history.ImportProgress
import me.fru1t.gitgood.core.contracts.history.ImportSummaryCard
import me.fru1t.gitgood.core.contracts.history.MatchConfidence
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.ui.UiLoadState

/** Active step inside the 4-step FitNotes Import Wizard (`View 24`). */
enum class WizardStep(val stepNumber: Int, val title: String) {
  STEP_1_SOURCE(1, "Source & Diagnostics"),
  STEP_2_MAPPING(2, "Exercise Mapping"),
  STEP_3_REVIEW(3, "Dedup & Warmup Review"),
  STEP_4_EXECUTION(4, "Import Execution"),
}

/** Target document slot for Android SAF `OpenDocument` picker launches. */
enum class FilePickerTarget {
  SQLITE_BACKUP,
  WORKOUT_CSV,
  BODY_TRACKER_CSV,
}

/** User resolution state for an imported FitNotes exercise name in Step 2. */
@Immutable
sealed interface MappingResolution {
  data object Unmapped : MappingResolution

  data class Mapped(
    val exerciseId: String,
    val canonicalName: String,
  ) : MappingResolution

  data object Skipped : MappingResolution
}

/** Step 2 row model for a distinct imported FitNotes exercise. */
@Immutable
data class ExerciseMappingRowUi(
  val importedName: String,
  val importedCategory: String? = null,
  val autoMatchedExerciseId: String? = null,
  val autoMatchedCanonicalName: String? = null,
  val confidence: MatchConfidence,
  val consolidationSuggestedName: String? = null,
  val consolidationDismissed: Boolean = false,
  val consolidationAccepted: Boolean = false,
  val importedSetupNotes: String? = null,
  val importedDefaultRestSeconds: Int? = null,
  val importedWeightIncrement: Double? = null,
  val disambiguationKind: ImportDisambiguationKind? = null,
  val suggestedInvertWeightSign: Boolean = false,
  val invertWeightSign: Boolean = false,
  val occurrenceCount: Int = 0,
  val resolution: MappingResolution = MappingResolution.Unmapped,
)

/** Step 3 row model for an inferred `< 65%` top-set `[W]` warmup candidate. */
@Immutable
data class WarmupCandidateUi(
  val rowKey: String,
  val localDate: LocalDate,
  val importedExerciseName: String,
  val rawWeight: Double,
  val weightUnit: WeightUnit,
  val reps: Int,
  val sessionTopWeight: Double,
  val isWarmup: Boolean,
)

/** Computed net-new vs duplicate counts for Step 3 review. */
@Immutable
data class Step3DedupSummary(
  val netNewCommitsCount: Int = 0,
  val duplicateCommitsCount: Int = 0,
  val netNewSetsCount: Int = 0,
  val duplicateSetsCount: Int = 0,
  val netNewBodyweightCount: Int = 0,
  val skippedExercisesCount: Int = 0,
) {
  val totalNetNewItems: Int get() = netNewSetsCount + netNewBodyweightCount
  val isAllDuplicates: Boolean get() = totalNetNewItems == 0
}

/** Success payload rendered across the 4 steps of [FitNotesImportWizardScreen]. */
@Immutable
data class FitNotesImportWizardContent(
  val step: WizardStep = WizardStep.STEP_1_SOURCE,
  val selectedFormat: FitNotesSourceFormat = FitNotesSourceFormat.FITNOTES_SQLITE,
  val sqliteUri: String? = null,
  val workoutCsvUri: String? = null,
  val bodyTrackerCsvUri: String? = null,
  val isInspecting: Boolean = false,
  val inspectError: String? = null,
  val preview: ImportPreview? = null,
  val mappingRows: List<ExerciseMappingRowUi> = emptyList(),
  val warmupRows: List<WarmupCandidateUi> = emptyList(),
  val dedupSummary: Step3DedupSummary = Step3DedupSummary(),
  val dedupDetailsExpanded: Boolean = true,
  val cancelledRollbackMessage: String? = null,
  val isImporting: Boolean = false,
  val importProgress: ImportProgress? = null,
  val importError: String? = null,
  val summaryCard: ImportSummaryCard? = null,
  val unitSystem: UnitSystem = UnitSystem.IMPERIAL,
) {
  val hasSelectedSourceFile: Boolean
    get() = when (selectedFormat) {
      FitNotesSourceFormat.FITNOTES_SQLITE -> !sqliteUri.isNullOrBlank()
      FitNotesSourceFormat.FITNOTES_CSV -> !workoutCsvUri.isNullOrBlank() || !bodyTrackerCsvUri.isNullOrBlank()
    }

  val hasImportablePreviewRows: Boolean
    get() = preview != null && (preview.totalSets > 0 || preview.totalBodyweightRows > 0)

  val canAdvanceStep1: Boolean
    get() = !isInspecting && inspectError == null && hasImportablePreviewRows

  val unmappedCount: Int
    get() = mappingRows.count { it.resolution is MappingResolution.Unmapped }

  val pendingConsolidationCount: Int
    get() = mappingRows.count {
      it.consolidationSuggestedName != null && !it.consolidationDismissed && !it.consolidationAccepted
    }

  val canAdvanceStep2: Boolean
    get() = unmappedCount == 0

  val activeWarmupRows: List<WarmupCandidateUi>
    get() {
      val skippedNames = mappingRows
        .filter { it.resolution is MappingResolution.Skipped }
        .mapTo(HashSet()) { it.importedName }
      return warmupRows.filterNot { it.importedExerciseName in skippedNames }
    }

  val allWarmupsEnabled: Boolean
    get() = activeWarmupRows.isNotEmpty() && activeWarmupRows.all { it.isWarmup }

  val canStartImport: Boolean
    get() = preview != null && !dedupSummary.isAllDuplicates && !isImporting
}

/** Top-level UI state for [FitNotesImportWizardScreen] (`View 24`). */
@Immutable
data class FitNotesImportWizardUiState(
  val loadState: UiLoadState<FitNotesImportWizardContent>,
)

/** User intents handled by [FitNotesImportWizardViewModel]. */
sealed interface FitNotesImportWizardUiEvent {
  data class SelectFormat(val format: FitNotesSourceFormat) : FitNotesImportWizardUiEvent
  data class PickFileClicked(val target: FilePickerTarget) : FitNotesImportWizardUiEvent
  data class OnFileUriSelected(val target: FilePickerTarget, val uri: String) : FitNotesImportWizardUiEvent
  data class ClearSelectedFile(val target: FilePickerTarget) : FitNotesImportWizardUiEvent
  data object ReInspectClicked : FitNotesImportWizardUiEvent
  data object DismissInspectError : FitNotesImportWizardUiEvent

  data object NextStepClicked : FitNotesImportWizardUiEvent
  data object PreviousStepClicked : FitNotesImportWizardUiEvent
  data object CloseWizardClicked : FitNotesImportWizardUiEvent

  data class MapToExistingClicked(val importedName: String) : FitNotesImportWizardUiEvent
  data class CreateNewExerciseClicked(val importedName: String) : FitNotesImportWizardUiEvent
  data class OnExerciseSelected(val exerciseId: String) : FitNotesImportWizardUiEvent
  data class OnExerciseCreated(val exerciseId: String) : FitNotesImportWizardUiEvent
  data class ToggleSkipExercise(val importedName: String) : FitNotesImportWizardUiEvent
  data class ToggleInvertWeightSign(val importedName: String) : FitNotesImportWizardUiEvent
  data class ResetToAutoMatch(val importedName: String) : FitNotesImportWizardUiEvent
  data class AcceptConsolidation(val importedName: String) : FitNotesImportWizardUiEvent
  data class DismissConsolidation(val importedName: String) : FitNotesImportWizardUiEvent
  data object AcceptAllConsolidations : FitNotesImportWizardUiEvent

  data object ToggleDedupDetails : FitNotesImportWizardUiEvent
  data class SetAllWarmups(val enabled: Boolean) : FitNotesImportWizardUiEvent
  data class SetExerciseWarmups(val importedExerciseName: String, val enabled: Boolean) : FitNotesImportWizardUiEvent
  data class ToggleWarmupRow(val rowKey: String) : FitNotesImportWizardUiEvent

  data object StartImportClicked : FitNotesImportWizardUiEvent
  data object CancelActiveImportClicked : FitNotesImportWizardUiEvent
  data object RetryImportClicked : FitNotesImportWizardUiEvent
  data object BackToReviewClicked : FitNotesImportWizardUiEvent
  data object DoneClicked : FitNotesImportWizardUiEvent
}

/** One-shot side effects emitted by [FitNotesImportWizardViewModel]. */
sealed interface FitNotesImportWizardUiEffect {
  data class LaunchFilePicker(val target: FilePickerTarget) : FitNotesImportWizardUiEffect
  data class Navigate(val route: NavRoute) : FitNotesImportWizardUiEffect
  data object NavigateBack : FitNotesImportWizardUiEffect
}
