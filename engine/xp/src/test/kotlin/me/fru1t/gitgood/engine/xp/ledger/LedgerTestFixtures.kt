package me.fru1t.gitgood.engine.xp.ledger

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.character.DaySegmentXpInput
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.model.XpBucket

internal object LedgerTestFixtures {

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
    familyId = "fam-1",
    systemicCostFactor = 1.0,
    createdAtUtc = 1_000L,
  )

  fun exercise(
    id: String,
    exerciseId: String,
    versionId: String,
    sortOrder: Int = 0,
    rir: RirFeedback? = RirFeedback.MODERATE,
    isCutShort: Boolean = false,
  ): CommitExercise = CommitExercise(
    id = id,
    sectionId = "sec-1",
    exerciseId = exerciseId,
    exerciseVersionId = versionId,
    canonicalNameSnapshot = exerciseId,
    sortOrder = sortOrder,
    restSecondsUsed = 90,
    rirFeedback = rir,
    isCutShort = isCutShort,
  )

  fun commitSet(
    id: String,
    commitExerciseId: String,
    versionId: String,
    seq: Int = 0,
    rawReactive: Int = 8,
    stimulus: Double = 1.0,
    attributes: SetAttributes = SetAttributes(),
    prFlags: PrFlags = PrFlags(),
  ): CommitSet = CommitSet(
    id = id,
    commitExerciseId = commitExerciseId,
    sequenceIndex = seq,
    exerciseVersionId = versionId,
    rawAnchor = 80.0,
    rawReactive = rawReactive,
    stationSnapshot = StationSnapshot(),
    effectiveLoadSi = 80.0,
    attributes = attributes,
    completedAtUtc = 1_000L + seq,
    setStimulus = stimulus,
    prFlags = prFlags,
  )

  fun segment(
    id: String,
    commitId: String = "commit-1",
    segmentIndex: Int = 0,
    templateId: String? = "tpl-1",
    sentiment: WorkoutSentiment? = WorkoutSentiment.GOOD,
    finalizationStatus: FinalizationStatus = FinalizationStatus.FINALIZED,
  ): CommitSegment = CommitSegment(
    id = id,
    commitId = commitId,
    segmentIndex = segmentIndex,
    originType = if (templateId != null) OriginType.TEMPLATE else OriginType.BLANK,
    workoutTemplateId = templateId,
    effortSlider = 5,
    overallSentiment = sentiment,
    startedAtUtc = 1_000L,
    finishedAtUtc = 2_000L,
    elapsedDurationMs = 1_000L,
    templateCompletionStatus = if (templateId != null) {
      TemplateCompletionStatus.COMPLETE
    } else {
      TemplateCompletionStatus.NOT_APPLICABLE
    },
    finalizationStatus = finalizationStatus,
  )

  fun segmentInput(
    segment: CommitSegment,
    exercises: List<CommitExercise>,
    setsByExerciseId: Map<String, List<CommitSet>>,
    versionsById: Map<String, ExerciseVersion>,
    muscleLoads: Map<MajorMuscleGroup, Double>,
    expectedMuscleLoads: Map<MajorMuscleGroup, Double> = muscleLoads,
    systemicLoad: Double = 10.0,
    expectedSystemicLoad: Double? = 10.0,
    capacityHighMuscles: Set<MajorMuscleGroup> = emptySet(),
  ): DaySegmentXpInput = DaySegmentXpInput(
    segment = segment,
    exercises = exercises,
    setsByExerciseId = setsByExerciseId,
    versionsById = versionsById,
    muscleLoads = muscleLoads,
    expectedMuscleLoads = expectedMuscleLoads,
    systemicLoad = systemicLoad,
    expectedSystemicLoad = expectedSystemicLoad,
    capacityHighMuscles = capacityHighMuscles,
  )

  fun commit(
    id: String,
    localDate: LocalDate,
    seasonId: SeasonId = SeasonId.fromLocalDate(localDate),
  ): Commit = Commit(
    id = id,
    localDate = localDate,
    timestampUtc = 10_000L,
    createdAtUtc = 10_000L,
    utcOffsetMinutes = 0,
    ianaZoneId = "UTC",
    seasonId = seasonId,
  )

  fun ledgerEntry(
    id: String,
    localDate: LocalDate,
    seasonId: SeasonId = SeasonId.fromLocalDate(localDate),
    countsTowardSeasonal: Boolean = true,
    sourceType: LedgerSourceType = LedgerSourceType.COMMIT,
    bucket: XpBucket,
    xpDelta: Int,
    muscleId: MajorMuscleGroup? = null,
  ): LedgerEntry = LedgerEntry(
    id = id,
    localDate = localDate,
    createdAtUtc = 10_000L,
    seasonId = seasonId,
    countsTowardSeasonal = countsTowardSeasonal,
    sourceType = sourceType,
    bucket = bucket,
    xpDelta = xpDelta,
    muscleId = muscleId,
    description = "test-$id",
  )
}
