package me.fru1t.gitgood.core.testing.fixture

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.branches.BranchCycleWithStates
import me.fru1t.gitgood.core.contracts.branches.BranchWithTemplates
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.FitNotesParsedBundle
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.CycleStatus
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.FixtureTag
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.UnitIncrementSteps
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.model.XpBucket

/**
 * Deterministic synthetic fixture builders for unit tests and the debug walking skeleton.
 * Contains strictly synthetic names, values, and dates (zero real PII).
 */
object SyntheticFixtures {
  val DEFAULT_DATE: LocalDate = LocalDate.of(2026, 1, 15)
  const val DEFAULT_UTC_MILLIS: Long = 1_768_478_400_000L
  val DEFAULT_SEASON_ID: SeasonId = SeasonId.fromLocalDate(DEFAULT_DATE)

  fun exerciseFamily(
    id: String = "fam_press_1",
    name: String = "Synthetic Horizontal Press",
    primaryMuscle: MajorMuscleGroup = MajorMuscleGroup.CHEST,
    reactiveDimension: ReactiveDimension = ReactiveDimension.REPS,
    defaultSubRegionShares: Map<MuscleSubRegion, Double> =
      MuscleSubRegion.defaultSharesForGroup(primaryMuscle),
  ): ExerciseFamily = buildExerciseFamily(
    id, name, primaryMuscle, reactiveDimension, defaultSubRegionShares,
  )

  fun exerciseWithVersion(
    id: String = "ex_press_1",
    canonicalName: String = "Synthetic Barbell Bench Press",
    synonyms: List<String> = listOf("Synthetic Flat Press"),
    movementVerb: MovementVerb = MovementVerb.PRESS,
    equipmentType: EquipmentType = EquipmentType.BARBELL,
    defaultLoadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
    bodyweightFraction: Double = 0.0,
    fixtures: List<FixtureTag> = emptyList(),
    isHidden: Boolean = false,
    familyId: String = "fam_press_1",
    versionId: String = "${id}_v1",
    versionNum: Int = 1,
    ratios: MajorSubregionRatios = defaultPressRatios(),
    profile: MeasurementProfile = defaultLoadRepsProfile(),
    systemicCostFactor: Double = 1.0,
    createdAtUtc: Long = DEFAULT_UTC_MILLIS,
    defaultImplementCount: Int = 1,
  ): Pair<Exercise, ExerciseVersion> = buildExerciseWithVersion(
    id = id,
    canonicalName = canonicalName,
    synonyms = synonyms,
    movementVerb = movementVerb,
    equipmentType = equipmentType,
    defaultLoadMode = defaultLoadMode,
    bodyweightFraction = bodyweightFraction,
    fixtures = fixtures,
    isHidden = isHidden,
    familyId = familyId,
    versionId = versionId,
    versionNum = versionNum,
    ratios = ratios,
    profile = profile,
    systemicCostFactor = systemicCostFactor,
    createdAtUtc = createdAtUtc,
    defaultImplementCount = defaultImplementCount,
  )

  fun stationPreset(
    id: String = "station_barbell_1",
    name: String = "Synthetic Standard Barbell",
    pulleyRatio: Double = 1.0,
    baseWeightSi: Double = 0.0,
    stepsByUnit: Map<InputUnit, UnitIncrementSteps> = mapOf(
      InputUnit.LB to UnitIncrementSteps(fine = 5.0, large = 50.0),
      InputUnit.KG to UnitIncrementSteps(fine = 2.5, large = 20.0),
    ),
    equipmentCategory: StationEquipmentCategory = StationEquipmentCategory.BARBELLS,
    supportedEquipmentTypes: Set<EquipmentType> = setOf(EquipmentType.BARBELL),
    isHidden: Boolean = false,
  ): StationPreset = buildStationPreset(
    id,
    name,
    pulleyRatio,
    baseWeightSi,
    stepsByUnit,
    equipmentCategory,
    supportedEquipmentTypes,
    isHidden,
  )

  fun stationSnapshot(
    presetId: String? = "station_barbell_1",
    presetName: String? = "Synthetic Standard Barbell",
    pulleyRatio: Double = 1.0,
    implementCount: Int = 1,
    loadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
    bodyweightFraction: Double = 0.0,
    baseWeightSi: Double = 0.0,
    incrementStep: Double = 2.5,
    largeIncrementStep: Double? = null,
    inputUnit: InputUnit = InputUnit.LB,
  ): StationSnapshot = buildStationSnapshot(
    presetId, presetName, pulleyRatio, implementCount, loadMode, bodyweightFraction,
    baseWeightSi, incrementStep, largeIncrementStep, inputUnit,
  )

  fun workoutTemplate(
    id: String = "tpl_upper_1",
    name: String = "Synthetic Upper A",
    items: List<TemplateItem> = defaultTemplateItems(id),
    createdAtUtc: Long = DEFAULT_UTC_MILLIS,
  ): WorkoutTemplateWithItems = buildWorkoutTemplate(id, name, items, createdAtUtc)

  fun branchWithTemplates(
    branchId: String = "branch_1",
    name: String = "Synthetic Upper/Lower Split",
    templates: List<WorkoutTemplateWithItems> = listOf(
      workoutTemplate(id = "tpl_upper_1", name = "Synthetic Upper A"),
      workoutTemplate(id = "tpl_lower_1", name = "Synthetic Lower A"),
    ),
    createdAtUtc: Long = DEFAULT_UTC_MILLIS,
  ): BranchWithTemplates = buildBranchWithTemplates(branchId, name, templates, createdAtUtc)

  fun branchCycle(
    cycleId: String = "cycle_1",
    branchId: String = "branch_1",
    templateIds: List<String> = listOf("tpl_upper_1", "tpl_lower_1"),
    status: CycleStatus = CycleStatus.OPEN,
    startedLocalDate: LocalDate = DEFAULT_DATE,
    closedLocalDate: LocalDate? = null,
    sequenceIntact: Boolean = true,
  ): BranchCycleWithStates = buildBranchCycle(
    cycleId, branchId, templateIds, status, startedLocalDate, closedLocalDate, sequenceIntact,
  )

  fun draftAggregate(
    draftId: String = "draft_1",
    state: DraftState = DraftState.ACTIVE,
    originType: OriginType = OriginType.TEMPLATE,
    originLocalDate: LocalDate = DEFAULT_DATE,
    workoutTemplateId: String? = "tpl_upper_1",
    branchId: String? = "branch_1",
    exerciseId: String = "ex_press_1",
    exerciseVersionId: String = "ex_press_1_v1",
    completedSetCount: Int = 1,
    plannedSetCount: Int = 2,
    startedAtUtc: Long = DEFAULT_UTC_MILLIS,
    lastActivityAtUtc: Long = DEFAULT_UTC_MILLIS,
  ): DraftAggregate = buildDraftAggregate(
    draftId, state, originType, originLocalDate, workoutTemplateId, branchId, exerciseId,
    exerciseVersionId, completedSetCount, plannedSetCount, startedAtUtc, lastActivityAtUtc,
  )

  fun commitAggregate(
    commitId: String = "commit_1",
    localDate: LocalDate = DEFAULT_DATE,
    createdAtUtc: Long = DEFAULT_UTC_MILLIS,
    utcOffsetMinutes: Int = 0,
    ianaZoneId: String = "UTC",
    originType: OriginType = OriginType.TEMPLATE,
    finalizationStatus: FinalizationStatus = FinalizationStatus.FINALIZED,
    lootboxOpened: Boolean = true,
    exerciseId: String = "ex_press_1",
    exerciseName: String = "Synthetic Barbell Bench Press",
    workoutTemplateId: String? = "tpl_upper_1",
    branchId: String? = "branch_1",
    setCount: Int = 3,
  ): CommitAggregate = buildCommitAggregate(
    commitId, localDate, createdAtUtc, utcOffsetMinutes, ianaZoneId, originType,
    finalizationStatus, lootboxOpened, exerciseId, exerciseName, workoutTemplateId, branchId, setCount,
  )

  fun ledgerEntry(
    id: String = "ledger_1",
    localDate: LocalDate = DEFAULT_DATE,
    createdAtUtc: Long = DEFAULT_UTC_MILLIS,
    countsTowardSeasonal: Boolean = true,
    sourceType: LedgerSourceType = LedgerSourceType.COMMIT,
    bucket: XpBucket = XpBucket.A,
    xpDelta: Int = 45,
    muscleId: MajorMuscleGroup? = if (bucket == XpBucket.A) MajorMuscleGroup.CHEST else null,
    commitId: String? = "commit_1",
    segmentId: String? = "commit_1_seg_0",
    description: String = "Synthetic workout stimulus XP",
  ): LedgerEntry = LedgerEntry(
    id = id,
    localDate = localDate,
    createdAtUtc = createdAtUtc,
    seasonId = SeasonId.fromLocalDate(localDate),
    countsTowardSeasonal = countsTowardSeasonal,
    sourceType = sourceType,
    bucket = bucket,
    xpDelta = xpDelta,
    muscleId = muscleId,
    commitId = commitId,
    segmentId = segmentId,
    description = description,
  )

  fun bodyweightRecord(
    id: String = "bw_1",
    localDate: LocalDate = DEFAULT_DATE,
    createdAtUtc: Long = DEFAULT_UTC_MILLIS,
    rawValue: Double = 175.0,
    unit: WeightUnit = WeightUnit.LB,
    utcOffsetMinutes: Int = 0,
    ianaZoneId: String = "UTC",
  ): BodyweightRecord = BodyweightRecord(
    id = id,
    timestampUtc = createdAtUtc,
    createdAtUtc = createdAtUtc,
    utcOffsetMinutes = utcOffsetMinutes,
    ianaZoneId = ianaZoneId,
    localDate = localDate,
    rawValue = rawValue,
    unit = unit,
  )

  fun recoveryWindow(
    id: String = "rec_1",
    type: RecoveryWindowType = RecoveryWindowType.DELOAD,
    startLocalDate: LocalDate = DEFAULT_DATE,
    endLocalDate: LocalDate? = DEFAULT_DATE.plusDays(6),
    targetMuscleIds: Set<MajorMuscleGroup> = emptySet(),
    targetExerciseIds: Set<String> = emptySet(),
    note: String? = "Synthetic scheduled deload",
  ): RecoveryWindow = RecoveryWindow(
    id = id,
    type = type,
    startLocalDate = startLocalDate,
    endLocalDate = endLocalDate,
    targetMuscleIds = targetMuscleIds,
    targetExerciseIds = targetExerciseIds,
    note = note,
  )

  fun fitNotesParsedBundle(
    sourceFormat: FitNotesSourceFormat = FitNotesSourceFormat.FITNOTES_SQLITE,
    baseDate: LocalDate = DEFAULT_DATE.minusDays(7),
  ): FitNotesParsedBundle = buildSyntheticFitNotesBundle(sourceFormat, baseDate)

  fun syntheticFitNotesWorkoutCsv(baseDate: LocalDate = DEFAULT_DATE.minusDays(7)): String =
    buildSyntheticWorkoutCsv(baseDate)

  fun syntheticFitNotesBodyTrackerCsv(baseDate: LocalDate = DEFAULT_DATE.minusDays(7)): String =
    buildSyntheticBodyTrackerCsv(baseDate)
}
