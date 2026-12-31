package me.fru1t.gitgood.core.database.store.planning

import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftSectionAggregate
import me.fru1t.gitgood.core.database.entity.DraftEntity
import me.fru1t.gitgood.core.database.entity.DraftExerciseEntity
import me.fru1t.gitgood.core.database.entity.DraftSectionEntity
import me.fru1t.gitgood.core.database.entity.DraftSetEntity
import me.fru1t.gitgood.core.model.Draft
import me.fru1t.gitgood.core.model.DraftExercise
import me.fru1t.gitgood.core.model.DraftMuscleSlot
import me.fru1t.gitgood.core.model.DraftSection
import me.fru1t.gitgood.core.model.DraftSet

internal fun DraftEntity.toDomain(): Draft = Draft(
  id = id,
  state = state,
  originType = originType,
  originLocalDate = originLocalDate,
  workoutTemplateId = workoutTemplateId,
  branchId = branchId,
  copiedFromTemplateName = copiedFromTemplateName,
  effortSlider = effortSlider,
  startedAtUtc = startedAtUtc,
  lastActivityAtUtc = lastActivityAtUtc,
  firstSetTimestampUtc = firstSetTimestampUtc,
  elapsedMs = elapsedMs,
  setCountMode = setCountMode,
  isEffortLocked = isEffortLocked,
)

internal fun Draft.toEntity(
  muscleSlots: List<DraftMuscleSlot> = emptyList(),
): DraftEntity = DraftEntity(
  id = id,
  state = state,
  originType = originType,
  originLocalDate = originLocalDate,
  workoutTemplateId = workoutTemplateId,
  branchId = branchId,
  copiedFromTemplateName = copiedFromTemplateName,
  effortSlider = effortSlider,
  startedAtUtc = startedAtUtc,
  lastActivityAtUtc = lastActivityAtUtc,
  firstSetTimestampUtc = firstSetTimestampUtc,
  elapsedMs = elapsedMs,
  setCountMode = setCountMode,
  muscleSlots = muscleSlots,
  isEffortLocked = isEffortLocked,
)

internal fun DraftSectionEntity.toDomain(): DraftSection = DraftSection(
  id = id,
  draftId = draftId,
  sortOrder = sortOrder,
  isSupersetGroup = isSupersetGroup,
)

internal fun DraftSection.toEntity(draftIdOverride: String = draftId): DraftSectionEntity =
  DraftSectionEntity(
    id = id,
    draftId = draftIdOverride,
    sortOrder = sortOrder,
    isSupersetGroup = isSupersetGroup,
  )

internal fun DraftExerciseEntity.toDomain(): DraftExercise = DraftExercise(
  id = id,
  sectionId = sectionId,
  exerciseId = exerciseId,
  exerciseVersionId = exerciseVersionId,
  sortOrder = sortOrder,
  customSectionTitle = customSectionTitle,
  restSecondsOverride = restSecondsOverride,
  stationSnapshot = stationSnapshot,
  targetZone = targetZone,
  isCutShort = isCutShort,
  rirFeedback = rirFeedback,
  autoFilledFromMuscleSlotId = autoFilledFromMuscleSlotId,
  isSetCountManuallyEdited = isSetCountManuallyEdited,
  setupNotesOverride = setupNotesOverride,
)

internal fun DraftExercise.toEntity(sectionIdOverride: String = sectionId): DraftExerciseEntity =
  DraftExerciseEntity(
    id = id,
    sectionId = sectionIdOverride,
    exerciseId = exerciseId,
    exerciseVersionId = exerciseVersionId,
    sortOrder = sortOrder,
    customSectionTitle = customSectionTitle,
    restSecondsOverride = restSecondsOverride,
    stationSnapshot = stationSnapshot,
    targetZone = targetZone,
    isCutShort = isCutShort,
    rirFeedback = rirFeedback,
    autoFilledFromMuscleSlotId = autoFilledFromMuscleSlotId,
    isSetCountManuallyEdited = isSetCountManuallyEdited,
    setupNotesOverride = setupNotesOverride,
  )

internal fun DraftSetEntity.toDomain(): DraftSet = DraftSet(
  id = id,
  draftExerciseId = draftExerciseId,
  sequenceIndex = sequenceIndex,
  exerciseVersionId = exerciseVersionId,
  pinnedTupleKey = pinnedTupleKey,
  pinnedValues = pinnedValues,
  plannedAnchor = plannedAnchor,
  plannedReactive = plannedReactive,
  actualAnchor = actualAnchor,
  actualReactive = actualReactive,
  isCompleted = isCompleted,
  completedAtUtc = completedAtUtc,
  isUnilateralSplit = isUnilateralSplit,
  actualReactiveLeft = actualReactiveLeft,
  actualReactiveRight = actualReactiveRight,
  stationSnapshot = stationSnapshot,
  targetZone = targetZone,
  attributes = attributes,
  autoFailureTriggered = autoFailureTriggered,
  wasSwapped = wasSwapped,
  predictionTier = predictionTier,
  isAnchorPinned = isAnchorPinned,
  isReactivePinned = isReactivePinned,
  basePlannedAnchor = basePlannedAnchor,
  basePlannedReactive = basePlannedReactive,
  plannedReactiveLeft = plannedReactiveLeft,
  plannedReactiveRight = plannedReactiveRight,
  targetReactiveMin = targetReactiveMin,
  targetReactiveMax = targetReactiveMax,
)

internal fun DraftSet.toEntity(draftExerciseIdOverride: String = draftExerciseId): DraftSetEntity =
  DraftSetEntity(
    id = id,
    draftExerciseId = draftExerciseIdOverride,
    sequenceIndex = sequenceIndex,
    exerciseVersionId = exerciseVersionId,
    pinnedTupleKey = pinnedTupleKey,
    pinnedValues = pinnedValues,
    plannedAnchor = plannedAnchor,
    plannedReactive = plannedReactive,
    actualAnchor = actualAnchor,
    actualReactive = actualReactive,
    isCompleted = isCompleted,
    completedAtUtc = completedAtUtc,
    isUnilateralSplit = isUnilateralSplit,
    actualReactiveLeft = actualReactiveLeft,
    actualReactiveRight = actualReactiveRight,
    stationSnapshot = stationSnapshot,
    targetZone = targetZone,
    attributes = attributes,
    autoFailureTriggered = autoFailureTriggered,
    wasSwapped = wasSwapped,
    predictionTier = predictionTier,
    isAnchorPinned = isAnchorPinned,
    isReactivePinned = isReactivePinned,
    basePlannedAnchor = basePlannedAnchor,
    basePlannedReactive = basePlannedReactive,
    plannedReactiveLeft = plannedReactiveLeft,
    plannedReactiveRight = plannedReactiveRight,
    targetReactiveMin = targetReactiveMin,
    targetReactiveMax = targetReactiveMax,
  )

internal fun assembleDraftAggregate(
  draft: DraftEntity,
  sections: List<DraftSectionEntity>,
  exercises: List<DraftExerciseEntity>,
  sets: List<DraftSetEntity>,
): DraftAggregate {
  val exercisesBySection = exercises.groupBy { it.sectionId }
  val setsByExercise = sets.groupBy { it.draftExerciseId }

  val sectionAggregates = sections
    .sortedBy { it.sortOrder }
    .map { sectionEntity ->
      val exerciseAggregates = exercisesBySection[sectionEntity.id].orEmpty()
        .sortedBy { it.sortOrder }
        .map { exerciseEntity ->
          val orderedSets = setsByExercise[exerciseEntity.id].orEmpty()
            .sortedBy { it.sequenceIndex }
            .map { it.toDomain() }
          DraftExerciseAggregate(
            exercise = exerciseEntity.toDomain(),
            sets = orderedSets,
          )
        }
      DraftSectionAggregate(
        section = sectionEntity.toDomain(),
        exercises = exerciseAggregates,
      )
    }

  return DraftAggregate(
    draft = draft.toDomain(),
    sections = sectionAggregates,
    muscleSlots = draft.muscleSlots.sortedBy { it.sortOrder },
  )
}
