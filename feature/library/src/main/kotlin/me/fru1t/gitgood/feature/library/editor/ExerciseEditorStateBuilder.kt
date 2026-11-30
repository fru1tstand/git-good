package me.fru1t.gitgood.feature.library.editor

import me.fru1t.gitgood.core.contracts.library.ExerciseDetail
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.StationPreset

/** Builds initial state and handles pure form-field state transitions for View 29. */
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
      val pctMap = ver.majorSubregionRatios.majorWeights.keys.associateWith { group ->
        ExerciseEditorValidation.toPercentStrings(
          ver.majorSubregionRatios.effectiveSubRegionShares(group),
          group,
        )
      }
      return ExerciseEditorContent(
        exerciseId = ex.uuid,
        isMidWorkout = isMidWorkout,
        totalCommitsCount = detail.totalCommitsCount,
        originalActiveVersion = ver,
        canonicalName = ex.canonicalName,
        synonymsInput = ex.synonyms.joinToString(", "),
        movementVerb = ex.movementVerb,
        equipmentType = ex.equipmentType,
        isHidden = ex.isHidden,
        setupNotes = ex.setupNotes.orEmpty(),
        defaultRestSeconds = ex.defaultRestSeconds,
        globalDefaultRestSeconds = globalRest,
        defaultStationPresetId = ex.defaultStationPresetId,
        defaultStationLabel = ex.defaultStationPresetId?.let { id ->
          presets.firstOrNull { it.id == id }?.name
        },
        isBodyweightRelative = ex.isBodyweightRelative,
        familyId = ver.familyId,
        families = families,
        stationPresets = presets,
        muscleWeights = ver.majorSubregionRatios.majorWeights,
        subRegionPercentages = pctMap,
        anchorDimension = ver.measurementProfile.anchorDimension,
        anchorUnitClass = ver.measurementProfile.anchorUnitClass,
        reactiveDimension = ver.measurementProfile.reactiveDimension,
        pinnedTrackedDimensions = ver.measurementProfile.pinnedTrackedDimensions.toSet(),
        systemicCostInput = ver.systemicCostFactor.toString(),
        versionHistory = detail.versions.sortedByDescending { it.versionNum }.map { v ->
          ExerciseEditorValidation.mapVersionRow(v, detail.commitsPerVersionId[v.id] ?: 0, families)
        },
      )
    }

    val initialWeights = seedMuscleId?.let { mapOf(it to 1.0) }.orEmpty()
    val initialPcts = seedMuscleId?.let { m ->
      mapOf(m to ExerciseEditorValidation.toPercentStrings(emptyMap(), m))
    }.orEmpty()
    val defaultFam = families.firstOrNull { it.reactiveDimension == ReactiveDimension.REPS }
      ?: families.firstOrNull()
    return ExerciseEditorContent(
      exerciseId = null,
      isMidWorkout = isMidWorkout,
      canonicalName = seedName.orEmpty(),
      globalDefaultRestSeconds = globalRest,
      familyId = defaultFam?.id,
      families = families,
      stationPresets = presets,
      muscleWeights = initialWeights,
      subRegionPercentages = initialPcts,
      reactiveDimension = defaultFam?.reactiveDimension ?: ReactiveDimension.REPS,
    )
  }

  fun selectFamily(state: ExerciseEditorContent, familyId: String): ExerciseEditorContent {
    val fam = state.families.firstOrNull { it.id == familyId }
    return state.copy(
      familyId = familyId,
      reactiveDimension = fam?.reactiveDimension ?: state.reactiveDimension,
      validationErrors = state.validationErrors.copy(familyError = null, profileError = null),
    )
  }

  fun selectReactiveDimension(
    state: ExerciseEditorContent,
    reactive: ReactiveDimension,
  ): ExerciseEditorContent {
    val currentFamily = state.families.firstOrNull { it.id == state.familyId }
    val nextFamilyId = if (currentFamily?.reactiveDimension == reactive) {
      currentFamily.id
    } else {
      state.families.firstOrNull { it.reactiveDimension == reactive }?.id
    }
    return state.copy(
      reactiveDimension = reactive,
      familyId = nextFamilyId,
      validationErrors = state.validationErrors.copy(profileError = null, familyError = null),
    )
  }

  fun selectMuscleRole(
    state: ExerciseEditorContent,
    muscle: MajorMuscleGroup,
    role: MuscleCreditRole,
  ): ExerciseEditorContent {
    val nextWeights = state.muscleWeights.toMutableMap()
    val nextSubs = state.subRegionPercentages.toMutableMap()
    when (role) {
      MuscleCreditRole.NONE -> {
        nextWeights.remove(muscle)
        nextSubs.remove(muscle)
      }
      MuscleCreditRole.PRIMARY -> {
        nextWeights[muscle] = 1.0
        nextSubs.putIfAbsent(muscle, ExerciseEditorValidation.toPercentStrings(emptyMap(), muscle))
      }
      MuscleCreditRole.SECONDARY -> {
        val existing = nextWeights[muscle]?.takeIf { it in 0.25..0.50 } ?: 0.50
        nextWeights[muscle] = existing
        nextSubs.putIfAbsent(muscle, ExerciseEditorValidation.toPercentStrings(emptyMap(), muscle))
      }
    }
    return state.copy(
      muscleWeights = nextWeights,
      subRegionPercentages = nextSubs,
      validationErrors = state.validationErrors.copy(
        musclesError = null,
        subRegionErrors = state.validationErrors.subRegionErrors - muscle,
      ),
    )
  }

  fun updateSubRegionPercent(
    state: ExerciseEditorContent,
    event: ExerciseEditorUiEvent.SubRegionPercentChanged,
  ): ExerciseEditorContent {
    val currentGroup = state.subRegionPercentages[event.muscle]
      ?: ExerciseEditorValidation.toPercentStrings(emptyMap(), event.muscle)
    val updatedGroup = currentGroup + (event.subRegion to event.text)
    return state.copy(
      subRegionPercentages = state.subRegionPercentages + (event.muscle to updatedGroup),
      validationErrors = state.validationErrors.copy(
        subRegionErrors = state.validationErrors.subRegionErrors - event.muscle,
      ),
    )
  }

  fun togglePinnedDimension(
    state: ExerciseEditorContent,
    dimension: MetricDimension,
  ): ExerciseEditorContent {
    val next = if (dimension in state.pinnedTrackedDimensions) {
      state.pinnedTrackedDimensions - dimension
    } else {
      state.pinnedTrackedDimensions + dimension
    }
    return state.copy(pinnedTrackedDimensions = next)
  }
}
