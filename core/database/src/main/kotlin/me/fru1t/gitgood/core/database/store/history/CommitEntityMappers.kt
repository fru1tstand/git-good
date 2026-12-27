package me.fru1t.gitgood.core.database.store.history

import me.fru1t.gitgood.core.contracts.history.CommitSegmentRef
import me.fru1t.gitgood.core.contracts.workout.PendingLootboxRef
import me.fru1t.gitgood.core.database.dao.PendingDebriefSegmentRow
import me.fru1t.gitgood.core.database.dao.PendingLootboxQueryRow
import me.fru1t.gitgood.core.database.entity.CommitEntity
import me.fru1t.gitgood.core.database.entity.CommitExerciseEntity
import me.fru1t.gitgood.core.database.entity.CommitSectionEntity
import me.fru1t.gitgood.core.database.entity.CommitSegmentEntity
import me.fru1t.gitgood.core.database.entity.CommitSetEntity
import me.fru1t.gitgood.core.database.entity.PredictionTelemetryEntity
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSection
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.PredictionTelemetry

internal fun CommitEntity.toDomain(): Commit = Commit(
  id = id,
  localDate = localDate,
  timestampUtc = timestampUtc,
  createdAtUtc = createdAtUtc,
  utcOffsetMinutes = utcOffsetMinutes,
  ianaZoneId = ianaZoneId,
  seasonId = seasonId,
  note = note,
)

internal fun Commit.toEntity(): CommitEntity = CommitEntity(
  id = id,
  localDate = localDate,
  timestampUtc = timestampUtc,
  createdAtUtc = createdAtUtc,
  utcOffsetMinutes = utcOffsetMinutes,
  ianaZoneId = ianaZoneId,
  seasonId = seasonId,
  note = note,
)

internal fun CommitSegmentEntity.toDomain(): CommitSegment = CommitSegment(
  id = id,
  commitId = commitId,
  segmentIndex = segmentIndex,
  originType = originType,
  workoutTemplateId = workoutTemplateId,
  branchId = branchId,
  cycleId = cycleId,
  effortSlider = effortSlider,
  overallSentiment = overallSentiment,
  debriefNote = debriefNote,
  updateTemplateRequested = updateTemplateRequested,
  startedAtUtc = startedAtUtc,
  finishedAtUtc = finishedAtUtc,
  elapsedDurationMs = elapsedDurationMs,
  templateCompletionStatus = templateCompletionStatus,
  finalizationStatus = finalizationStatus,
  lootboxOpened = lootboxOpened,
  frozenLoads = frozenLoads,
  frozenCalibrationDiff = frozenCalibrationDiff,
)

internal fun CommitSegment.toEntity(): CommitSegmentEntity = CommitSegmentEntity(
  id = id,
  commitId = commitId,
  segmentIndex = segmentIndex,
  originType = originType,
  workoutTemplateId = workoutTemplateId,
  branchId = branchId,
  cycleId = cycleId,
  effortSlider = effortSlider,
  overallSentiment = overallSentiment,
  debriefNote = debriefNote,
  updateTemplateRequested = updateTemplateRequested,
  startedAtUtc = startedAtUtc,
  finishedAtUtc = finishedAtUtc,
  elapsedDurationMs = elapsedDurationMs,
  templateCompletionStatus = templateCompletionStatus,
  finalizationStatus = finalizationStatus,
  lootboxOpened = lootboxOpened,
  frozenLoads = frozenLoads,
  frozenCalibrationDiff = frozenCalibrationDiff,
)

internal fun CommitSectionEntity.toDomain(): CommitSection = CommitSection(
  id = id,
  segmentId = segmentId,
  sortOrder = sortOrder,
  isSupersetGroup = isSupersetGroup,
)

internal fun CommitSection.toEntity(): CommitSectionEntity = CommitSectionEntity(
  id = id,
  segmentId = segmentId,
  sortOrder = sortOrder,
  isSupersetGroup = isSupersetGroup,
)

internal fun CommitExerciseEntity.toDomain(): CommitExercise = CommitExercise(
  id = id,
  sectionId = sectionId,
  exerciseId = exerciseId,
  exerciseVersionId = exerciseVersionId,
  canonicalNameSnapshot = canonicalNameSnapshot,
  customSectionTitle = customSectionTitle,
  sortOrder = sortOrder,
  restSecondsUsed = restSecondsUsed,
  rirFeedback = rirFeedback,
  isCutShort = isCutShort,
  wasSwapped = wasSwapped,
)

internal fun CommitExercise.toEntity(): CommitExerciseEntity = CommitExerciseEntity(
  id = id,
  sectionId = sectionId,
  exerciseId = exerciseId,
  exerciseVersionId = exerciseVersionId,
  canonicalNameSnapshot = canonicalNameSnapshot,
  customSectionTitle = customSectionTitle,
  sortOrder = sortOrder,
  restSecondsUsed = restSecondsUsed,
  rirFeedback = rirFeedback,
  isCutShort = isCutShort,
  wasSwapped = wasSwapped,
)

internal fun CommitSetEntity.toDomain(): CommitSet = CommitSet(
  id = id,
  commitExerciseId = commitExerciseId,
  sequenceIndex = sequenceIndex,
  exerciseVersionId = exerciseVersionId,
  pinnedTupleKey = pinnedTupleKey,
  pinnedValues = pinnedValues,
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
  note = note,
  completedAtUtc = completedAtUtc,
  setStimulus = setStimulus,
  prFlags = prFlags,
)

internal fun CommitSet.toEntity(): CommitSetEntity = CommitSetEntity(
  id = id,
  commitExerciseId = commitExerciseId,
  sequenceIndex = sequenceIndex,
  exerciseVersionId = exerciseVersionId,
  pinnedTupleKey = pinnedTupleKey,
  pinnedValues = pinnedValues,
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
  note = note,
  completedAtUtc = completedAtUtc,
  setStimulus = setStimulus,
  prFlags = prFlags,
)

internal fun PredictionTelemetry.toEntity(): PredictionTelemetryEntity = PredictionTelemetryEntity(
  id = id,
  commitSetId = commitSetId,
  exerciseId = exerciseId,
  exerciseVersionId = exerciseVersionId,
  pinnedTupleKey = pinnedTupleKey,
  predictedAnchor = predictedAnchor,
  predictedReactive = predictedReactive,
  predictionTier = predictionTier,
  actualAnchor = actualAnchor,
  actualReactive = actualReactive,
  effortSlider = effortSlider,
  intraSessionFatigue = intraSessionFatigue,
  rirFeedback = rirFeedback,
  recordedAtUtc = recordedAtUtc,
)

internal fun PendingDebriefSegmentRow.toDomain(): CommitSegmentRef = CommitSegmentRef(
  commitId = commitId,
  segmentId = segmentId,
  localDate = localDate,
  segmentIndex = segmentIndex,
  originType = originType,
  finishedAtUtc = finishedAtUtc,
)

internal fun PendingLootboxQueryRow.toDomain(): PendingLootboxRef = PendingLootboxRef(
  commitId = commitId,
  segmentId = segmentId,
  localDate = localDate,
  originType = originType,
  xpDeltaTotal = xpDeltaTotal,
)
