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

@Composable
internal fun SkillGainSubAreaStrip(
  muscleId: MajorMuscleGroup,
  subAreaShifts: List<SkillSubAreaShiftUi>,
  hasAbsorbedXp: Boolean,
  accentColor: Color,
) {
  val colors = GitGoodTheme.colors
  val subAreas = remember(muscleId, subAreaShifts) {
    subAreaShifts.ifEmpty { DebriefSubAreaMapper.dynamicFallbackSubAreaShifts(muscleId) }
  }
  if (subAreas.isEmpty()) return

  HorizontalDivider(color = colors.border.copy(alpha = 0.55f))
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    subAreas.forEach { sa ->
      val safeNameTag = sa.name.lowercase().replace(SUBREGION_TAG_REGEX, "_").trim('_')
      CompactSubRegionDeltaBarRow(
        title = sa.name,
        beforePct = sa.beforePct,
        afterPct = sa.afterPct,
        deltaPct = sa.deltaPct,
        deltaLabel = sa.deltaLabel,
        hasAbsorbedXp = hasAbsorbedXp,
        accentColor = accentColor,
        rowTestTag = "debrief_skill_subregion_${muscleId.name.lowercase()}_$safeNameTag",
        animationLabel = "subregion_delta_${muscleId.name}_$safeNameTag",
      )
    }
  }
}

private val SUBREGION_TAG_REGEX = Regex("[^a-z0-9]+")
