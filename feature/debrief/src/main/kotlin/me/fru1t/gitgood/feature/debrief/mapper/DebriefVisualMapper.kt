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
import me.fru1t.gitgood.core.ui.components.defaultNonagonTargetShares
import me.fru1t.gitgood.feature.debrief.contract.CalibrationExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.contract.MuscleStaminaUsageUi
import me.fru1t.gitgood.feature.debrief.contract.SkillSubAreaShiftUi
import me.fru1t.gitgood.feature.debrief.contract.SubRegionStaminaUi
import me.fru1t.gitgood.feature.debrief.contract.TemplateDiffKind
import me.fru1t.gitgood.feature.debrief.contract.TemplateDiffLineUi
import me.fru1t.gitgood.feature.debrief.contract.TrainedMuscleBadgeUi

/**
 * Pure presentation helpers deriving Obsidian Forge visual metadata (Data Lab fun facts,
 * template git-style diff previews, Nonagon scores, SkillBadges, and stamina rows)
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
      String.format(Locale.US, "Data Lab: ~%.1f grand pianos moved across %d sets (%d reps).", pianos, sets, reps),
      String.format(Locale.US, "Data Lab: Equivalent to hoisting %.1f compact cars off the floor (%s logged).", civicFraction, unitTag),
      "Data Lab: $reps clean reps banked — prediction curve ready for calibration.",
    )
  }

  fun buildTemplateDiffPreview(snapshot: DebriefSnapshot): List<TemplateDiffLineUi> {
    if (!snapshot.canUpdateTemplate) return emptyList()
    val lines = mutableListOf<TemplateDiffLineUi>()
    val firstExercises = snapshot.unansweredRirExercises.take(2)
    if (firstExercises.isNotEmpty()) {
      firstExercises.forEachIndexed { idx, item ->
        lines += if (idx == 0) {
          TemplateDiffLineUi(TemplateDiffKind.ADDED, "Sets: ${item.canonicalName} (${item.workingSetsCount} working sets synced)")
        } else {
          TemplateDiffLineUi(TemplateDiffKind.MODIFIED, "Targets: ${item.canonicalName} curve & working range updated")
        }
      }
    } else {
      lines += TemplateDiffLineUi(TemplateDiffKind.ADDED, "Working sets: ${snapshot.workingSetsCount} sets synced to template")
    }
    lines += TemplateDiffLineUi(TemplateDiffKind.MODIFIED, "Progression baseline refreshed from ${snapshot.totalCompletedReps} logged reps")
    lines += TemplateDiffLineUi(TemplateDiffKind.REMOVED, "Unused or skipped slots pruned on next launch")
    return lines
  }

  fun buildNonagonTargetShares(snapshot: DebriefSnapshot): Map<MajorMuscleGroup, Float> =
    if (snapshot.nonagonTargetShares.isNotEmpty()) {
      snapshot.nonagonTargetShares.mapValues { (_, share) -> share.toFloat().coerceIn(0f, 1f) }
    } else {
      defaultNonagonTargetShares()
    }

  fun buildNonagonBeforeAfter(
    snapshot: DebriefSnapshot,
  ): Pair<Map<MajorMuscleGroup, Float>, Map<MajorMuscleGroup, Float>> {
    if (snapshot.nonagonAfterShares.isNotEmpty()) {
      return snapshot.nonagonBeforeShares.mapValues { (_, s) -> s.toFloat().coerceIn(0f, 1f) } to
        snapshot.nonagonAfterShares.mapValues { (_, s) -> s.toFloat().coerceIn(0f, 1f) }
    }
    val loadByMuscle = snapshot.muscleLoadPercents.associateBy { it.muscleId }
    val diffByMuscle = snapshot.workoutDiff?.muscleDiffs.orEmpty().associateBy { it.muscleId }
    val xpByMuscle = bucketAXpByMuscle(snapshot)
    val targets = buildNonagonTargetShares(snapshot)
    val rawBefore = LinkedHashMap<MajorMuscleGroup, Float>(MajorMuscleGroup.entries.size)
    val rawAfter = LinkedHashMap<MajorMuscleGroup, Float>(MajorMuscleGroup.entries.size)
    MajorMuscleGroup.entries.forEach { muscle ->
      val target = targets[muscle] ?: muscle.defaultNonagonShare.toFloat()
      val load = loadByMuscle[muscle]
      val diff = diffByMuscle[muscle]
      val xp = xpByMuscle[muscle] ?: 0
      val pctExpected = load?.percentOfExpected
      if ((load == null && diff == null && xp <= 0) || snapshot.isSoleZeroRepCommit) {
        rawBefore[muscle] = BASELINE_UNTRAINED_SCORE * target
        rawAfter[muscle] = BASELINE_UNTRAINED_SCORE * target
      } else {
        val ratio = when {
          pctExpected != null -> (pctExpected / 100.0).toFloat()
          load != null -> (load.sessionLoad / 1.1).toFloat()
          diff != null -> (diff.currentLoad / 1.1).toFloat()
          else -> (0.85f + xp / 250f)
        }.coerceIn(0.45f, 1.75f)
        val delta = (0.14f + (xp / 420f)).coerceIn(0.10f, 0.36f)
        val after = (0.72f + ratio * 0.42f).coerceIn(0.55f, 1.85f)
        rawBefore[muscle] = (after - delta).coerceAtLeast(0.32f) * target
        rawAfter[muscle] = after * target
      }
    }
    return normalizeShareMap(rawBefore) to normalizeShareMap(rawAfter)
  }

  private fun normalizeShareMap(raw: Map<MajorMuscleGroup, Float>): Map<MajorMuscleGroup, Float> {
    val total = raw.values.sum().takeIf { it > 0f } ?: return emptyMap()
    return raw.mapValues { (_, weight) -> (weight / total).coerceIn(0f, 1f) }
  }

  fun buildTrainedMuscleBadges(snapshot: DebriefSnapshot): List<TrainedMuscleBadgeUi> {
    if (snapshot.isSoleZeroRepCommit) return emptyList()
    val loot = snapshot.lootChestItems
    val loadByMuscle = snapshot.muscleLoadPercents.associateBy { it.muscleId }
    val staminaByMuscle = snapshot.muscleStaminaUsage.associateBy { it.muscleId }
    val xpByMuscle = bucketAXpByMuscle(snapshot)
    val levelUps = loot?.levelUps.orEmpty()
    val seasonalUpByMuscle = levelUps.filter { it.track == LevelTrack.SEASONAL_MUSCLE && it.muscleId != null }.associateBy { it.muscleId!! }
    val lifetimeUpByMuscle = levelUps.filter { it.track == LevelTrack.LIFETIME_MUSCLE && it.muscleId != null }.associateBy { it.muscleId!! }
    val shiftsByMuscle = snapshot.subRegionShift?.items.orEmpty().groupBy { it.subRegion.parentGroup }
    val highSet = snapshot.capacityHighMuscles.toSet()

    val orderedMuscles = buildList {
      snapshot.muscleLoadPercents.forEach { add(it.muscleId) }
      snapshot.workoutDiff?.muscleDiffs.orEmpty().forEach { add(it.muscleId) }
      xpByMuscle.keys.forEach { add(it) }
    }.distinct()

    return orderedMuscles.map { muscle ->
      val loadItem = loadByMuscle[muscle]
      val xpGain = xpByMuscle[muscle] ?: 0
      val sProg = loot?.muscleSeasonalProgress?.get(muscle)
      val lProg = loot?.muscleLifetimeProgress?.get(muscle)
      val sUp = seasonalUpByMuscle[muscle]
      val lUp = lifetimeUpByMuscle[muscle]
      val isHigh = muscle in highSet || loadItem?.isCapacityHigh == true
      val pctExpected = loadItem?.percentOfExpected?.toFloat()
      val seasonalAfter = sProg?.levelAfter ?: sUp?.newLevel ?: (1 + (xpGain / 80).coerceAtLeast(0))
      val seasonalBefore = sProg?.levelBefore ?: sUp?.previousLevel ?: seasonalAfter
      val lifetimeAfter = lProg?.levelAfter ?: lUp?.newLevel
      val lifetimeBefore = lProg?.levelBefore ?: lUp?.previousLevel ?: lifetimeAfter
      val progressAfter = sProg?.afterFraction ?: ((pctExpected ?: (65f + (xpGain / 4f))) / 120f).coerceIn(0.18f, 1f)
      val progressBefore = sProg?.beforeFraction ?: (progressAfter - 0.24f).coerceIn(0.08f, 0.90f)
      val readiness = staminaByMuscle[muscle]?.afterReadinessPct ?: (92f - (pctExpected ?: 75f) * 0.42f).coerceIn(18f, 84f)
      val subAreaShifts = shiftsByMuscle[muscle].orEmpty()
        .filter { it.afterShare > 0.0 || it.beforeShare > 0.0 }
        .sortedByDescending { it.afterShare }
        .take(2)
        .map { item ->
          val diffPct = ((item.afterShare - item.beforeShare) * 100.0).roundToInt()
          val delta = when {
            diffPct > 0 -> "+$diffPct%"
            diffPct < 0 -> "−${abs(diffPct)}%"
            else -> "0%"
          }
          SkillSubAreaShiftUi(
            name = DebriefUiMapper.subRegionLabel(item.subRegion),
            beforePct = (item.beforeShare * 100.0).roundToInt().coerceIn(0, 100),
            afterPct = (item.afterShare * 100.0).roundToInt().coerceIn(0, 100),
            deltaLabel = delta,
            isPositive = diffPct >= 0,
          )
        }
      TrainedMuscleBadgeUi(
        muscleId = muscle,
        seasonalLevel = seasonalAfter,
        lifetimeLevel = lifetimeAfter,
        xpGainLabel = when {
          xpGain > 0 -> "+$xpGain XP"
          pctExpected != null -> "${pctExpected.roundToInt()}%"
          else -> null
        },
        scoreLabel = when {
          isHigh -> "Cap High"
          seasonalAfter > seasonalBefore -> "Lv.$seasonalBefore→$seasonalAfter"
          pctExpected != null -> "${pctExpected.roundToInt()}% load"
          else -> null
        },
        readinessPct = readiness,
        progressFraction = progressAfter,
        isCapacityHigh = isHigh,
        leveledUp = sProg?.leveledUp == true || lProg?.leveledUp == true || sUp != null || lUp != null,
        seasonalLevelBefore = seasonalBefore,
        lifetimeLevelBefore = lifetimeBefore,
        beforeProgressFraction = progressBefore,
        subAreaShifts = subAreaShifts,
      )
    }
  }

  fun buildMuscleStaminaUsage(snapshot: DebriefSnapshot): List<MuscleStaminaUsageUi> {
    if (snapshot.muscleStaminaUsage.isNotEmpty()) {
      return snapshot.muscleStaminaUsage.map { item ->
        val beforePct = item.beforeReadinessPct.roundToInt().coerceIn(0, 100)
        val afterPct = item.afterReadinessPct.roundToInt().coerceIn(0, 100)
        MuscleStaminaUsageUi(
          muscleId = item.muscleId,
          beforePct = beforePct,
          afterPct = afterPct,
          usedDeltaPct = (beforePct - afterPct).coerceAtLeast(0),
          isCapacityHigh = item.isCapacityHigh,
          subRegions = item.subRegions.map { sr ->
            val srB = sr.beforeReadinessPct.roundToInt().coerceIn(0, 100)
            val srA = sr.afterReadinessPct.roundToInt().coerceIn(0, 100)
            SubRegionStaminaUi(sr.subRegion, DebriefUiMapper.subRegionLabel(sr.subRegion), srB, srA, (srB - srA).coerceAtLeast(0))
          },
        )
      }
    }
    val shiftByMuscle = snapshot.subRegionShift?.items.orEmpty().groupBy { it.subRegion.parentGroup }
    return snapshot.muscleLoadPercents.map { load ->
      val pct = (load.percentOfExpected ?: 85.0).toFloat()
      val beforePct = (86f + (pct - 85f) * 0.08f).coerceIn(72f, 96f).roundToInt()
      val afterPct = (92f - pct * 0.42f).coerceIn(18f, 84f).roundToInt().coerceAtMost(beforePct)
      val subRegions = shiftByMuscle[load.muscleId].orEmpty()
        .filter { it.afterShare > 0.0 || it.beforeShare > 0.0 }
        .take(3)
        .map { sr ->
          val srAfter = (afterPct - ((sr.afterShare - sr.beforeShare) * 40.0).roundToInt()).coerceIn(12, beforePct)
          SubRegionStaminaUi(sr.subRegion, DebriefUiMapper.subRegionLabel(sr.subRegion), beforePct, srAfter, (beforePct - srAfter).coerceAtLeast(0))
        }
      MuscleStaminaUsageUi(load.muscleId, beforePct, afterPct, (beforePct - afterPct).coerceAtLeast(0), load.isCapacityHigh, subRegions)
    }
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
    val isEarly = sessionCount != null && sessionCount <= config.calibrationInitialClampSessionCount
    val clampRate = if (isEarly) config.calibrationInitialClamp else config.calibrationSteadyClamp
    val maxRatio = maxRelativeChange(delta)
    val baseBand = when {
      sessionCount == null -> if (maxRatio > config.calibrationSteadyClamp + 1e-4) "±15% (Early)" else "±5% (Steady)"
      isEarly -> "±15% (Early)"
      else -> "±5% (Steady)"
    }
    return CalibrationExerciseDiffUi(
      exerciseId = delta.exerciseId,
      exerciseName = exerciseName,
      pinnedTupleKey = delta.pinnedTupleKey,
      previousKeLabel = delta.previousKe?.let(DebriefUiMapper::formatDecimal3) ?: "Initial",
      newKeLabel = DebriefUiMapper.formatDecimal3(delta.newKe),
      clampBandLabel = if (abs(maxRatio - clampRate) <= 2e-3) "$baseBand • Clamped" else baseBand,
      muscleScaleDeltas = delta.muscleScaleDeltas,
      previousKe = delta.previousKe,
      newKe = delta.newKe,
      keDeltaLabel = formatKeDelta(delta.previousKe, delta.newKe),
    )
  }

  private fun bucketAXpByMuscle(snapshot: DebriefSnapshot): Map<MajorMuscleGroup, Int> =
    snapshot.lootChestItems?.bucketA.orEmpty()
      .filter { it.muscleId != null }
      .groupBy { it.muscleId!! }
      .mapValues { (_, items) -> items.sumOf { it.xpAmount } }

  private fun maxRelativeChange(delta: ExerciseCalibrationDelta): Double {
    val keRatio = delta.previousKe?.takeIf { it > 0.0 }?.let { abs(delta.newKe - it) / it } ?: 0.0
    val semRatio = delta.muscleScaleDeltas.maxOfOrNull { scale ->
      scale.previousSem?.takeIf { it > 0.0 }?.let { abs(scale.newSem - it) / it } ?: 0.0
    } ?: 0.0
    return maxOf(keRatio, semRatio)
  }

  private const val BASELINE_UNTRAINED_SCORE = 0.68f
}
