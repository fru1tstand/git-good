package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.components.CompactSubRegionDeltaBarRow
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.SkillSubAreaShiftUi
import me.fru1t.gitgood.feature.debrief.mapper.DebriefSubAreaMapper

internal const val SUBAREA_CASCADE_STAGGER_MS: Int = 80
internal const val SUBAREA_CASCADE_BAR_DURATION_MS: Int = 220
internal const val SUBAREA_CASCADE_SETTLE_MS: Int = 60

internal fun computeSubAreaCascadeDurationMs(
  muscleId: MajorMuscleGroup,
  subAreaShifts: List<SkillSubAreaShiftUi>,
): Long {
  val subAreas = subAreaShifts.ifEmpty { DebriefSubAreaMapper.dynamicFallbackSubAreaShifts(muscleId) }
  if (subAreas.isEmpty()) return 0L
  val changedCount = subAreas.count { it.deltaPct != 0 || it.afterPct != it.beforePct }
  if (changedCount == 0) return SUBAREA_CASCADE_BAR_DURATION_MS.toLong()
  return ((changedCount - 1) * SUBAREA_CASCADE_STAGGER_MS +
    SUBAREA_CASCADE_BAR_DURATION_MS +
    SUBAREA_CASCADE_SETTLE_MS).toLong()
}

@Composable
internal fun SkillGainSubAreaStrip(
  muscleId: MajorMuscleGroup,
  subAreaShifts: List<SkillSubAreaShiftUi>,
  subAreasRevealed: Boolean,
  staggerCascade: Boolean,
  accentColor: Color,
) {
  val colors = GitGoodTheme.colors
  val subAreas = remember(muscleId, subAreaShifts) {
    subAreaShifts.ifEmpty { DebriefSubAreaMapper.dynamicFallbackSubAreaShifts(muscleId) }
  }
  if (subAreas.isEmpty()) return

  val rowDelays = remember(subAreas, staggerCascade) {
    if (!staggerCascade) {
      List(subAreas.size) { 0 }
    } else {
      val lastActiveDelay = ((subAreas.count { it.deltaPct != 0 || it.afterPct != it.beforePct } - 1)
        .coerceAtLeast(0)) * SUBAREA_CASCADE_STAGGER_MS
      var activeIdx = 0
      subAreas.map { sa ->
        if (sa.deltaPct != 0 || sa.afterPct != sa.beforePct) {
          (activeIdx++) * SUBAREA_CASCADE_STAGGER_MS
        } else {
          lastActiveDelay
        }
      }
    }
  }

  HorizontalDivider(color = colors.border.copy(alpha = 0.55f))
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    subAreas.forEachIndexed { index, sa ->
      val safeNameTag = sa.name.lowercase().replace(SUBREGION_TAG_REGEX, "_").trim('_')
      CompactSubRegionDeltaBarRow(
        title = sa.name,
        beforePct = sa.beforePct,
        afterPct = sa.afterPct,
        deltaPct = sa.deltaPct,
        deltaLabel = sa.deltaLabel,
        hasAbsorbedXp = subAreasRevealed,
        accentColor = accentColor,
        rowTestTag = "debrief_skill_subregion_${muscleId.name.lowercase()}_$safeNameTag",
        animationLabel = "subregion_delta_${muscleId.name}_$safeNameTag",
        animationDelayMillis = rowDelays[index],
      )
    }
  }
}

private val SUBREGION_TAG_REGEX = Regex("[^a-z0-9]+")
