package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private val HoloTabPopEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Collapsible Obsidian Forge filter/sort drawer shared between Template Picker and Library Workouts.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkoutsFilterDrawer(
  sortBy: WorkoutSortBy,
  sortDirection: WorkoutSortDirection,
  setRangeFilter: WorkoutSetRange,
  onSortSelect: (WorkoutSortBy) -> Unit,
  onSetRangeSelect: (WorkoutSetRange) -> Unit,
  tagPrefix: String = "picker",
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("${tagPrefix}_filters_drawer"),
    containerColor = colors.card,
    borderColor = colors.borderStrong,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "SORT BY",
          style = typography.monoMicro,
          color = colors.inkMuted,
          modifier = Modifier.width(64.dp),
        )
        FlowRow(
          modifier = Modifier.weight(1f),
          horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(
            WorkoutSortBy.NAME_AZ to "A-Z",
            WorkoutSortBy.SETS_DESC to "Sets",
            WorkoutSortBy.DURATION_ASC to "Time",
          ).forEach { (option, baseLabel) ->
            val isSelected = sortBy == option
            val dir = if (isSelected) sortDirection else option.defaultDirection()
            val arrow = if (dir == WorkoutSortDirection.ASC) "↑" else "↓"
            CompactFilterPillChip(
              label = "$arrow $baseLabel",
              selected = isSelected,
              onClick = { onSortSelect(option) },
              containerColor = colors.card,
              selectedContainerColor = colors.xp,
              borderColor = colors.border,
              selectedBorderColor = colors.xp,
              contentColor = colors.inkSecondary,
              selectedContentColor = colors.inkInverse,
              modifier = Modifier.testTag("${tagPrefix}_sort_${option.name}"),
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
        Text(
          text = "SETS",
          style = typography.monoMicro,
          color = colors.inkMuted,
          modifier = Modifier.width(64.dp),
        )
        FlowRow(
          modifier = Modifier.weight(1f),
          horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(
            WorkoutSetRange.ANY to "Any",
            WorkoutSetRange.QUICK_LE_12 to "≤12",
            WorkoutSetRange.STANDARD_13_18 to "13–18",
            WorkoutSetRange.HEAVY_19_PLUS to "19+",
          ).forEach { (option, label) ->
            CompactFilterPillChip(
              label = label,
              selected = setRangeFilter == option,
              onClick = { onSetRangeSelect(option) },
              containerColor = colors.card,
              selectedContainerColor = colors.xp,
              borderColor = colors.border,
              selectedBorderColor = colors.xp,
              contentColor = colors.inkSecondary,
              selectedContentColor = colors.inkInverse,
              modifier = Modifier.testTag("${tagPrefix}_sets_${option.name}"),
            )
          }
        }
      }
    }
  }
}

/**
 * Bottom scrim prompt allowing users to launch a rotation-attached workout for cycle credit or as a
 * standalone 1-off workout.
 */
@Composable
fun RotationLaunchChoiceSheet(
  workoutName: String,
  rotationName: String?,
  onLaunchInRotation: () -> Unit,
  onLaunchStandalone: () -> Unit,
  onDismiss: () -> Unit,
  tagPrefix: String = "picker",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ModalScrimScaffold(
    title = workoutName,
    dismissBehavior = ScrimDismissBehavior.CLOSE,
    onDismiss = onDismiss,
    modifier = Modifier.testTag("${tagPrefix}_rotation_choice_sheet"),
  ) {
    Text(
      text = "This workout belongs to rotation \"${rotationName ?: "Rotation"}\". Launch it for cycle credit or as a standalone 1-off?",
      style = typography.bodyMd,
      color = colors.inkSecondary,
    )
    ObsidianActionButton(
      label = "Launch in Rotation",
      onClick = onLaunchInRotation,
      size = ObsidianButtonSize.FULL,
      colors = ObsidianActionButtonDefaults.primary(
        containerColor = colors.commit,
        contentColor = colors.inkInverse,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("${tagPrefix}_choice_rotation"),
    )
    ObsidianActionButton(
      label = "Launch as 1-Off Workout",
      onClick = onLaunchStandalone,
      size = ObsidianButtonSize.FULL,
      colors = ObsidianActionButtonDefaults.secondary(
        containerColor = colors.elevated,
        contentColor = colors.inkPrimary,
        borderColor = colors.borderStrong,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("${tagPrefix}_choice_standalone"),
    )
  }
}

/** Standard 350ms pop-in / 120ms fade-out transition for [HoloDeckTabBar]-driven tab swaps. */
fun holoTabPopInTransition(density: Density): ContentTransform {
  val enterOffsetPx = with(density) { 10.dp.roundToPx() }
  val enter = fadeIn(animationSpec = tween(durationMillis = 350, easing = HoloTabPopEase)) +
    scaleIn(
      initialScale = 0.95f,
      animationSpec = tween(durationMillis = 350, easing = HoloTabPopEase),
    ) +
    slideInVertically(
      initialOffsetY = { enterOffsetPx },
      animationSpec = tween(durationMillis = 350, easing = HoloTabPopEase),
    )
  val exit = fadeOut(animationSpec = tween(durationMillis = 120))
  return enter togetherWith exit
}
