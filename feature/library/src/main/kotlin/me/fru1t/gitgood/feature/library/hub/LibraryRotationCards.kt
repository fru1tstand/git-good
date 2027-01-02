package me.fru1t.gitgood.feature.library.hub

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.OverflowMenuTone
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.MuscleSetChips
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.ObsidianWorkoutSummaryCard
import me.fru1t.gitgood.core.ui.components.PulsingActiveRotationLabel
import me.fru1t.gitgood.core.ui.components.StatusPillBadge
import me.fru1t.gitgood.core.ui.components.WorkoutSummaryCardData
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun ActiveLibraryRotationCard(
  active: ActiveRotationUi,
  expanded: Boolean,
  hasActiveDraft: Boolean,
  isSubmitting: Boolean,
  onToggleExpand: () -> Unit,
  onEvent: (LibraryHubUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val chevronRotation by animateFloatAsState(
    targetValue = if (expanded) 180f else 0f,
    animationSpec = tween(durationMillis = 220),
    label = "library_active_rotation_chevron_${active.branchId}",
  )

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("library_active_rotation_card"),
    containerColor = colors.card,
    borderColor = colors.commitSoftBorder,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(0.dp),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Surface(
        onClick = onToggleExpand,
        color = colors.card,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("library_active_rotation_header"),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
              PulsingActiveRotationLabel(dotTestTag = "library_active_rotation_dot")
              Text(
                text = active.branchName,
                style = typography.titleMd,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("library_active_rotation_name"),
              )
              Text(
                text = "${active.cycleStartedLabel} · ${active.sequenceStatusLabel}",
                style = typography.monoLabelSm,
                color = colors.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            StatusPillBadge(
              label = "${active.completedOrSkippedCount}/${active.totalTemplatesCount} done",
              containerColor = colors.commitSoftFill,
              borderColor = colors.commitSoftBorder,
              textColor = colors.commitHi,
              modifier = Modifier.testTag("library_active_rotation_progress"),
            )
            ActiveRotationOverflowMenu(
              active = active,
              isSubmitting = isSubmitting,
              onEvent = onEvent,
            )
            Box(
              modifier = Modifier.size(32.dp),
              contentAlignment = Alignment.Center,
            ) {
              GitGoodIcon(
                icon = GitGoodIconType.CHEVRON_DOWN,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = if (expanded) colors.commitHi else colors.inkSecondary,
                size = 18.dp,
                modifier = Modifier.graphicsLayer { rotationZ = chevronRotation },
              )
            }
          }
          if (active.aggregatedMuscleCounts.isNotEmpty()) {
            MuscleSetChips(
              counts = active.aggregatedMuscleCounts,
              tagPrefix = "library_active_rot_muscle",
            )
          }
        }
      }

      AnimatedVisibility(visible = expanded) {
        Column(
          modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          HorizontalDivider(color = colors.border)
          active.workouts.forEach { card ->
            ActiveRotationWorkoutRow(
              cycleId = active.cycleId,
              branchId = active.branchId,
              card = card,
              hasActiveDraft = hasActiveDraft,
              isSubmitting = isSubmitting,
              onEvent = onEvent,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ActiveRotationOverflowMenu(
  active: ActiveRotationUi,
  isSubmitting: Boolean,
  onEvent: (LibraryHubUiEvent) -> Unit,
) {
  RowOverflowFallbackMenu(
    actions = listOf(
      OverflowMenuAction(
        id = "skip",
        label = "Skip Next Workout",
        enabled = !isSubmitting && active.nextExpectedTemplateId != null,
        tone = OverflowMenuTone.DEFAULT,
      ),
      OverflowMenuAction(
        id = "edit",
        label = "Edit Rotation",
        tone = OverflowMenuTone.DEFAULT,
      ),
      OverflowMenuAction(
        id = "duplicate",
        label = "Duplicate",
        enabled = !isSubmitting,
        tone = OverflowMenuTone.DEFAULT,
      ),
      OverflowMenuAction(
        id = "reset",
        label = "Reset Cycle",
        enabled = !isSubmitting,
        tone = OverflowMenuTone.DESTRUCTIVE,
      ),
      OverflowMenuAction(
        id = "deactivate",
        label = "Deactivate",
        enabled = !isSubmitting,
        tone = OverflowMenuTone.DESTRUCTIVE,
      ),
      OverflowMenuAction(
        id = "delete",
        label = "Delete",
        enabled = !isSubmitting,
        tone = OverflowMenuTone.DESTRUCTIVE,
      ),
    ),
    onActionClick = { action ->
      when (action.id) {
        "skip" -> onEvent(LibraryHubUiEvent.SkipCurrentWorkoutClicked)
        "edit" -> onEvent(LibraryHubUiEvent.EditRotationClicked(active.branchId))
        "duplicate" -> onEvent(LibraryHubUiEvent.DuplicateRotationClicked(active.branchId))
        "reset" -> onEvent(LibraryHubUiEvent.RequestResetCycle(active.cycleId, active.branchName))
        "deactivate" -> onEvent(LibraryHubUiEvent.DeactivateActiveRotationClicked)
        "delete" -> onEvent(LibraryHubUiEvent.RequestDeleteRotation(active.branchId, active.branchName))
      }
    },
    tagPrefix = "library_active_rotation",
    compact = true,
    compactHorizontalPadding = 6.dp,
  )
}

@Composable
private fun ActiveRotationWorkoutRow(
  cycleId: String,
  branchId: String,
  card: WorkoutSummaryCardData,
  hasActiveDraft: Boolean,
  isSubmitting: Boolean,
  onEvent: (LibraryHubUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val tagPrefix = "library_active_tpl_${card.templateId}"
  val actions = listOf(
    OverflowMenuAction(id = "start", label = "Start Workout", enabled = !isSubmitting && !hasActiveDraft),
    OverflowMenuAction(
      id = "skip",
      label = "Mark Skipped",
      enabled = !isSubmitting && card.cycleStatus == CycleTemplateStatus.PENDING,
    ),
    OverflowMenuAction(id = "edit", label = "Edit"),
    OverflowMenuAction(id = "duplicate", label = "Duplicate", enabled = !isSubmitting),
    OverflowMenuAction(id = "delete", label = "Delete", enabled = !isSubmitting, isDestructive = true),
  )

  ObsidianWorkoutSummaryCard(
    item = card,
    enabled = true,
    tagPrefix = tagPrefix,
    onClick = { onEvent(LibraryHubUiEvent.EditWorkoutClicked(card.templateId)) },
    trailingContent = {
      when {
        card.isTodayExpected ->
          StatusPillBadge("TODAY", colors.commit, colors.commitHi, colors.inkInverse)
        card.cycleStatus == CycleTemplateStatus.COMPLETE ->
          StatusPillBadge("Done ✓", colors.interactive, colors.borderStrong, colors.inkSecondary)
        card.cycleStatus == CycleTemplateStatus.SKIPPED ->
          StatusPillBadge("Skipped", colors.legendarySoftFill, colors.legendarySoftBorder, colors.legendaryHi)
      }
      RowOverflowFallbackMenu(
        actions = actions,
        onActionClick = { action ->
          when (action.id) {
            "start" -> onEvent(LibraryHubUiEvent.StartWorkoutDirect(card.templateId, branchId))
            "skip" -> onEvent(LibraryHubUiEvent.SkipTemplateClicked(cycleId, card.templateId))
            "edit" -> onEvent(LibraryHubUiEvent.EditWorkoutClicked(card.templateId))
            "duplicate" -> onEvent(LibraryHubUiEvent.DuplicateWorkoutClicked(card.templateId))
            "delete" -> onEvent(LibraryHubUiEvent.RequestDeleteWorkout(card.templateId, card.name))
          }
        },
        tagPrefix = tagPrefix,
        compact = true,
        compactHorizontalPadding = 6.dp,
      )
    },
  )
}
