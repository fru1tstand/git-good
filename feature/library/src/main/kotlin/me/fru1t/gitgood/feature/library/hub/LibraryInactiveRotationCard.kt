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
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.OverflowMenuTone
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.MuscleSetChips
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.ObsidianWorkoutSummaryCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun InactiveLibraryRotationCard(
  rotation: InactiveRotationUi,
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
    label = "library_inactive_rotation_chevron_${rotation.branchId}",
  )

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("library_inactive_rotation_${rotation.branchId}"),
    containerColor = colors.card,
    borderColor = if (expanded) colors.xpSoftBorder else colors.border,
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
          .testTag("library_inactive_rotation_header_${rotation.branchId}"),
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
              Text(
                text = rotation.branchName,
                style = typography.titleMd,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              val workoutWord = if (rotation.workouts.size == 1) "workout" else "workouts"
              val cycleWord = if (rotation.completedCyclesCount == 1) "completed cycle" else "completed cycles"
              Text(
                text = "${rotation.workouts.size} $workoutWord · ${rotation.completedCyclesCount} $cycleWord",
                style = typography.monoLabelSm,
                color = colors.inkSecondary,
              )
            }
            RotationOverflowMenu(
              branchId = rotation.branchId,
              branchName = rotation.branchName,
              isSubmitting = isSubmitting,
              tagPrefix = "library_rotation_${rotation.branchId}",
              onEvent = onEvent,
            )
            Box(
              modifier = Modifier.size(32.dp),
              contentAlignment = Alignment.Center,
            ) {
              GitGoodIcon(
                icon = GitGoodIconType.CHEVRON_DOWN,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = if (expanded) colors.xp else colors.inkSecondary,
                size = 18.dp,
                modifier = Modifier.graphicsLayer { rotationZ = chevronRotation },
              )
            }
          }
          if (rotation.aggregatedMuscleCounts.isNotEmpty()) {
            MuscleSetChips(
              counts = rotation.aggregatedMuscleCounts,
              tagPrefix = "library_inactive_rot_muscle_${rotation.branchId}",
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
          rotation.workouts.forEach { card ->
            val tagPrefix = "library_inactive_tpl_${rotation.branchId}_${card.templateId}"
            ObsidianWorkoutSummaryCard(
              item = card,
              enabled = true,
              tagPrefix = tagPrefix,
              onClick = { onEvent(LibraryHubUiEvent.EditWorkoutClicked(card.templateId)) },
              trailingContent = {
                RowOverflowFallbackMenu(
                  actions = listOf(
                    OverflowMenuAction(
                      id = "start",
                      label = "Start Workout",
                      enabled = !isSubmitting && !hasActiveDraft,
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
                      "start" -> onEvent(LibraryHubUiEvent.StartWorkoutDirect(card.templateId, rotation.branchId))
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
        }
      }
    }
  }
}

@Composable
internal fun RotationOverflowMenu(
  branchId: String,
  branchName: String,
  isSubmitting: Boolean,
  tagPrefix: String,
  onEvent: (LibraryHubUiEvent) -> Unit,
) {
  RowOverflowFallbackMenu(
    actions = listOf(
      OverflowMenuAction(
        id = "activate",
        label = "Activate",
        enabled = !isSubmitting,
        tone = OverflowMenuTone.POSITIVE,
      ),
      OverflowMenuAction(id = "edit", label = "Edit Rotation"),
      OverflowMenuAction(id = "duplicate", label = "Duplicate", enabled = !isSubmitting),
      OverflowMenuAction(
        id = "delete",
        label = "Delete",
        enabled = !isSubmitting,
        tone = OverflowMenuTone.DESTRUCTIVE,
      ),
    ),
    onActionClick = { action ->
      when (action.id) {
        "activate" -> onEvent(LibraryHubUiEvent.ActivateRotationClicked(branchId))
        "edit" -> onEvent(LibraryHubUiEvent.EditRotationClicked(branchId))
        "duplicate" -> onEvent(LibraryHubUiEvent.DuplicateRotationClicked(branchId))
        "delete" -> onEvent(LibraryHubUiEvent.RequestDeleteRotation(branchId, branchName))
      }
    },
    tagPrefix = tagPrefix,
    compact = true,
    compactHorizontalPadding = 6.dp,
  )
}
