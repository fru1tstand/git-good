package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Renders `"· <count> ✓"` inline when [count] > 0, shared by family cards and variant chips. */
@Composable
internal fun CompactLogCount(
  count: Int,
  textStyle: TextStyle,
  color: Color,
  iconSize: Dp,
  dotStyle: TextStyle = textStyle,
  countTestTag: String? = null,
) {
  if (count <= 0) return
  val colors = GitGoodTheme.colors
  Text(text = "·", style = dotStyle, color = colors.inkMuted)
  Text(
    text = "$count",
    style = textStyle,
    color = color,
    modifier = if (countTestTag != null) Modifier.testTag(countTestTag) else Modifier,
  )
  GitGoodIcon(
    icon = GitGoodIconType.CHECK,
    contentDescription = "times logged",
    tint = color,
    size = iconSize,
  )
}

@Composable
internal fun ExerciseSelectorVariantChip(
  item: ExerciseSelectorRowUi,
  enabled: Boolean,
  onClick: () -> Unit,
  onToggleHidden: () -> Unit,
  onEdit: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val actions = listOf(
    OverflowMenuAction(id = "toggle_hidden", label = if (item.isHidden) "Unhide" else "Hide"),
    OverflowMenuAction(id = "edit", label = "Edit Exercise"),
  )

  Surface(
    shape = RoundedCornerShape(GitGoodRadii.md),
    color = if (item.isHidden) colors.completed else colors.interactive,
    border = BorderStroke(
      1.dp,
      if (item.hasActiveInjury) colors.legendarySoftBorder else colors.borderStrong,
    ),
    modifier = Modifier.testTag("selector_row_${item.exerciseId}_chip"),
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(0.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.height(IntrinsicSize.Min),
    ) {
      Column(
        modifier = Modifier
          .clickable(enabled = enabled, onClick = onClick)
          .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 6.dp)
          .testTag("selector_row_${item.exerciseId}"),
        verticalArrangement = Arrangement.spacedBy(1.dp),
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = if (item.isHidden) "${item.variantChipLabel} (Hidden)" else item.variantChipLabel,
            style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
            color = if (item.isHidden) colors.inkMuted else colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("selector_row_${item.exerciseId}_name"),
          )
          if (item.hasActiveInjury) {
            GitGoodIcon(
              icon = GitGoodIconType.WARNING,
              contentDescription = "Active injury",
              tint = colors.injury,
              size = 12.dp,
              modifier = Modifier.testTag("selector_row_${item.exerciseId}_injury_badge"),
            )
          }
        }
        Row(
          horizontalArrangement = Arrangement.spacedBy(3.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = item.equipmentLabel,
            style = typography.monoMicro,
            color = colors.inkMuted,
            maxLines = 1,
          )
          CompactLogCount(
            count = item.totalCommitsCount,
            textStyle = typography.monoMicro,
            color = colors.inkMuted,
            iconSize = 10.dp,
            countTestTag = "selector_row_${item.exerciseId}_log_count",
          )
        }
      }
      RowOverflowFallbackMenu(
        actions = actions,
        onActionClick = { action ->
          when (action.id) {
            "toggle_hidden" -> onToggleHidden()
            "edit" -> onEdit()
          }
        },
        tagPrefix = "selector_row_${item.exerciseId}",
        compact = true,
        compactHorizontalPadding = 10.dp,
        compactVerticalPadding = 8.dp,
        compactMinWidth = 32.dp,
        compactMinHeight = 36.dp,
        fillMaxHeightInCompact = true,
      )
    }
  }
}
