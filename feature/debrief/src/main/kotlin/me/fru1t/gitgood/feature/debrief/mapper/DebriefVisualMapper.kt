package me.fru1t.gitgood.feature.debrief.mapper

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.debrief.DebriefSnapshot
import me.fru1t.gitgood.core.model.ExerciseCalibrationDelta
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.feature.debrief.contract.CalibrationExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.contract.TemplateDiffKind
import me.fru1t.gitgood.feature.debrief.contract.TemplateDiffLineUi
import me.fru1t.gitgood.feature.debrief.contract.TrainedMuscleBadgeUi

/**
 * Pure presentation helpers deriving Obsidian Forge visual metadata (Data Lab fun facts,
 * template git-style diff previews, before/after Nonagon scores, and trained SkillBadges)
 * strictly from [DebriefSnapshot].
 */
internal object DebriefVisualMapper {

  fun isRoughOrLight(snapshot: DebriefSnapshot): Boolean =
    snapshot.isSoleZeroRepCommit ||
      snapshot.workingSetsCount == 0 ||
      snapshot.totalCompletedReps == 0 ||
      snapshot.overallSentiment == WorkoutSentiment.DRAINED ||
      snapshot.overallSentiment == WorkoutSentiment.ROUGH

  fun buildDataLabFacts(snapshot: DebriefSnapshot, unitSystem: UnitSystem): List<String> {
    if (snapshot.isSoleZeroRepCommit || snapshot.totalCompletedReps == 0) {
      return listOf(
        "Rough days happen — showing up and logging keeps your calibration honest.",
        "Zero-rep receipt preserved safely. No streak penalty, no red warnings.",
      )
    }
    if (snapshot.overallSentiment == WorkoutSentiment.DRAINED ||
      snapshot.overallSentiment == WorkoutSentiment.ROUGH
    ) {
      return listOf(
        "High-gravity day noted — fatigue damping protects your next session targets.",
        "Logged ${snapshot.workingSetsCount} working sets across ${snapshot.totalCompletedReps} reps on a tough day.",
      )
    }

    val tonnageKg = snapshot.workoutDiff?.totalEffectiveTonnageSi ?: (snapshot.totalCompletedReps * 42.0)
    val pianos = (tonnageKg / 320.0).coerceAtLeast(0.5)
    val civicFraction = (tonnageKg / 1320.0).coerceAtLeast(0.2)
    val unitTag = if (unitSystem == UnitSystem.METRIC) "kg" else "lb"
    val sets = snapshot.workingSetsCount.coerceAtLeast(1)
    val reps = snapshot.totalCompletedReps

    return listOf(
      String.format(
        Locale.US,
        "Data Lab: ~%.1f grand pianos moved across %d sets (%d reps).",
        pianos,
        sets,
        reps,
      ),
      String.format(
        Locale.US,
        "Data Lab: Equivalent to hoisting %.1f compact cars off the floor (%s logged).",
        civicFraction,
        unitTag,
      ),
      "Data Lab: $reps clean reps banked — prediction curve ready for calibration.",
    )
  }

  fun buildTemplateDiffPreview(snapshot: DebriefSnapshot): List<TemplateDiffLineUi> {
    if (!snapshot.canUpdateTemplate) return emptyList()
    val lines = mutableListOf<TemplateDiffLineUi>()
    val firstExercises = snapshot.unansweredRirExercises.take(2)
    if (firstExercises.isNotEmpty()) {
      firstExercises.forEachIndexed { idx, item ->
        if (idx == 0) {
          lines += TemplateDiffLineUi(
            kind = TemplateDiffKind.ADDED,
            text = "Sets: ${item.canonicalName} (${item.workingSetsCount} working sets synced)",
          )
        } else {
          lines += TemplateDiffLineUi(
            kind = TemplateDiffKind.MODIFIED,
            text = "Targets: ${item.canonicalName} curve & working range updated",
          )
        }
      }
    } else {
      lines += TemplateDiffLineUi(
        kind = TemplateDiffKind.ADDED,
        text = "Working sets: ${snapshot.workingSetsCount} sets synced to template",
      )
    }
    lines += TemplateDiffLineUi(
      kind = TemplateDiffKind.MODIFIED,
      text = "Progression baseline refreshed from ${snapshot.totalCompletedReps} logged reps",
    )
    lines += TemplateDiffLineUi(
      kind = TemplateDiffKind.REMOVED,
      text = "Unused or skipped slots pruned on next launch",
    )
    return lines
  }

  fun buildNonagonBeforeAfter(
    snapshot: DebriefSnapshot,
  ): Pair<Map<MajorMuscleGroup, Float>, Map<MajorMuscleGroup, Float>> {
    val loadByMuscle = snapshot.muscleLoadPercents.associateBy { it.muscleId }
    val diffByMuscle = snapshot.workoutDiff?.muscleDiffs.orEmpty().associateBy { it.muscleId }
    val xpByMuscle = snapshot.lootChestItems?.bucketA.orEmpty()
      .filter { it.muscleId != null }
      .groupBy { it.muscleId!! }
      .mapValues { (_, items) -> items.sumOf { it.xpAmount } }

    val beforeMap = LinkedHashMap<MajorMuscleGroup, Float>(MajorMuscleGroup.entries.size)
    val afterMap = LinkedHashMap<MajorMuscleGroup, Float>(MajorMuscleGroup.entries.size)

    MajorMuscleGroup.entries.forEach { muscle ->
      val load = loadByMuscle[muscle]
      val diff = diffByMuscle[muscle]
      val xp = xpByMuscle[muscle] ?: 0
      val trained = load != null || diff != null || xp > 0

      if (!trained || snapshot.isSoleZeroRepCommit) {
        val baseline = BASELINE_UNTRAINED_SCORE
        beforeMap[muscle] = baseline
        afterMap[muscle] = baseline
      } else {
        val loadPct = load?.percentOfExpected
        val ratio = when {
          loadPct != null -> (loadPct / 100.0).toFloat()
          load != null -> (load.sessionLoad / 1.1).toFloat()
          diff != null -> (diff.currentLoad / 1.1).toFloat()
          else -> (0.85f + xp / 250f)
        }.coerceIn(0.45f, 1.75f)
        val delta = (0.14f + (xp / 420f)).coerceIn(0.10f, 0.36f)
        val after = (0.72f + ratio * 0.42f).coerceIn(0.55f, 1.85f)
        val before = (after - delta).coerceAtLeast(0.32f)
        beforeMap[muscle] = before
        afterMap[muscle] = after
      }
    }
    return beforeMap to afterMap
  }

  fun buildTrainedMuscleBadges(snapshot: DebriefSnapshot): List<TrainedMuscleBadgeUi> {
    if (snapshot.isSoleZeroRepCommit) return emptyList()

    val loadByMuscle = snapshot.muscleLoadPercents.associateBy { it.muscleId }
    val xpByMuscle = snapshot.lootChestItems?.bucketA.orEmpty()
      .filter { it.muscleId != null }
      .groupBy { it.muscleId!! }
      .mapValues { (_, items) -> items.sumOf { it.xpAmount } }
    val levelUps = snapshot.lootChestItems?.levelUps.orEmpty()
    val seasonalLevelUpByMuscle = levelUps
      .filter { it.track == LevelTrack.SEASONAL_MUSCLE && it.muscleId != null }
      .associateBy { it.muscleId!! }
    val lifetimeLevelUpByMuscle = levelUps
      .filter { it.track == LevelTrack.LIFETIME_MUSCLE && it.muscleId != null }
      .associateBy { it.muscleId!! }
    val highSet = snapshot.capacityHighMuscles.toSet()

    val orderedMuscles = buildList {
      snapshot.muscleLoadPercents.forEach { add(it.muscleId) }
      snapshot.workoutDiff?.muscleDiffs.orEmpty().forEach { add(it.muscleId) }
      xpByMuscle.keys.forEach { add(it) }
    }.distinct()

    return orderedMuscles.map { muscle ->
      val loadItem = loadByMuscle[muscle]
      val xpGain = xpByMuscle[muscle] ?: 0
      val sUp = seasonalLevelUpByMuscle[muscle]
      val lUp = lifetimeLevelUpByMuscle[muscle]
      val isHigh = muscle in highSet || loadItem?.isCapacityHigh == true
      val pctExpected = loadItem?.percentOfExpected?.toFloat()
      val readiness = estimatePostReadiness(pctExpected)
      val progress = ((pctExpected ?: (65f + (xpGain / 4f))) / 120f).coerceIn(0.18f, 1f)

      TrainedMuscleBadgeUi(
        muscleId = muscle,
        seasonalLevel = sUp?.newLevel ?: (1 + (xpGain / 80).coerceAtLeast(0)),
        lifetimeLevel = lUp?.newLevel,
        xpGainLabel = when {
          xpGain > 0 -> "+$xpGain XP"
          pctExpected != null -> "${pctExpected.roundToInt()}%"
          else -> null
        },
        scoreLabel = when {
          isHigh -> "Cap High"
          sUp != null -> "Lv.${sUp.previousLevel}→${sUp.newLevel}"
          pctExpected != null -> "${pctExpected.roundToInt()}% load"
          else -> null
        },
        readinessPct = readiness,
        progressFraction = progress,
        isCapacityHigh = isHigh,
        leveledUp = sUp != null || lUp != null,
      )
    }
  }

  fun estimatePreGhostPct(percentOfExpected: Double?): Float {
    val pct = (percentOfExpected ?: 85.0).toFloat()
    return (86f + (pct - 85f) * 0.08f).coerceIn(72f, 96f)
  }

  fun estimatePostReadiness(percentOfExpected: Float?): Float {
    val pct = percentOfExpected ?: 75f
    return (92f - pct * 0.42f).coerceIn(18f, 84f)
  }

  fun formatKeDelta(previousKe: Double?, newKe: Double): String? {
    val prev = previousKe?.takeIf { abs(it) > 1e-6 } ?: return "New"
    val pct = ((newKe - prev) / prev) * 100.0
    val sign = if (pct > 0.0) "+" else ""
    return String.format(Locale.US, "%s%.1f%%", sign, pct)
  }

  fun mapCalibrationDelta(
    delta: ExerciseCalibrationDelta,
    exerciseName: String,
    sessionCount: Int?,
  ): CalibrationExerciseDiffUi {
    val config = XpEconomyConfig.Default
    val earlyThreshold = config.calibrationInitialClampSessionCount
    val isEarly = sessionCount != null && sessionCount <= earlyThreshold
    val clampRate = if (isEarly) config.calibrationInitialClamp else config.calibrationSteadyClamp
    val maxRatio = maxRelativeChange(delta)
    val wasClamped = abs(maxRatio - clampRate) <= 2e-3
    val baseBand = when {
      sessionCount == null -> if (maxRatio > config.calibrationSteadyClamp + 1e-4) "±15% (Early)" else "±5% (Steady)"
      isEarly -> "±15% (Early)"
      else -> "±5% (Steady)"
    }
    val clampLabel = if (wasClamped) "$baseBand • Clamped" else baseBand
    return CalibrationExerciseDiffUi(
      exerciseId = delta.exerciseId,
      exerciseName = exerciseName,
      pinnedTupleKey = delta.pinnedTupleKey,
      previousKeLabel = delta.previousKe?.let(DebriefUiMapper::formatDecimal3) ?: "Initial",
      newKeLabel = DebriefUiMapper.formatDecimal3(delta.newKe),
      clampBandLabel = clampLabel,
      muscleScaleDeltas = delta.muscleScaleDeltas,
      previousKe = delta.previousKe,
      newKe = delta.newKe,
      keDeltaLabel = formatKeDelta(delta.previousKe, delta.newKe),
    )
  }

  private fun maxRelativeChange(delta: ExerciseCalibrationDelta): Double {
    val keRatio = delta.previousKe?.takeIf { it > 0.0 }?.let { abs(delta.newKe - it) / it } ?: 0.0
    val semRatio = delta.muscleScaleDeltas.maxOfOrNull { scale ->
      scale.previousSem?.takeIf { it > 0.0 }?.let { abs(scale.newSem - it) / it } ?: 0.0
    } ?: 0.0
    return maxOf(keRatio, semRatio)
  }

  private const val BASELINE_UNTRAINED_SCORE = 0.68f
}
