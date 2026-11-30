package me.fru1t.gitgood.core.testing.usecase

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.library.ConsolidationAction
import me.fru1t.gitgood.core.contracts.library.ConsolidationSuggestion
import me.fru1t.gitgood.core.contracts.library.ExerciseAssistResult
import me.fru1t.gitgood.core.contracts.library.ExerciseEditDraft
import me.fru1t.gitgood.core.contracts.library.ExerciseSaveReceipt
import me.fru1t.gitgood.core.contracts.library.ManageExerciseUseCase
import me.fru1t.gitgood.core.contracts.library.MergePreview

@Singleton
class FakeManageExerciseUseCase : ManageExerciseUseCase {
  @Inject
  constructor()

  val suggestionsFlow = MutableStateFlow<List<ConsolidationSuggestion>>(emptyList())
  var nextUnitResult: AppResult<Unit> = AppResult.Ok(Unit)
  var nextMergePreview: MergePreview? = null
  var nextSaveResult: AppResult<ExerciseSaveReceipt>? = null
  var nextAssistResult: AppResult<ExerciseAssistResult>? = null

  val recordedConsolidations = mutableListOf<ConsolidationAction>()
  val recordedMerges = mutableListOf<Pair<String, String>>()
  val recordedDeletes = mutableListOf<Pair<String, String?>>()
  val recordedSaves = mutableListOf<Pair<ExerciseEditDraft, Boolean>>()
  val recordedAssists = mutableListOf<Pair<ExerciseEditDraft, String>>()

  override fun observeConsolidationSuggestions(): Flow<List<ConsolidationSuggestion>> =
    suggestionsFlow.asStateFlow()

  override suspend fun applyConsolidation(action: ConsolidationAction): AppResult<Unit> {
    recordedConsolidations.add(action)
    return nextUnitResult
  }

  override suspend fun previewMerge(
    sourceExerciseId: String,
    targetExerciseId: String,
  ): MergePreview = nextMergePreview ?: MergePreview(
    sourceExerciseId = sourceExerciseId,
    sourceName = "Synthetic Source",
    targetExerciseId = targetExerciseId,
    targetName = "Synthetic Target",
    historicalSetCount = 0,
    affectedTemplateCount = 0,
    reactiveCompatible = true,
    anchorUnitClassCompatible = true,
    calibrationResetWarning = false,
  )

  override suspend fun mergeExercises(
    sourceExerciseId: String,
    targetExerciseId: String,
  ): AppResult<Unit> {
    recordedMerges.add(sourceExerciseId to targetExerciseId)
    return nextUnitResult
  }

  override suspend fun deleteExercise(
    exerciseId: String,
    replacementForTemplatesId: String?,
  ): AppResult<Unit> {
    recordedDeletes.add(exerciseId to replacementForTemplatesId)
    return nextUnitResult
  }

  override suspend fun saveExercise(
    draft: ExerciseEditDraft,
    isMidWorkout: Boolean,
  ): AppResult<ExerciseSaveReceipt> {
    recordedSaves.add(draft to isMidWorkout)
    return nextSaveResult ?: AppResult.Ok(
      ExerciseSaveReceipt(
        exerciseId = draft.exerciseId ?: "ex_new_${recordedSaves.size}",
        versionId = "ver_1",
        versionNum = 1,
        createdNewVersion = false,
        calibrationCarriedOver = true,
        appliedMidWorkoutFutureOnly = isMidWorkout,
      ),
    )
  }

  override suspend fun assistExerciseWithGemini(
    seedFields: ExerciseEditDraft,
    freeformDescription: String,
  ): AppResult<ExerciseAssistResult> {
    recordedAssists.add(seedFields to freeformDescription)
    return nextAssistResult ?: AppResult.Ok(
      ExerciseAssistResult(
        suggestedDraft = seedFields,
        rationale = "Synthetic AI assist response.",
      ),
    )
  }
}
