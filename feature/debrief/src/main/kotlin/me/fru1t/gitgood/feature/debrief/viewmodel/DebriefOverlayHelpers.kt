package me.fru1t.gitgood.feature.debrief.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.toRoute
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.debrief.DebriefInputPatch
import me.fru1t.gitgood.core.contracts.debrief.DebriefSnapshot
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent

internal data class DebriefLocalOverlay(
  val segmentId: String,
  val noteDraft: String? = null,
  val rirOverrides: Map<String, RirFeedback?> = emptyMap(),
  val sentimentOverride: WorkoutSentiment? = null,
  val hasSentimentOverride: Boolean = false,
  val updateTemplateOverride: Boolean? = null,
  val isFinalizing: Boolean = false,
  val finalizeError: String? = null,
  val inputSaveError: String? = null,
  val lootRevealExpanded: Boolean = false,
  val isMarkingLootbox: Boolean = false,
  val lootboxOpenedOptimistic: Boolean = false,
  val calibrationDiffDrawerOpen: Boolean = false,
)

internal data class DebriefAuxiliaryMetadata(
  val exerciseNamesById: Map<String, String> = emptyMap(),
  val primaryMuscleByExerciseId: Map<String, MajorMuscleGroup> = emptyMap(),
  val calibrationSessionCounts: Map<Pair<String, String>, Int> = emptyMap(),
)

internal suspend fun loadDebriefAuxiliaryMetadata(
  snapshot: DebriefSnapshot,
  exerciseStore: ExerciseStore,
  calibrationStore: CalibrationStore,
): DebriefAuxiliaryMetadata {
  val exercises = runCatching { exerciseStore.getAllExercises() }.getOrDefault(emptyList())
  val namesById = exercises.associate { it.exercise.uuid to it.exercise.canonicalName }
  val primaryMuscleById = exercises.mapNotNull { item ->
    val primary = item.activeVersion.majorSubregionRatios.primaryMuscles().firstOrNull()
      ?: item.activeVersion.majorSubregionRatios.majorWeights.keys.firstOrNull()
    primary?.let { item.exercise.uuid to it }
  }.toMap()

  val sessionCounts = if (snapshot.calibrationDiff != null) {
    runCatching {
      calibrationStore.getAllCalibrationState().exerciseCalibrations.associate {
        (it.exerciseId to it.pinnedTupleKey) to it.sessionCount
      }
    }.getOrDefault(emptyMap())
  } else {
    emptyMap()
  }

  return DebriefAuxiliaryMetadata(
    exerciseNamesById = namesById,
    primaryMuscleByExerciseId = primaryMuscleById,
    calibrationSessionCounts = sessionCounts,
  )
}

internal fun applyDebriefOverlay(
  base: DebriefContent,
  overlay: DebriefLocalOverlay,
): DebriefContent {
  if (overlay.segmentId != base.segmentId) return base
  val isPending = base.finalizationStatus == FinalizationStatus.PENDING_DEBRIEF
  val updatedRirs = if (isPending && overlay.rirOverrides.isNotEmpty()) {
    base.unansweredRirExercises.map { item ->
      if (item.commitExerciseId in overlay.rirOverrides) {
        item.copy(selectedRir = overlay.rirOverrides[item.commitExerciseId])
      } else {
        item
      }
    }
  } else {
    base.unansweredRirExercises
  }
  val resolvedSentiment = if (isPending && overlay.hasSentimentOverride) {
    overlay.sentimentOverride
  } else {
    base.overallSentiment
  }
  val resolvedRoughOrLight = base.isSoleZeroRepCommit ||
    base.workingSetsCount == 0 ||
    base.totalCompletedReps == 0 ||
    resolvedSentiment == WorkoutSentiment.DRAINED ||
    resolvedSentiment == WorkoutSentiment.ROUGH
  return base.copy(
    unansweredRirExercises = updatedRirs,
    overallSentiment = resolvedSentiment,
    isRoughOrLightSession = resolvedRoughOrLight,
    debriefNote = if (isPending && overlay.noteDraft != null) {
      overlay.noteDraft
    } else {
      base.debriefNote
    },
    updateTemplateRequested = if (isPending && overlay.updateTemplateOverride != null) {
      overlay.updateTemplateOverride
    } else {
      base.updateTemplateRequested
    },
    isFinalizing = overlay.isFinalizing,
    finalizeError = overlay.finalizeError,
    inputSaveError = overlay.inputSaveError,
    lootboxOpened = base.lootboxOpened || overlay.lootboxOpenedOptimistic,
    lootRevealExpanded = overlay.lootRevealExpanded,
    isMarkingLootbox = overlay.isMarkingLootbox,
    calibrationDiffDrawerOpen = overlay.calibrationDiffDrawerOpen,
  )
}

internal data class DebriefRouteArgs(
  val commitId: String,
  val initialSegmentId: String,
  val launchMode: DebriefLaunchMode,
)

internal fun extractDebriefRouteArgs(handle: SavedStateHandle): DebriefRouteArgs {
  val parsed = runCatching { handle.toRoute<NavRoute.Debrief>() }.getOrNull()
  val commitId = handle.get<String>("commitId") ?: parsed?.commitId ?: ""
  val segmentId = handle.get<String>("segmentId") ?: parsed?.segmentId ?: ""
  val mode = when (val raw = handle.get<Any>("mode")) {
    is DebriefLaunchMode -> raw
    is String -> runCatching { DebriefLaunchMode.valueOf(raw) }.getOrNull()
    else -> null
  } ?: parsed?.mode ?: DebriefLaunchMode.LIVE
  return DebriefRouteArgs(commitId = commitId, initialSegmentId = segmentId, launchMode = mode)
}

internal fun buildRirToggleAction(
  content: DebriefContent,
  commitExerciseId: String,
  rir: RirFeedback,
): Pair<RirFeedback?, DebriefInputPatch> {
  val current = content.unansweredRirExercises
    .firstOrNull { it.commitExerciseId == commitExerciseId }?.selectedRir
  val nextRir = if (current == rir) null else rir
  return nextRir to DebriefInputPatch(exerciseRirUpdates = mapOf(commitExerciseId to nextRir))
}

internal fun buildSentimentToggleAction(
  content: DebriefContent,
  sentiment: WorkoutSentiment,
): Pair<WorkoutSentiment?, DebriefInputPatch> {
  val clearing = content.overallSentiment == sentiment
  val next = if (clearing) null else sentiment
  val patch = if (clearing) {
    DebriefInputPatch(clearOverallSentiment = true)
  } else {
    DebriefInputPatch(overallSentiment = sentiment)
  }
  return next to patch
}

internal fun formatDebriefAppError(error: AppError): String = when (error) {
  is AppError.ValidationError -> error.reason
  is AppError.InvariantBlocked -> error.reason
  is AppError.Conflict -> error.details
  is AppError.NotFound -> "${error.entity} (${error.id}) not found."
  is AppError.StorageCorrupt -> error.details
  is AppError.SchemaInvalid -> error.details
  is AppError.UnsupportedSchemaVersion -> "Unsupported version ${error.found}."
  AppError.Offline -> "Offline."
  AppError.AuthUnconfigured -> "Authentication unconfigured."
  AppError.AuthInvalid -> "Authentication invalid."
  AppError.RateLimited -> "Rate limited."
  AppError.Timeout20s -> "Request timed out."
}
