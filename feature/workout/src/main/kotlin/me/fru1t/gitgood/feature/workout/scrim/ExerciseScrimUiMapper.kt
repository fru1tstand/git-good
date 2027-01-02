package me.fru1t.gitgood.feature.workout.scrim

import java.util.Locale
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.workout.ExerciseScrimContext
import me.fru1t.gitgood.core.contracts.workout.GhostOverloadPreview
import me.fru1t.gitgood.core.contracts.workout.ScrimHistorySetItem
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.PinnedTupleKey
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.displayLabel
import me.fru1t.gitgood.core.ui.shortLabel
import me.fru1t.gitgood.feature.workout.canvas.PendingTargetPropagation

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
    activeOverlayTarget: ScrimOverlayTarget? = null,
    pendingTargetPropagation: PendingTargetPropagation? = null,
    needsStationDefaultPrompt: Boolean = false,
  ): ExerciseScrimContent {
    val profile = context.activeVersion.measurementProfile
    val reactiveDim = profile.reactiveDimension
    val unitClass = profile.anchorUnitClass
    val sameExercise = priorContent?.draftExerciseId == context.draftExerciseId
    val anchorInput = if (sameExercise) priorContent.manualAnchorInput else ""
    val reactiveInput = if (sameExercise) priorContent.manualReactiveInput else ""
    val manualValidation = validateManualInput(
      anchorText = anchorInput,
      reactiveText = reactiveInput,
      isBodyweightRelative = context.isBodyweightRelative,
      profile = profile,
      unitSystem = unitSystem,
      preferredSpeedUnit = context.preferredSpeedUnit,
    )

    val notesDirty = sameExercise && (priorContent.isSavingNotes || priorContent.setupNotesDirty)
    val notesInput = if (notesDirty) priorContent.setupNotesInput else context.setupNotes.orEmpty()
    val restDirty = sameExercise && priorContent.restInputDirty
    val restInput = if (restDirty) priorContent.restInput else context.draftRestSeconds.toString()
    val (est1RmTrend, volumeTrend) = ExerciseScrimContextMapper.mapTrends(context, unitSystem)

    val speedUnit = UnitFormatters.defaultSpeedUnit(unitSystem, context.preferredSpeedUnit)
    val anchorUnitLabel = UnitFormatters.anchorUnitLabel(
      dimension = profile.anchorDimension,
      inputUnit = context.stationSnapshot.inputUnit,
      unitSystem = unitSystem,
      preferredSpeedUnit = context.preferredSpeedUnit,
    )
    val anchorInputLabel = when (profile.anchorDimension) {
      AnchorDimension.SPEED -> if (speedUnit.isInversePace) {
        "Pace ($anchorUnitLabel, m:ss)"
      } else {
        "Speed ($anchorUnitLabel)"
      }
      AnchorDimension.DURATION -> "Duration (mm:ss)"
      else -> "${profile.anchorDimension.name.lowercase().replaceFirstChar { it.uppercase() }} ($anchorUnitLabel)"
    }
    val reactiveInputLabel = when (reactiveDim) {
      ReactiveDimension.DURATION -> "Duration (mm:ss)"
      ReactiveDimension.DISTANCE -> "Distance (m)"
      ReactiveDimension.CYCLES -> "Cycles"
      ReactiveDimension.REPS -> "Reps"
    }

    return ExerciseScrimContent(
      draftExerciseId = context.draftExerciseId,
      exerciseId = context.exerciseId,
      title = context.canonicalName,
      customSectionTitle = context.customSectionTitle,
      draftRestSeconds = context.draftRestSeconds,
      restLabel = UnitFormatters.formatDuration(context.draftRestSeconds),
      restInput = restInput,
      restInputDirty = restDirty,
      stationLabel = formatStationBadge(context.stationSnapshot, context.targetZone),
      stationSnapshot = context.stationSnapshot,
      needsStationDefaultPrompt = needsStationDefaultPrompt,
      targetZone = context.targetZone,
      setupNotesInput = notesInput,
      setupNotesDirty = sameExercise && priorContent.setupNotesDirty,
      isSavingNotes = sameExercise && priorContent.isSavingNotes,
      setupNotesStatus = if (sameExercise) priorContent.setupNotesStatus else null,
      isCutShort = context.isCutShort,
      isBodyweightRelative = context.isBodyweightRelative,
      missingBodyweight = context.isBodyweightRelative && context.bwEffKg == null,
      bwEffLabel = context.bwEffKg?.let { UnitFormatters.formatWeight(it, unitSystem) },
      exerciseItem = ScrimSetOverlayMapper.toDraftExerciseItem(context),
      unitSystem = unitSystem,
      isEffortLocked = context.isEffortLocked,
      todayDraftSets = context.todaySets,
      todaySets = context.todaySets.mapIndexed { idx, item ->
        ScrimSetOverlayMapper.mapTodaySet(item, idx + 1, context, unitSystem)
      },
      quickAddPills = context.quickAddPills.map {
        ScrimInputAndPreviewMapper.mapQuickAddPill(
          pill = it,
          profile = profile,
          inputUnit = context.stationSnapshot.inputUnit,
          unitSystem = unitSystem,
          bodyweightFraction = context.bodyweightFraction,
          preferredSpeedUnit = context.preferredSpeedUnit,
        )
      },
      showTier0Notice = context.calibrationCard.predictionTier == 0 && context.multiDayHistory.isEmpty(),
      manualAnchorInput = anchorInput,
      manualReactiveInput = reactiveInput,
      anchorInputLabel = anchorInputLabel,
      reactiveInputLabel = reactiveInputLabel,
      manualWarmupChecked = sameExercise && priorContent.manualWarmupChecked,
      manualInputError = manualValidation.error,
      isAddSetEnabled = manualValidation.isAddEnabled,
      ghostPreview = mapGhostPreview(
        preview = ghostPreview,
        profile = profile,
        inputUnit = context.stationSnapshot.inputUnit,
        unitSystem = unitSystem,
        defaultFatigue = context.intraSessionFatigue,
        defaultTier = context.calibrationCard.predictionTier,
        preferredSpeedUnit = context.preferredSpeedUnit,
      ),
      availablePinnedTuples = context.availablePinnedTuples.map { key ->
        ScrimPinnedTupleOption(key = key, label = if (key.isEmpty()) "Default (No Pinned)" else key)
      },
      selectedPinnedTupleKey = context.selectedPinnedTupleKey,
      projectionCurve = ExerciseScrimContextMapper.mapProjection(context, context.stationSnapshot.inputUnit, unitSystem),
      todayScatterPoints = ScrimInputAndPreviewMapper.mapScatterPoints(
        sets = context.todaySets,
        profile = profile,
        unitSystem = unitSystem,
        preferredSpeedUnit = context.preferredSpeedUnit,
      ),
      showAllProjectionPoints = sameExercise && priorContent.showAllProjectionPoints,
      multiDayHistory = ExerciseScrimContextMapper.mapHistoryDays(
        history = context.multiDayHistory,
        profile = profile,
        unitSystem = unitSystem,
        preferredSpeedUnit = context.preferredSpeedUnit,
      ),
      prTable = ExerciseScrimContextMapper.mapPrTable(context, unitSystem),
      est1RmTrend = est1RmTrend,
      volumeTrend = volumeTrend,
      calibrationCard = ExerciseScrimContextMapper.mapCalibrationCard(
        card = context.calibrationCard,
        unitClass = unitClass,
        unitSystem = unitSystem,
        preferredSpeedUnit = context.preferredSpeedUnit,
      ),
      versionHistory = ExerciseScrimContextMapper.mapVersions(context),
      versionHistoryExpanded = sameExercise && priorContent.versionHistoryExpanded,
      activeSetOverlay = ScrimSetOverlayMapper.resolveOverlay(context, activeOverlayTarget, unitSystem),
      targetPropagationPrompt = pendingTargetPropagation?.let {
        me.fru1t.gitgood.feature.workout.canvas.ActiveWorkoutTargetPropagationHelper.resolvePropagationPrompt(
          ScrimSetOverlayMapper.toSyntheticDraftState(context), it,
        )
      },
      propagationPopEvent = if (sameExercise) priorContent.propagationPopEvent else null,
      pendingUndoToken = if (sameExercise) priorContent.pendingUndoToken else null,
      bannerMessage = if (sameExercise) priorContent.bannerMessage else null,
    )
  }

  fun mapGhostPreview(
    preview: GhostOverloadPreview?,
    profile: MeasurementProfile = MeasurementProfile.P01,
    inputUnit: InputUnit,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    defaultFatigue: Double,
    defaultTier: Int,
    preferredSpeedUnit: SpeedDisplayUnit? = null,
  ): ScrimGhostPreviewUi = ScrimInputAndPreviewMapper.mapGhostPreview(
    preview, profile, inputUnit, unitSystem, defaultFatigue, defaultTier, preferredSpeedUnit,
  )

  fun validateManualInput(
    anchorText: String,
    reactiveText: String,
    isBodyweightRelative: Boolean,
    profile: MeasurementProfile = MeasurementProfile.P01,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    preferredSpeedUnit: SpeedDisplayUnit? = null,
  ): ManualInputValidation = ScrimInputAndPreviewMapper.validateManualInput(
    anchorText, reactiveText, isBodyweightRelative, profile, unitSystem, preferredSpeedUnit,
  )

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

  private fun formatStationBadge(station: StationSnapshot, targetZone: CardioZone?): String {
    val name = station.presetName ?: "Custom Station"
    val parts = buildList {
      add(name)
      if (station.implementCount > 1) add("${station.implementCount}×")
      add(station.loadMode.displayLabel())
      add("${String.format(Locale.US, "%.2gx", station.pulleyRatio)}")
      add(station.inputUnit.name)
      targetZone?.let { add(it.shortLabel()) }
    }
    return parts.joinToString(" · ")
  }
}
