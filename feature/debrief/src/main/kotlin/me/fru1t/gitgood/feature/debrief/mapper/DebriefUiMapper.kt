package me.fru1t.gitgood.feature.debrief.mapper

import java.time.format.DateTimeFormatter
import java.util.Locale
import me.fru1t.gitgood.core.contracts.debrief.DebriefSnapshot
import me.fru1t.gitgood.core.contracts.debrief.TrackXpProgress
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.model.AchievementCatalog
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.RirDisplayFormatters
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.ExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.contract.MuscleDiffUi
import me.fru1t.gitgood.feature.debrief.contract.MuscleLoadPercentUi
import me.fru1t.gitgood.feature.debrief.contract.TrackXpProgressUi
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
            bestSetSummary = DebriefPredictionUiMapper.formatBestSetSummary(ex, unitSystem),
            prTypes = ex.prTypes,
            volumeDeltaPct = ex.volumeDeltaPct,
            isRoughDay = (ex.volumeDeltaPct?.let { it < -0.5 } == true) || snapshot.isSoleZeroRepCommit,
            predictionCurve = ex.predictionCurve?.let {
              DebriefPredictionUiMapper.mapPredictionCurve(it, unitSystem)
            },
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

    val staminaItems = DebriefVisualMapper.buildMuscleStaminaUsage(snapshot)
    val staminaByMuscle = staminaItems.associateBy { it.muscleId }
    val muscleLoadPercentsUi = snapshot.muscleLoadPercents.map { item ->
      val pctFloat = item.percentOfExpected?.toFloat()
      val stamina = staminaByMuscle[item.muscleId]
      val fallbackPct = (item.percentOfExpected ?: 85.0).toFloat()
      val preGhost = stamina?.beforePct?.toFloat()
        ?: (86f + (fallbackPct - 85f) * 0.08f).coerceIn(72f, 96f)
      val postRemain = stamina?.afterPct?.toFloat()
        ?: (92f - (pctFloat ?: 75f) * 0.42f).coerceIn(18f, 84f)
      MuscleLoadPercentUi(
        muscleId = item.muscleId,
        sessionLoadLabel = formatDecimal2(item.sessionLoad),
        expectedLoadLabel = item.expectedLoad?.let(::formatDecimal2),
        percentLabel = item.percentOfExpected?.let { "${formatDecimal0(it)}%" },
        isCapacityHigh = item.isCapacityHigh,
        percentValue = pctFloat,
        preWorkoutGhostPct = preGhost,
        postWorkoutRemainingPct = postRemain,
        isBelowBaseline = (item.percentOfExpected?.let { it < 80.0 } == true) ||
          snapshot.isSoleZeroRepCommit,
      )
    }

    val exDiffById = snapshot.workoutDiff?.exerciseDiffs?.associateBy { it.exerciseId }.orEmpty()
    val calibItems = snapshot.calibrationDiff?.exerciseDeltas.orEmpty().map { delta ->
      val mapped = DebriefVisualMapper.mapCalibrationDelta(
        delta = delta,
        exerciseName = mergedNames[delta.exerciseId] ?: delta.exerciseId,
        sessionCount = calibrationSessionCounts[delta.exerciseId to delta.pinnedTupleKey],
      )
      DebriefPredictionUiMapper.enrichCalibrationDiff(
        base = mapped,
        delta = delta,
        exDiff = exDiffById[delta.exerciseId],
        unitSystem = unitSystem,
      )
    }

    val dataLabFacts = DebriefVisualMapper.buildDataLabFacts(snapshot, unitSystem)
    val (beforeScores, afterScores) = DebriefVisualMapper.buildNonagonBeforeAfter(snapshot)
    val nonagonTargets = DebriefVisualMapper.buildNonagonTargetShares(snapshot)
    val trainedBadges = DebriefVisualMapper.buildTrainedMuscleBadges(snapshot)
    val seasonTrackProgress = snapshot.lootChestItems?.seasonAthleteProgress?.toUi()
    val lifetimeTrackProgress = snapshot.lootChestItems?.lifetimeAthleteProgress?.toUi()
    val totalXp = snapshot.lootChestItems?.totalXpDelta ?: 0
    val seasonBefore = seasonTrackProgress?.beforeFraction ?: 0.62f
    val seasonAfter = seasonTrackProgress?.afterFraction
      ?: (seasonBefore + (totalXp / 900f)).coerceIn(seasonBefore, 1f)
    val lifetimeAfter = lifetimeTrackProgress?.afterFraction
      ?: (0.68f + (totalXp / 2400f)).coerceIn(0.68f, 1f)
    val cycleBadgeLabel = snapshot.templateCompletionResult?.let { result ->
      val completed = result.cycleCompletedCount
      val total = result.cycleTotalCount
      if (completed != null && total != null && total > 0) "Cycle $completed/$total" else null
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
      dataLabFact = dataLabFacts.firstOrNull().orEmpty(),
      dataLabFacts = dataLabFacts,
      isRoughOrLightSession = DebriefVisualMapper.isRoughOrLight(snapshot),
      templateDiffPreviewLines = DebriefVisualMapper.buildTemplateDiffPreview(snapshot),
      nonagonBeforeScores = beforeScores,
      nonagonAfterScores = afterScores,
      nonagonTargetShares = nonagonTargets,
      trainedMuscleBadges = trainedBadges,
      seasonXpProgressBefore = seasonBefore,
      seasonXpProgressAfter = seasonAfter,
      lifetimeXpProgressAfter = lifetimeAfter,
      seasonLabel = snapshot.seasonId?.let { "Season: ${it.value}" } ?: "Season",
      seasonTrackProgress = seasonTrackProgress,
      lifetimeTrackProgress = lifetimeTrackProgress,
      cycleBadgeLabel = cycleBadgeLabel,
      muscleStaminaItems = staminaItems,
    )
  }

  private fun TrackXpProgress.toUi(): TrackXpProgressUi = TrackXpProgressUi(
    levelBefore = levelBefore,
    levelAfter = levelAfter,
    beforeFraction = beforeFraction,
    afterFraction = afterFraction,
    xpIntoAfter = xpIntoLevelAfter,
    xpToNextAfter = xpToNextLevelAfter,
    leveledUp = leveledUp,
  )

  private fun resolveSegmentDisplayNumber(snapshot: DebriefSnapshot): Int {
    val byAvailable = snapshot.availableSegmentIds.indexOf(snapshot.segmentId)
    if (byAvailable >= 0) return byAvailable + 1
    return if (snapshot.segmentIndex == 0) 1 else snapshot.segmentIndex.coerceAtLeast(1)
  }

  fun rirLabel(rir: RirFeedback): String = RirDisplayFormatters.fullLabel(rir)

  fun sentimentLabel(sentiment: WorkoutSentiment): String = when (sentiment) {
    WorkoutSentiment.DRAINED -> "Rough"
    WorkoutSentiment.ROUGH -> "Heavy"
    WorkoutSentiment.NEUTRAL -> "Normal"
    WorkoutSentiment.GOOD -> "Solid"
    WorkoutSentiment.GREAT -> "Dialed"
  }

  fun sentimentIcon(sentiment: WorkoutSentiment): GitGoodIconType = when (sentiment) {
    WorkoutSentiment.DRAINED -> GitGoodIconType.SENTIMENT_DRAINED
    WorkoutSentiment.ROUGH -> GitGoodIconType.SENTIMENT_ROUGH
    WorkoutSentiment.NEUTRAL -> GitGoodIconType.SENTIMENT_NEUTRAL
    WorkoutSentiment.GOOD -> GitGoodIconType.SENTIMENT_GOOD
    WorkoutSentiment.GREAT -> GitGoodIconType.SENTIMENT_GREAT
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
