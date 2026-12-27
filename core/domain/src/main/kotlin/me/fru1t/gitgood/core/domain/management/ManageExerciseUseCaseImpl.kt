package me.fru1t.gitgood.core.domain.management

import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.CatalogBenchmarkRef
import me.fru1t.gitgood.core.contracts.branches.ExerciseSeedFields
import me.fru1t.gitgood.core.contracts.branches.GeminiGateway
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.RecomputeDerivedCacheUseCase
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.contracts.library.ConsolidationAction
import me.fru1t.gitgood.core.contracts.library.ConsolidationSuggestion
import me.fru1t.gitgood.core.contracts.library.ExerciseAssistResult
import me.fru1t.gitgood.core.contracts.library.ExerciseEditDraft
import me.fru1t.gitgood.core.contracts.library.ExerciseSaveReceipt
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ManageExerciseUseCase
import me.fru1t.gitgood.core.contracts.library.MergePreview
import me.fru1t.gitgood.core.contracts.workout.DraftStore

/**
 * Manages Exercise Library consolidation, merging, deletion guardrails, immutable versioning,
 * mid-workout edits, and offline-resilient Gemini AI creation assist (`Views 28–29`, `ADR-011`).
 */
class ManageExerciseUseCaseImpl @Inject constructor(
  private val exerciseStore: ExerciseStore,
  private val commitStore: CommitStore,
  private val draftStore: DraftStore,
  private val branchTemplateStore: BranchTemplateStore,
  private val calibrationStore: CalibrationStore,
  private val geminiGateway: GeminiGateway,
  private val recomputeDerivedCacheUseCase: RecomputeDerivedCacheUseCase,
  private val transactionRunner: TransactionRunner,
  private val clockProvider: ClockProvider,
) : ManageExerciseUseCase {

  override fun observeConsolidationSuggestions(): Flow<List<ConsolidationSuggestion>> = combine(
    exerciseStore.observeCatalog(CatalogFilter(showHidden = true)),
    exerciseStore.observeFamilies(),
    exerciseStore.observeConsolidationDismissals(),
  ) { catalog, families, dismissedIds ->
    ManageExerciseHelpers.buildConsolidationSuggestions(catalog, families, dismissedIds)
  }

  override suspend fun applyConsolidation(action: ConsolidationAction): AppResult<Unit> =
    when (action) {
      is ConsolidationAction.Ignore -> {
        exerciseStore.dismissConsolidation(action.exerciseId, action.suggestedCanonicalName)
        AppResult.Ok(Unit)
      }
      is ConsolidationAction.RenameMine -> {
        val trimmed = action.newCanonicalName.trim()
        if (trimmed.isEmpty()) {
          AppResult.Err(AppError.ValidationError("newCanonicalName", "Canonical name cannot be blank."))
        } else {
          transactionRunner.inTransaction {
            val detail = exerciseStore.getExerciseWithVersions(action.exerciseId)
              ?: return@inTransaction AppResult.Err(AppError.NotFound("Exercise", action.exerciseId))
            exerciseStore.upsertExerciseAndVersion(
              exercise = detail.exercise.copy(canonicalName = trimmed, isUserEdited = true),
              version = detail.activeVersion,
            )
            AppResult.Ok(Unit)
          }
        }
      }
      is ConsolidationAction.BatchRenameFamily -> {
        if (action.renamesByExerciseId.values.any { it.isBlank() }) {
          AppResult.Err(AppError.ValidationError("renamesByExerciseId", "Canonical names cannot be blank."))
        } else {
          transactionRunner.inTransaction {
            for ((exId, newName) in action.renamesByExerciseId) {
              val detail = exerciseStore.getExerciseWithVersions(exId)
                ?: return@inTransaction AppResult.Err(AppError.NotFound("Exercise", exId))
              exerciseStore.upsertExerciseAndVersion(
                exercise = detail.exercise.copy(canonicalName = newName.trim(), isUserEdited = true),
                version = detail.activeVersion,
              )
            }
            AppResult.Ok(Unit)
          }
        }
      }
    }

  override suspend fun previewMerge(
    sourceExerciseId: String,
    targetExerciseId: String,
  ): MergePreview = ManageExerciseDeleteAndPreviewHelper.buildMergePreview(
    sourceExerciseId = sourceExerciseId,
    targetExerciseId = targetExerciseId,
    exerciseStore = exerciseStore,
    commitStore = commitStore,
    allTemplates = loadAllTemplates(),
  )

  override suspend fun mergeExercises(
    sourceExerciseId: String,
    targetExerciseId: String,
  ): AppResult<Unit> = transactionRunner.inTransaction {
    ManageExerciseMutationSupport.executeMerge(
      sourceExerciseId = sourceExerciseId,
      targetExerciseId = targetExerciseId,
      exerciseStore = exerciseStore,
      commitStore = commitStore,
      draftStore = draftStore,
      branchTemplateStore = branchTemplateStore,
      calibrationStore = calibrationStore,
      recomputeDerivedCacheUseCase = recomputeDerivedCacheUseCase,
      allTemplates = loadAllTemplates(),
      nowUtc = clockProvider.nowUtcMillis(),
      today = clockProvider.currentLocalDate(),
    )
  }

  override suspend fun deleteExercise(
    exerciseId: String,
    replacementForTemplatesId: String?,
  ): AppResult<Unit> = transactionRunner.inTransaction {
    ManageExerciseDeleteAndPreviewHelper.executeDelete(
      exerciseId = exerciseId,
      replacementForTemplatesId = replacementForTemplatesId,
      exerciseStore = exerciseStore,
      commitStore = commitStore,
      branchTemplateStore = branchTemplateStore,
      allTemplates = loadAllTemplates(),
    )
  }

  override suspend fun saveExercise(
    draft: ExerciseEditDraft,
    isMidWorkout: Boolean,
  ): AppResult<ExerciseSaveReceipt> {
    val families = exerciseStore.observeFamilies().first()
    val family = families.firstOrNull { it.id == draft.familyId }
    val validationError = ManageExerciseHelpers.validateEditDraft(draft, family)
    if (validationError != null) return AppResult.Err(validationError)

    return transactionRunner.inTransaction {
      ManageExerciseMutationSupport.executeSave(
        draft = draft,
        isMidWorkout = isMidWorkout,
        exerciseStore = exerciseStore,
        commitStore = commitStore,
        draftStore = draftStore,
        calibrationStore = calibrationStore,
        nowUtc = clockProvider.nowUtcMillis(),
      )
    }
  }

  override suspend fun assistExerciseWithGemini(
    seedFields: ExerciseEditDraft,
    freeformDescription: String,
  ): AppResult<ExerciseAssistResult> {
    val allExercises = exerciseStore.getAllExercises()
    val storeDuplicates = exerciseStore.findLocalDuplicates(
      name = seedFields.canonicalName,
      muscleIds = seedFields.majorSubregionRatios.majorWeights.keys,
    )
    val localMatches = ManageExerciseHelpers.findLocalCaseInsensitiveMatches(
      seedFields = seedFields,
      freeformDescription = freeformDescription,
      allExercises = allExercises,
      storeDuplicates = storeDuplicates,
    )

    val benchmarks = allExercises.take(15).map { entry ->
      CatalogBenchmarkRef(
        exerciseId = entry.exercise.uuid,
        canonicalName = entry.exercise.canonicalName,
        movementVerb = entry.exercise.movementVerb,
        equipmentType = entry.exercise.equipmentType,
        majorSubregionRatios = entry.activeVersion.majorSubregionRatios,
        measurementProfile = entry.activeVersion.measurementProfile,
        systemicCostFactor = entry.activeVersion.systemicCostFactor,
      )
    }
    val geminiResult = geminiGateway.assistExerciseCreation(
      seedFields = ExerciseSeedFields(
        name = seedFields.canonicalName.takeIf { it.isNotBlank() },
        movementVerb = seedFields.movementVerb,
        equipmentType = seedFields.equipmentType,
        primaryMuscle = seedFields.majorSubregionRatios.primaryMuscles().firstOrNull(),
      ),
      freeformDescription = freeformDescription,
      benchmarks = benchmarks,
    )

    return when (geminiResult) {
      is AppResult.Ok -> {
        val families = exerciseStore.observeFamilies().first()
        val mapped = ManageExerciseHelpers.dtoToEditDraft(geminiResult.value, seedFields, families)
        AppResult.Ok(
          ExerciseAssistResult(
            matchingLocalDuplicates = localMatches,
            suggestedDraft = mapped,
            rationale = geminiResult.value.rationale,
          ),
        )
      }
      is AppResult.Err -> {
        if (localMatches.isNotEmpty()) {
          AppResult.Ok(
            ExerciseAssistResult(
              matchingLocalDuplicates = localMatches,
              suggestedDraft = null,
              rationale = "Local catalog duplicate(s) found; Gemini unavailable (${geminiResult.error}).",
            ),
          )
        } else {
          geminiResult
        }
      }
    }
  }

  private suspend fun loadAllTemplates(): List<WorkoutTemplateWithItems> {
    val branchTemplates = branchTemplateStore.observeBranches().first().flatMap { it.templates }
    val standalone = branchTemplateStore.observeStandaloneTemplates().first()
    return (branchTemplates + standalone).distinctBy { it.template.id }
  }
}
