package me.fru1t.gitgood.feature.library.editor

import kotlin.math.abs
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension

/** Pure field-level state transition helpers for [ExerciseEditorViewModel]. */
internal object ExerciseEditorStateTransitions {

  fun selectMeasurementProfile(
    state: ExerciseEditorContent,
    profile: MeasurementProfile,
  ): ExerciseEditorContent {
    val currentFamily = state.families.firstOrNull { it.id == state.familyId }
    val nextFamily = if (currentFamily?.reactiveDimension == profile.reactiveDimension) {
      currentFamily
    } else {
      val primary = state.muscleWeights.entries.firstOrNull { abs(it.value - 1.0) <= 1e-6 }?.key
      state.families.firstOrNull {
        it.reactiveDimension == profile.reactiveDimension && (primary == null || it.primaryMuscle == primary)
      } ?: state.families.firstOrNull { it.reactiveDimension == profile.reactiveDimension }
    }
    return state.copy(
      selectedProfileId = profile.id,
      anchorDimension = profile.anchorDimension,
      anchorUnitClass = profile.anchorUnitClass,
      reactiveDimension = profile.reactiveDimension,
      pinnedTrackedDimensions = profile.pinnedTrackedDimensions.toSet(),
      familyId = nextFamily?.id ?: state.familyId,
      validationErrors = state.validationErrors.copy(profileError = null, familyError = null),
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
      selectedProfileId = "CUSTOM",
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
    val selectedFamily = state.families.firstOrNull { it.id == state.familyId }
    when (role) {
      MuscleCreditRole.NONE -> {
        nextWeights.remove(muscle)
        nextSubs.remove(muscle)
      }
      MuscleCreditRole.PRIMARY -> {
        nextWeights.entries
          .filter { it.key != muscle && abs(it.value - 1.0) <= 1e-6 }
          .map { it.key }
          .forEach { prevPrimary -> nextWeights[prevPrimary] = 0.5 }
        nextWeights[muscle] = 1.0
        val defaultShares = if (selectedFamily?.primaryMuscle == muscle) {
          selectedFamily.defaultSubRegionShares
        } else {
          emptyMap()
        }
        nextSubs.putIfAbsent(muscle, ExerciseEditorValidation.toPercentStrings(defaultShares, muscle))
      }
      MuscleCreditRole.SYNERGIST -> {
        nextWeights[muscle] = 0.5
        nextSubs.putIfAbsent(muscle, ExerciseEditorValidation.toPercentStrings(emptyMap(), muscle))
      }
      MuscleCreditRole.STABILIZER -> {
        nextWeights[muscle] = 0.25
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

  fun toggleCustomSubRegions(
    state: ExerciseEditorContent,
    enabled: Boolean,
  ): ExerciseEditorContent {
    val primary = state.muscleWeights.entries.firstOrNull { abs(it.value - 1.0) <= 1e-6 }?.key
    val selectedFamily = state.families.firstOrNull { it.id == state.familyId }
    val nextSubs = if (!enabled && primary != null && selectedFamily?.primaryMuscle == primary) {
      state.subRegionPercentages + (
        primary to ExerciseEditorValidation.toPercentStrings(selectedFamily.defaultSubRegionShares, primary)
      )
    } else {
      state.subRegionPercentages
    }
    return state.copy(
      isCustomSubRegionsEnabled = enabled,
      subRegionPercentages = nextSubs,
      validationErrors = if (!enabled && primary != null) {
        state.validationErrors.copy(subRegionErrors = state.validationErrors.subRegionErrors - primary)
      } else {
        state.validationErrors
      },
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
      isCustomSubRegionsEnabled = true,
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
    return state.copy(selectedProfileId = "CUSTOM", pinnedTrackedDimensions = next)
  }

  fun selectNewFamilyPrimaryMuscle(
    state: ExerciseEditorContent,
    muscle: MajorMuscleGroup,
  ): ExerciseEditorContent = state.copy(
    newFamilyPrimaryMuscle = muscle,
    newFamilySubRegionPercentages = ExerciseEditorValidation.toPercentStrings(emptyMap(), muscle),
    newFamilyError = null,
  )

  fun updateNewFamilySubRegionPercent(
    state: ExerciseEditorContent,
    subRegion: MuscleSubRegion,
    text: String,
  ): ExerciseEditorContent = state.copy(
    newFamilySubRegionPercentages = state.newFamilySubRegionPercentages + (subRegion to text),
    newFamilyError = null,
  )
}
