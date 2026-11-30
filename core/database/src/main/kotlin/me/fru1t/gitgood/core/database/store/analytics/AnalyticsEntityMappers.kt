package me.fru1t.gitgood.core.database.store.analytics

import me.fru1t.gitgood.core.database.entity.CachedInsightEntity
import me.fru1t.gitgood.core.database.entity.CustomChartConfigEntity
import me.fru1t.gitgood.core.database.entity.DerivedDailySnapshotEntity
import me.fru1t.gitgood.core.database.entity.ExerciseCalibrationEntity
import me.fru1t.gitgood.core.database.entity.ExerciseMuscleScaleEntity
import me.fru1t.gitgood.core.database.entity.MuscleStrengthIndexEntity
import me.fru1t.gitgood.core.model.CachedInsight
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.MuscleStrengthIndex

internal fun ExerciseCalibrationEntity.toDomain(): ExerciseCalibration = ExerciseCalibration(
  exerciseId = exerciseId,
  pinnedTupleKey = pinnedTupleKey,
  ke = ke,
  sessionCount = sessionCount,
  updatedAtUtc = updatedAtUtc,
)

internal fun ExerciseCalibration.toEntity(): ExerciseCalibrationEntity = ExerciseCalibrationEntity(
  exerciseId = exerciseId,
  pinnedTupleKey = pinnedTupleKey,
  ke = ke,
  sessionCount = sessionCount,
  updatedAtUtc = updatedAtUtc,
)

internal fun ExerciseMuscleScaleEntity.toDomain(): ExerciseMuscleScale = ExerciseMuscleScale(
  exerciseId = exerciseId,
  pinnedTupleKey = pinnedTupleKey,
  muscleId = muscleId,
  sem = sem,
  updatedAtUtc = updatedAtUtc,
)

internal fun ExerciseMuscleScale.toEntity(): ExerciseMuscleScaleEntity = ExerciseMuscleScaleEntity(
  exerciseId = exerciseId,
  pinnedTupleKey = pinnedTupleKey,
  muscleId = muscleId,
  sem = sem,
  updatedAtUtc = updatedAtUtc,
)

internal fun MuscleStrengthIndexEntity.toDomain(): MuscleStrengthIndex = MuscleStrengthIndex(
  muscleId = muscleId,
  anchorUnitClass = anchorUnitClass,
  referenceExerciseId = referenceExerciseId,
  msi = msi,
  isManualOverride = isManualOverride,
  updatedAtUtc = updatedAtUtc,
)

internal fun MuscleStrengthIndex.toEntity(): MuscleStrengthIndexEntity = MuscleStrengthIndexEntity(
  muscleId = muscleId,
  anchorUnitClass = anchorUnitClass,
  referenceExerciseId = referenceExerciseId,
  msi = msi,
  isManualOverride = isManualOverride,
  updatedAtUtc = updatedAtUtc,
)

internal fun DerivedDailySnapshotEntity.toDomain(): DerivedDailySnapshot = DerivedDailySnapshot(
  localDate = localDate,
  muscleId = muscleId,
  dailyLoad = dailyLoad,
  capacity42d = capacity42d,
  acute7d = acute7d,
  freshness = freshness,
  neglectRatio = neglectRatio,
  dailySystemicLoad = dailySystemicLoad,
  dailyXp = dailyXp,
  commitCount = commitCount,
  activeRecoveryMask = activeRecoveryMask,
  subRegionL1Error = subRegionL1Error,
  subRegionWatermark = subRegionWatermark,
)

internal fun DerivedDailySnapshot.toEntity(): DerivedDailySnapshotEntity =
  DerivedDailySnapshotEntity(
    localDate = localDate,
    muscleId = muscleId,
    dailyLoad = dailyLoad,
    capacity42d = capacity42d,
    acute7d = acute7d,
    freshness = freshness,
    neglectRatio = neglectRatio,
    dailySystemicLoad = dailySystemicLoad,
    dailyXp = dailyXp,
    commitCount = commitCount,
    activeRecoveryMask = activeRecoveryMask,
    subRegionL1Error = subRegionL1Error,
    subRegionWatermark = subRegionWatermark,
  )

internal fun CachedInsightEntity.toDomain(): CachedInsight = CachedInsight(
  id = id,
  ruleId = ruleId,
  title = title,
  summary = summary,
  bucketAN = bucketAN,
  bucketBN = bucketBN,
  metricDelta = metricDelta,
  dismissed = dismissed,
  computedAtUtc = computedAtUtc,
)

internal fun CachedInsight.toEntity(): CachedInsightEntity = CachedInsightEntity(
  id = id,
  ruleId = ruleId,
  title = title,
  summary = summary,
  bucketAN = bucketAN,
  bucketBN = bucketBN,
  metricDelta = metricDelta,
  dismissed = dismissed,
  computedAtUtc = computedAtUtc,
)

internal fun CustomChartConfigEntity.toDomain(): CustomChartConfig = CustomChartConfig(
  id = id,
  title = title,
  axisMode = axisMode,
  primarySeries = primarySeries,
  secondarySeries = secondarySeries,
  timeframe = timeframe,
  useViewTimeNormalized = useViewTimeNormalized,
  pinnedToToday = pinnedToToday,
  pinOrder = pinOrder,
)

internal fun CustomChartConfig.toEntity(): CustomChartConfigEntity = CustomChartConfigEntity(
  id = id,
  title = title,
  axisMode = axisMode,
  primarySeries = primarySeries,
  secondarySeries = secondarySeries,
  timeframe = timeframe,
  useViewTimeNormalized = useViewTimeNormalized,
  pinnedToToday = pinnedToToday,
  pinOrder = pinOrder,
)
