package me.fru1t.gitgood.feature.library.editor

import kotlin.math.abs
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.library.ExerciseEditDraft
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.BODYWEIGHT_FRACTION_TIERS
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MuscleCreditTier
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.ui.components.displayName

/** Pure form mapping, validation, and version-impact helpers for View 29. */
internal object ExerciseEditorValidation {

  private const val MIN_SYSTEMIC_COST = 0.5
  private const val MAX_SYSTEMIC_COST = 2.0

  fun defaultUnitClassFor(anchor: AnchorDimension): AnchorUnitClass = when (anchor) {
    AnchorDimension.WEIGHT -> AnchorUnitClass.MASS_KG
    AnchorDimension.PRESSURE -> AnchorUnitClass.PRESSURE_PSI
    AnchorDimension.INTENSITY -> AnchorUnitClass.INTENSITY_DIAL
    AnchorDimension.REPS -> AnchorUnitClass.REPS_COUNT
    AnchorDimension.DURATION -> AnchorUnitClass.DURATION_S
    AnchorDimension.DISTANCE -> AnchorUnitClass.DISTANCE_M
    AnchorDimension.SPEED -> AnchorUnitClass.SPEED_MPS
    AnchorDimension.INCLINE -> AnchorUnitClass.INCLINE_PCT
    AnchorDimension.TEMPO -> AnchorUnitClass.DURATION_S
  }

  fun toPercentStrings(
    shares: Map<MuscleSubRegion, Double>,
    group: MajorMuscleGroup,
  ): Map<MuscleSubRegion, String> {
    val effective = if (shares.isEmpty()) MuscleSubRegion.defaultSharesForGroup(group) else shares
    return effective.mapValues { (_, v) -> (v * 100.0).roundToInt().toString() }
  }

  fun parseSubRegionPercentages(
    subMap: Map<MuscleSubRegion, String>,
    groupLabel: String,
  ): Pair<Map<MuscleSubRegion, Double>?, String?> {
    val parsed = LinkedHashMap<MuscleSubRegion, Double>()
    for ((sub, raw) in subMap) {
      val pct = raw.trim().toDoubleOrNull()
      if (pct == null || !pct.isFinite() || pct < 0.0) {
        return null to "Enter valid non-negative percentages for $groupLabel."
      }
      parsed[sub] = pct
    }
    val sumPct = parsed.values.sum()
    if (abs(sumPct - 100.0) > 0.5) {
      return null to "Sub-region shares for $groupLabel sum to ${sumPct.roundToInt()}% (must be 100%)."
    }
    return parsed.mapValues { (_, pct) -> pct / 100.0 } to null
  }

  fun buildSubRegionShares(
    content: ExerciseEditorContent,
  ): Pair<Map<MajorMuscleGroup, Map<MuscleSubRegion, Double>>, Map<MajorMuscleGroup, String>> {
    val sharesByGroup = LinkedHashMap<MajorMuscleGroup, Map<MuscleSubRegion, Double>>()
    val errors = LinkedHashMap<MajorMuscleGroup, String>()
    val selectedFamily = content.families.firstOrNull { it.id == content.familyId }

    for (muscle in content.muscleWeights.keys) {
      val isPrimary = abs((content.muscleWeights[muscle] ?: 0.0) - 1.0) <= 1e-6
      if (isPrimary && !content.isCustomSubRegionsEnabled && selectedFamily?.primaryMuscle == muscle) {
        sharesByGroup[muscle] = selectedFamily.defaultSubRegionShares
        continue
      }
      val subMap = content.subRegionPercentages[muscle]
      if (subMap.isNullOrEmpty()) {
        sharesByGroup[muscle] = if (selectedFamily?.primaryMuscle == muscle) {
          selectedFamily.defaultSubRegionShares
        } else {
          MuscleSubRegion.defaultSharesForGroup(muscle)
        }
        continue
      }
      val (shares, err) = parseSubRegionPercentages(subMap, muscle.name)
      if (err != null) {
        errors[muscle] = err
      } else if (shares != null) {
        sharesByGroup[muscle] = shares
      }
    }
    return sharesByGroup to errors
  }

  fun resolveProfile(content: ExerciseEditorContent): MeasurementProfile {
    val matched = MeasurementProfile.STANDARD_PROFILES.firstOrNull { std ->
      std.anchorDimension == content.anchorDimension &&
        std.anchorUnitClass == content.anchorUnitClass &&
        std.reactiveDimension == content.reactiveDimension &&
        std.pinnedTrackedDimensions.toSet() == content.pinnedTrackedDimensions
    }
    return matched ?: MeasurementProfile(
      id = content.selectedProfileId.ifBlank { "CUSTOM" },
      name = "${content.anchorDimension} × ${content.reactiveDimension}",
      anchorDimension = content.anchorDimension,
      anchorUnitClass = content.anchorUnitClass,
      reactiveDimension = content.reactiveDimension,
      pinnedTrackedDimensions = content.pinnedTrackedDimensions.toList(),
    )
  }

  fun validate(content: ExerciseEditorContent): Pair<ExerciseEditDraft?, EditorValidationErrors> {
    val nameErr = if (content.canonicalName.trim().isEmpty()) "Exercise name is required." else null

    val primaries = content.muscleWeights.filterValues { abs(it - 1.0) <= 1e-6 }.keys
    val allTiersValid = content.muscleWeights.values.all { MuscleCreditTier.fromWeight(it) != null }
    val family = content.families.firstOrNull { it.id == content.familyId }

    val musclesErr = when {
      content.muscleWeights.isEmpty() || primaries.size != 1 ->
        "Select strictly one Primary muscle (1.0x)."
      !allTiersValid ->
        "Muscle credits must be Primary (1.0x), Synergist (0.5x), or Stabilizer (0.25x)."
      family != null && primaries.single() != family.primaryMuscle ->
        "Primary muscle (${primaries.single().displayName}) must match family's primary muscle (${family.primaryMuscle.displayName})."
      else -> null
    }

    val (subShares, subErrors) = buildSubRegionShares(content)
    val profile = resolveProfile(content)
    val profileErr = if (profile.anchorDimension.toMetricDimension() == profile.reactiveDimension.toMetricDimension()) {
      "Anchor and Reactive dimensions cannot be identical."
    } else null

    val systemic = content.systemicCostInput.trim().toDoubleOrNull()
    val systemicErr = if (systemic == null || !systemic.isFinite() ||
      systemic < MIN_SYSTEMIC_COST || systemic > MAX_SYSTEMIC_COST
    ) {
      "Systemic cost factor must be between $MIN_SYSTEMIC_COST and $MAX_SYSTEMIC_COST."
    } else null

    val restErr = if (content.defaultRestSeconds != null && content.defaultRestSeconds < 0) {
      "Rest seconds must be >= 0."
    } else null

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

    val bwFrac = BODYWEIGHT_FRACTION_TIERS.minByOrNull { abs(it - content.bodyweightFraction) } ?: 0.0
    val draft = ExerciseEditDraft(
      exerciseId = content.exerciseId,
      canonicalName = content.canonicalName.trim(),
      synonyms = synonyms,
      movementVerb = content.movementVerb,
      equipmentType = content.equipmentType,
      defaultLoadMode = content.defaultLoadMode,
      bodyweightFraction = bwFrac,
      fixtures = content.fixtures.sortedBy { it.ordinal },
      isHidden = content.isHidden,
      setupNotes = content.setupNotes.trim().takeIf { it.isNotEmpty() },
      defaultRestSeconds = content.defaultRestSeconds,
      defaultStationPresetId = content.defaultStationPresetId,
      familyId = family!!.id,
      majorSubregionRatios = MajorSubregionRatios(
        majorWeights = content.muscleWeights,
        subRegionShares = subShares,
      ),
      measurementProfile = profile,
      preferredSpeedUnit = if (profile.anchorDimension == AnchorDimension.SPEED) content.preferredSpeedUnit else null,
      systemicCostFactor = systemic!!,
      defaultImplementCount = content.defaultImplementCount.coerceIn(1, 2),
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
    val currentProfile = resolveProfile(content)
    val currentSystemic = content.systemicCostInput.trim().toDoubleOrNull()
    val origEx = content.originalExercise

    val ratiosChanged = !ratiosEquivalent(orig.majorSubregionRatios, currentRatios)
    val profileChanged = orig.measurementProfile != currentProfile
    val familyChanged = content.familyId != null && orig.familyId != content.familyId
    val systemicChanged = currentSystemic != null && abs(orig.systemicCostFactor - currentSystemic) > 1e-6
    val loadModeChanged = origEx != null && origEx.defaultLoadMode != content.defaultLoadMode
    val bwChanged = origEx != null && abs(origEx.bodyweightFraction - content.bodyweightFraction) > 1e-6
    val implementCountChanged = origEx != null && origEx.defaultImplementCount != content.defaultImplementCount

    if (!ratiosChanged &&
      !profileChanged &&
      !familyChanged &&
      !systemicChanged &&
      !loadModeChanged &&
      !bwChanged &&
      !implementCountChanged
    ) {
      return null
    }

    val nextNum = (versions.maxOfOrNull { it.versionNum } ?: orig.versionNum) + 1
    val oldLoadScale = origEx?.let {
      it.defaultImplementCount.toDouble() / it.defaultLoadMode.activeLimbDivisor
    }
    val newLoadScale = content.defaultImplementCount.toDouble() / content.defaultLoadMode.activeLimbDivisor
    val limbDivisorChanged = oldLoadScale != null && abs(oldLoadScale - newLoadScale) > 1e-6
    val resets = orig.measurementProfile.anchorUnitClass != content.anchorUnitClass ||
      familyChanged ||
      limbDivisorChanged ||
      bwChanged
    val midNote = if (content.isMidWorkout) " (applies to future/unlogged sets only)" else ""
    val calibNote = if (resets) {
      "Calibration will reset (Anchor unit class, Family, Load Mode, or Bodyweight fraction changed)."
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

  private fun ratiosEquivalent(
    a: MajorSubregionRatios,
    b: MajorSubregionRatios,
  ): Boolean {
    if (a.majorWeights.keys != b.majorWeights.keys) return false
    for (muscle in a.majorWeights.keys) {
      if (abs((a.majorWeights[muscle] ?: 0.0) - (b.majorWeights[muscle] ?: 0.0)) > 1e-6) return false
      val aSub = a.effectiveSubRegionShares(muscle)
      val bSub = b.effectiveSubRegionShares(muscle)
      if (aSub.keys != bSub.keys) return false
      for (sub in aSub.keys) {
        if (abs((aSub[sub] ?: 0.0) - (bSub[sub] ?: 0.0)) > 1e-6) return false
      }
    }
    return true
  }
}
