package me.fru1t.gitgood.feature.library.list

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.ui.components.CompactFilterPillChip
import me.fru1t.gitgood.core.ui.components.FadingHorizontalChipRow
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun LibraryExercisesPinnedHeader(
  state: ExerciseLibraryUiState,
  isFiltersExpanded: Boolean,
  onToggleFilters: () -> Unit,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var isSearchFocused by remember { mutableStateOf(false) }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.md),
        color = colors.card,
        border = BorderStroke(1.dp, if (isSearchFocused) colors.xp else colors.border),
        modifier = Modifier
          .weight(1f)
          .height(48.dp)
          .testTag("library_search_container"),
      ) {
        Row(
          modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          GitGoodIcon(GitGoodIconType.SEARCH, contentDescription = null, tint = colors.inkMuted, size = 18.dp)
          Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (state.searchQuery.isEmpty()) {
              Text(
                text = "Search exercises or synonyms…",
                style = typography.bodyMd,
                color = colors.inkMuted,
                maxLines = 1,
              )
            }
            BasicTextField(
              value = state.searchQuery,
              onValueChange = { onEvent(ExerciseLibraryUiEvent.SearchQueryChanged(it)) },
              singleLine = true,
              textStyle = typography.bodyMd.copy(color = colors.inkPrimary),
              cursorBrush = SolidColor(colors.xp),
              modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { isSearchFocused = it.isFocused }
                .testTag("library_search_input"),
            )
          }
        }
      }

      Surface(
        onClick = { onEvent(ExerciseLibraryUiEvent.CreateExerciseClicked) },
        shape = RoundedCornerShape(GitGoodRadii.md),
        color = colors.card,
        border = BorderStroke(1.dp, colors.commitSoftBorder),
        modifier = Modifier
          .size(48.dp)
          .testTag("library_create_exercise_button"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          GitGoodIcon(GitGoodIconType.ADD, contentDescription = "Create exercise", tint = colors.commitHi, size = 20.dp)
        }
      }
    }

    FadingHorizontalChipRow(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("library_exercises_utility_strip"),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      item(key = "stations") {
        CompactFilterPillChip(
          label = "Stations (${state.stationPresetsCount})",
          selected = false,
          onClick = { onEvent(ExerciseLibraryUiEvent.ManageStationPresetsClicked) },
          containerColor = colors.card,
          borderColor = colors.borderStrong,
          contentColor = colors.inkPrimary,
          modifier = Modifier.testTag("library_manage_stations_button"),
        )
      }
      item(key = "profiles") {
        CompactFilterPillChip(
          label = "Profiles (${MeasurementProfile.STANDARD_PROFILES.size})",
          selected = state.isProfilesSheetOpen,
          onClick = { onEvent(ExerciseLibraryUiEvent.OpenProfilesSheet) },
          containerColor = colors.card,
          borderColor = colors.borderStrong,
          contentColor = colors.inkPrimary,
          modifier = Modifier.testTag("library_manage_profiles_button"),
        )
      }
      item(key = "bulk") {
        CompactFilterPillChip(
          label = if (state.isBulkMode) "Done Bulk" else "Bulk Select",
          selected = state.isBulkMode,
          onClick = { onEvent(ExerciseLibraryUiEvent.ToggleBulkMode) },
          containerColor = colors.card,
          borderColor = colors.borderStrong,
          contentColor = colors.inkPrimary,
          modifier = Modifier.testTag("library_bulk_mode_toggle"),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FadingHorizontalChipRow(
        modifier = Modifier
          .weight(1f)
          .testTag("library_muscle_chips"),
      ) {
        items(MajorMuscleGroup.entries, key = { it.name }) { muscle ->
          val selected = state.selectedMuscle == muscle
          CompactFilterPillChip(
            label = muscle.displayName,
            selected = selected,
            onClick = { onEvent(ExerciseLibraryUiEvent.MuscleFilterToggled(muscle)) },
            leadingIcon = {
              MuscleIcon(
                muscle = muscle,
                tint = if (selected) colors.xpHi else colors.xp,
                size = 14.dp,
              )
            },
            modifier = Modifier.testTag("library_muscle_chip_${muscle.name}"),
          )
        }
      }

      LibraryFiltersToggleButton(
        isExpanded = isFiltersExpanded,
        activeCount = state.activeSecondaryFilterCount,
        onClick = onToggleFilters,
      )
    }

    AnimatedVisibility(visible = isFiltersExpanded) {
      LibraryExercisesFilterDrawer(state = state, onEvent = onEvent)
    }
  }
}

@Composable
private fun LibraryFiltersToggleButton(
  isExpanded: Boolean,
  activeCount: Int,
  onClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val highlighted = isExpanded || activeCount > 0

  Box {
    Surface(
      onClick = onClick,
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = if (highlighted) colors.xpSoftFill else colors.card,
      border = BorderStroke(1.dp, if (highlighted) colors.xpSoftBorder else colors.borderStrong),
      modifier = Modifier
        .size(40.dp)
        .testTag("library_filters_toggle"),
    ) {
      Box(contentAlignment = Alignment.Center) {
        GitGoodIcon(
          icon = GitGoodIconType.FILTER,
          contentDescription = "Toggle movement, equipment, and hidden filters",
          tint = if (highlighted) colors.xpHi else colors.inkSecondary,
          size = 16.dp,
        )
      }
    }
    if (activeCount > 0) {
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .offset(x = 3.dp, y = (-3).dp)
          .size(16.dp)
          .clip(CircleShape)
          .background(colors.xp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "$activeCount",
          style = typography.monoMicro,
          color = colors.inkInverse,
          modifier = Modifier.testTag("library_filters_badge"),
        )
      }
    }
  }
}
