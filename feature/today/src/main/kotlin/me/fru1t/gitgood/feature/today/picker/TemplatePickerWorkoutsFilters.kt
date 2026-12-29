package me.fru1t.gitgood.feature.today.picker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun FilterPillChip(
  label: String,
  selected: Boolean,
  tag: String,
  onClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Surface(
      onClick = onClick,
      shape = RoundedCornerShape(GitGoodRadii.full),
      color = if (selected) colors.xp else colors.card,
      border = BorderStroke(1.dp, if (selected) colors.xp else colors.border),
      modifier = Modifier
        .heightIn(min = 30.dp)
        .testTag(tag),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = label,
          style = GitGoodTheme.typography.monoLabelSm,
          color = if (selected) colors.inkInverse else colors.inkSecondary,
          maxLines = 1,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WorkoutsFilterDrawer(
  sortBy: WorkoutSortBy,
  sortDirection: WorkoutSortDirection,
  setRangeFilter: WorkoutSetRange,
  onSortSelect: (WorkoutSortBy) -> Unit,
  onSetRangeSelect: (WorkoutSetRange) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("picker_filters_drawer"),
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
            FilterPillChip(
              label = "$arrow $baseLabel",
              selected = isSelected,
              tag = "picker_sort_${option.name}",
              onClick = { onSortSelect(option) },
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
            FilterPillChip(
              label = label,
              selected = setRangeFilter == option,
              tag = "picker_sets_${option.name}",
              onClick = { onSetRangeSelect(option) },
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun RotationChoiceOverlay(
  template: TemplateCardUi,
  onLaunchAsRotation: () -> Unit,
  onLaunchStandalone: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ModalScrimScaffold(
    title = template.name,
    dismissBehavior = ScrimDismissBehavior.CLOSE,
    onDismiss = onDismiss,
    modifier = Modifier.testTag("picker_rotation_choice_sheet"),
  ) {
    Text(
      text = "This workout belongs to rotation \"${template.branchName ?: "Rotation"}\". Launch it for cycle credit or as a standalone 1-off?",
      style = typography.bodyMd,
      color = colors.inkSecondary,
    )
    Button(
      onClick = onLaunchAsRotation,
      colors = ButtonDefaults.buttonColors(
        containerColor = colors.commit,
        contentColor = colors.inkInverse,
      ),
      shape = RoundedCornerShape(GitGoodRadii.md),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .testTag("picker_choice_rotation"),
    ) {
      Text(text = "Launch in Rotation", style = typography.titleMd)
    }
    OutlinedButton(
      onClick = onLaunchStandalone,
      border = BorderStroke(1.dp, colors.borderStrong),
      shape = RoundedCornerShape(GitGoodRadii.md),
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .testTag("picker_choice_standalone"),
    ) {
      Text(text = "Launch as 1-Off Workout", style = typography.bodyMd, color = colors.inkPrimary)
    }
  }
}
