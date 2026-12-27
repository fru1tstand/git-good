package me.fru1t.gitgood.engine.xp.bucketb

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
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.WorkoutSentiment

internal object BucketBTestFixtures {

  fun version(id: String, primary: MajorMuscleGroup) = ExerciseVersion(
    id = id,
    exerciseId = "exercise-$id",
    versionNum = 1,
    majorSubregionRatios = MajorSubregionRatios(majorWeights = mapOf(primary to 1.0)),
    measurementProfile = MeasurementProfile(
      anchorDimension = AnchorDimension.WEIGHT,
      anchorUnitClass = AnchorUnitClass.MASS_KG,
      reactiveDimension = ReactiveDimension.REPS,
    ),
    familyId = "fam-1",
    systemicCostFactor = 1.0,
    createdAtUtc = 1L,
  )

  fun exercise(
    id: String,
    versionId: String,
    rir: RirFeedback?,
    isCutShort: Boolean = false,
  ) = CommitExercise(
    id = id,
    sectionId = "sec-1",
    exerciseId = "exercise-$id",
    exerciseVersionId = versionId,
    canonicalNameSnapshot = "Exercise $id",
    sortOrder = 0,
    restSecondsUsed = 90,
    rirFeedback = rir,
    isCutShort = isCutShort,
  )

  fun commitSet(exId: String, verId: String, stimulus: Double) = CommitSet(
    id = "set-$exId",
    commitExerciseId = exId,
    sequenceIndex = 0,
    exerciseVersionId = verId,
    rawAnchor = 60.0,
    rawReactive = 8,
    stationSnapshot = StationSnapshot(),
    effectiveLoadSi = 60.0,
    completedAtUtc = 1_000L,
    setStimulus = stimulus,
  )

  fun segment(sentiment: WorkoutSentiment?) = CommitSegment(
    id = "seg-1",
    commitId = "commit-1",
    segmentIndex = 0,
    originType = OriginType.TEMPLATE,
    workoutTemplateId = "tpl-1",
    effortSlider = 5,
    overallSentiment = sentiment,
    startedAtUtc = 1_000L,
    finishedAtUtc = 2_000L,
    elapsedDurationMs = 1_000L,
    templateCompletionStatus = TemplateCompletionStatus.COMPLETE,
    finalizationStatus = FinalizationStatus.FINALIZED,
  )
}
