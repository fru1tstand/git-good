package me.fru1t.gitgood.engine.prediction

import me.fru1t.gitgood.core.contracts.workout.CatalogExerciseInput
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot

/** Synthetic pure-JVM test fixtures for `:engine:prediction`. */
internal object PredictionTestFixtures {
  val kgStation = StationSnapshot(
    presetId = "st-kg",
    presetName = "Barbell KG",
    pulleyRatio = 1.0,
    implementCount = 1,
    loadMode = LoadMode.COMBINED_BILATERAL,
    bodyweightFraction = 0.0,
    baseWeightSi = 0.0,
    incrementStep = 2.5,
    inputUnit = InputUnit.KG,
  )

  val lbStation = StationSnapshot(
    presetId = "st-lb",
    presetName = "Barbell LB",
    pulleyRatio = 1.0,
    implementCount = 1,
    loadMode = LoadMode.COMBINED_BILATERAL,
    bodyweightFraction = 0.0,
    baseWeightSi = 0.0,
    incrementStep = 5.0,
    inputUnit = InputUnit.LB,
  )

  val dbPairKgStation = StationSnapshot(
    presetId = "st-db-pair-kg",
    presetName = "Dumbbell Pair KG",
    pulleyRatio = 1.0,
    implementCount = 2,
    loadMode = LoadMode.SYMMETRIC_PER_SIDE,
    bodyweightFraction = 0.0,
    baseWeightSi = 0.0,
    incrementStep = 1.0,
    inputUnit = InputUnit.KG,
  )

  val dbSingleKgStation = StationSnapshot(
    presetId = "st-db-single-kg",
    presetName = "Single Dumbbell KG",
    pulleyRatio = 1.0,
    implementCount = 1,
    loadMode = LoadMode.INDEPENDENT_PER_SIDE,
    bodyweightFraction = 0.0,
    baseWeightSi = 0.0,
    incrementStep = 1.0,
    inputUnit = InputUnit.KG,
  )

  fun exercise(
    id: String = "ex-1",
    name: String = "Synthetic Bench Press",
    verb: MovementVerb = MovementVerb.PRESS,
    equipment: EquipmentType = EquipmentType.BARBELL,
    defaultLoadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
    bodyweightFraction: Double = 0.0,
    isHidden: Boolean = false,
    defaultRestSeconds: Int? = 120,
  ): Exercise = Exercise(
    uuid = id,
    canonicalName = name,
    activeVersionId = "$id-v1",
    movementVerb = verb,
    equipmentType = equipment,
    defaultLoadMode = defaultLoadMode,
    bodyweightFraction = bodyweightFraction,
    isHidden = isHidden,
    defaultRestSeconds = defaultRestSeconds,
    createdAtUtc = 1_000L,
  )

  fun version(
    exerciseId: String = "ex-1",
    familyId: String = "fam-press",
    majorWeights: Map<MajorMuscleGroup, Double> = mapOf(MajorMuscleGroup.CHEST to 1.0),
    subRegionShares: Map<MajorMuscleGroup, Map<MuscleSubRegion, Double>> = emptyMap(),
    anchorDimension: AnchorDimension = AnchorDimension.WEIGHT,
    anchorUnitClass: AnchorUnitClass = AnchorUnitClass.MASS_KG,
    reactiveDimension: ReactiveDimension = ReactiveDimension.REPS,
    profile: MeasurementProfile? = null,
  ): ExerciseVersion = ExerciseVersion(
    id = "$exerciseId-v1",
    exerciseId = exerciseId,
    versionNum = 1,
    majorSubregionRatios = MajorSubregionRatios(
      majorWeights = majorWeights,
      subRegionShares = subRegionShares,
    ),
    measurementProfile = profile ?: MeasurementProfile(
      anchorDimension = anchorDimension,
      anchorUnitClass = anchorUnitClass,
      reactiveDimension = reactiveDimension,
    ),
    familyId = familyId,
    systemicCostFactor = 1.0,
    createdAtUtc = 1_000L,
  )

  fun catalogEntry(
    id: String,
    name: String,
    familyId: String = "fam-$id",
    verb: MovementVerb = MovementVerb.COMPOUND,
    equipment: EquipmentType = EquipmentType.BARBELL,
    defaultLoadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
    bodyweightFraction: Double = 0.0,
    isHidden: Boolean = false,
    defaultRestSeconds: Int? = 120,
    majorWeights: Map<MajorMuscleGroup, Double>,
    subRegionShares: Map<MajorMuscleGroup, Map<MuscleSubRegion, Double>> = emptyMap(),
    profile: MeasurementProfile = MeasurementProfile.P01,
  ): CatalogExerciseInput = CatalogExerciseInput(
    exercise = exercise(
      id = id,
      name = name,
      verb = verb,
      equipment = equipment,
      defaultLoadMode = defaultLoadMode,
      bodyweightFraction = bodyweightFraction,
      isHidden = isHidden,
      defaultRestSeconds = defaultRestSeconds,
    ),
    activeVersion = version(
      exerciseId = id,
      familyId = familyId,
      majorWeights = majorWeights,
      subRegionShares = subRegionShares,
      profile = profile,
    ),
  )

  fun commitSet(
    id: String = "cs-1",
    exerciseVersionId: String = "ex-1-v1",
    pinnedTupleKey: String = "",
    rawAnchor: Double,
    rawReactive: Int,
    effectiveLoadSi: Double = rawAnchor,
    station: StationSnapshot = kgStation,
    perSideEffectiveLoadSi: Double = effectiveLoadSi / station.loadMode.activeLimbDivisor,
    attributes: SetAttributes = SetAttributes(),
    completedAtUtc: Long = 10_000L,
    sequenceIndex: Int = 0,
  ): CommitSet = CommitSet(
    id = id,
    commitExerciseId = "ce-1",
    sequenceIndex = sequenceIndex,
    exerciseVersionId = exerciseVersionId,
    pinnedTupleKey = pinnedTupleKey,
    rawAnchor = rawAnchor,
    rawReactive = rawReactive,
    stationSnapshot = station,
    effectiveLoadSi = effectiveLoadSi,
    perSideEffectiveLoadSi = perSideEffectiveLoadSi,
    attributes = attributes,
    completedAtUtc = completedAtUtc,
  )

  fun draftSet(
    id: String = "ds-1",
    sequenceIndex: Int = 0,
    plannedAnchor: Double? = null,
    plannedReactive: Int? = null,
    actualAnchor: Double? = null,
    actualReactive: Int? = null,
    isCompleted: Boolean = false,
    station: StationSnapshot = kgStation,
    attributes: SetAttributes = SetAttributes(),
    completedAtUtc: Long? = null,
  ): DraftSet = DraftSet(
    id = id,
    draftExerciseId = "de-1",
    sequenceIndex = sequenceIndex,
    exerciseVersionId = "ex-1-v1",
    plannedAnchor = plannedAnchor,
    plannedReactive = plannedReactive,
    actualAnchor = actualAnchor,
    actualReactive = actualReactive,
    isCompleted = isCompleted,
    completedAtUtc = completedAtUtc,
    stationSnapshot = station,
    attributes = attributes,
  )
}
