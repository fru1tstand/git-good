package me.fru1t.gitgood.engine.capacity

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateCompletionStatus

internal object CapacityTestFixtures {
  val BASE_DATE: LocalDate = LocalDate.of(2026, 3, 1)

  fun version(
    exerciseId: String = "ex-bench",
    versionId: String = "ver-1",
    majorWeights: Map<MajorMuscleGroup, Double> = mapOf(
      MajorMuscleGroup.CHEST to 1.0,
      MajorMuscleGroup.TRICEPS to 0.5,
    ),
    subRegionShares: Map<MajorMuscleGroup, Map<MuscleSubRegion, Double>> = emptyMap(),
    anchorDimension: AnchorDimension = AnchorDimension.WEIGHT,
    anchorUnitClass: AnchorUnitClass = AnchorUnitClass.MASS_KG,
    reactiveDimension: ReactiveDimension = ReactiveDimension.REPS,
    measurementProfile: MeasurementProfile? = null,
    systemicCostFactor: Double = 1.4,
  ): ExerciseVersion = ExerciseVersion(
    id = versionId,
    exerciseId = exerciseId,
    versionNum = 1,
    majorSubregionRatios = MajorSubregionRatios(
      majorWeights = majorWeights,
      subRegionShares = subRegionShares,
    ),
    measurementProfile = measurementProfile ?: MeasurementProfile(
      anchorDimension = anchorDimension,
      anchorUnitClass = anchorUnitClass,
      reactiveDimension = reactiveDimension,
    ),
    familyId = "fam-1",
    systemicCostFactor = systemicCostFactor,
    createdAtUtc = 1_000L,
  )

  fun segment(
    id: String = "seg-1",
    templateId: String? = null,
    elapsedDurationMs: Long = 3_600_000L,
  ): CommitSegment = CommitSegment(
    id = id,
    commitId = "commit-1",
    segmentIndex = 0,
    originType = if (templateId != null) OriginType.TEMPLATE else OriginType.BLANK,
    workoutTemplateId = templateId,
    effortSlider = 5,
    startedAtUtc = 1_000L,
    finishedAtUtc = 1_000L + elapsedDurationMs,
    elapsedDurationMs = elapsedDurationMs,
    templateCompletionStatus = TemplateCompletionStatus.NOT_APPLICABLE,
    finalizationStatus = FinalizationStatus.FINALIZED,
  )

  fun exercise(
    id: String = "ce-1",
    exerciseId: String = "ex-bench",
    versionId: String = "ver-1",
    rirFeedback: RirFeedback? = null,
  ): CommitExercise = CommitExercise(
    id = id,
    sectionId = "sec-1",
    exerciseId = exerciseId,
    exerciseVersionId = versionId,
    canonicalNameSnapshot = "Synthetic Lift",
    sortOrder = 0,
    restSecondsUsed = 120,
    rirFeedback = rirFeedback,
  )

  fun set(
    id: String = "set-1",
    exerciseVersionId: String = "ver-1",
    rawAnchor: Double = 80.0,
    rawReactive: Int = 8,
    stationSnapshot: StationSnapshot = StationSnapshot(),
    effectiveLoadSi: Double = rawAnchor,
    perSideEffectiveLoadSi: Double = effectiveLoadSi / stationSnapshot.loadMode.activeLimbDivisor,
    targetZone: CardioZone? = null,
    attributes: SetAttributes = SetAttributes(),
    isUnilateralSplit: Boolean = false,
    actualReactiveLeft: Int? = null,
    actualReactiveRight: Int? = null,
    setStimulus: Double = 0.0,
  ): CommitSet = CommitSet(
    id = id,
    commitExerciseId = "ce-1",
    sequenceIndex = 0,
    exerciseVersionId = exerciseVersionId,
    rawAnchor = rawAnchor,
    rawReactive = rawReactive,
    isUnilateralSplit = isUnilateralSplit,
    actualReactiveLeft = actualReactiveLeft,
    actualReactiveRight = actualReactiveRight,
    stationSnapshot = stationSnapshot,
    effectiveLoadSi = effectiveLoadSi,
    perSideEffectiveLoadSi = perSideEffectiveLoadSi,
    targetZone = targetZone,
    attributes = attributes,
    completedAtUtc = 2_000L,
    setStimulus = setStimulus,
  )

  fun calib(
    exerciseId: String = "ex-bench",
    muscleId: MajorMuscleGroup = MajorMuscleGroup.CHEST,
    sem: Double = 1.0,
    msi: Double = 100.0,
    unitClass: AnchorUnitClass = AnchorUnitClass.MASS_KG,
  ): CalibrationSnapshot = CalibrationSnapshot(
    muscleScales = listOf(
      ExerciseMuscleScale(
        exerciseId = exerciseId,
        muscleId = muscleId,
        sem = sem,
        updatedAtUtc = 1_000L,
      ),
    ),
    muscleStrengthIndices = listOf(
      MuscleStrengthIndex(
        muscleId = muscleId,
        anchorUnitClass = unitClass,
        msi = msi,
        updatedAtUtc = 1_000L,
      ),
    ),
  )
}
