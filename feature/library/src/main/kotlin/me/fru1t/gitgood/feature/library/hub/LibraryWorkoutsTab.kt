package me.fru1t.gitgood.feature.library.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianActionButton
import me.fru1t.gitgood.core.ui.components.ObsidianActionButtonDefaults
import me.fru1t.gitgood.core.ui.components.ObsidianButtonSize
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.ObsidianWorkoutSummaryCard
import me.fru1t.gitgood.core.ui.components.StatusPillBadge
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Workouts tab inside the unified Library hub (`View 13`), with edit-first cards and `⋮` launch. */
@Composable
internal fun LibraryWorkoutsTab(
  content: LibraryHubContent,
  isSubmitting: Boolean,
  onEvent: (LibraryHubUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var filtersOpen by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("library_workouts_tab"),
    contentPadding = PaddingValues(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item(key = "workouts_actions") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ObsidianActionButton(
          label = "New Workout",
          onClick = { onEvent(LibraryHubUiEvent.CreateWorkoutClicked) },
          size = ObsidianButtonSize.CARD,
          colors = ObsidianActionButtonDefaults.primary(
            containerColor = colors.commit,
            contentColor = colors.inkInverse,
          ),
          leadingIcon = GitGoodIconType.ADD,
          modifier = Modifier
            .weight(1f)
            .testTag("library_create_workout_button"),
        )
        ObsidianActionButton(
          label = "AI Planner",
          onClick = { onEvent(LibraryHubUiEvent.AiWorkoutPlannerClicked) },
          size = ObsidianButtonSize.CARD,
          colors = ObsidianActionButtonDefaults.softAccent(),
          leadingIcon = GitGoodIconType.SPARKLE,
          modifier = Modifier
            .weight(1f)
            .testTag("library_workout_planner_button"),
        )
      }
    }

    item(key = "workouts_search_and_filters") {
      LibraryWorkoutsFilterBar(
        content = content,
        filtersOpen = filtersOpen,
        onToggleFilters = { filtersOpen = !filtersOpen },
        onEvent = onEvent,
      )
    }

    if (content.filteredWorkouts.isEmpty()) {
      item(key = "workouts_empty") {
        ObsidianCard(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("library_workouts_empty"),
          containerColor = colors.card,
          borderColor = colors.border,
          cornerRadius = GitGoodRadii.md,
          contentPadding = PaddingValues(16.dp),
        ) {
          Text(
            text = when {
              content.totalWorkoutsCount == 0 ->
                "No workouts yet. Create a new workout or build one with AI Planner."
              content.selectedFilterMuscles.size > 1 ->
                "No workouts match all selected muscles."
              else -> "No workouts match these filters."
            },
            style = typography.bodyMd,
            color = colors.inkSecondary,
          )
        }
      }
    } else {
      items(content.filteredWorkouts, key = { "workout_${it.templateId}" }) { card ->
        val tagPrefix = "library_workout_card_${card.templateId}"
        ObsidianWorkoutSummaryCard(
          item = card,
          enabled = true,
          tagPrefix = tagPrefix,
          onClick = { onEvent(LibraryHubUiEvent.EditWorkoutClicked(card.templateId)) },
          trailingContent = {
            val branchName = card.branchName
            if (branchName != null) {
              StatusPillBadge(
                label = branchName,
                leadingPrefix = "↻",
                containerColor = if (card.isActiveBranch) colors.commitSoftFill else colors.interactive,
                borderColor = if (card.isActiveBranch) colors.commitSoftBorder else colors.borderStrong,
                textColor = if (card.isActiveBranch) colors.commitHi else colors.inkSecondary,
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
            RowOverflowFallbackMenu(
              actions = listOf(
                OverflowMenuAction(
                  id = "start",
                  label = "Start Workout",
                  enabled = !isSubmitting && !content.hasActiveDraft,
                ),
                OverflowMenuAction(id = "edit", label = "Edit"),
                OverflowMenuAction(id = "duplicate", label = "Duplicate", enabled = !isSubmitting),
                OverflowMenuAction(
                  id = "delete",
                  label = "Delete",
                  enabled = !isSubmitting,
                  isDestructive = true,
                ),
              ),
              onActionClick = { action ->
                when (action.id) {
                  "start" -> onEvent(LibraryHubUiEvent.RequestStartFromWorkoutsTab(card))
                  "edit" -> onEvent(LibraryHubUiEvent.EditWorkoutClicked(card.templateId))
                  "duplicate" -> onEvent(LibraryHubUiEvent.DuplicateWorkoutClicked(card.templateId))
                  "delete" -> onEvent(LibraryHubUiEvent.RequestDeleteWorkout(card.templateId, card.name))
                }
              },
              tagPrefix = "library_workout_${card.templateId}",
              compact = true,
              compactHorizontalPadding = 6.dp,
            )
          },
        )
      }
    }
  }
}
