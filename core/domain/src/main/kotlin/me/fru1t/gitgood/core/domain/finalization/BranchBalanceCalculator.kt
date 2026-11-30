package me.fru1t.gitgood.core.domain.finalization

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.branches.BalancePreview
import me.fru1t.gitgood.core.contracts.branches.BalanceSuggestion
import me.fru1t.gitgood.core.contracts.branches.BalanceSuggestionSeverity
import me.fru1t.gitgood.core.contracts.branches.SubRegionBalancePreviewItem
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType

/**
 * Pure deterministic balance, duration, and targeted-muscle helper shared across Branch/Template
 * hubs, builders, and Gemini/Local planners.
 */
internal object BranchBalanceCalculator {

  private const val MAX_NONAGON_SCORE = 2.0
  private const val SECONDS_PER_SET = 45
  private const val TRANSITION_SECONDS_PER_EX = 120

  fun computeBalancePreview(
    templates: List<TemplateDraft>,
    focusOverrides: Map<MajorMuscleGroup, FocusPriority>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    baseNonagonShares: Map<MajorMuscleGroup, Double>,
    targetSubRegionShares: Map<MuscleSubRegion, Double>,
  ): BalancePreview {
    val muscleLoad = MajorMuscleGroup.entries.associateWith { 0.0 }.toMutableMap()
    val subRegionLoad = MajorMuscleGroup.entries.associateWith { group ->
      MuscleSubRegion.forGroup(group).associateWith { 0.0 }.toMutableMap()
    }

    for (template in templates) {
      for (item in template.items) {
        val sets = item.targetSetCount.coerceAtLeast(1).toDouble()
        if (item.itemType == TemplateItemType.EXACT_EXERCISE && item.exerciseId != null) {
          val version = exercisesById[item.exerciseId]?.activeVersion ?: continue
          for ((muscle, credit) in version.majorSubregionRatios.majorWeights) {
            val amount = sets * credit
            muscleLoad[muscle] = muscleLoad.getValue(muscle) + amount
            val shares = version.majorSubregionRatios.effectiveSubRegionShares(muscle)
            val subMap = subRegionLoad.getValue(muscle)
            for ((sub, share) in shares) {
              subMap[sub] = subMap.getValue(sub) + amount * share
            }
          }
        } else if (item.itemType == TemplateItemType.MUSCLE_SLOT && item.slotMajorMuscleId != null) {
          val muscle = item.slotMajorMuscleId!!
          muscleLoad[muscle] = muscleLoad.getValue(muscle) + sets
          val subMap = subRegionLoad.getValue(muscle)
          val slotSub = item.slotSubRegionId
          if (slotSub != null && slotSub.parentGroup == muscle) {
            subMap[slotSub] = subMap.getValue(slotSub) + sets
          } else {
            val shares = MuscleSubRegion.defaultSharesForGroup(muscle)
            for ((sub, share) in shares) {
              subMap[sub] = subMap.getValue(sub) + sets * share
            }
          }
        }
      }
    }

    val targetShares = normalizeTargetShares(baseNonagonShares, focusOverrides)
    val totalProjected = muscleLoad.values.sum()
    val projectedShares = MajorMuscleGroup.entries.associateWith { muscle ->
      if (totalProjected > 0.0) muscleLoad.getValue(muscle) / totalProjected else 0.0
    }
    val nonagonScores = MajorMuscleGroup.entries.associateWith { muscle ->
      val target = targetShares.getValue(muscle)
      if (totalProjected > 0.0 && target > 0.0) {
        min(projectedShares.getValue(muscle) / target, MAX_NONAGON_SCORE)
      } else {
        0.0
      }
    }

    val subRegionPreviews = MajorMuscleGroup.entries.associateWith { group ->
      val groupMap = subRegionLoad.getValue(group)
      val groupTotal = groupMap.values.sum()
      MuscleSubRegion.forGroup(group).map { sub ->
        val target = targetSubRegionShares[sub] ?: sub.defaultShare
        val actual = if (groupTotal > 0.0) groupMap.getValue(sub) / groupTotal else 0.0
        SubRegionBalancePreviewItem(
          subRegion = sub,
          projectedShare = actual,
          targetShare = target,
        )
      }
    }

    val suggestions = buildSuggestions(
      totalProjected = totalProjected,
      muscleLoad = muscleLoad,
      projectedShares = projectedShares,
      targetShares = targetShares,
      subRegionPreviews = subRegionPreviews,
    )

    return BalancePreview(
      nonagonProjectedScores = nonagonScores,
      projectedMuscleShares = projectedShares,
      targetMuscleShares = targetShares,
      subRegionPreviews = subRegionPreviews,
      suggestions = suggestions,
    )
  }

  fun deriveTargetedMuscles(
    items: List<TemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
  ): List<MajorMuscleGroup> {
    val result = LinkedHashSet<MajorMuscleGroup>()
    for (item in items) {
      when (item.itemType) {
        TemplateItemType.EXACT_EXERCISE -> {
          val version = item.exerciseId?.let { exercisesById[it]?.activeVersion } ?: continue
          result.addAll(version.majorSubregionRatios.primaryMuscles())
        }
        TemplateItemType.MUSCLE_SLOT -> {
          item.slotMajorMuscleId?.let { result.add(it) }
        }
      }
    }
    return result.toList()
  }

  fun estimateTemplateDurationMinutes(
    items: List<TemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    defaultRestSeconds: Int,
  ): Int {
    if (items.isEmpty()) return 0
    val totalSeconds = items.sumOf { item ->
      val exerciseRest = item.exerciseId?.let { exercisesById[it]?.exercise?.defaultRestSeconds }
      val restSec = item.restSecondsOverride ?: exerciseRest ?: defaultRestSeconds
      val totalSets = max(0, item.targetSetCount) + max(0, item.warmupSetCount)
      val restIntervals = max(0, item.targetSetCount - 1)
      totalSets * SECONDS_PER_SET + restIntervals * max(0, restSec) + TRANSITION_SECONDS_PER_EX
    }
    return max(1, (totalSeconds / 60.0).roundToInt())
  }

  private fun normalizeTargetShares(
    baseShares: Map<MajorMuscleGroup, Double>,
    focusOverrides: Map<MajorMuscleGroup, FocusPriority>,
  ): Map<MajorMuscleGroup, Double> {
    val weighted = MajorMuscleGroup.entries.associateWith { muscle ->
      val base = (baseShares[muscle] ?: muscle.defaultNonagonShare).coerceAtLeast(0.0)
      val mult = focusOverrides[muscle]?.relativeWeight ?: 1.0
      base * mult
    }
    val sum = weighted.values.sum()
    if (sum <= 0.0) return MajorMuscleGroup.defaultNonagonTargetShares()
    return weighted.mapValues { (_, v) -> v / sum }
  }

  private fun buildSuggestions(
    totalProjected: Double,
    muscleLoad: Map<MajorMuscleGroup, Double>,
    projectedShares: Map<MajorMuscleGroup, Double>,
    targetShares: Map<MajorMuscleGroup, Double>,
    subRegionPreviews: Map<MajorMuscleGroup, List<SubRegionBalancePreviewItem>>,
  ): List<BalanceSuggestion> {
    if (totalProjected <= 0.0) return emptyList()
    val suggestions = mutableListOf<BalanceSuggestion>()

    for (muscle in MajorMuscleGroup.entries) {
      val proj = projectedShares.getValue(muscle)
      val target = targetShares.getValue(muscle)
      if (target > 0.0 && proj < target * 0.5) {
        suggestions += BalanceSuggestion(
          code = "UNDER_TARGETED_${muscle.name}",
          muscleId = muscle,
          message = "${muscle.name} is under-targeted (${(proj * 100).roundToInt()}% vs ${(target * 100).roundToInt()}% target).",
          severity = BalanceSuggestionSeverity.WARNING,
        )
      }
    }

    val shoulder = muscleLoad.getValue(MajorMuscleGroup.SHOULDERS)
    val push = muscleLoad.getValue(MajorMuscleGroup.CHEST) +
      muscleLoad.getValue(MajorMuscleGroup.TRICEPS) +
      shoulder * (MuscleSubRegion.FRONT_DELT.defaultShare + MuscleSubRegion.SIDE_DELT.defaultShare)
    val pull = muscleLoad.getValue(MajorMuscleGroup.BACK) +
      muscleLoad.getValue(MajorMuscleGroup.BICEPS) +
      muscleLoad.getValue(MajorMuscleGroup.FOREARMS) +
      shoulder * MuscleSubRegion.REAR_DELT.defaultShare
    if (pull > 0.0 && push / pull > 1.5) {
      suggestions += BalanceSuggestion(
        code = "PUSH_PULL_HIGH",
        message = "Push volume significantly exceeds Pull volume.",
        severity = BalanceSuggestionSeverity.WARNING,
      )
    } else if (push > 0.0 && pull / push > 1.5) {
      suggestions += BalanceSuggestion(
        code = "PULL_PUSH_HIGH",
        message = "Pull volume significantly exceeds Push volume.",
        severity = BalanceSuggestionSeverity.WARNING,
      )
    }

    val legs = muscleLoad.getValue(MajorMuscleGroup.LEGS)
    val quads = legs * MuscleSubRegion.QUADS.defaultShare
    val posterior = legs * (MuscleSubRegion.HAMSTRINGS.defaultShare + MuscleSubRegion.GLUTES.defaultShare) +
      muscleLoad.getValue(MajorMuscleGroup.BACK) * MuscleSubRegion.LOWER_BACK.defaultShare
    if (quads > 0.0 && posterior / quads < 0.7) {
      suggestions += BalanceSuggestion(
        code = "POSTERIOR_UNDER_QUADS",
        muscleId = MajorMuscleGroup.LEGS,
        message = "Posterior chain volume is low relative to Quads.",
        severity = BalanceSuggestionSeverity.INFO,
      )
    }

    for ((muscle, items) in subRegionPreviews) {
      if (muscleLoad.getValue(muscle) <= 0.0) continue
      for (item in items) {
        if (item.targetShare >= 0.20 && item.projectedShare < 0.05) {
          suggestions += BalanceSuggestion(
            code = "SUBREGION_LOW_${item.subRegion.name}",
            muscleId = muscle,
            subRegion = item.subRegion,
            message = "${item.subRegion.name} has minimal projected work inside ${muscle.name}.",
            severity = BalanceSuggestionSeverity.INFO,
          )
        }
      }
    }
    return suggestions
  }
}
