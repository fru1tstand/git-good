package me.fru1t.gitgood.feature.workout

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftMuscleSlotItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.ExerciseScrimContext
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.contracts.workout.QuickAddPill
import me.fru1t.gitgood.core.contracts.workout.RepMaxPrEntry
import me.fru1t.gitgood.core.contracts.workout.ScrimCalibrationCard
import me.fru1t.gitgood.core.contracts.workout.ScrimHistoryDay
import me.fru1t.gitgood.core.contracts.workout.ScrimProjectionPoint
import me.fru1t.gitgood.core.contracts.workout.ScrimVersionSummary
import me.fru1t.gitgood.core.contracts.workout.SynergistPreFatigueWarning
import me.fru1t.gitgood.core.contracts.workout.TrendPoint
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures

/** Shared pure-JVM builders for `:feature:workout` tests. */
internal fun sampleActiveDraftSet(
  setId: String = "set_1",
  draftExerciseId: String = "dex_1",
  exerciseId: String = "ex_1",
  exerciseCanonicalName: String = "Bench Press",
  exerciseVersionId: String = "ex_1_v1",
  sequenceIndex: Int = 0,
  isCompleted: Boolean = false,
  completedAtUtc: Long? = null,
  plannedAnchor: Double? = 100.0,
  plannedReactive: Int? = 8,
  actualAnchor: Double? = if (isCompleted) plannedAnchor else null,
  actualReactive: Int? = if (isCompleted) plannedReactive else null,
  isUnilateralSplit: Boolean = false,
  actualReactiveLeft: Int? = null,
  actualReactiveRight: Int? = null,
  stationSnapshot: StationSnapshot = StationSnapshot(),
  effectiveLoadPreviewSi: Double = 0.0,
  targetZone: CardioZone? = null,
  attributes: SetAttributes = SetAttributes(),
  prTypes: Set<PrType> = emptySet(),
  isPrFlagged: Boolean = prTypes.isNotEmpty(),
  predictionTier: Int = 0,
  liveAdjustmentChip: LiveAdjustmentChip? = null,
  isAnchorPinned: Boolean = false,
  isReactivePinned: Boolean = false,
  plannedReactiveLeft: Int? = null,
  plannedReactiveRight: Int? = null,
  targetReactiveMin: Int? = null,
  targetReactiveMax: Int? = null,
): ActiveDraftSetItem = ActiveDraftSetItem(
  setId = setId,
  draftExerciseId = draftExerciseId,
  exerciseId = exerciseId,
  exerciseCanonicalName = exerciseCanonicalName,
  exerciseVersionId = exerciseVersionId,
  sequenceIndex = sequenceIndex,
  isCompleted = isCompleted,
  completedAtUtc = completedAtUtc,
  plannedAnchor = plannedAnchor,
  plannedReactive = plannedReactive,
  actualAnchor = actualAnchor,
  actualReactive = actualReactive,
  isUnilateralSplit = isUnilateralSplit,
  actualReactiveLeft = actualReactiveLeft,
  actualReactiveRight = actualReactiveRight,
  stationSnapshot = stationSnapshot,
  effectiveLoadPreviewSi = effectiveLoadPreviewSi,
  targetZone = targetZone,
  attributes = attributes,
  prTypes = prTypes,
  isPrFlagged = isPrFlagged,
  predictionTier = predictionTier,
  liveAdjustmentChip = liveAdjustmentChip,
  isAnchorPinned = isAnchorPinned,
  isReactivePinned = isReactivePinned,
  plannedReactiveLeft = plannedReactiveLeft,
  plannedReactiveRight = plannedReactiveRight,
  targetReactiveMin = targetReactiveMin,
  targetReactiveMax = targetReactiveMax,
)

internal fun sampleActiveDraftExercise(
  draftExerciseId: String = "dex_1",
  exerciseId: String = "ex_1",
  exerciseVersionId: String = "ex_1_v1",
  canonicalName: String = "Bench Press",
  restSecondsEffective: Int = 120,
  stationSnapshot: StationSnapshot = StationSnapshot(),
  measurementProfile: MeasurementProfile = MeasurementProfile.P01,
  defaultLoadMode: LoadMode = stationSnapshot.loadMode,
  bodyweightFraction: Double = stationSnapshot.bodyweightFraction,
  targetZone: CardioZone? = null,
  isCutShort: Boolean = false,
  preFatigueWarnings: List<SynergistPreFatigueWarning> = emptyList(),
  sets: List<ActiveDraftSetItem> = emptyList(),
  preferredSpeedUnit: SpeedDisplayUnit? = null,
  needsStationDefaultPrompt: Boolean = false,
): ActiveDraftExerciseItem = ActiveDraftExerciseItem(
  draftExerciseId = draftExerciseId,
  exerciseId = exerciseId,
  exerciseVersionId = exerciseVersionId,
  canonicalName = canonicalName,
  restSecondsEffective = restSecondsEffective,
  stationSnapshot = stationSnapshot,
  measurementProfile = measurementProfile,
  defaultLoadMode = defaultLoadMode,
  bodyweightFraction = bodyweightFraction,
  targetZone = targetZone,
  isCutShort = isCutShort,
  preFatigueWarnings = preFatigueWarnings,
  sets = sets,
  preferredSpeedUnit = preferredSpeedUnit,
  needsStationDefaultPrompt = needsStationDefaultPrompt,
)

internal fun sampleActiveDraftSection(
  sectionId: String = "sec_1",
  sortOrder: Int = 0,
  isSupersetGroup: Boolean = false,
  exercises: List<ActiveDraftExerciseItem>,
  completedSets: List<ActiveDraftSetItem> = exercises.flatMap { it.sets }.filter { it.isCompleted },
  plannedSets: List<ActiveDraftSetItem> = exercises.flatMap { it.sets }.filterNot { it.isCompleted },
): ActiveDraftSectionItem = ActiveDraftSectionItem(
  sectionId = sectionId,
  sortOrder = sortOrder,
  isSupersetGroup = isSupersetGroup,
  exercises = exercises,
  completedSets = completedSets,
  plannedSets = plannedSets,
)

internal fun sampleActiveDraftState(
  draftId: String = "draft_1",
  state: DraftState = DraftState.ACTIVE,
  originType: OriginType = OriginType.TEMPLATE,
  originLocalDate: LocalDate = LocalDate.of(2026, 4, 1),
  copiedFromTemplateName: String? = null,
  effortSlider: Int = EffortLevelSpec.DEFAULT,
  sections: List<ActiveDraftSectionItem> = emptyList(),
  completedSetRowsCount: Int = sections.sumOf { it.completedSets.size },
  totalSetRowsCount: Int = sections.sumOf { it.completedSets.size + it.plannedSets.size },
  totalCompletedExercises: Int = 0,
  totalCompletedReps: Int = sections.sumOf { sec -> sec.completedSets.sumOf { it.actualReactive ?: 0 } },
  synergistPreFatigueWarnings: List<SynergistPreFatigueWarning> = emptyList(),
  showDoneButton: Boolean = false,
  missingBodyweightForRelativeExercise: Boolean = false,
  bwEffKg: Double? = null,
  setCountMode: DraftSetCountMode = DraftSetCountMode.FIXED_3,
  hasManualPins: Boolean = false,
  muscleSlots: List<ActiveDraftMuscleSlotItem> = emptyList(),
  isEffortLocked: Boolean = false,
): ActiveDraftState = ActiveDraftState(
  draftId = draftId,
  state = state,
  originType = originType,
  originLocalDate = originLocalDate,
  copiedFromTemplateName = copiedFromTemplateName,
  effortSlider = effortSlider,
  completedSetRowsCount = completedSetRowsCount,
  totalSetRowsCount = totalSetRowsCount,
  totalCompletedExercises = totalCompletedExercises,
  totalCompletedReps = totalCompletedReps,
  sections = sections,
  synergistPreFatigueWarnings = synergistPreFatigueWarnings,
  showDoneButton = showDoneButton,
  missingBodyweightForRelativeExercise = missingBodyweightForRelativeExercise,
  bwEffKg = bwEffKg,
  setCountMode = setCountMode,
  hasManualPins = hasManualPins,
  muscleSlots = muscleSlots,
  isEffortLocked = isEffortLocked,
)

internal fun sampleExerciseScrimContext(
  draftExerciseId: String = "dex_1",
  exerciseId: String = "ex_1",
  canonicalName: String = "Bench Press",
  setupNotes: String? = null,
  draftRestSeconds: Int = 90,
  activeVersion: ExerciseVersion = SyntheticFixtures.exerciseWithVersion().second,
  stationSnapshot: StationSnapshot = SyntheticFixtures.stationSnapshot(),
  bodyweightFraction: Double = stationSnapshot.bodyweightFraction,
  targetZone: CardioZone? = null,
  bwEffKg: Double? = null,
  todaySets: List<ActiveDraftSetItem> = emptyList(),
  quickAddPills: List<QuickAddPill> = emptyList(),
  availablePinnedTuples: List<String> = listOf(""),
  selectedPinnedTupleKey: String = "",
  projectionCurvePoints: List<ScrimProjectionPoint> = emptyList(),
  multiDayHistory: List<ScrimHistoryDay> = emptyList(),
  prTable: List<RepMaxPrEntry> = emptyList(),
  est1RmTrend: List<TrendPoint> = emptyList(),
  volumeTrend: List<TrendPoint> = emptyList(),
  calibrationCard: ScrimCalibrationCard = ScrimCalibrationCard(predictionTier = 2, sessionCount = 3),
  versionHistory: List<ScrimVersionSummary> = emptyList(),
  hasSetupNotesOverride: Boolean = false,
  effortSlider: Int = EffortLevelSpec.DEFAULT,
  isEffortLocked: Boolean = false,
  preferredSpeedUnit: SpeedDisplayUnit? = null,
): ExerciseScrimContext = ExerciseScrimContext(
  draftExerciseId = draftExerciseId,
  exerciseId = exerciseId,
  canonicalName = canonicalName,
  setupNotes = setupNotes,
  draftRestSeconds = draftRestSeconds,
  activeVersion = activeVersion,
  stationSnapshot = stationSnapshot,
  bodyweightFraction = bodyweightFraction,
  targetZone = targetZone,
  bwEffKg = bwEffKg,
  todaySets = todaySets,
  quickAddPills = quickAddPills,
  availablePinnedTuples = availablePinnedTuples,
  selectedPinnedTupleKey = selectedPinnedTupleKey,
  projectionCurvePoints = projectionCurvePoints,
  multiDayHistory = multiDayHistory,
  prTable = prTable,
  est1RmTrend = est1RmTrend,
  volumeTrend = volumeTrend,
  calibrationCard = calibrationCard,
  versionHistory = versionHistory,
  hasSetupNotesOverride = hasSetupNotesOverride,
  effortSlider = effortSlider,
  isEffortLocked = isEffortLocked,
  preferredSpeedUnit = preferredSpeedUnit,
)
