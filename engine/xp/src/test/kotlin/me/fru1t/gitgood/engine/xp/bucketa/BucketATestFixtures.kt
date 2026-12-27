package me.fru1t.gitgood.engine.xp.bucketa

import me.fru1t.gitgood.core.contracts.character.DaySegmentXpInput
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateCompletionStatus

internal object BucketATestFixtures {
  fun version(
    id: String,
    exerciseId: String,
    weights: Map<MajorMuscleGroup, Double>,
  ): ExerciseVersion = ExerciseVersion(
    id = id,
    exerciseId = exerciseId,
    versionNum = 1,
    majorSubregionRatios = MajorSubregionRatios(majorWeights = weights),
    measurementProfile = MeasurementProfile(
      anchorDimension = AnchorDimension.WEIGHT,
      anchorUnitClass = AnchorUnitClass.MASS_KG,
      reactiveDimension = ReactiveDimension.REPS,
    ),
    familyId = "fam_1",
    systemicCostFactor = 1.2,
    createdAtUtc = 1_000L,
  )

  fun commitExercise(
    id: String,
    exerciseId: String,
    versionId: String,
    sortOrder: Int,
    isCutShort: Boolean = false,
  ): CommitExercise = CommitExercise(
    id = id,
    sectionId = "sec_1",
    exerciseId = exerciseId,
    exerciseVersionId = versionId,
    canonicalNameSnapshot = exerciseId,
    sortOrder = sortOrder,
    restSecondsUsed = 90,
    isCutShort = isCutShort,
  )

  fun commitSet(
    id: String,
    commitExerciseId: String,
    versionId: String,
    seq: Int,
    rawReactive: Int = 8,
    stimulus: Double,
    attributes: SetAttributes = SetAttributes(),
    prFlags: PrFlags = PrFlags(),
  ): CommitSet = CommitSet(
    id = id,
    commitExerciseId = commitExerciseId,
    sequenceIndex = seq,
    exerciseVersionId = versionId,
    rawAnchor = 60.0,
    rawReactive = rawReactive,
    stationSnapshot = StationSnapshot(),
    effectiveLoadSi = 60.0,
    attributes = attributes,
    completedAtUtc = 1_000L + seq,
    setStimulus = stimulus,
    prFlags = prFlags,
  )

  fun segmentInput(
    id: String,
    exercises: List<CommitExercise>,
    setsByExerciseId: Map<String, List<CommitSet>>,
    versionsById: Map<String, ExerciseVersion>,
    systemicLoad: Double,
    expectedSystemicLoad: Double?,
    capacityHighMuscles: Set<MajorMuscleGroup> = emptySet(),
  ): DaySegmentXpInput = DaySegmentXpInput(
    segment = CommitSegment(
      id = id,
      commitId = "c1",
      segmentIndex = 0,
      originType = OriginType.TEMPLATE,
      effortSlider = 5,
      startedAtUtc = 1_000L,
      finishedAtUtc = 2_000L,
      elapsedDurationMs = 1_000L,
      templateCompletionStatus = TemplateCompletionStatus.COMPLETE,
      finalizationStatus = FinalizationStatus.FINALIZED,
    ),
    exercises = exercises,
    setsByExerciseId = setsByExerciseId,
    versionsById = versionsById,
    muscleLoads = emptyMap(),
    systemicLoad = systemicLoad,
    expectedSystemicLoad = expectedSystemicLoad,
    capacityHighMuscles = capacityHighMuscles,
  )
}
