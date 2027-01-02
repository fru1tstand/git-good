package me.fru1t.gitgood.feature.library.editor

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.library.ExerciseEditDraft
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ManageExerciseUseCase
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.ui.UiLoadState

/** Handles local duplicate scanning, Gemini AI assist, family creation, and exercise persistence for View 29. */
internal class ExerciseEditorActionsHandler(
  private val exerciseStore: ExerciseStore,
  private val manageExerciseUseCase: ManageExerciseUseCase,
  private val dispatchers: DispatcherProvider,
  private val scope: CoroutineScope,
  private val uiState: MutableStateFlow<ExerciseEditorUiState>,
  private val versionsProvider: () -> List<ExerciseVersion>,
  private val emitEffect: (ExerciseEditorUiEffect) -> Unit,
) {
  private var duplicateScanJob: Job? = null
  private var geminiJob: Job? = null

  fun currentContent(): ExerciseEditorContent? =
    (uiState.value.loadState as? UiLoadState.Success)?.data

  fun updateContent(transform: (ExerciseEditorContent) -> ExerciseEditorContent) {
    uiState.update { state ->
      val current = (state.loadState as? UiLoadState.Success)?.data ?: return@update state
      val next = transform(current)
      val impact = ExerciseEditorValidation.computeVersionImpact(next, versionsProvider())
      state.copy(loadState = UiLoadState.Success(next.copy(versionImpact = impact)))
    }
  }

  fun scheduleLocalDuplicateScan(canonicalName: String, freeformDescription: String, excludingId: String?) {
    duplicateScanJob?.cancel()
    duplicateScanJob = scope.launch(dispatchers.io) {
      val all = exerciseStore.getAllExercises()
      val matches = ExerciseEditorSupport.findCaseInsensitiveLocalDuplicates(
        canonicalName = canonicalName,
        freeformDescription = freeformDescription,
        excludingExerciseId = excludingId,
        allExercises = all,
      )
      updateContent { it.copy(localDuplicates = matches) }
    }
  }

  fun assistWithGemini() {
    val current = currentContent() ?: return
    if (current.isGeminiLoading) return
    val seedDraft = buildBestEffortSeedDraft(current)
    geminiJob?.cancel()
    updateContent { it.copy(isGeminiLoading = true, geminiError = null, geminiRationale = null) }
    geminiJob = scope.launch(dispatchers.io) {
      val all = exerciseStore.getAllExercises()
      val localMatches = ExerciseEditorSupport.findCaseInsensitiveLocalDuplicates(
        canonicalName = current.canonicalName,
        freeformDescription = current.freeformDescription,
        excludingExerciseId = current.exerciseId,
        allExercises = all,
      )
      when (val res = manageExerciseUseCase.assistExerciseWithGemini(seedDraft, current.freeformDescription)) {
        is AppResult.Ok -> {
          val mergedDuplicates = (localMatches + res.value.matchingLocalDuplicates)
            .distinctBy { it.exercise.uuid }
          val suggested = res.value.suggestedDraft
          updateContent { state ->
            val applied = if (suggested != null) applySuggestedDraft(state, suggested) else state
            applied.copy(
              isGeminiLoading = false,
              localDuplicates = mergedDuplicates,
              geminiRationale = res.value.rationale,
              geminiError = null,
            )
          }
        }
        is AppResult.Err -> {
          updateContent { state ->
            state.copy(
              isGeminiLoading = false,
              localDuplicates = localMatches,
              geminiError = ExerciseEditorSupport.formatGeminiError(res.error),
            )
          }
        }
      }
    }
  }

  fun cancelGemini() {
    geminiJob?.cancel()
    geminiJob = null
    updateContent { it.copy(isGeminiLoading = false) }
  }

  fun useDuplicate(exerciseId: String, isHidden: Boolean) {
    scope.launch(dispatchers.io) {
      if (isHidden) {
        exerciseStore.bulkSetHidden(setOf(exerciseId), hidden = false)
      }
      emitEffect(ExerciseEditorUiEffect.ExerciseCreated(exerciseId))
    }
  }

  fun createFamily() {
    val current = currentContent() ?: return
    val name = current.newFamilyNameInput.trim()
    if (name.isEmpty()) {
      updateContent { it.copy(newFamilyError = "Family name cannot be blank.") }
      return
    }
    val (shares, shareErr) = ExerciseEditorValidation.parseSubRegionPercentages(
      current.newFamilySubRegionPercentages,
      current.newFamilyPrimaryMuscle.name,
    )
    if (shareErr != null || shares == null) {
      updateContent { it.copy(newFamilyError = shareErr ?: "Invalid sub-region shares.") }
      return
    }
    scope.launch(dispatchers.io) {
      val created = exerciseStore.createFamily(
        name = name,
        primaryMuscle = current.newFamilyPrimaryMuscle,
        reactiveDimension = current.newFamilyReactive,
        defaultSubRegionShares = shares,
      )
      updateContent { state ->
        val selectedState = ExerciseEditorStateBuilder.selectFamily(
          state.copy(families = (state.families + created).distinctBy { it.id }),
          created.id,
        )
        selectedState.copy(
          isCreateFamilyDialogVisible = false,
          newFamilyNameInput = "",
          newFamilyError = null,
        )
      }
    }
  }

  fun saveExercise() {
    val current = currentContent() ?: return
    if (current.isSaving) return
    val (draft, errors) = ExerciseEditorValidation.validate(current)
    if (draft == null || errors.hasErrors) {
      updateContent { it.copy(validationErrors = errors) }
      return
    }
    updateContent { it.copy(isSaving = true, saveError = null, validationErrors = EditorValidationErrors()) }
    scope.launch(dispatchers.io) {
      when (val res = manageExerciseUseCase.saveExercise(draft, isMidWorkout = current.isMidWorkout)) {
        is AppResult.Ok -> {
          updateContent { it.copy(isSaving = false) }
          if (current.exerciseId == null) {
            emitEffect(ExerciseEditorUiEffect.ExerciseCreated(res.value.exerciseId))
          } else {
            emitEffect(ExerciseEditorUiEffect.ExerciseSaved(res.value))
          }
        }
        is AppResult.Err -> {
          updateContent {
            it.copy(
              isSaving = false,
              saveError = formatSaveError(res.error),
            )
          }
        }
      }
    }
  }

  private fun buildBestEffortSeedDraft(c: ExerciseEditorContent): ExerciseEditDraft {
    val (subShares, _) = ExerciseEditorValidation.buildSubRegionShares(c)
    return ExerciseEditDraft(
      exerciseId = c.exerciseId,
      canonicalName = c.canonicalName.trim(),
      synonyms = c.synonymsInput.split(",").map { it.trim() }.filter { it.isNotEmpty() },
      movementVerb = c.movementVerb,
      equipmentType = c.equipmentType,
      defaultLoadMode = c.defaultLoadMode,
      bodyweightFraction = c.bodyweightFraction,
      fixtures = c.fixtures.sortedBy { it.ordinal },
      isHidden = c.isHidden,
      setupNotes = c.setupNotes.trim().takeIf { it.isNotEmpty() },
      defaultRestSeconds = c.defaultRestSeconds,
      defaultStationPresetId = c.defaultStationPresetId,
      familyId = c.familyId ?: c.families.firstOrNull()?.id.orEmpty(),
      majorSubregionRatios = MajorSubregionRatios(
        majorWeights = c.muscleWeights,
        subRegionShares = subShares,
      ),
      measurementProfile = ExerciseEditorValidation.resolveProfile(c),
      preferredSpeedUnit = c.preferredSpeedUnit,
      systemicCostFactor = c.systemicCostInput.toDoubleOrNull()?.takeIf { it in 0.5..2.0 } ?: 1.0,
      defaultImplementCount = c.defaultImplementCount.coerceIn(1, 2),
    )
  }

  private fun applySuggestedDraft(
    state: ExerciseEditorContent,
    draft: ExerciseEditDraft,
  ): ExerciseEditorContent {
    val pctMap = draft.majorSubregionRatios.majorWeights.keys.associateWith { group ->
      ExerciseEditorValidation.toPercentStrings(
        draft.majorSubregionRatios.effectiveSubRegionShares(group),
        group,
      )
    }
    val matchedStd = MeasurementProfile.STANDARD_PROFILES.firstOrNull { std ->
      std.anchorDimension == draft.measurementProfile.anchorDimension &&
        std.anchorUnitClass == draft.measurementProfile.anchorUnitClass &&
        std.reactiveDimension == draft.measurementProfile.reactiveDimension &&
        std.pinnedTrackedDimensions == draft.measurementProfile.pinnedTrackedDimensions
    }
    return state.copy(
      canonicalName = draft.canonicalName,
      synonymsInput = draft.synonyms.joinToString(", "),
      movementVerb = draft.movementVerb,
      equipmentType = draft.equipmentType,
      defaultLoadMode = draft.defaultLoadMode,
      defaultImplementCount = draft.defaultImplementCount.coerceIn(1, 2),
      bodyweightFraction = draft.bodyweightFraction,
      fixtures = draft.fixtures.toSet(),
      setupNotes = draft.setupNotes.orEmpty(),
      defaultRestSeconds = draft.defaultRestSeconds,
      familyId = draft.familyId.takeIf { it.isNotBlank() } ?: state.familyId,
      muscleWeights = draft.majorSubregionRatios.majorWeights,
      subRegionPercentages = pctMap,
      selectedProfileId = matchedStd?.id ?: draft.measurementProfile.id,
      anchorDimension = draft.measurementProfile.anchorDimension,
      anchorUnitClass = draft.measurementProfile.anchorUnitClass,
      reactiveDimension = draft.measurementProfile.reactiveDimension,
      preferredSpeedUnit = draft.preferredSpeedUnit,
      pinnedTrackedDimensions = draft.measurementProfile.pinnedTrackedDimensions.toSet(),
      isCustomProfileExpanded = matchedStd == null,
      systemicCostInput = draft.systemicCostFactor.toString(),
      validationErrors = EditorValidationErrors(),
    )
  }

  private fun formatSaveError(error: AppError): String = when (error) {
    is AppError.ValidationError -> error.reason
    is AppError.InvariantBlocked -> error.reason
    is AppError.Conflict -> error.details
    is AppError.NotFound -> "${error.entity} (${error.id}) not found."
    else -> ExerciseEditorSupport.formatGeminiError(error)
  }
}
