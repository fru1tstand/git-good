package me.fru1t.gitgood.engine.calibration

import me.fru1t.gitgood.core.contracts.datalab.CalibrationSetInput
import me.fru1t.gitgood.core.contracts.datalab.ReferenceContender
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot

internal object CalibrationTestFixtures {
  const val NOW_UTC: Long = 1_700_000_000_000L

  fun makeExercise(
    id: String = "ex-bench",
    name: String = "Barbell Bench Press",
    loadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
    bodyweightFraction: Double = 0.0,
  ): Exercise = Exercise(
    uuid = id,
    canonicalName = name,
    activeVersionId = "$id-v1",
    movementVerb = MovementVerb.PRESS,
    equipmentType = EquipmentType.BARBELL,
    defaultLoadMode = loadMode,
    bodyweightFraction = bodyweightFraction,
    createdAtUtc = 1_000L,
  )

  fun makeVersion(
    exerciseId: String = "ex-bench",
    primaryMuscles: Set<MajorMuscleGroup> = setOf(MajorMuscleGroup.CHEST),
    secondaryMuscles: Map<MajorMuscleGroup, Double> = emptyMap(),
    unitClass: AnchorUnitClass = AnchorUnitClass.MASS_KG,
    profile: MeasurementProfile? = null,
  ): ExerciseVersion {
    val weights = LinkedHashMap<MajorMuscleGroup, Double>()
    primaryMuscles.forEach { weights[it] = 1.0 }
    secondaryMuscles.forEach { (m, w) -> weights[m] = w }
    return ExerciseVersion(
      id = "$exerciseId-v1",
      exerciseId = exerciseId,
      versionNum = 1,
      majorSubregionRatios = MajorSubregionRatios(majorWeights = weights),
      measurementProfile = profile ?: MeasurementProfile(
        anchorDimension = when (unitClass) {
          AnchorUnitClass.PRESSURE_PSI -> AnchorDimension.PRESSURE
          else -> AnchorDimension.WEIGHT
        },
        anchorUnitClass = unitClass,
        reactiveDimension = ReactiveDimension.REPS,
      ),
      familyId = "fam-press",
      systemicCostFactor = 1.0,
      createdAtUtc = 1_000L,
    )
  }

  fun makeSet(
    id: String = "set-1",
    sequenceIndex: Int = 0,
    effectiveLoadSi: Double = 100.0,
    rawAnchor: Double = effectiveLoadSi,
    rawReactive: Int = 8,
    loadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
    perSideEffectiveLoadSi: Double = effectiveLoadSi / loadMode.activeLimbDivisor,
    attributes: SetAttributes = SetAttributes(),
    isUnilateralSplit: Boolean = false,
    leftReps: Int? = null,
    rightReps: Int? = null,
    pinnedTupleKey: String = "",
  ): CommitSet = CommitSet(
    id = id,
    commitExerciseId = "ce-1",
    sequenceIndex = sequenceIndex,
    exerciseVersionId = "ex-bench-v1",
    pinnedTupleKey = pinnedTupleKey,
    rawAnchor = rawAnchor,
    rawReactive = rawReactive,
    isUnilateralSplit = isUnilateralSplit,
    actualReactiveLeft = leftReps,
    actualReactiveRight = rightReps,
    stationSnapshot = StationSnapshot(loadMode = loadMode),
    effectiveLoadSi = effectiveLoadSi,
    perSideEffectiveLoadSi = perSideEffectiveLoadSi,
    attributes = attributes,
    completedAtUtc = NOW_UTC,
  )

  fun makeInput(
    set: CommitSet,
    exercise: Exercise = makeExercise(),
    version: ExerciseVersion = makeVersion(exerciseId = exercise.uuid),
    explicitRir: RirFeedback? = null,
    inferredRir: Double? = null,
    intraSessionFatigue: Double = 1.0,
    isCutShort: Boolean = false,
  ): CalibrationSetInput = CalibrationSetInput(
    set = set,
    exercise = exercise,
    version = version,
    explicitRir = explicitRir,
    inferredRir = inferredRir,
    intraSessionFatigue = intraSessionFatigue,
    isCutShort = isCutShort,
  )

  fun makeContender(
    exerciseId: String,
    muscleId: MajorMuscleGroup = MajorMuscleGroup.CHEST,
    unitClass: AnchorUnitClass = AnchorUnitClass.MASS_KG,
    qualifyingSessionCount: Int,
    totalWorkingSets: Int = qualifyingSessionCount * 3,
    isCurrentReference: Boolean = false,
    isManualOverride: Boolean = false,
  ): ReferenceContender = ReferenceContender(
    muscleId = muscleId,
    anchorUnitClass = unitClass,
    exerciseId = exerciseId,
    canonicalName = exerciseId,
    qualifyingSessionCount = qualifyingSessionCount,
    totalWorkingSets = totalWorkingSets,
    isCurrentReference = isCurrentReference,
    isManualOverride = isManualOverride,
    hysteresisMarginNeeded = 2,
  )
}
