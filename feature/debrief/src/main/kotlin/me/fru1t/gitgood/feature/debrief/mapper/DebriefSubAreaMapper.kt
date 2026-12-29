package me.fru1t.gitgood.feature.debrief.mapper

import kotlin.math.abs
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.debrief.SubRegionShiftItem
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.ui.displayName
import me.fru1t.gitgood.feature.debrief.contract.SkillSubAreaShiftUi

/**
 * Pure mapper building 1-line sub-region delta shifts across all canonical [MuscleSubRegion]s
 * for a trained [MajorMuscleGroup].
 */
internal object DebriefSubAreaMapper {

  fun buildSubAreaShifts(
    muscle: MajorMuscleGroup,
    items: List<SubRegionShiftItem>,
  ): List<SkillSubAreaShiftUi> {
    if (items.isEmpty()) return emptyList()
    val bySubRegion = items.associateBy { it.subRegion }
    val canonical = MuscleSubRegion.entries.filter { it.parentGroup == muscle }
    return canonical.map { subRegion ->
      val item = bySubRegion[subRegion]
      if (item == null) {
        SkillSubAreaShiftUi(
          name = subRegion.displayName,
          beforePct = 0,
          afterPct = 0,
          deltaLabel = "0%",
          isPositive = true,
          deltaPct = 0,
        )
      } else {
        val beforePct = (item.beforeShare * 100.0).roundToInt().coerceIn(0, 100)
        val afterPct = (item.afterShare * 100.0).roundToInt().coerceIn(0, 100)
        val diffPct = ((item.afterShare - item.beforeShare) * 100.0).roundToInt()
        SkillSubAreaShiftUi(
          name = subRegion.displayName,
          beforePct = beforePct,
          afterPct = afterPct,
          deltaLabel = formatDeltaLabel(diffPct),
          isPositive = diffPct >= 0,
          deltaPct = diffPct,
        )
      }
    }
  }

  fun dynamicFallbackSubAreaShifts(muscle: MajorMuscleGroup): List<SkillSubAreaShiftUi> {
    val regions = MuscleSubRegion.entries.filter { it.parentGroup == muscle }
    if (regions.isEmpty()) return emptyList()
    val n = regions.size
    val base = 100 / n
    val remainder = 100 % n
    return regions.mapIndexed { idx, subRegion ->
      val before = base + if (idx < remainder) 1 else 0
      val shift = when {
        n == 1 -> 0
        idx == 0 -> 3
        idx == n - 1 -> -3
        else -> 0
      }
      val after = (before + shift).coerceIn(0, 100)
      val deltaPct = after - before
      SkillSubAreaShiftUi(
        name = subRegion.displayName,
        beforePct = before,
        afterPct = after,
        deltaLabel = formatDeltaLabel(deltaPct),
        isPositive = deltaPct >= 0,
        deltaPct = deltaPct,
      )
    }
  }

  private fun formatDeltaLabel(deltaPct: Int): String = when {
    deltaPct > 0 -> "+$deltaPct%"
    deltaPct < 0 -> "−${abs(deltaPct)}%"
    else -> "0%"
  }
}
