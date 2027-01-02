package me.fru1t.gitgood.feature.today.picker

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.CompactFilterPillChip
import me.fru1t.gitgood.core.ui.components.FadingHorizontalChipRow
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.StatusPillBadge
import me.fru1t.gitgood.core.ui.components.WorkoutFilterMuscle
import me.fru1t.gitgood.core.ui.components.WorkoutSetRange
import me.fru1t.gitgood.core.ui.components.WorkoutSortBy
import me.fru1t.gitgood.core.ui.components.WorkoutSortDirection
import me.fru1t.gitgood.core.ui.components.WorkoutsFilterDrawer
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun PickerWorkoutsTab(
  content: TemplatePickerContent,
  onEvent: (TemplatePickerUiEvent) -> Unit,
  onPromptRotationChoice: (TemplateCardUi) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var filtersOpen by remember { mutableStateOf(false) }
  val activeFilterCount =
    (if (content.setRangeFilter != WorkoutSetRange.ANY) 1 else 0) +
      (if (content.sortBy != WorkoutSortBy.NAME_AZ || content.sortDirection != WorkoutSortDirection.ASC) 1 else 0)

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("picker_workouts_tab"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedTextField(
        value = content.searchQuery,
        onValueChange = { onEvent(TemplatePickerUiEvent.SearchQueryChanged(it)) },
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
          .weight(1f)
          .heightIn(min = 48.dp)
          .testTag("picker_workouts_search"),
      )

      Surface(
        onClick = { onEvent(TemplatePickerUiEvent.CreateTemplateClicked) },
        enabled = !content.isLaunching,
        shape = RoundedCornerShape(GitGoodRadii.md),
        color = colors.card,
        border = BorderStroke(1.dp, colors.commitSoftBorder),
        modifier = Modifier
          .size(48.dp)
          .testTag("picker_create_template_button"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          GitGoodIcon(
            icon = GitGoodIconType.ADD,
            contentDescription = "Create workout",
            tint = colors.commitHi,
            size = 20.dp,
          )
        }
      }
    }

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
            onClick = { onEvent(TemplatePickerUiEvent.FilterMuscleToggled(null)) },
            containerColor = colors.card,
            selectedContainerColor = colors.xp,
            borderColor = colors.border,
            selectedBorderColor = colors.xp,
            contentColor = colors.inkSecondary,
            selectedContentColor = colors.inkInverse,
            modifier = Modifier.testTag("picker_filter_muscle_ALL"),
          )
        }
        items(WorkoutFilterMuscle.entries, key = { it.name }) { filter ->
          CompactFilterPillChip(
            label = filter.displayName,
            selected = filter in content.selectedFilterMuscles,
            onClick = { onEvent(TemplatePickerUiEvent.FilterMuscleToggled(filter)) },
            containerColor = colors.card,
            selectedContainerColor = colors.xp,
            borderColor = colors.border,
            selectedBorderColor = colors.xp,
            contentColor = colors.inkSecondary,
            selectedContentColor = colors.inkInverse,
            modifier = Modifier.testTag("picker_filter_muscle_${filter.name}"),
          )
        }
      }

      Box {
        Surface(
          onClick = { filtersOpen = !filtersOpen },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = if (filtersOpen || activeFilterCount > 0) colors.xpSoftFill else colors.card,
          border = BorderStroke(
            1.dp,
            if (filtersOpen || activeFilterCount > 0) colors.xpSoftBorder else colors.borderStrong,
          ),
          modifier = Modifier
            .size(40.dp)
            .testTag("picker_filters_toggle"),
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
        onSortSelect = { onEvent(TemplatePickerUiEvent.SortBySelected(it)) },
        onSetRangeSelect = { onEvent(TemplatePickerUiEvent.SetRangeSelected(it)) },
        tagPrefix = "picker",
      )
    }

    if (content.filteredWorkouts.isEmpty()) {
      ObsidianCard(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("picker_workouts_empty"),
        containerColor = colors.card,
        borderColor = colors.border,
        cornerRadius = GitGoodRadii.md,
        contentPadding = PaddingValues(16.dp),
      ) {
        Text(
          text = if (content.selectedFilterMuscles.size > 1) {
            "No workouts match all selected muscles."
          } else {
            "No workouts match these filters."
          },
          style = typography.bodyMd,
          color = colors.inkSecondary,
        )
      }
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        content.filteredWorkouts.forEach { item ->
          UnifiedWorkoutLaunchCard(
            item = item,
            enabled = !content.isLaunching,
            tagPrefix = "picker_template_${item.templateId}",
            onEditClick = { onEvent(TemplatePickerUiEvent.EditTemplateClicked(item.templateId)) },
            rightPill = {
              val branchName = item.branchName
              if (branchName != null) {
                val isActive = item.branchId == content.activeBranchId
                StatusPillBadge(
                  label = branchName,
                  leadingPrefix = "↻",
                  containerColor = if (isActive) colors.commitSoftFill else colors.interactive,
                  borderColor = if (isActive) colors.commitSoftBorder else colors.borderStrong,
                  textColor = if (isActive) colors.commitHi else colors.inkSecondary,
                  maxWidth = 104.dp,
                  enableMarquee = true,
                )
              } else {
                StatusPillBadge(
                  label = "Solo",
                  containerColor = colors.canvas,
                  borderColor = colors.border,
                  textColor = colors.inkMuted,
                )
              }
            },
            onClick = {
              if (item.branchId != null) {
                onPromptRotationChoice(item)
              } else {
                onEvent(
                  TemplatePickerUiEvent.TemplateSelected(
                    templateId = item.templateId,
                    isBranchTemplate = false,
                    explicitBranchId = null,
                  ),
                )
              }
            },
          )
        }
      }
    }
  }
}
