package me.fru1t.gitgood.feature.history.importwizard

import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.contracts.history.ImportDisambiguationKind
import me.fru1t.gitgood.core.contracts.history.ImportPreview
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion

/** Pure state-transition helpers for Step 1–3 of `FitNotesImportWizardViewModel` (`View 24`). */
internal object FitNotesImportWizardMutator {

  fun selectFormat(
    current: FitNotesImportWizardContent,
    format: FitNotesSourceFormat,
  ): FitNotesImportWizardContent = current.copy(
    selectedFormat = format,
    isInspecting = false,
    inspectError = null,
    preview = null,
    mappingRows = emptyList(),
    warmupRows = emptyList(),
    dedupSummary = Step3DedupSummary(),
    cancelledRollbackMessage = null,
  )

  fun setFileUri(
    current: FitNotesImportWizardContent,
    target: FilePickerTarget,
    uri: String,
  ): FitNotesImportWizardContent = when (target) {
    FilePickerTarget.SQLITE_BACKUP ->
      current.copy(selectedFormat = FitNotesSourceFormat.FITNOTES_SQLITE, sqliteUri = uri, inspectError = null)
    FilePickerTarget.WORKOUT_CSV ->
      current.copy(selectedFormat = FitNotesSourceFormat.FITNOTES_CSV, workoutCsvUri = uri, inspectError = null)
    FilePickerTarget.BODY_TRACKER_CSV ->
      current.copy(selectedFormat = FitNotesSourceFormat.FITNOTES_CSV, bodyTrackerCsvUri = uri, inspectError = null)
  }

  fun clearFileUri(
    current: FitNotesImportWizardContent,
    target: FilePickerTarget,
  ): FitNotesImportWizardContent {
    val updated = when (target) {
      FilePickerTarget.SQLITE_BACKUP -> current.copy(sqliteUri = null)
      FilePickerTarget.WORKOUT_CSV -> current.copy(workoutCsvUri = null)
      FilePickerTarget.BODY_TRACKER_CSV -> current.copy(bodyTrackerCsvUri = null)
    }
    return updated.copy(
      isInspecting = false,
      inspectError = null,
      preview = null,
      mappingRows = emptyList(),
      warmupRows = emptyList(),
      dedupSummary = Step3DedupSummary(),
    )
  }

  fun applyInspectSuccess(
    current: FitNotesImportWizardContent,
    preview: ImportPreview,
  ): FitNotesImportWizardContent {
    val mappingRows = FitNotesImportWizardUiMapper.buildMappingRows(preview)
    val warmupRows = FitNotesImportWizardUiMapper.buildWarmupRows(preview)
    val dedupSummary = FitNotesImportWizardUiMapper.computeDedupSummary(preview, mappingRows)
    return current.copy(
      isInspecting = false,
      inspectError = null,
      preview = preview,
      mappingRows = mappingRows,
      warmupRows = warmupRows,
      dedupSummary = dedupSummary,
    )
  }

  fun advanceNextStep(current: FitNotesImportWizardContent): FitNotesImportWizardContent =
    when (current.step) {
      WizardStep.STEP_1_SOURCE ->
        if (current.canAdvanceStep1) current.copy(step = WizardStep.STEP_2_MAPPING) else current
      WizardStep.STEP_2_MAPPING -> {
        val preview = current.preview
        if (current.canAdvanceStep2 && preview != null) {
          current.copy(
            step = WizardStep.STEP_3_REVIEW,
            dedupSummary = FitNotesImportWizardUiMapper.computeDedupSummary(preview, current.mappingRows),
            cancelledRollbackMessage = null,
          )
        } else {
          current
        }
      }
      WizardStep.STEP_3_REVIEW, WizardStep.STEP_4_EXECUTION -> current
    }

  fun stepBack(current: FitNotesImportWizardContent): FitNotesImportWizardContent =
    when (current.step) {
      WizardStep.STEP_1_SOURCE -> current
      WizardStep.STEP_2_MAPPING -> current.copy(step = WizardStep.STEP_1_SOURCE)
      WizardStep.STEP_3_REVIEW -> current.copy(step = WizardStep.STEP_2_MAPPING, cancelledRollbackMessage = null)
      WizardStep.STEP_4_EXECUTION ->
        if (!current.isImporting) current.copy(step = WizardStep.STEP_3_REVIEW, importError = null) else current
    }

  fun applyResolvedExercise(
    current: FitNotesImportWizardContent,
    importedName: String,
    exerciseId: String,
    canonicalName: String,
    disambiguationKind: ImportDisambiguationKind? = null,
    suggestedInvertWeightSign: Boolean = false,
  ): FitNotesImportWizardContent = updateMappingRows(current) { rows ->
    rows.map { row ->
      if (row.importedName == importedName) {
        row.copy(
          resolution = MappingResolution.Mapped(exerciseId = exerciseId, canonicalName = canonicalName),
          disambiguationKind = disambiguationKind ?: row.disambiguationKind,
          suggestedInvertWeightSign = suggestedInvertWeightSign,
          invertWeightSign = suggestedInvertWeightSign,
        )
      } else {
        row
      }
    }
  }

  fun toggleInvertWeightSign(
    current: FitNotesImportWizardContent,
    importedName: String,
  ): FitNotesImportWizardContent = updateMappingRows(current) { rows ->
    rows.map { row ->
      if (row.importedName == importedName) {
        row.copy(invertWeightSign = !row.invertWeightSign)
      } else {
        row
      }
    }
  }

  fun toggleSkipExercise(
    current: FitNotesImportWizardContent,
    importedName: String,
  ): FitNotesImportWizardContent = updateMappingRows(current) { rows ->
    rows.map { row ->
      if (row.importedName != importedName) return@map row
      val nextResolution = when (row.resolution) {
        MappingResolution.Skipped -> {
          val autoId = row.autoMatchedExerciseId
          val autoName = row.autoMatchedCanonicalName
          if (autoId != null && autoName != null) MappingResolution.Mapped(autoId, autoName)
          else MappingResolution.Unmapped
        }
        else -> MappingResolution.Skipped
      }
      row.copy(resolution = nextResolution)
    }
  }

  fun resetToAutoMatch(
    current: FitNotesImportWizardContent,
    importedName: String,
  ): FitNotesImportWizardContent = updateMappingRows(current) { rows ->
    rows.map { row ->
      if (row.importedName != importedName) return@map row
      val autoId = row.autoMatchedExerciseId ?: return@map row
      val autoName = row.autoMatchedCanonicalName ?: return@map row
      row.copy(
        resolution = MappingResolution.Mapped(autoId, autoName),
        invertWeightSign = row.suggestedInvertWeightSign,
      )
    }
  }

  fun applyConsolidations(
    current: FitNotesImportWizardContent,
    importedNames: Set<String>,
    catalog: List<ExerciseWithActiveVersion>,
  ): FitNotesImportWizardContent = updateMappingRows(current) { rows ->
    rows.map { row ->
      if (row.importedName !in importedNames) return@map row
      val suggested = row.consolidationSuggestedName ?: return@map row
      val match = catalog.firstOrNull { ex ->
        ex.exercise.canonicalName.equals(suggested, ignoreCase = true) ||
          ex.exercise.synonyms.any { syn -> syn.equals(suggested, ignoreCase = true) }
      }
      val nextRes = if (match != null) {
        MappingResolution.Mapped(match.exercise.uuid, match.exercise.canonicalName)
      } else {
        row.resolution
      }
      row.copy(consolidationAccepted = true, consolidationDismissed = false, resolution = nextRes)
    }
  }

  fun dismissConsolidation(
    current: FitNotesImportWizardContent,
    importedName: String,
  ): FitNotesImportWizardContent = updateMappingRows(current) { rows ->
    rows.map { row ->
      if (row.importedName == importedName) row.copy(consolidationDismissed = true) else row
    }
  }

  fun setAllWarmups(
    current: FitNotesImportWizardContent,
    enabled: Boolean,
  ): FitNotesImportWizardContent {
    val skipped = current.mappingRows
      .filter { it.resolution is MappingResolution.Skipped }
      .mapTo(HashSet()) { it.importedName }
    return current.copy(
      warmupRows = current.warmupRows.map { row ->
        if (row.importedExerciseName in skipped) row else row.copy(isWarmup = enabled)
      },
    )
  }

  fun setExerciseWarmups(
    current: FitNotesImportWizardContent,
    importedExerciseName: String,
    enabled: Boolean,
  ): FitNotesImportWizardContent = current.copy(
    warmupRows = current.warmupRows.map { row ->
      if (row.importedExerciseName == importedExerciseName) row.copy(isWarmup = enabled) else row
    },
  )

  fun toggleWarmupRow(
    current: FitNotesImportWizardContent,
    rowKey: String,
  ): FitNotesImportWizardContent = current.copy(
    warmupRows = current.warmupRows.map { row ->
      if (row.rowKey == rowKey) row.copy(isWarmup = !row.isWarmup) else row
    },
  )

  private fun updateMappingRows(
    current: FitNotesImportWizardContent,
    transform: (List<ExerciseMappingRowUi>) -> List<ExerciseMappingRowUi>,
  ): FitNotesImportWizardContent {
    val updatedRows = transform(current.mappingRows)
    val summary = current.preview?.let {
      FitNotesImportWizardUiMapper.computeDedupSummary(it, updatedRows)
    } ?: current.dedupSummary
    return current.copy(mappingRows = updatedRows, dedupSummary = summary)
  }
}
