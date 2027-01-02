package me.fru1t.gitgood.feature.history.common

import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem

/** Shared builder aligning View 22 & View 23 [StationSnapshot] creation with hardware-only presets. */
internal object HistoryStationSnapshotHelper {

  fun build(
    exercise: Exercise,
    activeVersion: ExerciseVersion,
    defaultPreset: StationPreset?,
    unitSystem: UnitSystem,
  ): StationSnapshot {
    val preferredUnit = when (activeVersion.measurementProfile.anchorUnitClass) {
      AnchorUnitClass.MASS_KG -> if (unitSystem == UnitSystem.METRIC) InputUnit.KG else InputUnit.LB
      AnchorUnitClass.PRESSURE_PSI -> InputUnit.PSI
      AnchorUnitClass.INTENSITY_DIAL -> InputUnit.INTENSITY
      else -> if (unitSystem == UnitSystem.METRIC) InputUnit.KG else InputUnit.LB
    }
    if (defaultPreset != null) {
      val resolvedUnit = if (preferredUnit in defaultPreset.stepsByUnit) {
        preferredUnit
      } else {
        defaultPreset.stepsByUnit.keys.firstOrNull() ?: preferredUnit
      }
      val steps = defaultPreset.stepsFor(resolvedUnit)
      return StationSnapshot(
        presetId = defaultPreset.id,
        presetName = defaultPreset.name,
        pulleyRatio = defaultPreset.pulleyRatio,
        implementCount = exercise.defaultImplementCount,
        loadMode = exercise.defaultLoadMode,
        bodyweightFraction = exercise.bodyweightFraction,
        baseWeightSi = defaultPreset.baseWeightSi,
        incrementStep = steps.fine,
        largeIncrementStep = steps.large,
        inputUnit = resolvedUnit,
      )
    }
    val defaultStep = when (preferredUnit) {
      InputUnit.LB -> 5.0
      InputUnit.KG -> 2.5
      InputUnit.PSI -> 5.0
      InputUnit.INTENSITY -> 1.0
    }
    return StationSnapshot(
      pulleyRatio = 1.0,
      implementCount = exercise.defaultImplementCount,
      loadMode = exercise.defaultLoadMode,
      bodyweightFraction = exercise.bodyweightFraction,
      baseWeightSi = 0.0,
      incrementStep = defaultStep,
      largeIncrementStep = null,
      inputUnit = preferredUnit,
    )
  }
}
