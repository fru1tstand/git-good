package me.fru1t.gitgood.core.database.schema

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.entity.CommitEntity
import me.fru1t.gitgood.core.database.entity.CommitExerciseEntity
import me.fru1t.gitgood.core.database.entity.CommitSectionEntity
import me.fru1t.gitgood.core.database.entity.CommitSegmentEntity
import me.fru1t.gitgood.core.database.entity.CommitSetEntity
import me.fru1t.gitgood.core.database.entity.ExerciseEntity
import me.fru1t.gitgood.core.database.entity.ExerciseFamilyEntity
import me.fru1t.gitgood.core.database.entity.ExerciseVersionEntity
import me.fru1t.gitgood.core.database.entity.LedgerEntryEntity
import me.fru1t.gitgood.core.database.entity.PredictionTelemetryEntity
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.XpBucket

internal object GitGoodDatabaseTestHelper {
  fun createInMemoryDb(): GitGoodDatabase {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return Room.inMemoryDatabaseBuilder(context, GitGoodDatabase::class.java)
      .allowMainThreadQueries()
      .build()
  }

  fun syntheticProfile(): MeasurementProfile = MeasurementProfile(
    anchorDimension = AnchorDimension.WEIGHT,
    anchorUnitClass = AnchorUnitClass.MASS_KG,
    reactiveDimension = ReactiveDimension.REPS,
  )

  fun syntheticRatios(
    primary: MajorMuscleGroup = MajorMuscleGroup.CHEST,
  ): MajorSubregionRatios = MajorSubregionRatios(
    majorWeights = mapOf(primary to 1.0),
  )

  fun family(id: String = "fam_press"): ExerciseFamilyEntity = ExerciseFamilyEntity(
    id = id,
    name = "Horizontal Press",
    primaryMuscle = MajorMuscleGroup.CHEST,
    reactiveDimension = ReactiveDimension.REPS,
    defaultSubRegionShares = MuscleSubRegion.defaultSharesForGroup(MajorMuscleGroup.CHEST),
  )

  fun exercise(
    uuid: String = "ex_1",
    name: String = "Synthetic Bench",
    defaultPresetId: String? = null,
    createdAtUtc: Long = 1_768_478_400_000L,
    preferredSpeedUnit: SpeedDisplayUnit? = null,
  ): ExerciseEntity = ExerciseEntity(
    uuid = uuid,
    canonicalName = name,
    catalogSlug = null,
    synonyms = listOf("Flat Bench"),
    activeVersionId = "${uuid}_v1",
    movementVerb = MovementVerb.PRESS,
    equipmentType = EquipmentType.BARBELL,
    defaultLoadMode = LoadMode.COMBINED_BILATERAL,
    bodyweightFraction = 0.0,
    fixtures = emptyList(),
    isHidden = false,
    isUserEdited = false,
    setupNotes = null,
    defaultRestSeconds = 120,
    defaultStationPresetId = defaultPresetId,
    createdAtUtc = createdAtUtc,
    preferredSpeedUnit = preferredSpeedUnit,
  )

  fun version(
    exerciseId: String = "ex_1",
    versionNum: Int = 1,
    familyId: String = "fam_press",
    createdAtUtc: Long = 1_768_478_400_000L,
  ): ExerciseVersionEntity = ExerciseVersionEntity(
    id = "${exerciseId}_v$versionNum",
    exerciseId = exerciseId,
    versionNum = versionNum,
    majorSubregionRatios = syntheticRatios(),
    measurementProfile = syntheticProfile(),
    familyId = familyId,
    systemicCostFactor = 1.0,
    createdAtUtc = createdAtUtc,
  )

  fun commit(
    id: String,
    localDate: LocalDate,
    createdAtUtc: Long,
  ): CommitEntity = CommitEntity(
    id = id,
    localDate = localDate,
    timestampUtc = createdAtUtc,
    createdAtUtc = createdAtUtc,
    utcOffsetMinutes = 0,
    ianaZoneId = "UTC",
    seasonId = SeasonId.fromLocalDate(localDate),
    note = null,
  )

  fun segment(
    id: String,
    commitId: String,
    index: Int = 0,
    finalizationStatus: FinalizationStatus = FinalizationStatus.FINALIZED,
    lootboxOpened: Boolean = true,
    finishedAtUtc: Long = 1_768_478_400_000L,
  ): CommitSegmentEntity = CommitSegmentEntity(
    id = id,
    commitId = commitId,
    segmentIndex = index,
    originType = OriginType.BLANK,
    workoutTemplateId = null,
    branchId = null,
    cycleId = null,
    effortSlider = 7,
    overallSentiment = null,
    debriefNote = null,
    updateTemplateRequested = false,
    startedAtUtc = finishedAtUtc - 1_800_000L,
    finishedAtUtc = finishedAtUtc,
    elapsedDurationMs = 1_800_000L,
    templateCompletionStatus = TemplateCompletionStatus.NOT_APPLICABLE,
    finalizationStatus = finalizationStatus,
    lootboxOpened = lootboxOpened,
    frozenLoads = null,
    frozenCalibrationDiff = null,
  )

  fun section(id: String, segmentId: String): CommitSectionEntity = CommitSectionEntity(
    id = id,
    segmentId = segmentId,
    sortOrder = 0,
    isSupersetGroup = false,
  )

  fun commitExercise(
    id: String,
    sectionId: String,
    exerciseId: String = "ex_1",
  ): CommitExerciseEntity = CommitExerciseEntity(
    id = id,
    sectionId = sectionId,
    exerciseId = exerciseId,
    exerciseVersionId = "${exerciseId}_v1",
    canonicalNameSnapshot = "Synthetic Bench",
    customSectionTitle = null,
    sortOrder = 0,
    restSecondsUsed = 120,
    rirFeedback = null,
    isCutShort = false,
    wasSwapped = false,
  )

  fun commitSet(
    id: String,
    commitExerciseId: String,
    exerciseVersionId: String = "ex_1_v1",
    completedAtUtc: Long = 1_768_478_400_000L,
  ): CommitSetEntity = CommitSetEntity(
    id = id,
    commitExerciseId = commitExerciseId,
    sequenceIndex = 0,
    exerciseVersionId = exerciseVersionId,
    pinnedTupleKey = "",
    pinnedValues = emptyMap(),
    rawAnchor = 100.0,
    rawReactive = 8,
    isUnilateralSplit = false,
    actualReactiveLeft = null,
    actualReactiveRight = null,
    stationSnapshot = StationSnapshot(inputUnit = InputUnit.KG),
    effectiveLoadSi = 100.0,
    perSideEffectiveLoadSi = 50.0,
    attributes = SetAttributes(),
    completedAtUtc = completedAtUtc,
    setStimulus = 42.0,
    prFlags = PrFlags(),
  )

  fun ledgerEntry(
    id: String,
    localDate: LocalDate,
    createdAtUtc: Long,
    xpDelta: Int,
    bucket: XpBucket = XpBucket.A,
    muscleId: MajorMuscleGroup? = MajorMuscleGroup.CHEST,
    countsTowardSeasonal: Boolean = true,
    sourceType: LedgerSourceType = LedgerSourceType.COMMIT,
    commitId: String? = null,
    segmentId: String? = null,
  ): LedgerEntryEntity = LedgerEntryEntity(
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
    description = "Synthetic XP",
  )

  fun telemetry(
    id: String,
    commitSetId: String?,
    exerciseId: String = "ex_1",
  ): PredictionTelemetryEntity = PredictionTelemetryEntity(
    id = id,
    commitSetId = commitSetId,
    exerciseId = exerciseId,
    exerciseVersionId = "${exerciseId}_v1",
    pinnedTupleKey = "",
    predictedAnchor = 100.0,
    predictedReactive = 8,
    predictionTier = 1,
    actualAnchor = 100.0,
    actualReactive = 8,
    effortSlider = 7,
    intraSessionFatigue = 0.0,
    rirFeedback = null,
    recordedAtUtc = 1_768_478_400_000L,
  )
}
