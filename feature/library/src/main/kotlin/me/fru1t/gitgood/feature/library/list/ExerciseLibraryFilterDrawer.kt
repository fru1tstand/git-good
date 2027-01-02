package me.fru1t.gitgood.feature.library.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.ui.components.CompactFilterPillChip
import me.fru1t.gitgood.core.ui.components.FadingHorizontalChipRow
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.displayLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun LibraryExercisesFilterDrawer(
  state: ExerciseLibraryUiState,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val hiddenBadgeCount = if (state.showHidden) state.totalHiddenCount else state.hiddenMatchCount
  val hiddenLabel = if (hiddenBadgeCount > 0) {
    "Show hidden exercises ($hiddenBadgeCount)"
  } else {
    "Show hidden exercises"
  }

  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.borderStrong,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("library_filters_drawer"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "MOVEMENT", style = typography.monoMicro, color = colors.inkMuted, modifier = Modifier.width(72.dp))
        FadingHorizontalChipRow(modifier = Modifier.weight(1f)) {
          items(MovementVerb.entries, key = { it.name }) { verb ->
            CompactFilterPillChip(
              label = verb.displayLabel(),
              selected = state.selectedVerb == verb,
              onClick = { onEvent(ExerciseLibraryUiEvent.VerbFilterToggled(verb)) },
              modifier = Modifier.testTag("library_verb_chip_${verb.name}"),
            )
          }
        }
      }

      HorizontalDivider(color = colors.border)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "EQUIPMENT", style = typography.monoMicro, color = colors.inkMuted, modifier = Modifier.width(72.dp))
        FadingHorizontalChipRow(modifier = Modifier.weight(1f)) {
          items(EquipmentType.entries, key = { it.name }) { equip ->
            CompactFilterPillChip(
              label = equip.displayLabel(),
              selected = state.selectedEquipment == equip,
              onClick = { onEvent(ExerciseLibraryUiEvent.EquipmentFilterToggled(equip)) },
              modifier = Modifier.testTag("library_equipment_chip_${equip.name}"),
            )
          }
        }
      }

      HorizontalDivider(color = colors.border)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CompactFilterPillChip(
          label = hiddenLabel,
          selected = state.showHidden,
          onClick = { onEvent(ExerciseLibraryUiEvent.ShowHiddenToggled) },
          modifier = Modifier.testTag("library_show_hidden_chip"),
        )
        if (state.hasActiveDiscoveryFilters || state.showHidden) {
          CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            TextButton(
              onClick = { onEvent(ExerciseLibraryUiEvent.ClearFiltersClicked) },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
              modifier = Modifier
                .heightIn(min = 30.dp)
                .testTag("library_clear_filters_button"),
            ) {
              Text(text = "Clear Filters", style = typography.labelSm, color = colors.xpHi)
            }
          }
        }
      }
    }
  }
}
