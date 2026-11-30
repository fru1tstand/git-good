package me.fru1t.gitgood.feature.debrief.mapper

import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import me.fru1t.gitgood.core.contracts.debrief.DebriefSnapshot
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.model.AchievementCatalog
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.ExerciseCalibrationDelta
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.feature.debrief.contract.CalibrationExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.ExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.contract.MuscleDiffUi
import me.fru1t.gitgood.feature.debrief.contract.MuscleLoadPercentUi
import me.fru1t.gitgood.feature.debrief.contract.WorkoutDiffUi

/** Pure mapper transforming domain [DebriefSnapshot] + [UnitSystem] into [DebriefContent]. */
internal object DebriefUiMapper {

  private val dateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

  fun map(
    snapshot: DebriefSnapshot,
    launchMode: DebriefLaunchMode,
    unitSystem: UnitSystem,
    exerciseNamesById: Map<String, String> = emptyMap(),
    primaryMuscleByExerciseId: Map<String, MajorMuscleGroup> = emptyMap(),
    calibrationSessionCounts: Map<Pair<String, String>, Int> = emptyMap(),
  ): DebriefContent {
    val fallbackNames = snapshot.workoutDiff?.exerciseDiffs
      ?.associate { it.exerciseId to it.canonicalName }
      .orEmpty() + snapshot.unansweredRirExercises.associate { it.exerciseId to it.canonicalName }

    val mergedNames = fallbackNames + exerciseNamesById
    val segmentDisplayNumber = resolveSegmentDisplayNumber(snapshot)

    val workoutDiffUi = snapshot.workoutDiff?.let { diff ->
      WorkoutDiffUi(
        exerciseDiffs = diff.exerciseDiffs.map { ex ->
          ExerciseDiffUi(
            exerciseId = ex.exerciseId,
            canonicalName = ex.canonicalName,
            primaryMuscle = primaryMuscleByExerciseId[ex.exerciseId],
            currentVolumeLabel = UnitFormatters.formatWeight(ex.currentVolumeSi, unitSystem, decimals = 0),
            baselineVolumeLabel = ex.baselineVolumeSi?.let {
              UnitFormatters.formatWeight(it, unitSystem, decimals = 0)
            },
            volumeDeltaLabel = ex.volumeDeltaPct?.let(::formatSignedPercent),
            bestSetSummary = ex.bestSetSummary,
            prTypes = ex.prTypes,
          )
        },
        muscleDiffs = diff.muscleDiffs.map { m ->
          MuscleDiffUi(
            muscleId = m.muscleId,
            currentLoadLabel = formatDecimal2(m.currentLoad),
            baselineLoadLabel = m.baselineLoad?.let(::formatDecimal2),
            deltaLabel = m.deltaPct?.let(::formatSignedPercent),
          )
        },
        totalEffectiveTonnageLabel = UnitFormatters.formatWeight(
          kg = diff.totalEffectiveTonnageSi,
          unitSystem = unitSystem,
          decimals = 0,
        ),
        totalWorkingSets = diff.totalWorkingSets,
        totalCardioDistanceLabel = diff.totalCardioDistanceSi.takeIf { it > 0.0 }?.let {
          UnitFormatters.formatDistance(it, unitSystem)
        },
      )
    }

    val muscleLoadPercentsUi = snapshot.muscleLoadPercents.map { item ->
      MuscleLoadPercentUi(
        muscleId = item.muscleId,
        sessionLoadLabel = formatDecimal2(item.sessionLoad),
        expectedLoadLabel = item.expectedLoad?.let(::formatDecimal2),
        percentLabel = item.percentOfExpected?.let { "${formatDecimal0(it)}%" },
        isCapacityHigh = item.isCapacityHigh,
      )
    }

    val calibItems = snapshot.calibrationDiff?.exerciseDeltas.orEmpty().map { delta ->
      mapCalibrationDelta(
        delta = delta,
        exerciseName = mergedNames[delta.exerciseId] ?: delta.exerciseId,
        sessionCount = calibrationSessionCounts[delta.exerciseId to delta.pinnedTupleKey],
      )
    }

    return DebriefContent(
      commitId = snapshot.commitId,
      segmentId = snapshot.segmentId,
      segmentDisplayNumber = segmentDisplayNumber,
      totalSegmentsInCommit = snapshot.totalSegmentsInCommit,
      availableSegmentIds = snapshot.availableSegmentIds,
      localDateLabel = snapshot.localDate.format(dateFormatter),
      originType = snapshot.originType,
      launchMode = launchMode,
      isReadOnlyHistory = launchMode == DebriefLaunchMode.HISTORY_REPLAY,
      finalizationStatus = snapshot.finalizationStatus,
      lootboxOpened = snapshot.lootboxOpened,
      elapsedDurationLabel = UnitFormatters.formatDurationMs(snapshot.elapsedDurationMs),
      workingSetsCount = snapshot.workingSetsCount,
      totalCompletedReps = snapshot.totalCompletedReps,
      isSoleZeroRepCommit = snapshot.isSoleZeroRepCommit,
      unansweredRirExercises = snapshot.unansweredRirExercises,
      overallSentiment = snapshot.overallSentiment,
      debriefNote = snapshot.debriefNote.orEmpty(),
      updateTemplateRequested = snapshot.updateTemplateRequested,
      canUpdateTemplate = snapshot.canUpdateTemplate,
      workoutTemplateName = snapshot.workoutTemplateName,
      workoutDiff = workoutDiffUi,
      muscleLoadPercents = muscleLoadPercentsUi,
      systemicRatioLabel = snapshot.systemicRatio?.let(::formatDecimal2),
      capacityHighMuscles = snapshot.capacityHighMuscles,
      templateCompletion = snapshot.templateCompletionResult,
      subRegionShift = snapshot.subRegionShift,
      lootChest = snapshot.lootChestItems,
      calibrationDiffItems = calibItems,
    )
  }

  private fun mapCalibrationDelta(
    delta: ExerciseCalibrationDelta,
    exerciseName: String,
    sessionCount: Int?,
  ): CalibrationExerciseDiffUi {
    val config = XpEconomyConfig.Default
    val earlyThreshold = config.calibrationInitialClampSessionCount
    val isEarly = sessionCount != null && sessionCount <= earlyThreshold
    val clampRate = if (isEarly) config.calibrationInitialClamp else config.calibrationSteadyClamp
    val wasClamped = wasDeltaClamped(delta, clampRate)
    val baseBand = when {
      sessionCount == null -> resolveClampLabelFromDelta(delta)
      isEarly -> "±15% (Early)"
      else -> "±5% (Steady)"
    }
    val clampLabel = if (wasClamped) "$baseBand • Clamped" else baseBand

    return CalibrationExerciseDiffUi(
      exerciseId = delta.exerciseId,
      exerciseName = exerciseName,
      pinnedTupleKey = delta.pinnedTupleKey,
      previousKeLabel = delta.previousKe?.let(::formatDecimal3) ?: "Initial",
      newKeLabel = formatDecimal3(delta.newKe),
      clampBandLabel = clampLabel,
      muscleScaleDeltas = delta.muscleScaleDeltas,
    )
  }

  private fun resolveClampLabelFromDelta(delta: ExerciseCalibrationDelta): String {
    val maxRatio = maxRelativeChange(delta)
    return if (maxRatio > XpEconomyConfig.Default.calibrationSteadyClamp + 1e-4) {
      "±15% (Early)"
    } else {
      "±5% (Steady)"
    }
  }

  private fun wasDeltaClamped(delta: ExerciseCalibrationDelta, clampRate: Double): Boolean {
    val maxRatio = maxRelativeChange(delta)
    return abs(maxRatio - clampRate) <= 2e-3
  }

  private fun maxRelativeChange(delta: ExerciseCalibrationDelta): Double {
    val keRatio = delta.previousKe?.takeIf { it > 0.0 }?.let { abs(delta.newKe - it) / it } ?: 0.0
    val semRatio = delta.muscleScaleDeltas.maxOfOrNull { scale ->
      scale.previousSem?.takeIf { it > 0.0 }?.let { abs(scale.newSem - it) / it } ?: 0.0
    } ?: 0.0
    return maxOf(keRatio, semRatio)
  }

  private fun resolveSegmentDisplayNumber(snapshot: DebriefSnapshot): Int {
    val byAvailable = snapshot.availableSegmentIds.indexOf(snapshot.segmentId)
    if (byAvailable >= 0) return byAvailable + 1
    return if (snapshot.segmentIndex == 0) 1 else snapshot.segmentIndex.coerceAtLeast(1)
  }

  fun rirLabel(rir: RirFeedback): String = when (rir) {
    RirFeedback.EASY -> "Easy 4+"
    RirFeedback.MODERATE -> "Mod ~2"
    RirFeedback.HARD -> "Hard 0–1"
  }

  fun sentimentLabel(sentiment: WorkoutSentiment): String = when (sentiment) {
    WorkoutSentiment.DRAINED -> "Drained (1/5)"
    WorkoutSentiment.ROUGH -> "Rough (2/5)"
    WorkoutSentiment.NEUTRAL -> "Neutral (3/5)"
    WorkoutSentiment.GOOD -> "Good (4/5)"
    WorkoutSentiment.GREAT -> "Great (5/5)"
  }

  fun muscleLabel(muscle: MajorMuscleGroup): String = when (muscle) {
    MajorMuscleGroup.LEGS -> "Legs"
    MajorMuscleGroup.BACK -> "Back"
    MajorMuscleGroup.CHEST -> "Chest"
    MajorMuscleGroup.SHOULDERS -> "Shoulders"
    MajorMuscleGroup.CARDIO -> "Cardio"
    MajorMuscleGroup.CORE -> "Core"
    MajorMuscleGroup.TRICEPS -> "Triceps"
    MajorMuscleGroup.BICEPS -> "Biceps"
    MajorMuscleGroup.FOREARMS -> "Forearms"
  }

  fun subRegionLabel(subRegion: MuscleSubRegion): String =
    subRegion.name.lowercase(Locale.US)
      .split('_')
      .joinToString(" ") { part -> part.replaceFirstChar { it.titlecase(Locale.US) } }

  fun levelTrackLabel(track: LevelTrack): String = when (track) {
    LevelTrack.SEASONAL_MUSCLE -> "Seasonal Muscle"
    LevelTrack.LIFETIME_MUSCLE -> "Lifetime Muscle"
    LevelTrack.LIFETIME_ATHLETE -> "Lifetime Athlete"
    LevelTrack.SEASONAL_ATHLETE -> "Seasonal Athlete"
  }

  fun prLabel(prType: PrType): String = when (prType) {
    PrType.ANCHOR_AT_REACTIVE -> "Anchor PR"
    PrType.REACTIVE_AT_ANCHOR -> "Reactive PR"
    PrType.ESTIMATED_MAX -> "Est. 1RM PR"
  }

  fun originLabel(originType: OriginType): String = when (originType) {
    OriginType.TEMPLATE -> "Template"
    OriginType.BLANK -> "Blank Slate"
    OriginType.AI -> "AI Planner"
    OriginType.LOCAL_PLAN -> "Local Planner"
    OriginType.COPY -> "Copied Commit"
    OriginType.RETRO -> "Retroactive"
    OriginType.IMPORT -> "Imported"
  }

  fun completionStatusLabel(status: TemplateCompletionStatus): String = when (status) {
    TemplateCompletionStatus.COMPLETE -> "Complete"
    TemplateCompletionStatus.INCOMPLETE -> "Incomplete"
    TemplateCompletionStatus.NOT_APPLICABLE -> "N/A"
  }

  fun achievementTitle(id: AchievementId): String = AchievementCatalog.byId(id).title

  fun formatSignedPercent(pct: Double): String {
    val sign = if (pct > 0.0) "+" else ""
    return "$sign${formatDecimal1(pct)}%"
  }

  fun formatDecimal0(value: Double): String = String.format(Locale.US, "%.0f", value)
  fun formatDecimal1(value: Double): String = String.format(Locale.US, "%.1f", value)
  fun formatDecimal2(value: Double): String = String.format(Locale.US, "%.2f", value)
  fun formatDecimal3(value: Double): String = String.format(Locale.US, "%.3f", value)
}
