package me.fru1t.gitgood.tools.sim

import java.util.Locale
import me.fru1t.gitgood.core.contracts.history.FitNotesExerciseMetadata
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension

/** Deterministic classifier creating valid custom [Exercise] + [ExerciseVersion] entries for unmatched FitNotes names. */
internal object SimCatalogClassifier {

  fun buildCustomExercise(
    rawName: String,
    meta: FitNotesExerciseMetadata?,
    isCardio: Boolean,
    familiesById: Map<String, ExerciseFamily>,
    seedFamiliesByDim: Map<ReactiveDimension, List<ExerciseFamily>>,
    createdAtUtc: Long,
  ): Pair<Exercise, ExerciseVersion> {
    val slug = SimCatalogLoader.slugify(rawName)
    val uuid = "sim_custom_$slug"
    val versionId = "${uuid}_v1"
    val lower = "$rawName ${meta?.category.orEmpty()}".lowercase(Locale.ROOT)
    val muscle = inferMajorMuscle(lower, isCardio)
    val verb = inferMovementVerb(lower, isCardio)
    val equipment = inferEquipment(lower, isCardio)
    val reactiveDim = if (isCardio) ReactiveDimension.DURATION else ReactiveDimension.REPS
    val profile = if (isCardio) {
      MeasurementProfile(
        anchorDimension = AnchorDimension.DISTANCE,
        anchorUnitClass = AnchorUnitClass.DISTANCE_M,
        reactiveDimension = ReactiveDimension.DURATION,
      )
    } else {
      MeasurementProfile(
        anchorDimension = AnchorDimension.LOAD,
        anchorUnitClass = AnchorUnitClass.MASS_KG,
        reactiveDimension = ReactiveDimension.REPS,
      )
    }
    val family = seedFamiliesByDim[reactiveDim]?.firstOrNull()
      ?: familiesById.values.firstOrNull { it.reactiveDimension == reactiveDim }
      ?: error("No ExerciseFamily found for reactiveDimension=$reactiveDim in curated catalog")

    val subShares = MuscleSubRegion.defaultSharesForGroup(muscle)
    val ratios = MajorSubregionRatios(
      majorWeights = mapOf(muscle to 1.0),
      subRegionShares = mapOf(muscle to subShares),
    )
    val exercise = Exercise(
      uuid = uuid,
      canonicalName = rawName,
      activeVersionId = versionId,
      movementVerb = verb,
      equipmentType = equipment,
      setupNotes = meta?.notes,
      defaultRestSeconds = meta?.defaultRestSeconds,
      isBodyweightRelative = equipment == EquipmentType.BODYWEIGHT,
      createdAtUtc = createdAtUtc,
    )
    val version = ExerciseVersion(
      id = versionId,
      exerciseId = uuid,
      versionNum = 1,
      majorSubregionRatios = ratios,
      measurementProfile = profile,
      familyId = family.id,
      systemicCostFactor = if (verb == MovementVerb.COMPOUND || muscle == MajorMuscleGroup.LEGS) 1.2 else 1.0,
      createdAtUtc = createdAtUtc,
    )
    return exercise to version
  }

  private fun inferMajorMuscle(text: String, isCardio: Boolean): MajorMuscleGroup = when {
    isCardio || "run" in text || "cycle" in text || "bike" in text || "cardio" in text -> MajorMuscleGroup.CARDIO
    "chest" in text || "bench" in text || "pec" in text || "push up" in text -> MajorMuscleGroup.CHEST
    "back" in text || "row" in text || "lat" in text || "pull" in text || "chin" in text -> MajorMuscleGroup.BACK
    "shoulder" in text || "delt" in text || "ohp" in text || "raise" in text -> MajorMuscleGroup.SHOULDERS
    "bicep" in text || "curl" in text -> MajorMuscleGroup.BICEPS
    "tricep" in text || "skull" in text || "pushdown" in text || "dip" in text -> MajorMuscleGroup.TRICEPS
    "forearm" in text || "wrist" in text || "grip" in text -> MajorMuscleGroup.FOREARMS
    "abs" in text || "core" in text || "plank" in text || "crunch" in text -> MajorMuscleGroup.CORE
    "leg" in text || "squat" in text || "lunge" in text || "deadlift" in text || "calf" in text -> MajorMuscleGroup.LEGS
    else -> MajorMuscleGroup.LEGS
  }

  private fun inferMovementVerb(text: String, isCardio: Boolean): MovementVerb = when {
    isCardio -> MovementVerb.CONDITIONING
    "squat" in text || "deadlift" in text -> MovementVerb.COMPOUND
    "press" in text || "bench" in text || "dip" in text -> MovementVerb.PRESS
    "row" in text -> MovementVerb.ROW
    "pulldown" in text || "pull up" in text || "chin up" in text -> MovementVerb.PULLDOWN
    "fly" in text -> MovementVerb.FLY
    "curl" in text -> MovementVerb.CURL
    "extension" in text || "pushdown" in text -> MovementVerb.EXTENSION
    "raise" in text -> MovementVerb.RAISE
    else -> MovementVerb.COMPOUND
  }

  private fun inferEquipment(text: String, isCardio: Boolean): EquipmentType = when {
    isCardio -> EquipmentType.CARDIO_MACHINE
    "dumbbell" in text || " db " in " $text " -> EquipmentType.DUMBBELL
    "cable" in text -> EquipmentType.CABLE
    "machine" in text -> EquipmentType.MACHINE
    "smith" in text -> EquipmentType.SMITH_MACHINE
    "ez" in text -> EquipmentType.EZ_BAR
    "kettlebell" in text || " kb " in " $text " -> EquipmentType.KETTLEBELL
    "barbell" in text || "bench" in text || "squat" in text || "deadlift" in text -> EquipmentType.BARBELL
    "band" in text -> EquipmentType.BAND
    "bodyweight" in text || "pull up" in text || "push up" in text -> EquipmentType.BODYWEIGHT
    else -> EquipmentType.OTHER
  }
}
