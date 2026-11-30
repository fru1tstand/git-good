package me.fru1t.gitgood.feature.library.editor

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.library.ExerciseEditDraft
import me.fru1t.gitgood.core.contracts.library.ExerciseListItem
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension

/** Pure form mapping, validation, version-impact, and local duplicate helpers for View 29. */
internal object ExerciseEditorValidation {

  fun defaultUnitClassFor(anchor: AnchorDimension): AnchorUnitClass = when (anchor) {
    AnchorDimension.LOAD -> AnchorUnitClass.MASS_KG
    AnchorDimension.REPS -> AnchorUnitClass.REPS_COUNT
    AnchorDimension.DURATION -> AnchorUnitClass.DURATION_S
    AnchorDimension.DISTANCE -> AnchorUnitClass.DISTANCE_M
    AnchorDimension.SPEED -> AnchorUnitClass.SPEED_MPS
    AnchorDimension.INCLINE -> AnchorUnitClass.INCLINE_PCT
    AnchorDimension.LEVEL -> AnchorUnitClass.MACHINE_LEVEL
    AnchorDimension.RESISTANCE_PSI -> AnchorUnitClass.PRESSURE_PSI
    AnchorDimension.TEMPO -> AnchorUnitClass.DURATION_S
  }

  fun toPercentStrings(
    shares: Map<MuscleSubRegion, Double>,
    group: MajorMuscleGroup,
  ): Map<MuscleSubRegion, String> {
    val effective = if (shares.isEmpty()) MuscleSubRegion.defaultSharesForGroup(group) else shares
    return effective.mapValues { (_, v) ->
      val pct = (v * 100.0).roundToInt()
      pct.toString()
    }
  }

  fun buildSubRegionShares(
    content: ExerciseEditorContent,
  ): Pair<Map<MajorMuscleGroup, Map<MuscleSubRegion, Double>>, Map<MajorMuscleGroup, String>> {
    val sharesByGroup = LinkedHashMap<MajorMuscleGroup, Map<MuscleSubRegion, Double>>()
    val errors = LinkedHashMap<MajorMuscleGroup, String>()

    for (muscle in content.muscleWeights.keys) {
      val subMap = content.subRegionPercentages[muscle]
      if (subMap.isNullOrEmpty()) {
        sharesByGroup[muscle] = MuscleSubRegion.defaultSharesForGroup(muscle)
        continue
      }
      val parsed = LinkedHashMap<MuscleSubRegion, Double>()
      var invalidEntry = false
      for ((sub, raw) in subMap) {
        val pct = raw.trim().toDoubleOrNull()
        if (pct == null || !pct.isFinite() || pct < 0.0) {
          invalidEntry = true
          break
        }
        parsed[sub] = pct
      }
      if (invalidEntry) {
        errors[muscle] = "Enter valid non-negative percentages for ${muscle.name}."
        continue
      }
      val sumPct = parsed.values.sum()
      if (abs(sumPct - 100.0) > 0.5) {
        errors[muscle] = "Sub-region shares for ${muscle.name} sum to ${sumPct.roundToInt()}% (must be 100%)."
      } else {
        sharesByGroup[muscle] = parsed.mapValues { (_, pct) -> pct / 100.0 }
      }
    }
    return sharesByGroup to errors
  }

  fun validate(content: ExerciseEditorContent): Pair<ExerciseEditDraft?, EditorValidationErrors> {
    val nameErr = if (content.canonicalName.trim().isEmpty()) "Exercise name is required." else null

    val hasPrimary = content.muscleWeights.values.any { abs(it - 1.0) <= 1e-6 }
    val validSecondary = content.muscleWeights.values.all { w ->
      abs(w - 1.0) <= 1e-6 || (w >= 0.25 - 1e-6 && w <= 0.50 + 1e-6)
    }
    val musclesErr = when {
      content.muscleWeights.isEmpty() || !hasPrimary ->
        "Select at least one Primary Muscle (1.0)."
      !validSecondary -> "Secondary muscle weights must be between 0.25 and 0.50."
      else -> null
    }

    val (subShares, subErrors) = buildSubRegionShares(content)
    val profile = MeasurementProfile(
      anchorDimension = content.anchorDimension,
      anchorUnitClass = content.anchorUnitClass,
      reactiveDimension = content.reactiveDimension,
      pinnedTrackedDimensions = content.pinnedTrackedDimensions.toList(),
    )
    val profileErr = if (hasDuplicateAnchorReactive(profile)) {
      "Anchor and Reactive dimensions cannot be identical."
    } else null

    val systemic = content.systemicCostInput.trim().toDoubleOrNull()
    val systemicErr = if (systemic == null || !systemic.isFinite() || systemic <= 0.0) {
      "Systemic cost factor must be > 0."
    } else null

    val restErr = if (content.defaultRestSeconds != null && content.defaultRestSeconds < 0) {
      "Rest seconds must be >= 0."
    } else null

    val family = content.families.firstOrNull { it.id == content.familyId }
    val familyErr = when {
      family == null -> "Select or create an Exercise Family."
      family.reactiveDimension != content.reactiveDimension ->
        "Family reactive dimension (${family.reactiveDimension}) must match ${content.reactiveDimension}."
      else -> null
    }

    val errors = EditorValidationErrors(
      nameError = nameErr,
      musclesError = musclesErr,
      subRegionErrors = subErrors,
      profileError = profileErr,
      systemicCostError = systemicErr,
      restError = restErr,
      familyError = familyErr,
    )
    if (errors.hasErrors) return null to errors

    val synonyms = content.synonymsInput.split(",")
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .distinctBy { it.lowercase() }

    val draft = ExerciseEditDraft(
      exerciseId = content.exerciseId,
      canonicalName = content.canonicalName.trim(),
      synonyms = synonyms,
      movementVerb = content.movementVerb,
      equipmentType = content.equipmentType,
      isHidden = content.isHidden,
      setupNotes = content.setupNotes.trim().takeIf { it.isNotEmpty() },
      defaultRestSeconds = content.defaultRestSeconds,
      defaultStationPresetId = content.defaultStationPresetId,
      isBodyweightRelative = content.isBodyweightRelative,
      familyId = family!!.id,
      majorSubregionRatios = MajorSubregionRatios(
        majorWeights = content.muscleWeights,
        subRegionShares = subShares,
      ),
      measurementProfile = profile,
      systemicCostFactor = systemic!!,
    )
    return draft to errors
  }

  fun computeVersionImpact(
    content: ExerciseEditorContent,
    versions: List<ExerciseVersion>,
  ): VersionImpactInfo? {
    val orig = content.originalActiveVersion ?: return null
    if (content.totalCommitsCount <= 0) return null

    val (subShares, _) = buildSubRegionShares(content)
    val currentRatios = MajorSubregionRatios(
      majorWeights = content.muscleWeights,
      subRegionShares = subShares,
    )
    val currentProfile = MeasurementProfile(
      anchorDimension = content.anchorDimension,
      anchorUnitClass = content.anchorUnitClass,
      reactiveDimension = content.reactiveDimension,
      pinnedTrackedDimensions = content.pinnedTrackedDimensions.toList(),
    )
    val currentSystemic = content.systemicCostInput.trim().toDoubleOrNull()

    val ratiosChanged = orig.majorSubregionRatios != currentRatios
    val profileChanged = orig.measurementProfile != currentProfile
    val familyChanged = content.familyId != null && orig.familyId != content.familyId
    val systemicChanged = currentSystemic != null && abs(orig.systemicCostFactor - currentSystemic) > 1e-6

    if (!ratiosChanged && !profileChanged && !familyChanged && !systemicChanged) return null

    val nextNum = (versions.maxOfOrNull { it.versionNum } ?: orig.versionNum) + 1
    val resets = orig.measurementProfile.anchorUnitClass != content.anchorUnitClass || familyChanged
    val midNote = if (content.isMidWorkout) " (applies to future/unlogged sets only)" else ""
    val calibNote = if (resets) {
      "Calibration will reset (Anchor unit class or Family changed)."
    } else {
      "Calibration carries over from v${orig.versionNum}."
    }
    return VersionImpactInfo(
      nextVersionNum = nextNum,
      createsNewVersion = true,
      calibrationResets = resets,
      isMidWorkout = content.isMidWorkout,
      summaryText = "Creates Exercise Version v$nextNum$midNote. $calibNote",
    )
  }

  fun mapVersionRow(
    version: ExerciseVersion,
    commitsCount: Int,
    families: List<ExerciseFamily>,
  ): VersionHistoryRowUi {
    val famName = families.firstOrNull { it.id == version.familyId }?.name ?: version.familyId
    val muscles = version.majorSubregionRatios.majorWeights.entries
      .sortedByDescending { it.value }
      .joinToString(", ") { "${it.key.name} (${String.format(Locale.US, "%.2f", it.value)})" }
    return VersionHistoryRowUi(
      id = version.id,
      versionNum = version.versionNum,
      commitsCount = commitsCount,
      familyName = famName,
      profileSummary = "${version.measurementProfile.anchorDimension} × ${version.measurementProfile.reactiveDimension}",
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

  private fun hasDuplicateAnchorReactive(profile: MeasurementProfile): Boolean = when (profile.anchorDimension) {
    AnchorDimension.REPS -> profile.reactiveDimension == ReactiveDimension.REPS
    AnchorDimension.DURATION -> profile.reactiveDimension == ReactiveDimension.DURATION
    AnchorDimension.DISTANCE -> profile.reactiveDimension == ReactiveDimension.DISTANCE
    else -> false
  }
}
