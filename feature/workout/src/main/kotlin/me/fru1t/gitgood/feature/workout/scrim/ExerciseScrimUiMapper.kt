package me.fru1t.gitgood.feature.workout.scrim

import java.util.Locale
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ExerciseScrimContext
import me.fru1t.gitgood.core.contracts.workout.GhostOverloadPreview
import me.fru1t.gitgood.core.contracts.workout.QuickAddPill
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.contracts.workout.ScrimHistorySetItem
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.PinnedTupleKey
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters

/** Pure domain-to-UI mapping, validation, and localization helpers for View 8 (`scrim/`). */
internal object ExerciseScrimUiMapper {

  data class ManualInputValidation(
    val anchor: Double?,
    val reactive: Int?,
    val error: String?,
    val isAddEnabled: Boolean,
  )

  fun mapToContent(
    context: ExerciseScrimContext,
    unitSystem: UnitSystem,
    priorContent: ExerciseScrimContent?,
    ghostPreview: GhostOverloadPreview?,
  ): ExerciseScrimContent {
    val reactiveDim = context.activeVersion.measurementProfile.reactiveDimension
    val unitClass = context.activeVersion.measurementProfile.anchorUnitClass
    val sameExercise = priorContent?.draftExerciseId == context.draftExerciseId
    val anchorInput = if (sameExercise) priorContent.manualAnchorInput else ""
    val reactiveInput = if (sameExercise) priorContent.manualReactiveInput else ""
    val manualValidation = validateManualInput(anchorInput, reactiveInput, context.isBodyweightRelative)

    val notesInput = if (sameExercise && priorContent.isSavingNotes) {
      priorContent.setupNotesInput
    } else {
      context.setupNotes.orEmpty()
    }
    val (est1RmTrend, volumeTrend) = ExerciseScrimContextMapper.mapTrends(context, unitSystem)

    return ExerciseScrimContent(
      draftExerciseId = context.draftExerciseId,
      exerciseId = context.exerciseId,
      title = context.canonicalName,
      customSectionTitle = context.customSectionTitle,
      draftRestSeconds = context.draftRestSeconds,
      restLabel = UnitFormatters.formatDuration(context.draftRestSeconds),
      showRestPicker = priorContent?.showRestPicker ?: false,
      stationLabel = formatStationBadge(context.stationSnapshot),
      stationSnapshot = context.stationSnapshot,
      setupNotesInput = notesInput,
      isSavingNotes = priorContent?.isSavingNotes ?: false,
      setupNotesStatus = priorContent?.setupNotesStatus,
      isCutShort = context.isCutShort,
      isBodyweightRelative = context.isBodyweightRelative,
      missingBodyweight = context.isBodyweightRelative && context.bwEffKg == null,
      bwEffLabel = context.bwEffKg?.let { UnitFormatters.formatWeight(it, unitSystem) },
      todaySets = context.todaySets.mapIndexed { idx, item ->
        mapTodaySet(item, idx + 1, reactiveDim, unitSystem)
      },
      quickAddPills = context.quickAddPills.map {
        mapQuickAddPill(it, context.stationSnapshot.inputUnit, reactiveDim)
      },
      showTier0Notice = context.calibrationCard.predictionTier == 0 && context.multiDayHistory.isEmpty(),
      manualAnchorInput = anchorInput,
      manualReactiveInput = reactiveInput,
      manualWarmupChecked = priorContent?.manualWarmupChecked ?: false,
      manualInputError = manualValidation.error,
      isAddSetEnabled = manualValidation.isAddEnabled,
      ghostPreview = mapGhostPreview(
        preview = ghostPreview,
        inputUnit = context.stationSnapshot.inputUnit,
        reactiveDim = reactiveDim,
        defaultFatigue = context.intraSessionFatigue,
        defaultTier = context.calibrationCard.predictionTier,
      ),
      availablePinnedTuples = context.availablePinnedTuples.map { key ->
        ScrimPinnedTupleOption(key = key, label = if (key.isEmpty()) "Default (No Pinned)" else key)
      },
      selectedPinnedTupleKey = context.selectedPinnedTupleKey,
      projectionCurve = ExerciseScrimContextMapper.mapProjection(context, context.stationSnapshot.inputUnit),
      todayScatterPoints = mapScatterPoints(context.todaySets),
      showAllProjectionPoints = priorContent?.showAllProjectionPoints ?: false,
      multiDayHistory = ExerciseScrimContextMapper.mapHistoryDays(context.multiDayHistory, reactiveDim, unitSystem),
      prTable = ExerciseScrimContextMapper.mapPrTable(context, unitSystem),
      est1RmTrend = est1RmTrend,
      volumeTrend = volumeTrend,
      calibrationCard = ExerciseScrimContextMapper.mapCalibrationCard(context.calibrationCard, unitClass, unitSystem),
      versionHistory = ExerciseScrimContextMapper.mapVersions(context),
      versionHistoryExpanded = priorContent?.versionHistoryExpanded ?: false,
      editingSetMetrics = priorContent?.editingSetMetrics,
      editingSetNote = priorContent?.editingSetNote,
      editingSetSplit = priorContent?.editingSetSplit,
      pendingUndoToken = priorContent?.pendingUndoToken,
      bannerMessage = priorContent?.bannerMessage,
    )
  }

  fun mapGhostPreview(
    preview: GhostOverloadPreview?,
    inputUnit: InputUnit,
    reactiveDim: ReactiveDimension,
    defaultFatigue: Double,
    defaultTier: Int,
  ): ScrimGhostPreviewUi {
    if (preview == null) {
      return ScrimGhostPreviewUi(
        fatigueLabel = String.format(Locale.US, "%.2fx", defaultFatigue),
        tierLabel = "Tier $defaultTier",
      )
    }
    val anchorStr = preview.ghostAnchor?.let { UnitFormatters.formatInputValue(it, inputUnit) } ?: "—"
    val reactiveStr = when {
      preview.isReactiveInfinity -> "∞"
      preview.ghostReactive != null ->
        "${preview.ghostReactive} ${ExerciseScrimContextMapper.reactiveUnitShort(reactiveDim)}"
      else -> "—"
    }
    val overloadStr = preview.overloadDeltaPct?.let { pct ->
      val sign = if (pct >= 0.0) "+" else ""
      String.format(Locale.US, "%s%.1f%%", sign, pct)
    } ?: if (preview.predictionTier == 0) "N/A (Tier 0)" else "—"

    return ScrimGhostPreviewUi(
      suggestedTargetLabel = "$anchorStr × $reactiveStr",
      overloadDeltaLabel = overloadStr,
      isReactiveInfinity = preview.isReactiveInfinity,
      fatigueLabel = String.format(Locale.US, "%.2fx", preview.intraSessionFatigue),
      tierLabel = "Tier ${preview.predictionTier}",
      isComputing = false,
    )
  }

  fun validateManualInput(
    anchorText: String,
    reactiveText: String,
    isBodyweightRelative: Boolean,
  ): ManualInputValidation {
    val trimmedAnchor = anchorText.trim()
    val trimmedReactive = reactiveText.trim()
    if (trimmedAnchor.isEmpty() && trimmedReactive.isEmpty()) {
      return ManualInputValidation(null, null, error = null, isAddEnabled = false)
    }

    var parsedAnchor: Double? = null
    if (trimmedAnchor.isNotEmpty()) {
      val a = trimmedAnchor.toDoubleOrNull()
      if (a == null || !a.isFinite()) {
        return ManualInputValidation(null, null, error = "Enter a valid number for load/anchor.", isAddEnabled = false)
      }
      if (!isBodyweightRelative && a < 0.0) {
        return ManualInputValidation(null, null, error = "Load cannot be negative unless bodyweight-relative.", isAddEnabled = false)
      }
      parsedAnchor = a
    }

    var parsedReactive: Int? = null
    if (trimmedReactive.isNotEmpty()) {
      val r = trimmedReactive.toIntOrNull()
      if (r == null || r < 0) {
        return ManualInputValidation(null, null, error = "Enter a whole number >= 0 for reps/reactive.", isAddEnabled = false)
      }
      parsedReactive = r
    }

    return ManualInputValidation(parsedAnchor, parsedReactive, error = null, isAddEnabled = parsedAnchor != null && parsedReactive != null)
  }

  fun buildCommitSetForCopy(
    item: ScrimHistorySetItem,
    sequenceIndex: Int,
    exerciseVersionId: String,
    pinnedTupleKey: String,
  ): CommitSet = CommitSet(
    id = "copy_${sequenceIndex}_${item.rawReactive}",
    commitExerciseId = "copy_source",
    sequenceIndex = sequenceIndex,
    exerciseVersionId = exerciseVersionId,
    pinnedTupleKey = pinnedTupleKey,
    pinnedValues = PinnedTupleKey.parseOrNull(pinnedTupleKey).orEmpty(),
    rawAnchor = item.rawAnchor,
    rawReactive = item.rawReactive,
    stationSnapshot = item.stationSnapshot,
    effectiveLoadSi = item.effectiveLoadSi,
    attributes = item.attributes,
    note = item.note,
    completedAtUtc = 0L,
    prFlags = item.prFlags,
  )

  fun formatAppError(error: AppError): String = when (error) {
    is AppError.ValidationError -> error.reason
    is AppError.InvariantBlocked -> error.reason
    is AppError.Conflict -> error.details
    is AppError.NotFound -> "${error.entity} not found."
    else -> "Unable to complete action."
  }

  private fun mapTodaySet(
    item: ActiveDraftSetItem,
    displayNumber: Int,
    reactiveDim: ReactiveDimension,
    unitSystem: UnitSystem,
  ): ScrimTodaySetUi {
    val activeAnchor = if (item.isCompleted) item.actualAnchor ?: item.plannedAnchor else item.plannedAnchor
    val activeReactive = if (item.isCompleted) item.actualReactive ?: item.plannedReactive else item.plannedReactive
    val anchorStr = activeAnchor?.let { UnitFormatters.formatInputValue(it, item.stationSnapshot.inputUnit) } ?: "—"
    val unitShort = ExerciseScrimContextMapper.reactiveUnitShort(reactiveDim)
    val reactiveStr = when {
      item.isUnilateralSplit -> "L:${item.actualReactiveLeft ?: 0} / R:${item.actualReactiveRight ?: 0} $unitShort"
      activeReactive != null -> "$activeReactive $unitShort"
      else -> "—"
    }
    return ScrimTodaySetUi(
      setId = item.setId,
      displayNumber = displayNumber,
      isCompleted = item.isCompleted,
      anchorLabel = anchorStr,
      reactiveLabel = reactiveStr,
      effectiveLoadLabel = UnitFormatters.formatWeight(item.effectiveLoadPreviewSi, unitSystem),
      rawAnchorValue = activeAnchor,
      rawReactiveValue = activeReactive,
      isUnilateralSplit = item.isUnilateralSplit,
      leftReactive = item.actualReactiveLeft,
      rightReactive = item.actualReactiveRight,
      tagsLabel = ExerciseScrimContextMapper.buildTagsLabel(item.attributes, item.isPrFlagged, item.wasSwapped),
      isWarmup = item.attributes.warmup,
      isDropSet = item.attributes.dropSet,
      isFailure = item.attributes.failure,
      isFinisher = item.attributes.finisher,
      isRestPause = item.attributes.restPause,
      note = item.note,
      liveAdjustmentLabel = item.liveAdjustmentChip?.let {
        "${UnitFormatters.formatInputValue(it.suggestedAnchor, item.stationSnapshot.inputUnit)} × ${it.suggestedReactive}"
      },
      liveAdjustmentReason = item.liveAdjustmentChip?.reason,
    )
  }

  private fun mapQuickAddPill(
    pill: QuickAddPill,
    inputUnit: InputUnit,
    reactiveDim: ReactiveDimension,
  ): ScrimQuickAddPillUi {
    val visible = when (pill.type) {
      QuickAddPillType.LAST_SET, QuickAddPillType.WARMUP_RAMP -> pill.enabled
      else -> true
    }
    val preview = if (pill.previewSets.isEmpty()) {
      "—"
    } else {
      val first = pill.previewSets.first()
      val a = first.predictedAnchor?.let { UnitFormatters.formatInputValue(it, inputUnit) } ?: "—"
      val unitShort = ExerciseScrimContextMapper.reactiveUnitShort(reactiveDim)
      val r = when {
        first.isReactiveInfinity -> "∞"
        first.predictedReactive != null -> "${first.predictedReactive}$unitShort"
        else -> "—"
      }
      if (pill.previewSets.size > 1) "${pill.previewSets.size}× ($a × $r)" else "$a × $r"
    }
    return ScrimQuickAddPillUi(pill.type, pill.label, preview, pill.enabled, visible)
  }

  private fun mapScatterPoints(sets: List<ActiveDraftSetItem>): List<ScrimScatterPointUi> =
    sets.mapIndexedNotNull { idx, item ->
      val r = if (item.isCompleted) item.actualReactive else item.plannedReactive
      val a = if (item.isCompleted) item.actualAnchor else item.plannedAnchor
      if (r == null || a == null) {
        null
      } else {
        ScrimScatterPointUi(
          setNumber = idx + 1,
          reactive = r,
          anchorLabel = UnitFormatters.formatInputValue(a, item.stationSnapshot.inputUnit),
          isCompleted = item.isCompleted,
          rawAnchorValue = a,
        )
      }
    }

  private fun formatStationBadge(station: StationSnapshot): String {
    val name = station.presetName ?: "Custom Station"
    val mode = when (station.loadMode) {
      LoadMode.TOTAL -> "Total"
      LoadMode.PER_HAND -> "Per-Hand"
      LoadMode.UNILATERAL -> "Unilateral"
    }
    return "$name · $mode · ${String.format(Locale.US, "%.2gx", station.pulleyRatio)} · ${station.inputUnit.name}"
  }
}
