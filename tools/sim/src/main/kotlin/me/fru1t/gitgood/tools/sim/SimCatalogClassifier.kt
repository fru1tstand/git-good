package me.fru1t.gitgood.tools.sim

import java.util.Locale
import me.fru1t.gitgood.core.contracts.history.FitNotesExerciseMetadata
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.LoadMode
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
    val profile = inferMeasurementProfile(meta?.exerciseTypeId, isCardio)
    val reactiveDim = profile.reactiveDimension

    val family = seedFamiliesByDim[reactiveDim]
      ?.firstOrNull { it.primaryMuscle == muscle }
      ?: seedFamiliesByDim[reactiveDim]?.firstOrNull()
      ?: familiesById.values.firstOrNull { it.reactiveDimension == reactiveDim }
      ?: error("No ExerciseFamily found for reactiveDimension=$reactiveDim in default catalog")

    // Keep majorWeights primary aligned with family.primaryMuscle so validation invariants hold.
    val primaryMuscle = family.primaryMuscle
    val subShares = MuscleSubRegion.defaultSharesForGroup(primaryMuscle)
    val ratios = MajorSubregionRatios(
      majorWeights = mapOf(primaryMuscle to 1.0),
      subRegionShares = mapOf(primaryMuscle to subShares),
    )
    val loadMode = inferLoadMode(lower, equipment, isCardio)
    val bodyweightFraction = inferBodyweightFraction(lower, equipment)

    val exercise = Exercise(
      uuid = uuid,
      canonicalName = rawName,
      activeVersionId = versionId,
      movementVerb = verb,
      equipmentType = equipment,
      defaultLoadMode = loadMode,
      bodyweightFraction = bodyweightFraction,
      setupNotes = meta?.notes,
      defaultRestSeconds = meta?.defaultRestSeconds ?: 90,
      createdAtUtc = createdAtUtc,
    )
    val version = ExerciseVersion(
      id = versionId,
      exerciseId = uuid,
      versionNum = 1,
      majorSubregionRatios = ratios,
      measurementProfile = profile,
      familyId = family.id,
      systemicCostFactor = if (verb == MovementVerb.COMPOUND || primaryMuscle == MajorMuscleGroup.LEGS) 1.2 else 1.0,
      createdAtUtc = createdAtUtc,
    )
    return exercise to version
  }

  private fun inferMeasurementProfile(exerciseTypeId: Int?, isCardio: Boolean): MeasurementProfile =
    when (exerciseTypeId) {
      1 -> MeasurementProfile.P10
      3, 9 -> MeasurementProfile.P02
      5 -> MeasurementProfile.P12
      else -> if (isCardio) MeasurementProfile.P10 else MeasurementProfile.P01
    }

  private fun inferLoadMode(
    text: String,
    equipment: EquipmentType,
    isCardio: Boolean,
  ): LoadMode = when {
    isCardio -> LoadMode.WHOLE_BODY
    "1-hand" in text || "1-arm" in text || "one arm" in text || "single arm" in text ||
      "1-leg" in text || "single leg" in text || "split squat" in text || "lunge" in text ->
      LoadMode.INDEPENDENT_PER_SIDE
    equipment == EquipmentType.DUMBBELL || equipment == EquipmentType.KETTLEBELL ->
      LoadMode.SYMMETRIC_PER_SIDE
    else -> LoadMode.COMBINED_BILATERAL
  }

  private fun inferBodyweightFraction(text: String, equipment: EquipmentType): Double {
    if (equipment != EquipmentType.BODYWEIGHT) return 0.0
    return when {
      "push up" in text || "pushup" in text || "plank" in text || "extension" in text ||
        "inverted row" in text || "climber" in text -> 0.65
      "crunch" in text || "leg raise" in text || "knee raise" in text || "twist" in text -> 0.3
      else -> 1.0
    }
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
    isCardio -> when {
      "bike" in text || "cycle" in text -> EquipmentType.STATIONARY_BIKE
      "row" in text -> EquipmentType.ROWING_MACHINE
      "ski" in text -> EquipmentType.SKI_MACHINE
      "elliptical" in text -> EquipmentType.ELLIPTICAL
      "stair" in text -> EquipmentType.STAIR_CLIMBER
      else -> EquipmentType.TREADMILL
    }
    "dumbbell" in text || " db " in " $text " -> EquipmentType.DUMBBELL
    "cable" in text -> EquipmentType.CABLE
    "plate-loaded" in text || "plate loaded" in text || "hammer strength" in text ->
      EquipmentType.PLATE_LOADED_MACHINE
    "pneumatic" in text || "keiser" in text -> EquipmentType.PNEUMATIC_MACHINE
    "machine" in text -> EquipmentType.PIN_STACK_MACHINE
    "smith" in text -> EquipmentType.SMITH_MACHINE
    "ez" in text -> EquipmentType.EZ_BAR
    "kettlebell" in text || " kb " in " $text " -> EquipmentType.KETTLEBELL
    "barbell" in text || "bench" in text || "squat" in text || "deadlift" in text -> EquipmentType.BARBELL
    "band" in text -> EquipmentType.BAND
    "bodyweight" in text || "pull up" in text || "push up" in text -> EquipmentType.BODYWEIGHT
    else -> EquipmentType.OTHER
  }
}
