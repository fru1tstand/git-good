package me.fru1t.gitgood.infra.portability

import me.fru1t.gitgood.core.contracts.settings.FullDataSnapshot
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.ExerciseVersion

/**
 * Validates commit, telemetry, progression, health, calibration, and analytics integrity
 * inside a decoded [FullDataSnapshot].
 */
internal object SnapshotHistoryIntegrityValidator {

  fun validate(
    snapshot: FullDataSnapshot,
    exerciseIds: Set<String>,
    versionById: Map<String, ExerciseVersion>,
    templateIds: Set<String>,
  ): String? {
    validateCommits(snapshot, exerciseIds, versionById)?.let { return it }
    validateProgressionAndHealth(snapshot)?.let { return it }
    validateCalibrationAndAnalytics(snapshot, exerciseIds, templateIds)?.let { return it }
    return null
  }

  private fun validateCommits(
    snapshot: FullDataSnapshot,
    exerciseIds: Set<String>,
    versionById: Map<String, ExerciseVersion>,
  ): String? {
    val commitIds = collectUniqueIds(snapshot.commits.map { it.id })
      ?: return "Duplicate or blank Commit.id."
    val segmentIds = HashSet<String>(snapshot.commitSegments.size)
    for (segment in snapshot.commitSegments) {
      if (segment.id.isBlank() || !segmentIds.add(segment.id)) {
        return "Duplicate or blank CommitSegment.id '${segment.id}'."
      }
      if (segment.commitId !in commitIds) {
        return "CommitSegment '${segment.id}' references missing Commit '${segment.commitId}'."
      }
    }

    val sectionIds = HashSet<String>(snapshot.commitSections.size)
    for (section in snapshot.commitSections) {
      if (section.id.isBlank() || !sectionIds.add(section.id)) {
        return "Duplicate or blank CommitSection.id '${section.id}'."
      }
      if (section.segmentId !in segmentIds) {
        return "CommitSection '${section.id}' references missing CommitSegment '${section.segmentId}'."
      }
    }

    val commitExercisesById = HashMap<String, CommitExercise>(snapshot.commitExercises.size)
    for (ex in snapshot.commitExercises) {
      if (ex.id.isBlank() || commitExercisesById.put(ex.id, ex) != null) {
        return "Duplicate or blank CommitExercise.id '${ex.id}'."
      }
      if (ex.sectionId !in sectionIds) {
        return "CommitExercise '${ex.id}' references missing CommitSection '${ex.sectionId}'."
      }
      if (ex.exerciseId !in exerciseIds) {
        return "CommitExercise '${ex.id}' references missing Exercise '${ex.exerciseId}'."
      }
      val version = versionById[ex.exerciseVersionId]
        ?: return "CommitExercise '${ex.id}' references missing ExerciseVersion '${ex.exerciseVersionId}'."
      if (version.exerciseId != ex.exerciseId) {
        return "CommitExercise '${ex.id}' version '${ex.exerciseVersionId}' does not belong to '${ex.exerciseId}'."
      }
    }

    val commitSetIds = HashSet<String>(snapshot.commitSets.size)
    for (set in snapshot.commitSets) {
      if (set.id.isBlank() || !commitSetIds.add(set.id)) {
        return "Duplicate or blank CommitSet.id '${set.id}'."
      }
      val parent = commitExercisesById[set.commitExerciseId]
        ?: return "CommitSet '${set.id}' references missing CommitExercise '${set.commitExerciseId}'."
      val version = versionById[set.exerciseVersionId]
        ?: return "CommitSet '${set.id}' references missing ExerciseVersion '${set.exerciseVersionId}'."
      if (version.exerciseId != parent.exerciseId) {
        return "CommitSet '${set.id}' version '${set.exerciseVersionId}' mismatches exercise '${parent.exerciseId}'."
      }
      if (!set.effectiveLoadSi.isFinite() || !set.perSideEffectiveLoadSi.isFinite()) {
        return "CommitSet '${set.id}' has non-finite effective load values."
      }
    }

    return validateTelemetry(snapshot, commitSetIds, exerciseIds, versionById)
  }

  private fun validateTelemetry(
    snapshot: FullDataSnapshot,
    commitSetIds: Set<String>,
    exerciseIds: Set<String>,
    versionById: Map<String, ExerciseVersion>,
  ): String? {
    val telemetryIds = HashSet<String>(snapshot.predictionTelemetry.size)
    for (telemetry in snapshot.predictionTelemetry) {
      if (telemetry.id.isBlank() || !telemetryIds.add(telemetry.id)) {
        return "Duplicate or blank PredictionTelemetry.id '${telemetry.id}'."
      }
      val setId = telemetry.commitSetId
      if (setId != null && setId !in commitSetIds) {
        return "PredictionTelemetry '${telemetry.id}' references missing CommitSet '$setId'."
      }
      if (telemetry.exerciseId !in exerciseIds) {
        return "PredictionTelemetry '${telemetry.id}' references missing Exercise '${telemetry.exerciseId}'."
      }
      val version = versionById[telemetry.exerciseVersionId]
        ?: return "PredictionTelemetry '${telemetry.id}' references missing ExerciseVersion '${telemetry.exerciseVersionId}'."
      if (version.exerciseId != telemetry.exerciseId) {
        return "PredictionTelemetry '${telemetry.id}' version '${telemetry.exerciseVersionId}' mismatches exercise '${telemetry.exerciseId}'."
      }
    }
    return null
  }

  private fun validateProgressionAndHealth(snapshot: FullDataSnapshot): String? {
    if (collectUniqueIds(snapshot.ledgerEntries.map { it.id }) == null) {
      return "Duplicate or blank LedgerEntry.id."
    }
    if (snapshot.achievementProgress.map { it.achievementId }.toSet().size != snapshot.achievementProgress.size) {
      return "Duplicate AchievementProgress.achievementId."
    }
    val rewindSeasons = HashSet<String>(snapshot.quarterlyRewindSnapshots.size)
    for (rewind in snapshot.quarterlyRewindSnapshots) {
      if (!rewindSeasons.add(rewind.seasonId.value)) {
        return "Duplicate QuarterlyRewindSnapshot.seasonId '${rewind.seasonId.value}'."
      }
      if (rewind.endLocalDate.isBefore(rewind.startLocalDate)) {
        return "QuarterlyRewindSnapshot '${rewind.seasonId.value}' has endLocalDate before startLocalDate."
      }
    }
    val bwIds = HashSet<String>(snapshot.bodyweightRecords.size)
    for (bw in snapshot.bodyweightRecords) {
      if (bw.id.isBlank() || !bwIds.add(bw.id)) {
        return "Duplicate or blank BodyweightRecord.id '${bw.id}'."
      }
      if (!bw.rawValue.isFinite() || bw.rawValue <= 0.0) {
        return "BodyweightRecord '${bw.id}' has invalid rawValue ${bw.rawValue}."
      }
    }
    val windowIds = HashSet<String>(snapshot.recoveryWindows.size)
    for (window in snapshot.recoveryWindows) {
      if (window.id.isBlank() || !windowIds.add(window.id)) {
        return "Duplicate or blank RecoveryWindow.id '${window.id}'."
      }
      val end = window.endLocalDate
      if (end != null && end.isBefore(window.startLocalDate)) {
        return "RecoveryWindow '${window.id}' has endLocalDate before startLocalDate."
      }
    }
    return null
  }

  private fun validateCalibrationAndAnalytics(
    snapshot: FullDataSnapshot,
    exerciseIds: Set<String>,
    templateIds: Set<String>,
  ): String? {
    val calibKeys = HashSet<Pair<String, String>>(snapshot.exerciseCalibrations.size)
    for (calib in snapshot.exerciseCalibrations) {
      if (calib.exerciseId !in exerciseIds) {
        return "ExerciseCalibration references missing Exercise '${calib.exerciseId}'."
      }
      if (!calibKeys.add(calib.exerciseId to calib.pinnedTupleKey)) {
        return "Duplicate ExerciseCalibration (${calib.exerciseId}, ${calib.pinnedTupleKey})."
      }
    }
    val scaleKeys = HashSet<Triple<String, String, Any>>(snapshot.exerciseMuscleScales.size)
    for (scale in snapshot.exerciseMuscleScales) {
      if (scale.exerciseId !in exerciseIds) {
        return "ExerciseMuscleScale references missing Exercise '${scale.exerciseId}'."
      }
      if (!scaleKeys.add(Triple(scale.exerciseId, scale.pinnedTupleKey, scale.muscleId))) {
        return "Duplicate ExerciseMuscleScale (${scale.exerciseId}, ${scale.pinnedTupleKey}, ${scale.muscleId})."
      }
    }
    val msiKeys = HashSet<Pair<Any, Any>>(snapshot.muscleStrengthIndices.size)
    for (msi in snapshot.muscleStrengthIndices) {
      if (!msiKeys.add(msi.muscleId to msi.anchorUnitClass)) {
        return "Duplicate MuscleStrengthIndex (${msi.muscleId}, ${msi.anchorUnitClass})."
      }
      val refId = msi.referenceExerciseId
      if (refId != null && refId !in exerciseIds) {
        return "MuscleStrengthIndex references missing referenceExerciseId '$refId'."
      }
    }
    val baselineKeys = HashSet<Pair<String, Any>>(snapshot.templateMuscleBaselines.size)
    for (baseline in snapshot.templateMuscleBaselines) {
      if (baseline.templateId !in templateIds) {
        return "TemplateMuscleBaseline references missing WorkoutTemplate '${baseline.templateId}'."
      }
      if (!baselineKeys.add(baseline.templateId to baseline.muscleId)) {
        return "Duplicate TemplateMuscleBaseline (${baseline.templateId}, ${baseline.muscleId})."
      }
    }
    val dailyKeys = HashSet<Pair<Any, Any>>(snapshot.derivedDailySnapshots.size)
    for (daily in snapshot.derivedDailySnapshots) {
      if (!dailyKeys.add(daily.localDate to daily.muscleId)) {
        return "Duplicate DerivedDailySnapshot (${daily.localDate}, ${daily.muscleId})."
      }
    }
    if (collectUniqueIds(snapshot.customChartConfigs.map { it.id }) == null) {
      return "Duplicate or blank CustomChartConfig.id."
    }
    if (collectUniqueIds(snapshot.cachedInsights.map { it.id }) == null) {
      return "Duplicate or blank CachedInsight.id."
    }
    return null
  }
}

internal fun collectUniqueIds(ids: List<String>): Set<String>? {
  val set = HashSet<String>(ids.size)
  for (id in ids) {
    if (id.isBlank() || !set.add(id)) return null
  }
  return set
}
