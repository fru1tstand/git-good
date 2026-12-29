package me.fru1t.gitgood.feature.workout.swap

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.ui.components.FadingHorizontalChipRow
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.displayLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun SmartSwapSearchBar(
  sourceExerciseName: String,
  searchQuery: String,
  onQueryChanged: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (sourceExerciseName.isNotEmpty()) {
      Text(
        text = "Swapping: $sourceExerciseName",
        style = typography.monoLabelSm,
        color = colors.xpHi,
        modifier = Modifier.testTag("swap_source_exercise"),
      )
    }
    OutlinedTextField(
      value = searchQuery,
      onValueChange = onQueryChanged,
      label = { Text(text = "Search replacement exercise") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("swap_search_input"),
    )
  }
}

@Composable
internal fun SmartSwapFilterControls(
  state: SmartSwapUiState,
  onEvent: (SmartSwapUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val chipColors = FilterChipDefaults.filterChipColors(
    containerColor = colors.card,
    labelColor = colors.inkSecondary,
    selectedContainerColor = colors.xpSoftFill,
    selectedLabelColor = colors.xpHi,
  )

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    FadingHorizontalChipRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.testTag("swap_filter_chips"),
    ) {
      item(key = "same_family") {
        FilterChip(
          selected = state.sameFamilyOnly,
          onClick = { onEvent(SmartSwapUiEvent.SameFamilyToggled) },
          label = { Text(text = "Same Family", style = typography.labelSm) },
          colors = chipColors,
          modifier = Modifier.testTag("swap_filter_same_family"),
        )
      }
      item(key = "same_subregion") {
        FilterChip(
          selected = state.sameSubRegionOnly,
          onClick = { onEvent(SmartSwapUiEvent.SameSubRegionToggled) },
          label = { Text(text = "Same Sub-Region", style = typography.labelSm) },
          colors = chipColors,
          modifier = Modifier.testTag("swap_filter_same_subregion"),
        )
      }
      item(key = "show_hidden") {
        val label = when {
          state.showHidden -> "Showing Hidden"
          state.hiddenMatchCount > 0 -> "Show Hidden (${state.hiddenMatchCount})"
          else -> "Show Hidden"
        }
        FilterChip(
          selected = state.showHidden,
          onClick = { onEvent(SmartSwapUiEvent.ShowHiddenToggled) },
          label = { Text(text = label, style = typography.labelSm) },
          colors = chipColors,
          modifier = Modifier.testTag("swap_filter_show_hidden"),
        )
      }
      if (state.hasActiveFilters) {
        item(key = "clear") {
          TextButton(
            onClick = { onEvent(SmartSwapUiEvent.ClearFiltersClicked) },
            modifier = Modifier.testTag("swap_clear_filters"),
          ) { Text(text = "Clear Filters", style = typography.labelSm, color = colors.xpHi) }
        }
      }
    }

    FadingHorizontalChipRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.testTag("swap_equipment_chips"),
    ) {
      items(EquipmentType.entries, key = { it.name }) { equip ->
        FilterChip(
          selected = state.equipmentFilter == equip,
          onClick = { onEvent(SmartSwapUiEvent.EquipmentFilterToggled(equip)) },
          label = { Text(text = equip.displayLabel(), style = typography.labelSm) },
          colors = chipColors,
          modifier = Modifier.testTag("swap_filter_equipment_${equip.name}"),
        )
      }
    }
  }
}

@Composable
internal fun SmartSwapSameFamilyStrip(
  candidates: List<SwapCandidateRowUi>,
  onSelect: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.xpSoftBorder,
    contentPadding = PaddingValues(10.dp),
    modifier = modifier.fillMaxWidth().testTag("swap_same_family_strip"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        text = "SAME FAMILY — 1-STEP VARIANT SWAP",
        style = typography.monoMicro.copy(fontWeight = FontWeight.Bold),
        color = colors.xpHi,
      )
      FadingHorizontalChipRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(candidates, key = { it.exerciseId }) { candidate ->
          Surface(
            onClick = { onSelect(candidate.exerciseId) },
            shape = RoundedCornerShape(GitGoodRadii.full),
            color = colors.interactive,
            border = BorderStroke(1.dp, colors.xpSoftBorder),
            modifier = Modifier.testTag("swap_variant_chip_${candidate.exerciseId}"),
          ) {
            Text(
              text = "${candidate.variantChipLabel} · ${candidate.overlapPct}%",
              style = typography.monoLabelSm.copy(fontWeight = FontWeight.SemiBold),
              color = colors.inkPrimary,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun SmartSwapCandidateCard(
  candidate: SwapCandidateRowUi,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val overlapAccent = when {
    candidate.overlapPct >= 80 -> colors.commit
    candidate.overlapPct >= 50 -> colors.xp
    else -> colors.inkSecondary
  }

  ObsidianCard(
    onClick = onClick,
    containerColor = colors.card,
    borderColor = if (candidate.activeInjurySwapRecommended) colors.commitSoftBorder else colors.border,
    contentPadding = PaddingValues(12.dp),
    modifier = modifier.fillMaxWidth().testTag("swap_candidate_${candidate.exerciseId}"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = if (candidate.isHidden) "${candidate.canonicalName} (Hidden)" else candidate.canonicalName,
          style = typography.titleMd,
          color = if (candidate.isHidden) colors.inkMuted else colors.inkPrimary,
          modifier = Modifier.weight(1f).padding(end = 8.dp).testTag("swap_candidate_${candidate.exerciseId}_name"),
        )
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.xs),
          color = colors.softFill(overlapAccent, alpha = 0.16f),
          border = BorderStroke(1.dp, colors.softBorder(overlapAccent, alpha = 0.45f)),
        ) {
          Text(
            text = candidate.overlapLabel,
            style = typography.monoMicro,
            color = overlapAccent,
            modifier = Modifier
              .padding(horizontal = 6.dp, vertical = 2.dp)
              .testTag("swap_candidate_${candidate.exerciseId}_overlap"),
          )
        }
      }

      val tags = buildList {
        add(candidate.equipmentLabel)
        if (candidate.sameFamily) add("Same Family")
        if (candidate.sameSubRegion) add("Same Sub-Region")
      }
      Text(text = tags.joinToString(" · "), style = typography.labelSm, color = colors.inkSecondary)

      Text(
        text = candidate.targetPreviewLabel,
        style = typography.monoLabelSm,
        color = colors.xpHi,
        modifier = Modifier.testTag("swap_candidate_${candidate.exerciseId}_preview"),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (candidate.activeInjuryFlag) {
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.xs),
            color = colors.legendarySoftFill,
            border = BorderStroke(1.dp, colors.legendarySoftBorder),
            modifier = Modifier.testTag("swap_candidate_${candidate.exerciseId}_injury_flag"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              GitGoodIcon(
                icon = GitGoodIconType.WARNING,
                contentDescription = null,
                tint = colors.injury,
                size = 11.dp,
              )
              Text(
                text = "Injury Flag",
                style = typography.monoMicro,
                color = colors.injury,
              )
            }
          }
        }
        if (candidate.activeInjurySwapRecommended) {
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.xs),
            color = colors.commitSoftFill,
            border = BorderStroke(1.dp, colors.commitSoftBorder),
            modifier = Modifier.testTag("swap_candidate_${candidate.exerciseId}_injury_recommended"),
          ) {
            Text(
              text = "✦ Injury Swap Recommended",
              style = typography.monoMicro,
              color = colors.commitHi,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
      }
    }
  }
}
