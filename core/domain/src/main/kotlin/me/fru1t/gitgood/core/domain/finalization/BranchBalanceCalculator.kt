package me.fru1t.gitgood.core.domain.finalization

import kotlin.math.min
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.branches.BalancePreview
import me.fru1t.gitgood.core.contracts.branches.BalanceSuggestion
import me.fru1t.gitgood.core.contracts.branches.BalanceSuggestionSeverity
import me.fru1t.gitgood.core.contracts.branches.SubRegionBalancePreviewItem
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Pure deterministic balance, duration, and targeted-muscle helper shared across Branch/Template
 * hubs, builders, and Gemini/Local planners.
 */
internal object BranchBalanceCalculator {

  private const val MAX_NONAGON_SCORE = 2.0

  fun computeBalancePreview(
    templates: List<TemplateDraft>,
    focusOverrides: Map<MajorMuscleGroup, FocusPriority>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    baseNonagonShares: Map<MajorMuscleGroup, Double>,
    targetSubRegionShares: Map<MuscleSubRegion, Double>,
    familiesById: Map<String, ExerciseFamily> = emptyMap(),
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): BalancePreview {
    val muscleLoad = MajorMuscleGroup.entries.associateWith { 0.0 }.toMutableMap()
    val subRegionLoad = MajorMuscleGroup.entries.associateWith { group ->
      MuscleSubRegion.forGroup(group).associateWith { 0.0 }.toMutableMap()
    }

    for (template in templates) {
      for (item in template.items) {
        when (item.itemType) {
          TemplateItemType.EXACT_EXERCISE -> {
            val version = item.exerciseId?.let { exercisesById[it]?.activeVersion } ?: continue
            BranchBalanceAerobicHelper.accumulateExactExercise(
              item = item,
              version = version,
              muscleLoad = muscleLoad,
              subRegionLoad = subRegionLoad,
              config = config,
            )
          }
          TemplateItemType.MUSCLE_SLOT -> {
            val muscle = item.slotMajorMuscleId ?: continue
            BranchBalanceAerobicHelper.accumulateSlot(
              item = item,
              muscle = muscle,
              shares = MuscleSubRegion.defaultSharesForGroup(muscle),
              isDurationCardioSlot = false,
              muscleLoad = muscleLoad,
              subRegionLoad = subRegionLoad,
              config = config,
            )
          }
          TemplateItemType.FAMILY_SLOT -> {
            val family = item.slotFamilyId?.let { familiesById[it] }
            val muscle = family?.primaryMuscle ?: item.slotMajorMuscleId ?: continue
            val shares = family?.defaultSubRegionShares ?: MuscleSubRegion.defaultSharesForGroup(muscle)
            BranchBalanceAerobicHelper.accumulateSlot(
              item = item,
              muscle = muscle,
              shares = shares,
              isDurationCardioSlot = family?.reactiveDimension == ReactiveDimension.DURATION,
              muscleLoad = muscleLoad,
              subRegionLoad = subRegionLoad,
              config = config,
            )
          }
        }
      }
    }

    val targetShares = normalizeTargetShares(baseNonagonShares, focusOverrides)
    val totalProjected = muscleLoad.values.sum()
    val projectedShares = MajorMuscleGroup.entries.associateWith { muscle ->
      if (totalProjected > 0.0) muscleLoad.getValue(muscle) / totalProjected else 0.0
    }
    val unclamped = MajorMuscleGroup.entries.associateWith { muscle ->
      val target = targetShares.getValue(muscle)
      if (target > 0.0) projectedShares.getValue(muscle) / target else 0.0
    }
    val sortedUnclamped = unclamped.values.sorted()
    val medianAll = BranchBalanceAerobicHelper.medianOf(sortedUnclamped)
    val anchor = if (medianAll > 0.0) {
      medianAll
    } else {
      BranchBalanceAerobicHelper.medianOf(sortedUnclamped.filter { it > 0.0 })
    }
    val nonagonScores = MajorMuscleGroup.entries.associateWith { muscle ->
      val target = targetShares.getValue(muscle)
      if (anchor > 0.0 && target > 0.0) {
        min(unclamped.getValue(muscle) / anchor, MAX_NONAGON_SCORE)
      } else {
        0.0
      }
    }

    val subRegionPreviews = MajorMuscleGroup.entries.associateWith { group ->
      val groupMap = subRegionLoad.getValue(group)
      val subRegions = MuscleSubRegion.forGroup(group)
      val targetBySub = subRegions.associateWith { targetSubRegionShares[it] ?: it.defaultShare }
      val targetedTotal = subRegions
        .filter { targetBySub.getValue(it) > 0.0 }
        .sumOf { groupMap.getValue(it) }
      val allSubTotal = groupMap.values.sum()
      subRegions.map { sub ->
        val target = targetBySub.getValue(sub)
        val load = groupMap.getValue(sub)
        val actual = if (target > 0.0) {
          if (targetedTotal > 0.0) load / targetedTotal else 0.0
        } else {
          if (allSubTotal > 0.0) load / allSubTotal else 0.0
        }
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
    familiesById: Map<String, ExerciseFamily> = emptyMap(),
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
        TemplateItemType.FAMILY_SLOT -> {
          val muscle = item.slotFamilyId?.let { familiesById[it]?.primaryMuscle }
            ?: item.slotMajorMuscleId
          muscle?.let { result.add(it) }
        }
      }
    }
    return result.toList()
  }

  fun deriveMuscleSetCounts(
    items: List<TemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily> = emptyMap(),
  ): Map<MajorMuscleGroup, Int> {
    val counts = LinkedHashMap<MajorMuscleGroup, Int>()
    for (item in items) {
      val sets = item.targetSetCount.coerceAtLeast(1)
      val muscles = when (item.itemType) {
        TemplateItemType.EXACT_EXERCISE ->
          item.exerciseId?.let { exercisesById[it]?.activeVersion?.majorSubregionRatios?.primaryMuscles() }.orEmpty()
        TemplateItemType.MUSCLE_SLOT -> listOfNotNull(item.slotMajorMuscleId)
        TemplateItemType.FAMILY_SLOT -> listOfNotNull(
          item.slotFamilyId?.let { familiesById[it]?.primaryMuscle } ?: item.slotMajorMuscleId,
        )
      }
      for (muscle in muscles) {
        counts[muscle] = (counts[muscle] ?: 0) + sets
      }
    }
    return counts
  }

  fun estimateTemplateDurationMinutes(
    items: List<TemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    defaultRestSeconds: Int,
    familiesById: Map<String, ExerciseFamily> = emptyMap(),
  ): Int = BranchBalanceAerobicHelper.estimateTemplateDurationMinutes(
    items = items,
    exercisesById = exercisesById,
    familiesById = familiesById,
    defaultRestSeconds = defaultRestSeconds,
  )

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
