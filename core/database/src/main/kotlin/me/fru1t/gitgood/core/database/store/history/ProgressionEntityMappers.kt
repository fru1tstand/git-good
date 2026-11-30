package me.fru1t.gitgood.core.database.store.history

import me.fru1t.gitgood.core.contracts.character.QuarterlyRewindSummary
import me.fru1t.gitgood.core.database.entity.AchievementProgressEntity
import me.fru1t.gitgood.core.database.entity.BodyweightRecordEntity
import me.fru1t.gitgood.core.database.entity.LedgerEntryEntity
import me.fru1t.gitgood.core.database.entity.QuarterlyRewindSnapshotEntity
import me.fru1t.gitgood.core.database.entity.RecoveryWindowEntity
import me.fru1t.gitgood.core.model.AchievementProgress
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.RecoveryWindow

internal fun LedgerEntryEntity.toDomain(): LedgerEntry = LedgerEntry(
  id = id,
  localDate = localDate,
  createdAtUtc = createdAtUtc,
  seasonId = seasonId,
  countsTowardSeasonal = countsTowardSeasonal,
  sourceType = sourceType,
  bucket = bucket,
  xpDelta = xpDelta,
  muscleId = muscleId,
  commitId = commitId,
  segmentId = segmentId,
  description = description,
)

internal fun LedgerEntry.toEntity(): LedgerEntryEntity = LedgerEntryEntity(
  id = id,
  localDate = localDate,
  createdAtUtc = createdAtUtc,
  seasonId = seasonId,
  countsTowardSeasonal = countsTowardSeasonal,
  sourceType = sourceType,
  bucket = bucket,
  xpDelta = xpDelta,
  muscleId = muscleId,
  commitId = commitId,
  segmentId = segmentId,
  description = description,
)

internal fun AchievementProgressEntity.toDomain(): AchievementProgress = AchievementProgress(
  achievementId = achievementId,
  completionCount = completionCount,
  currentSiProgress = currentSiProgress,
  nextSiTarget = nextSiTarget,
  lastUnlockedAtUtc = lastUnlockedAtUtc,
)

internal fun AchievementProgress.toEntity(): AchievementProgressEntity = AchievementProgressEntity(
  achievementId = achievementId,
  completionCount = completionCount,
  currentSiProgress = currentSiProgress,
  nextSiTarget = nextSiTarget,
  lastUnlockedAtUtc = lastUnlockedAtUtc,
)

internal fun QuarterlyRewindSnapshotEntity.toDomain(): QuarterlyRewindSnapshot =
  QuarterlyRewindSnapshot(
    seasonId = seasonId,
    startLocalDate = startLocalDate,
    endLocalDate = endLocalDate,
    viewed = viewed,
    finalSeasonalAthleteLevel = finalSeasonalAthleteLevel,
    totalSeasonalXp = totalSeasonalXp,
    muscleFinalLevels = muscleFinalLevels,
    totalCommits = totalCommits,
    totalWorkingSets = totalWorkingSets,
    totalEffectiveTonnageSi = totalEffectiveTonnageSi,
    totalCardioDistanceSi = totalCardioDistanceSi,
    longestEffectiveStreak = longestEffectiveStreak,
    completedBranchCyclesCount = completedBranchCyclesCount,
    highlights = highlights,
    generatedAtUtc = generatedAtUtc,
  )

internal fun QuarterlyRewindSnapshot.toEntity(): QuarterlyRewindSnapshotEntity =
  QuarterlyRewindSnapshotEntity(
    seasonId = seasonId,
    startLocalDate = startLocalDate,
    endLocalDate = endLocalDate,
    viewed = viewed,
    finalSeasonalAthleteLevel = finalSeasonalAthleteLevel,
    totalSeasonalXp = totalSeasonalXp,
    muscleFinalLevels = muscleFinalLevels,
    totalCommits = totalCommits,
    totalWorkingSets = totalWorkingSets,
    totalEffectiveTonnageSi = totalEffectiveTonnageSi,
    totalCardioDistanceSi = totalCardioDistanceSi,
    longestEffectiveStreak = longestEffectiveStreak,
    completedBranchCyclesCount = completedBranchCyclesCount,
    highlights = highlights,
    generatedAtUtc = generatedAtUtc,
  )

internal fun QuarterlyRewindSnapshotEntity.toSummary(): QuarterlyRewindSummary =
  QuarterlyRewindSummary(
    seasonId = seasonId,
    startLocalDate = startLocalDate,
    endLocalDate = endLocalDate,
    finalSeasonalAthleteLevel = finalSeasonalAthleteLevel,
    totalCommits = totalCommits,
    viewed = viewed,
  )

internal fun BodyweightRecordEntity.toDomain(): BodyweightRecord = BodyweightRecord(
  id = id,
  timestampUtc = timestampUtc,
  createdAtUtc = createdAtUtc,
  utcOffsetMinutes = utcOffsetMinutes,
  ianaZoneId = ianaZoneId,
  localDate = localDate,
  rawValue = rawValue,
  unit = unit,
)

internal fun BodyweightRecord.toEntity(): BodyweightRecordEntity = BodyweightRecordEntity(
  id = id,
  timestampUtc = timestampUtc,
  createdAtUtc = createdAtUtc,
  utcOffsetMinutes = utcOffsetMinutes,
  ianaZoneId = ianaZoneId,
  localDate = localDate,
  rawValue = rawValue,
  unit = unit,
)

internal fun RecoveryWindowEntity.toDomain(): RecoveryWindow = RecoveryWindow(
  id = id,
  type = type,
  startLocalDate = startLocalDate,
  endLocalDate = endLocalDate,
  targetMuscleIds = targetMuscleIds,
  targetExerciseIds = targetExerciseIds,
  checkin14dEnabled = checkin14dEnabled,
  lastCheckinAcknowledgedLocalDate = lastCheckinAcknowledgedLocalDate,
  note = note,
)

internal fun RecoveryWindow.toEntity(): RecoveryWindowEntity = RecoveryWindowEntity(
  id = id,
  type = type,
  startLocalDate = startLocalDate,
  endLocalDate = endLocalDate,
  targetMuscleIds = targetMuscleIds,
  targetExerciseIds = targetExerciseIds,
  checkin14dEnabled = checkin14dEnabled,
  lastCheckinAcknowledgedLocalDate = lastCheckinAcknowledgedLocalDate,
  note = note,
)
