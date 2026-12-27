package me.fru1t.gitgood.feature.history.importwizard

import java.math.BigDecimal
import java.math.RoundingMode
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.history.FitNotesSource
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.contracts.history.ImportDisambiguationKind
import me.fru1t.gitgood.core.contracts.history.ImportExerciseMapping
import me.fru1t.gitgood.core.contracts.history.ImportPlan
import me.fru1t.gitgood.core.contracts.history.ImportPreview
import me.fru1t.gitgood.core.contracts.history.ImportProgress
import me.fru1t.gitgood.core.contracts.history.ImportStage
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.WeightUnit

/** Pure mapping and display formatting helpers for `View 24` FitNotes Import Wizard. */
internal object FitNotesImportWizardUiMapper {

  fun buildSource(content: FitNotesImportWizardContent): FitNotesSource? =
    when (content.selectedFormat) {
      FitNotesSourceFormat.FITNOTES_SQLITE ->
        content.sqliteUri?.takeIf { it.isNotBlank() }?.let { FitNotesSource.SqliteBackup(it) }

      FitNotesSourceFormat.FITNOTES_CSV -> {
        val workout = content.workoutCsvUri?.takeIf { it.isNotBlank() }
        val body = content.bodyTrackerCsvUri?.takeIf { it.isNotBlank() }
        if (workout == null && body == null) null else FitNotesSource.CsvExports(workout, body)
      }
    }

  fun formatInspectError(error: AppError): String = when (error) {
    is AppError.StorageCorrupt ->
      "Corrupted or unreadable FitNotes file: ${error.details}"
    is AppError.SchemaInvalid ->
      "Invalid FitNotes format or missing required tables/headers: ${error.details}"
    is AppError.ValidationError ->
      "Invalid file source (${error.field}): ${error.reason}"
    is AppError.UnsupportedSchemaVersion ->
      "Unsupported FitNotes schema version ${error.found} (max supported ${error.maxSupported})."
    is AppError.NotFound ->
      "Selected file could not be opened (${error.id})."
    else -> "Failed to inspect FitNotes file."
  }

  fun buildMappingRows(preview: ImportPreview): List<ExerciseMappingRowUi> =
    preview.exerciseCandidates.map { candidate ->
      val matchedId = candidate.matchedExerciseId
      val matchedName = candidate.matchedCanonicalName
      val resolution = if (!matchedId.isNullOrBlank() && !matchedName.isNullOrBlank()) {
        MappingResolution.Mapped(exerciseId = matchedId, canonicalName = matchedName)
      } else {
        MappingResolution.Unmapped
      }
      ExerciseMappingRowUi(
        importedName = candidate.importedName,
        importedCategory = candidate.importedCategory,
        autoMatchedExerciseId = matchedId,
        autoMatchedCanonicalName = matchedName,
        confidence = candidate.confidence,
        consolidationSuggestedName = candidate.consolidationSuggestedName,
        importedSetupNotes = candidate.importedSetupNotes,
        importedDefaultRestSeconds = candidate.importedDefaultRestSeconds,
        importedWeightIncrement = candidate.importedWeightIncrement,
        disambiguationKind = candidate.disambiguationKind,
        suggestedInvertWeightSign = candidate.suggestedInvertWeightSign,
        invertWeightSign = candidate.suggestedInvertWeightSign,
        occurrenceCount = candidate.occurrenceCount,
        resolution = resolution,
      )
    }

  fun detectDisambiguation(
    importedName: String,
    exercise: Exercise,
    activeVersion: ExerciseVersion,
  ): Pair<ImportDisambiguationKind?, Boolean> = when {
    exercise.bodyweightFraction > 0.0 &&
      importedName.contains("assisted", ignoreCase = true) ->
      ImportDisambiguationKind.COUNTERWEIGHT_ASSISTED_BW to true
    activeVersion.measurementProfile.anchorUnitClass == AnchorUnitClass.PRESSURE_PSI ->
      ImportDisambiguationKind.PNEUMATIC_PSI_UNIT to false
    else -> null to false
  }

  fun buildWarmupRows(preview: ImportPreview): List<WarmupCandidateUi> =
    preview.warmupCandidates.map { row ->
      WarmupCandidateUi(
        rowKey = row.rowKey,
        localDate = row.localDate,
        importedExerciseName = row.importedExerciseName,
        rawWeight = row.rawWeight,
        weightUnit = row.weightUnit,
        reps = row.reps,
        sessionTopWeight = row.sessionTopWeight,
        isWarmup = row.inferredWarmup,
      )
    }

  fun computeDedupSummary(
    preview: ImportPreview,
    mappingRows: List<ExerciseMappingRowUi>,
  ): Step3DedupSummary {
    val skippedNames = mappingRows
      .filter { it.resolution is MappingResolution.Skipped }
      .mapTo(HashSet()) { it.importedName }
    val allMappedExercisesSkipped =
      mappingRows.isNotEmpty() && mappingRows.all { it.resolution is MappingResolution.Skipped }

    val bundleRows = preview.parsedBundle.workoutRows
    val activeSetsCount = when {
      allMappedExercisesSkipped -> 0
      bundleRows.isNotEmpty() -> bundleRows.count { it.exerciseName !in skippedNames }
      else -> preview.totalSets
    }
    val netNewSets = (activeSetsCount - preview.duplicateSetsCount).coerceAtLeast(0)

    val activeDatesCount = when {
      allMappedExercisesSkipped -> 0
      bundleRows.isNotEmpty() ->
        bundleRows.asSequence()
          .filter { it.exerciseName !in skippedNames }
          .map { it.localDate }
          .distinct()
          .count()
      netNewSets > 0 -> (preview.duplicateCommitsCount + 1)
      else -> 0
    }
    val netNewCommits = (activeDatesCount - preview.duplicateCommitsCount).coerceAtLeast(0)

    return Step3DedupSummary(
      netNewCommitsCount = netNewCommits,
      duplicateCommitsCount = preview.duplicateCommitsCount,
      netNewSetsCount = netNewSets,
      duplicateSetsCount = preview.duplicateSetsCount,
      netNewBodyweightCount = preview.totalBodyweightRows,
      skippedExercisesCount = skippedNames.size,
    )
  }

  fun buildImportPlan(content: FitNotesImportWizardContent): ImportPlan? {
    val preview = content.preview ?: return null
    if (content.unmappedCount > 0) return null

    val mappings = buildMap {
      content.mappingRows.forEach { row ->
        when (val res = row.resolution) {
          is MappingResolution.Mapped -> put(
            row.importedName,
            ImportExerciseMapping.MapToExisting(
              targetExerciseId = res.exerciseId,
              invertWeightSign = row.invertWeightSign,
            ),
          )
          MappingResolution.Skipped ->
            put(row.importedName, ImportExerciseMapping.Skip)
          MappingResolution.Unmapped -> Unit
        }
      }
    }
    val warmupKeys = content.activeWarmupRows
      .asSequence()
      .filter { it.isWarmup }
      .mapTo(LinkedHashSet()) { it.rowKey }

    return ImportPlan(
      bundle = preview.parsedBundle,
      exerciseMappings = mappings,
      warmupRowKeys = warmupKeys,
      skipDuplicates = true,
    )
  }

  fun mapCategoryHintToMuscle(category: String?): MajorMuscleGroup? {
    val normalized = category?.trim()?.lowercase().orEmpty()
    return when {
      normalized.isEmpty() -> null
      "chest" in normalized || "pec" in normalized -> MajorMuscleGroup.CHEST
      "back" in normalized || "lat" in normalized -> MajorMuscleGroup.BACK
      "leg" in normalized || "quad" in normalized || "ham" in normalized || "glute" in normalized ||
        "calf" in normalized -> MajorMuscleGroup.LEGS
      "shoulder" in normalized || "delt" in normalized -> MajorMuscleGroup.SHOULDERS
      "bicep" in normalized -> MajorMuscleGroup.BICEPS
      "tricep" in normalized -> MajorMuscleGroup.TRICEPS
      "forearm" in normalized || "grip" in normalized -> MajorMuscleGroup.FOREARMS
      "core" in normalized || "ab" in normalized -> MajorMuscleGroup.CORE
      "cardio" in normalized || "run" in normalized || "conditioning" in normalized ->
        MajorMuscleGroup.CARDIO
      else -> null
    }
  }

  fun formatStageLabel(progress: ImportProgress?): String {
    if (progress == null) return "Preparing atomic import..."
    return when (progress.stage) {
      ImportStage.PARSING -> "Parsing source records..."
      ImportStage.DEDUPLICATING -> "Deduplicating set fingerprints..."
      ImportStage.REPLAYING -> if (progress.totalItems > 0) {
        "Replaying ${progress.completedItems} / ${progress.totalItems} Commits..."
      } else {
        "Replaying historical commits..."
      }
      ImportStage.REBUILDING_CACHE -> "Rebuilding derived capacity & calibration cache..."
      ImportStage.COMPLETED -> "Import completed."
    }
  }

  fun formatWeightDisplay(value: Double, unit: WeightUnit): String {
    val clean = if (value.isFinite()) {
      BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros()
        .let { if (it.compareTo(BigDecimal.ZERO) == 0) "0" else it.toPlainString() }
    } else {
      "0"
    }
    val unitLabel = when (unit) {
      WeightUnit.LB -> "lb"
      WeightUnit.KG -> "kg"
    }
    return "$clean $unitLabel"
  }

  fun formatMuscleName(muscle: MajorMuscleGroup): String =
    muscle.name.lowercase().replaceFirstChar { it.uppercase() }

  fun sanitizeTag(raw: String): String =
    raw.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "item" }
}
