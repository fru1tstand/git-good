package me.fru1t.gitgood.feature.library.editor

import kotlin.math.abs
import me.fru1t.gitgood.core.contracts.library.ExerciseDetail
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.StationPreset

/** Builds initial state and handles family selection for View 29. */
internal object ExerciseEditorStateBuilder {

  fun buildInitialContent(
    detail: ExerciseDetail?,
    seedName: String?,
    seedMuscleId: MajorMuscleGroup?,
    isMidWorkout: Boolean,
    families: List<ExerciseFamily>,
    presets: List<StationPreset>,
    globalRest: Int,
  ): ExerciseEditorContent {
    if (detail != null) {
      val ex = detail.exercise
      val ver = detail.activeVersion
      val fam = detail.family
      val primary = ver.majorSubregionRatios.primaryMuscleOrNull() ?: fam.primaryMuscle
      val storedPrimarySubs = ver.majorSubregionRatios.subRegionShares[primary]
      val hasCustomPrimarySubs = storedPrimarySubs != null && storedPrimarySubs.any { (k, v) ->
        abs((fam.defaultSubRegionShares[k] ?: 0.0) - v) > 1e-3
      }
      val pctMap = ver.majorSubregionRatios.majorWeights.keys.associateWith { group ->
        val fallback = if (group == fam.primaryMuscle) fam.defaultSubRegionShares else emptyMap()
        val effective = ver.majorSubregionRatios.subRegionShares[group]?.takeIf { it.isNotEmpty() } ?: fallback
        ExerciseEditorValidation.toPercentStrings(effective, group)
      }
      val matchedStd = MeasurementProfile.STANDARD_PROFILES.firstOrNull { std ->
        std.anchorDimension == ver.measurementProfile.anchorDimension &&
          std.anchorUnitClass == ver.measurementProfile.anchorUnitClass &&
          std.reactiveDimension == ver.measurementProfile.reactiveDimension &&
          std.pinnedTrackedDimensions == ver.measurementProfile.pinnedTrackedDimensions
      }
      return ExerciseEditorContent(
        exerciseId = ex.uuid,
        isMidWorkout = isMidWorkout,
        totalCommitsCount = detail.totalCommitsCount,
        originalExercise = ex,
        originalActiveVersion = ver,
        canonicalName = ex.canonicalName,
        synonymsInput = ex.synonyms.joinToString(", "),
        movementVerb = ex.movementVerb,
        equipmentType = ex.equipmentType,
        defaultLoadMode = ex.defaultLoadMode,
        defaultImplementCount = ex.defaultImplementCount.coerceIn(1, 2),
        bodyweightFraction = ex.bodyweightFraction,
        fixtures = ex.fixtures.toSet(),
        isHidden = ex.isHidden,
        setupNotes = ex.setupNotes.orEmpty(),
        defaultRestSeconds = ex.defaultRestSeconds,
        globalDefaultRestSeconds = globalRest,
        defaultStationPresetId = ex.defaultStationPresetId,
        defaultStationLabel = ex.defaultStationPresetId?.let { id ->
          presets.firstOrNull { it.id == id }?.name
        },
        needsStationDefaultPrompt = ex.needsStationDefaultPrompt,
        familyId = ver.familyId,
        families = families,
        stationPresets = presets,
        muscleWeights = ver.majorSubregionRatios.majorWeights,
        subRegionPercentages = pctMap,
        isCustomSubRegionsEnabled = hasCustomPrimarySubs,
        selectedProfileId = matchedStd?.id ?: ver.measurementProfile.id,
        anchorDimension = ver.measurementProfile.anchorDimension,
        anchorUnitClass = ver.measurementProfile.anchorUnitClass,
        reactiveDimension = ver.measurementProfile.reactiveDimension,
        preferredSpeedUnit = ex.preferredSpeedUnit,
        pinnedTrackedDimensions = ver.measurementProfile.pinnedTrackedDimensions.toSet(),
        isCustomProfileExpanded = matchedStd == null,
        systemicCostInput = ver.systemicCostFactor.toString(),
        versionHistory = detail.versions.sortedByDescending { it.versionNum }.map { v ->
          ExerciseEditorSupport.mapVersionRow(v, detail.commitsPerVersionId[v.id] ?: 0, families)
        },
      )
    }

    val defaultFam = seedMuscleId?.let { m ->
      families.firstOrNull { it.primaryMuscle == m && it.reactiveDimension == ReactiveDimension.REPS }
        ?: families.firstOrNull { it.primaryMuscle == m }
    } ?: families.firstOrNull { it.reactiveDimension == ReactiveDimension.REPS }
      ?: families.firstOrNull()

    val initialPrimary = seedMuscleId ?: defaultFam?.primaryMuscle
    val initialWeights = initialPrimary?.let { mapOf(it to 1.0) }.orEmpty()
    val initialPcts = initialPrimary?.let { m ->
      val shares = if (defaultFam?.primaryMuscle == m) defaultFam.defaultSubRegionShares else emptyMap()
      mapOf(m to ExerciseEditorValidation.toPercentStrings(shares, m))
    }.orEmpty()
    val initialProfile = MeasurementProfile.STANDARD_PROFILES.firstOrNull {
      it.reactiveDimension == (defaultFam?.reactiveDimension ?: ReactiveDimension.REPS)
    } ?: MeasurementProfile.P01

    return ExerciseEditorContent(
      exerciseId = null,
      isMidWorkout = isMidWorkout,
      canonicalName = seedName.orEmpty(),
      defaultRestSeconds = 90,
      globalDefaultRestSeconds = globalRest,
      familyId = defaultFam?.id,
      families = families,
      stationPresets = presets,
      muscleWeights = initialWeights,
      subRegionPercentages = initialPcts,
      selectedProfileId = initialProfile.id,
      anchorDimension = initialProfile.anchorDimension,
      anchorUnitClass = initialProfile.anchorUnitClass,
      reactiveDimension = initialProfile.reactiveDimension,
      pinnedTrackedDimensions = initialProfile.pinnedTrackedDimensions.toSet(),
      newFamilyPrimaryMuscle = initialPrimary ?: MajorMuscleGroup.CHEST,
      newFamilySubRegionPercentages = ExerciseEditorValidation.toPercentStrings(
        emptyMap(),
        initialPrimary ?: MajorMuscleGroup.CHEST,
      ),
    )
  }

  fun selectFamily(state: ExerciseEditorContent, familyId: String): ExerciseEditorContent {
    val fam = state.families.firstOrNull { it.id == familyId } ?: return state.copy(familyId = familyId)
    val nextProfile = if (state.reactiveDimension == fam.reactiveDimension) {
      null
    } else {
      MeasurementProfile.STANDARD_PROFILES.firstOrNull { it.reactiveDimension == fam.reactiveDimension }
    }

    val nextWeights = state.muscleWeights.toMutableMap()
    val currentPrimary = nextWeights.entries.firstOrNull { abs(it.value - 1.0) <= 1e-6 }?.key
    if (currentPrimary != fam.primaryMuscle) {
      if (currentPrimary != null) {
        nextWeights[currentPrimary] = 0.5
      }
      nextWeights[fam.primaryMuscle] = 1.0
    }

    val nextSubs = state.subRegionPercentages.toMutableMap()
    if (!state.isCustomSubRegionsEnabled) {
      nextSubs[fam.primaryMuscle] = ExerciseEditorValidation.toPercentStrings(
        fam.defaultSubRegionShares,
        fam.primaryMuscle,
      )
    } else {
      nextSubs.putIfAbsent(
        fam.primaryMuscle,
        ExerciseEditorValidation.toPercentStrings(fam.defaultSubRegionShares, fam.primaryMuscle),
      )
    }

    return state.copy(
      familyId = familyId,
      reactiveDimension = fam.reactiveDimension,
      selectedProfileId = nextProfile?.id ?: state.selectedProfileId,
      anchorDimension = nextProfile?.anchorDimension ?: state.anchorDimension,
      anchorUnitClass = nextProfile?.anchorUnitClass ?: state.anchorUnitClass,
      pinnedTrackedDimensions = nextProfile?.pinnedTrackedDimensions?.toSet() ?: state.pinnedTrackedDimensions,
      muscleWeights = nextWeights,
      subRegionPercentages = nextSubs,
      validationErrors = state.validationErrors.copy(
        familyError = null,
        profileError = null,
        musclesError = null,
      ),
    )
  }
}
