package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.PlannedSetCardShell
import me.fru1t.gitgood.core.ui.components.SwipeRevealDeleteBox
import me.fru1t.gitgood.core.ui.components.WorkoutSectionHeaderRow
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun TemplateBuilderSectionBlock(
  item: TemplateBuilderItemUi,
  supersetSlotIndex: Int,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
  canClickHeader: () -> Boolean = { true },
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val supersetAccent = colors.supersetColor(supersetSlotIndex)
  val displayTitle = item.customSectionTitle.takeIf { it.isNotBlank() } ?: item.title
  val subtitleText = buildString {
    append(item.subtitle)
    if (item.isGroupedInSuperset) append(" · Superset")
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("template_builder_item_${item.localId}"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    WorkoutSectionHeaderRow(
      title = displayTitle,
      subtitle = subtitleText,
      restSeconds = null,
      isSupersetGroup = item.isGroupedInSuperset,
      supersetAccent = supersetAccent,
      titleModifier = Modifier.testTag("template_builder_item_title_${item.localId}"),
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 4.dp)
        .clip(RoundedCornerShape(GitGoodRadii.md))
        .clickable {
          if (canClickHeader()) onEvent(TemplateBuilderUiEvent.OpenItemConfigSheet(item.localId))
        }
        .padding(horizontal = 6.dp, vertical = 6.dp)
        .testTag("template_builder_section_header_${item.localId}"),
      trailingContent = {
        Surface(
          onClick = { onEvent(TemplateBuilderUiEvent.OpenItemConfigSheet(item.localId)) },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.card,
          border = BorderStroke(1.dp, colors.border),
          modifier = Modifier.testTag("template_builder_rest_pill_${item.localId}"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            GitGoodIcon(
              icon = GitGoodIconType.REST,
              contentDescription = null,
              tint = colors.inkSecondary,
              size = 13.dp,
            )
            Text(
              text = "${item.effectiveRestSeconds}s",
              style = typography.monoLabelSm,
              color = colors.inkSecondary,
            )
          }
        }
      },
    )

    if (item.isHiddenExercise) {
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.xs),
        color = colors.interactive,
        border = BorderStroke(1.dp, colors.borderStrong),
        modifier = Modifier.testTag("template_builder_hidden_badge_${item.localId}"),
      ) {
        Text(
          text = "Hidden in Quick Search",
          style = typography.monoMicro,
          color = colors.inkSecondary,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
      }
    }

    val rangeError = item.reactiveRangeError
    if (rangeError != null) {
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = colors.destructiveSoftFill,
        border = BorderStroke(1.dp, colors.destructiveSoftBorder),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("template_builder_range_error_${item.localId}"),
      ) {
        Text(
          text = rangeError,
          style = typography.labelSm,
          color = colors.destructive,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
      }
    }

    Surface(
      onClick = { onEvent(TemplateBuilderUiEvent.ItemWarmupCountChanged(item.localId, 1)) },
      shape = RoundedCornerShape(GitGoodRadii.md),
      color = colors.card,
      border = BorderStroke(1.dp, colors.softBorder(colors.warmup, 0.35f)),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("template_builder_add_warmup_${item.localId}"),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "+ Warmup Set",
          style = typography.labelSm,
          color = colors.warmup,
        )
      }
    }

    item.plannedSetRows.forEach { row ->
      TemplateBuilderSetRow(
        item = item,
        row = row,
        supersetAccent = supersetAccent,
        onEvent = onEvent,
      )
    }

    Surface(
      onClick = { onEvent(TemplateBuilderUiEvent.ItemAddSetClicked(item.localId)) },
      shape = RoundedCornerShape(GitGoodRadii.md),
      color = colors.card,
      border = BorderStroke(1.dp, colors.border),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("template_builder_add_set_${item.localId}"),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "+ Add Set",
          style = typography.labelSm,
          color = colors.inkSecondary,
        )
      }
    }
  }
}

@Composable
private fun TemplateBuilderSetRow(
  item: TemplateBuilderItemUi,
  row: PlannedSetRowPreviewUi,
  supersetAccent: Color,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val rowShape = RoundedCornerShape(GitGoodRadii.md)
  var isDeleteRevealed by remember(item.localId, row.rowIndex) { mutableStateOf(false) }

  SwipeRevealDeleteBox(
    itemKey = "${item.localId}_${row.rowIndex}",
    enabled = true,
    isRevealed = isDeleteRevealed,
    onRevealChanged = { isDeleteRevealed = it },
    onDeleteClick = { onEvent(TemplateBuilderUiEvent.ItemSetRowDeleted(item.localId, row.rowIndex)) },
    shape = rowShape,
    deleteButtonTestTag = "template_builder_set_${item.localId}_${row.rowIndex}_delete",
    dismissScrimTestTag = "template_builder_set_${item.localId}_${row.rowIndex}_dismiss",
    modifier = Modifier.testTag("template_builder_planned_row_${item.localId}_${row.rowIndex}"),
  ) {
    PlannedSetCardShell(
      isSupersetGroup = item.isGroupedInSuperset,
      supersetAccent = supersetAccent,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = row.label,
            style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
            color = if (row.isWarmup) colors.warmup else colors.inkSecondary,
            modifier = Modifier.widthIn(min = 38.dp),
          )
          Surface(
            onClick = { onEvent(TemplateBuilderUiEvent.OpenItemConfigSheet(item.localId)) },
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = colors.interactive.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.testTag("template_builder_goal_pill_${item.localId}_${row.rowIndex}"),
          ) {
            Text(
              text = row.goalLabel,
              style = typography.monoBodyMd.copy(fontWeight = FontWeight.Bold),
              color = if (row.isWarmup) colors.warmup else colors.inkPrimary,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        }
      }
    }
  }
}
