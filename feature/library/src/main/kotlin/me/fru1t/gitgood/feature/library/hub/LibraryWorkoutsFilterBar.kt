package me.fru1t.gitgood.feature.library.hub

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.CompactFilterPillChip
import me.fru1t.gitgood.core.ui.components.FadingHorizontalChipRow
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.WorkoutFilterMuscle
import me.fru1t.gitgood.core.ui.components.WorkoutSetRange
import me.fru1t.gitgood.core.ui.components.WorkoutSortBy
import me.fru1t.gitgood.core.ui.components.WorkoutSortDirection
import me.fru1t.gitgood.core.ui.components.WorkoutsFilterDrawer
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun LibraryWorkoutsFilterBar(
  content: LibraryHubContent,
  filtersOpen: Boolean,
  onToggleFilters: () -> Unit,
  onEvent: (LibraryHubUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val activeFilterCount =
    (if (content.setRangeFilter != WorkoutSetRange.ANY) 1 else 0) +
      (if (content.sortBy != WorkoutSortBy.NAME_AZ || content.sortDirection != WorkoutSortDirection.ASC) 1 else 0)

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedTextField(
      value = content.searchQuery,
      onValueChange = { onEvent(LibraryHubUiEvent.SearchQueryChanged(it)) },
      placeholder = {
        Text(
          text = "Search workouts or rotations…",
          style = typography.bodyMd,
          color = colors.inkMuted,
        )
      },
      leadingIcon = {
        GitGoodIcon(
          icon = GitGoodIconType.SEARCH,
          contentDescription = null,
          tint = colors.inkMuted,
          size = 18.dp,
        )
      },
      singleLine = true,
      textStyle = typography.bodyMd.copy(color = colors.inkPrimary),
      shape = RoundedCornerShape(GitGoodRadii.md),
      colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colors.card,
        unfocusedContainerColor = colors.card,
        focusedBorderColor = colors.xp,
        unfocusedBorderColor = colors.border,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .testTag("library_workouts_search"),
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FadingHorizontalChipRow(
        modifier = Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        item(key = "muscle_all") {
          CompactFilterPillChip(
            label = "All",
            selected = content.selectedFilterMuscles.isEmpty(),
            onClick = { onEvent(LibraryHubUiEvent.FilterMuscleToggled(null)) },
            modifier = Modifier.testTag("library_workouts_filter_muscle_ALL"),
          )
        }
        items(WorkoutFilterMuscle.entries, key = { it.name }) { filter ->
          CompactFilterPillChip(
            label = filter.displayName,
            selected = filter in content.selectedFilterMuscles,
            onClick = { onEvent(LibraryHubUiEvent.FilterMuscleToggled(filter)) },
            modifier = Modifier.testTag("library_workouts_filter_muscle_${filter.name}"),
          )
        }
      }

      Box {
        Surface(
          onClick = onToggleFilters,
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = if (filtersOpen || activeFilterCount > 0) colors.xpSoftFill else colors.card,
          border = BorderStroke(
            1.dp,
            if (filtersOpen || activeFilterCount > 0) colors.xpSoftBorder else colors.borderStrong,
          ),
          modifier = Modifier
            .size(40.dp)
            .testTag("library_workouts_filters_toggle"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            GitGoodIcon(
              icon = GitGoodIconType.FILTER,
              contentDescription = "Toggle sort and filters",
              tint = if (filtersOpen || activeFilterCount > 0) colors.xpHi else colors.inkSecondary,
              size = 16.dp,
            )
          }
        }
        if (activeFilterCount > 0) {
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
              text = "$activeFilterCount",
              style = typography.monoMicro,
              color = colors.inkInverse,
            )
          }
        }
      }
    }

    AnimatedVisibility(visible = filtersOpen) {
      WorkoutsFilterDrawer(
        sortBy = content.sortBy,
        sortDirection = content.sortDirection,
        setRangeFilter = content.setRangeFilter,
        onSortSelect = { onEvent(LibraryHubUiEvent.SortBySelected(it)) },
        onSetRangeSelect = { onEvent(LibraryHubUiEvent.SetRangeSelected(it)) },
        tagPrefix = "library_workouts",
      )
    }
  }
}
