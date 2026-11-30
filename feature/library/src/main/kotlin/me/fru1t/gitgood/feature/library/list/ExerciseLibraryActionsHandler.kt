package me.fru1t.gitgood.feature.library.list

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.library.ConsolidationAction
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ManageExerciseUseCase

/** Handles bulk visibility, consolidation, merge preview/commit, and delete guardrails for View 28. */
internal class ExerciseLibraryActionsHandler(
  private val exerciseStore: ExerciseStore,
  private val manageExerciseUseCase: ManageExerciseUseCase,
  private val dispatchers: DispatcherProvider,
  private val scope: CoroutineScope,
  private val uiState: MutableStateFlow<ExerciseLibraryUiState>,
  private val allRowsProvider: () -> List<ExerciseLibraryRowUi>,
  private val emitEffect: (ExerciseLibraryUiEffect) -> Unit,
) {
  private var mergePreviewJob: Job? = null

  fun applyBulkHidden(hidden: Boolean) {
    val ids = uiState.value.selectedExerciseIds
    if (ids.isEmpty()) return
    uiState.update { it.copy(isMutating = true, actionError = null) }
    scope.launch(dispatchers.io) {
      exerciseStore.bulkSetHidden(ids, hidden)
      uiState.update { it.copy(isMutating = false, selectedExerciseIds = emptySet(), isBulkMode = false) }
      emitEffect(
        ExerciseLibraryUiEffect.ShowMessage(
          if (hidden) "Hidden ${ids.size} exercise(s)." else "Unhidden ${ids.size} exercise(s).",
        ),
      )
    }
  }

  fun toggleSingleHidden(exerciseId: String, currentlyHidden: Boolean) {
    scope.launch(dispatchers.io) {
      exerciseStore.bulkSetHidden(setOf(exerciseId), hidden = !currentlyHidden)
      emitEffect(
        ExerciseLibraryUiEffect.ShowMessage(if (currentlyHidden) "Exercise unhidden." else "Exercise hidden."),
      )
    }
  }

  fun applyConsolidation(action: ConsolidationAction, successMessage: String) {
    uiState.update { it.copy(isMutating = true, actionError = null) }
    scope.launch(dispatchers.io) {
      when (val res = manageExerciseUseCase.applyConsolidation(action)) {
        is AppResult.Ok -> {
          uiState.update { it.copy(isMutating = false) }
          emitEffect(ExerciseLibraryUiEffect.ShowMessage(successMessage))
        }
        is AppResult.Err -> uiState.update {
          it.copy(isMutating = false, actionError = ExerciseLibraryUiMapper.formatError(res.error))
        }
      }
    }
  }

  fun batchRenameFamily(familyId: String) {
    val renames = uiState.value.consolidationSuggestions
      .filter { it.familyId == familyId }
      .associate { it.exerciseId to it.suggestedCanonicalName }
    if (renames.isEmpty()) return
    applyConsolidation(
      ConsolidationAction.BatchRenameFamily(familyId = familyId, renamesByExerciseId = renames),
      "Batch-renamed ${renames.size} exercise(s) in family.",
    )
  }

  fun openMergeModal(sourceExerciseId: String) {
    val allRows = allRowsProvider()
    val source = allRows.firstOrNull { it.id == sourceExerciseId } ?: return
    uiState.update {
      it.copy(
        mergeModal = MergeModalState(
          sourceExerciseId = source.id,
          sourceName = source.canonicalName,
          candidates = allRows.filter { row -> row.id != sourceExerciseId },
        ),
      )
    }
  }

  fun updateMergeTargetQuery(query: String) {
    uiState.update { state ->
      val modal = state.mergeModal ?: return@update state
      state.copy(mergeModal = modal.copy(targetQuery = query))
    }
  }

  fun selectMergeTarget(targetExerciseId: String) {
    val modal = uiState.value.mergeModal ?: return
    mergePreviewJob?.cancel()
    uiState.update {
      it.copy(
        mergeModal = modal.copy(
          selectedTargetId = targetExerciseId,
          isPreviewLoading = true,
          preview = null,
          errorMessage = null,
        ),
      )
    }
    mergePreviewJob = scope.launch(dispatchers.io) {
      val preview = manageExerciseUseCase.previewMerge(modal.sourceExerciseId, targetExerciseId)
      uiState.update { state ->
        val current = state.mergeModal ?: return@update state
        if (current.selectedTargetId != targetExerciseId) return@update state
        state.copy(mergeModal = current.copy(isPreviewLoading = false, preview = preview))
      }
    }
  }

  fun dismissMergeModal() {
    mergePreviewJob?.cancel()
    uiState.update { it.copy(mergeModal = null) }
  }

  fun confirmMerge() {
    val modal = uiState.value.mergeModal ?: return
    val targetId = modal.selectedTargetId ?: return
    val preview = modal.preview ?: return
    if (!preview.reactiveCompatible || modal.isMerging) return

    uiState.update { it.copy(mergeModal = modal.copy(isMerging = true, errorMessage = null)) }
    scope.launch(dispatchers.io) {
      when (val res = manageExerciseUseCase.mergeExercises(modal.sourceExerciseId, targetId)) {
        is AppResult.Ok -> {
          uiState.update { it.copy(mergeModal = null) }
          emitEffect(ExerciseLibraryUiEffect.ShowMessage("Merged ${modal.sourceName} into ${preview.targetName}."))
        }
        is AppResult.Err -> uiState.update { state ->
          val cur = state.mergeModal ?: return@update state
          state.copy(mergeModal = cur.copy(isMerging = false, errorMessage = ExerciseLibraryUiMapper.formatError(res.error)))
        }
      }
    }
  }

  fun openDeleteModal(exerciseId: String) {
    val allRows = allRowsProvider()
    val row = allRows.firstOrNull { it.id == exerciseId } ?: return
    val modal = when {
      row.totalCommitsCount >= 1 -> DeleteModalState.BlockedHasCommits(
        exerciseId = row.id,
        exerciseName = row.canonicalName,
        commitCount = row.totalCommitsCount,
      )
      row.referencedByTemplateIds.isNotEmpty() -> DeleteModalState.NeedsTemplateReplacement(
        exerciseId = row.id,
        exerciseName = row.canonicalName,
        templateCount = row.referencedByTemplateIds.size,
        replacementCandidates = allRows.filter { it.id != row.id },
      )
      else -> DeleteModalState.ConfirmImmediate(
        exerciseId = row.id,
        exerciseName = row.canonicalName,
      )
    }
    uiState.update { it.copy(deleteModal = modal) }
  }

  fun hideFromDeleteBlock(exerciseId: String) {
    scope.launch(dispatchers.io) {
      exerciseStore.bulkSetHidden(setOf(exerciseId), hidden = true)
      uiState.update { it.copy(deleteModal = null) }
      emitEffect(ExerciseLibraryUiEffect.ShowMessage("Exercise hidden instead of deleted."))
    }
  }

  fun confirmDelete() {
    val modal = uiState.value.deleteModal ?: return
    val replacementId = when (modal) {
      is DeleteModalState.BlockedHasCommits -> return
      is DeleteModalState.NeedsTemplateReplacement -> {
        if (modal.selectedReplacementId == null || modal.isDeleting) return
        uiState.update { it.copy(deleteModal = modal.copy(isDeleting = true, errorMessage = null)) }
        modal.selectedReplacementId
      }
      is DeleteModalState.ConfirmImmediate -> {
        if (modal.isDeleting) return
        uiState.update { it.copy(deleteModal = modal.copy(isDeleting = true, errorMessage = null)) }
        null
      }
    }
    scope.launch(dispatchers.io) {
      when (val res = manageExerciseUseCase.deleteExercise(modal.exerciseId, replacementId)) {
        is AppResult.Ok -> {
          uiState.update { it.copy(deleteModal = null) }
          emitEffect(ExerciseLibraryUiEffect.ShowMessage("Deleted ${modal.exerciseName}."))
        }
        is AppResult.Err -> handleDeleteError(modal, res.error)
      }
    }
  }

  private fun handleDeleteError(modal: DeleteModalState, error: AppError) {
    if (error is AppError.InvariantBlocked && error.code == "EXERCISE_HAS_COMMITS") {
      uiState.update {
        it.copy(
          deleteModal = DeleteModalState.BlockedHasCommits(
            exerciseId = modal.exerciseId,
            exerciseName = modal.exerciseName,
            commitCount = 1,
          ),
        )
      }
      return
    }
    val msg = ExerciseLibraryUiMapper.formatError(error)
    uiState.update { state ->
      val updated = when (val cur = state.deleteModal) {
        is DeleteModalState.NeedsTemplateReplacement -> cur.copy(isDeleting = false, errorMessage = msg)
        is DeleteModalState.ConfirmImmediate -> cur.copy(isDeleting = false, errorMessage = msg)
        else -> cur
      }
      state.copy(deleteModal = updated)
    }
  }
}
