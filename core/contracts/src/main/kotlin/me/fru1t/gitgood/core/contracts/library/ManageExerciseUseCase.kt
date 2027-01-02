package me.fru1t.gitgood.core.contracts.library

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FixtureTag
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.SpeedDisplayUnit

/** Suggested soft canonical-name alignment surfaced in the Exercise Library (`View 28`). */
@Serializable
data class ConsolidationSuggestion(
  val exerciseId: String,
  val currentName: String,
  val suggestedCanonicalName: String,
  val familyId: String,
  val reason: String,
)

/** User action resolving a [ConsolidationSuggestion] (`View 28`). */
@Serializable
sealed interface ConsolidationAction {
  @Serializable
  data class Ignore(
    val exerciseId: String,
    val suggestedCanonicalName: String,
  ) : ConsolidationAction

  @Serializable
  data class RenameMine(
    val exerciseId: String,
    val newCanonicalName: String,
  ) : ConsolidationAction

  @Serializable
  data class BatchRenameFamily(
    val familyId: String,
    val renamesByExerciseId: Map<String, String>,
  ) : ConsolidationAction
}

/** Pre-flight impact and compatibility check before merging two exercises (`View 28`). */
@Serializable
data class MergePreview(
  val sourceExerciseId: String,
  val sourceName: String,
  val targetExerciseId: String,
  val targetName: String,
  val historicalSetCount: Int,
  val affectedTemplateCount: Int,
  val reactiveCompatible: Boolean,
  val anchorUnitClassCompatible: Boolean,
  val calibrationResetWarning: Boolean,
  val blockingReason: String? = null,
)

/** Form payload for creating or editing an exercise (`View 29`). */
@Serializable
data class ExerciseEditDraft(
  val exerciseId: String? = null,
  val canonicalName: String,
  val synonyms: List<String> = emptyList(),
  val movementVerb: MovementVerb,
  val equipmentType: EquipmentType,
  val defaultLoadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
  val bodyweightFraction: Double = 0.0,
  val fixtures: List<FixtureTag> = emptyList(),
  val isHidden: Boolean = false,
  val setupNotes: String? = null,
  val defaultRestSeconds: Int? = 90,
  val defaultStationPresetId: String? = null,
  val familyId: String,
  val majorSubregionRatios: MajorSubregionRatios,
  val measurementProfile: MeasurementProfile = MeasurementProfile.P01,
  val systemicCostFactor: Double = 1.0,
  val preferredSpeedUnit: SpeedDisplayUnit? = null,
  val defaultImplementCount: Int = 1,
)

/** Persistence outcome of [ManageExerciseUseCase.saveExercise] (`View 29`). */
@Serializable
data class ExerciseSaveReceipt(
  val exerciseId: String,
  val versionId: String,
  val versionNum: Int,
  val createdNewVersion: Boolean,
  val calibrationCarriedOver: Boolean,
  val appliedMidWorkoutFutureOnly: Boolean,
)

/** Combined local catalog duplicate check + optional Gemini pre-fill result (`View 29`). */
@Serializable
data class ExerciseAssistResult(
  val matchingLocalDuplicates: List<ExerciseListItem> = emptyList(),
  val suggestedDraft: ExerciseEditDraft? = null,
  val rationale: String? = null,
)

/** Manages Exercise Library consolidation, merging, deletion, versioning, and AI assist (`Views 28–29`). */
interface ManageExerciseUseCase {
  fun observeConsolidationSuggestions(): Flow<List<ConsolidationSuggestion>>

  suspend fun applyConsolidation(action: ConsolidationAction): AppResult<Unit>

  suspend fun previewMerge(
    sourceExerciseId: String,
    targetExerciseId: String,
  ): MergePreview

  suspend fun mergeExercises(
    sourceExerciseId: String,
    targetExerciseId: String,
  ): AppResult<Unit>

  suspend fun deleteExercise(
    exerciseId: String,
    replacementForTemplatesId: String? = null,
  ): AppResult<Unit>

  suspend fun saveExercise(
    draft: ExerciseEditDraft,
    isMidWorkout: Boolean = false,
  ): AppResult<ExerciseSaveReceipt>

  suspend fun assistExerciseWithGemini(
    seedFields: ExerciseEditDraft,
    freeformDescription: String,
  ): AppResult<ExerciseAssistResult>
}
