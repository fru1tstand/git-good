package me.fru1t.gitgood.feature.library.editor

import java.util.Locale
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.library.ExerciseListItem
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.displayLabel

/** Version history formatting, local duplicate matching, and Gemini error mapping for View 29. */
internal object ExerciseEditorSupport {

  fun mapVersionRow(
    version: ExerciseVersion,
    commitsCount: Int,
    families: List<ExerciseFamily>,
  ): VersionHistoryRowUi {
    val famName = families.firstOrNull { it.id == version.familyId }?.name ?: version.familyId
    val muscles = version.majorSubregionRatios.majorWeights.entries
      .sortedByDescending { it.value }
      .joinToString(", ") { "${it.key.displayName} (${String.format(Locale.US, "%.2f", it.value)})" }
    return VersionHistoryRowUi(
      id = version.id,
      versionNum = version.versionNum,
      commitsCount = commitsCount,
      familyName = famName,
      profileSummary = "${version.measurementProfile.id} (${version.measurementProfile.anchorDimension} × ${version.measurementProfile.reactiveDimension})",
      systemicCostFactor = version.systemicCostFactor,
      musclesSummary = muscles,
      createdAtUtc = version.createdAtUtc,
    )
  }

  fun findCaseInsensitiveLocalDuplicates(
    canonicalName: String,
    freeformDescription: String,
    excludingExerciseId: String?,
    allExercises: List<ExerciseWithActiveVersion>,
  ): List<ExerciseListItem> {
    val queries = listOfNotNull(
      canonicalName.trim().takeIf { it.length >= 2 }?.lowercase(),
      freeformDescription.trim().takeIf { it.length >= 2 }?.lowercase(),
    )
    if (queries.isEmpty()) return emptyList()

    return allExercises.mapNotNull { entry ->
      if (entry.exercise.uuid == excludingExerciseId) return@mapNotNull null
      val nameLower = entry.exercise.canonicalName.lowercase()
      val synLowers = entry.exercise.synonyms.map { it.lowercase() }
      val matched = queries.any { q ->
        nameLower == q || nameLower.contains(q) || q.contains(nameLower) ||
          synLowers.any { it == q || it.contains(q) || q.contains(it) }
      }
      if (!matched) null else ExerciseListItem(
        exercise = entry.exercise,
        activeVersion = entry.activeVersion,
        familyName = entry.family.name,
      )
    }
  }

  fun formatGeminiError(error: AppError): String = when (error) {
    AppError.Offline -> "Offline — Gemini AI unavailable. Manual entry remains ready."
    AppError.AuthUnconfigured -> "Gemini API key not configured in Settings. Manual entry remains ready."
    AppError.AuthInvalid -> "Gemini API key rejected. Check Settings or enter fields manually."
    AppError.RateLimited -> "Gemini rate limit reached. Retry shortly or enter manually."
    AppError.Timeout20s -> "Gemini request timed out after 20s. Retry or enter manually."
    is AppError.SchemaInvalid -> "Gemini response failed validation (${error.details}). Enter manually or retry."
    else -> "Gemini AI unavailable. Manual entry remains ready."
  }

  fun buildStationPickerRoute(content: ExerciseEditorContent?): NavRoute.StationPresetSheet =
    NavRoute.StationPresetSheet(
      mode = StationSheetMode.DEFAULT_PICK,
      exerciseId = content?.exerciseId,
      equipmentType = content?.equipmentType,
      initialPresetId = content?.defaultStationPresetId,
      exerciseName = content?.canonicalName?.trim()?.takeIf { it.isNotEmpty() },
      loadMode = content?.defaultLoadMode,
      implementCount = content?.defaultImplementCount ?: 1,
    )

  fun decodeStationResult(rawJson: String): Pair<String?, String>? {
    val snapshot = runCatching {
      Json.decodeFromString(StationSnapshot.serializer(), rawJson)
    }.getOrNull() ?: return null
    val label = snapshot.presetName?.takeIf { it.isNotBlank() }
      ?: "${snapshot.loadMode.displayLabel()} · ${snapshot.pulleyRatio}x"
    return snapshot.presetId to label
  }
}
