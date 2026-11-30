package me.fru1t.gitgood.feature.workout.swap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.EquipmentType

@Composable
internal fun SmartSwapSearchBar(
  sourceExerciseName: String,
  searchQuery: String,
  onQueryChanged: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (sourceExerciseName.isNotEmpty()) {
      Text(
        text = "Swapping: $sourceExerciseName",
        modifier = Modifier.testTag("swap_source_exercise"),
      )
    }
    OutlinedTextField(
      value = searchQuery,
      onValueChange = onQueryChanged,
      label = { Text(text = "Search replacement exercise") },
      singleLine = true,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("swap_search_input"),
    )
  }
}

@Composable
internal fun SmartSwapFilterControls(
  state: SmartSwapUiState,
  onEvent: (SmartSwapUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.testTag("swap_filter_chips"),
    ) {
      item(key = "same_family") {
        FilterChip(
          selected = state.sameFamilyOnly,
          onClick = { onEvent(SmartSwapUiEvent.SameFamilyToggled) },
          label = { Text(text = "Same Family") },
          modifier = Modifier.testTag("swap_filter_same_family"),
        )
      }
      item(key = "same_subregion") {
        FilterChip(
          selected = state.sameSubRegionOnly,
          onClick = { onEvent(SmartSwapUiEvent.SameSubRegionToggled) },
          label = { Text(text = "Same Sub-Region") },
          modifier = Modifier.testTag("swap_filter_same_subregion"),
        )
      }
      item(key = "show_hidden") {
        FilterChip(
          selected = state.showHidden,
          onClick = { onEvent(SmartSwapUiEvent.ShowHiddenToggled) },
          label = { Text(text = if (state.showHidden) "Showing Hidden" else "Show Hidden") },
          modifier = Modifier.testTag("swap_filter_show_hidden"),
        )
      }
      if (state.hasActiveFilters) {
        item(key = "clear") {
          TextButton(
            onClick = { onEvent(SmartSwapUiEvent.ClearFiltersClicked) },
            modifier = Modifier.testTag("swap_clear_filters"),
          ) {
            Text(text = "Clear Filters")
          }
        }
      }
    }

    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.testTag("swap_equipment_chips"),
    ) {
      items(EquipmentType.entries, key = { it.name }) { equip ->
        FilterChip(
          selected = state.equipmentFilter == equip,
          onClick = { onEvent(SmartSwapUiEvent.EquipmentFilterToggled(equip)) },
          label = { Text(text = SmartSwapUiMapper.formatEnumLabel(equip.name)) },
          modifier = Modifier.testTag("swap_filter_equipment_${equip.name}"),
        )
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
  OutlinedCard(
    onClick = onClick,
    modifier = modifier
      .fillMaxWidth()
      .testTag("swap_candidate_${candidate.exerciseId}"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = if (candidate.isHidden) "${candidate.canonicalName} (Hidden)" else candidate.canonicalName,
          modifier = Modifier
            .weight(1f)
            .testTag("swap_candidate_${candidate.exerciseId}_name"),
        )
        Text(
          text = candidate.overlapLabel,
          modifier = Modifier.testTag("swap_candidate_${candidate.exerciseId}_overlap"),
        )
      }

      val tags = buildList {
        add(candidate.equipmentLabel)
        if (candidate.sameFamily) add("Same Family")
        if (candidate.sameSubRegion) add("Same Sub-Region")
      }
      Text(text = tags.joinToString(" · "))

      Text(
        text = candidate.targetPreviewLabel,
        modifier = Modifier.testTag("swap_candidate_${candidate.exerciseId}_preview"),
      )

      if (candidate.activeInjuryFlag) {
        Text(
          text = "Injury Flag",
          modifier = Modifier.testTag("swap_candidate_${candidate.exerciseId}_injury_flag"),
        )
      }
      if (candidate.activeInjurySwapRecommended) {
        Text(
          text = "Injury Swap Recommended",
          modifier = Modifier.testTag("swap_candidate_${candidate.exerciseId}_injury_recommended"),
        )
      }
    }
  }
}
