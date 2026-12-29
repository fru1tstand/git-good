package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.shortLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun TemplateBuilderExerciseSheetHeader(
  title: String,
  localId: String,
  index: Int,
  totalCount: Int,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(end = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text = title,
      style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
      color = colors.inkPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    SheetHeaderMoveButton(
      icon = GitGoodIconType.ARROW_UP,
      contentDescription = "Move Up",
      enabled = index > 0,
      tag = "template_builder_move_up_$localId",
      onClick = { onEvent(TemplateBuilderUiEvent.ItemMoveUp(localId)) },
    )
    SheetHeaderMoveButton(
      icon = GitGoodIconType.ARROW_DOWN,
      contentDescription = "Move Down",
      enabled = index < totalCount - 1,
      tag = "template_builder_move_down_$localId",
      onClick = { onEvent(TemplateBuilderUiEvent.ItemMoveDown(localId)) },
    )
  }
}

@Composable
private fun SheetHeaderMoveButton(
  icon: GitGoodIconType,
  contentDescription: String,
  enabled: Boolean,
  tag: String,
  onClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Surface(
      onClick = onClick,
      enabled = enabled,
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = if (enabled) colors.interactive else colors.canvas.copy(alpha = 0.55f),
      border = BorderStroke(1.dp, if (enabled) colors.borderStrong else colors.border),
      modifier = Modifier
        .size(36.dp)
        .testTag(tag),
    ) {
      Box(contentAlignment = Alignment.Center) {
        GitGoodIcon(
          icon = icon,
          contentDescription = contentDescription,
          tint = if (enabled) colors.inkPrimary else colors.inkMuted,
          size = 18.dp,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TemplateBuilderZoneSelector(
  item: TemplateBuilderItemUi,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Text(text = "Target Cardio Zone", style = typography.labelSm, color = colors.inkSecondary)
  FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    SheetChoiceChip(
      label = "Auto",
      selected = item.targetZone == null,
      onClick = { onEvent(TemplateBuilderUiEvent.ItemTargetZoneChanged(item.localId, null)) },
      testTag = "template_builder_zone_${item.localId}_AUTO",
    )
    CardioZone.entries.forEach { zone ->
      SheetChoiceChip(
        label = zone.shortLabel(),
        selected = item.targetZone == zone,
        onClick = { onEvent(TemplateBuilderUiEvent.ItemTargetZoneChanged(item.localId, zone)) },
        testTag = "template_builder_zone_${item.localId}_${zone.name}",
      )
    }
  }
}

@Composable
internal fun TemplateBuilderSheetBottomActions(
  item: TemplateBuilderItemUi,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    OutlinedButton(
      onClick = { onEvent(TemplateBuilderUiEvent.ItemRemoved(item.localId)) },
      shape = RoundedCornerShape(GitGoodRadii.sm),
      border = BorderStroke(1.dp, colors.destructiveSoftBorder),
      colors = ButtonDefaults.outlinedButtonColors(
        containerColor = colors.destructiveSoftFill,
        contentColor = colors.destructive,
      ),
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
      modifier = Modifier.testTag("template_builder_sheet_remove_${item.localId}"),
    ) {
      Text(text = "Remove", style = typography.labelSm.copy(fontWeight = FontWeight.Bold))
    }
    if (item.isGroupedInSuperset || item.canPairWithNext) {
      OutlinedButton(
        onClick = {
          if (item.isGroupedInSuperset) {
            onEvent(TemplateBuilderUiEvent.ItemUngroupSuperset(item.localId))
          } else {
            onEvent(TemplateBuilderUiEvent.ItemToggleSupersetWithNext(item.localId))
          }
        },
        shape = RoundedCornerShape(GitGoodRadii.sm),
        border = BorderStroke(1.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = colors.card,
          contentColor = colors.inkPrimary,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = Modifier.testTag("template_builder_superset_toggle_${item.localId}"),
      ) {
        Text(
          text = if (item.isGroupedInSuperset) "Ungroup" else "Pair Superset",
          style = typography.labelSm,
        )
      }
    }
  }
}

@Composable
internal fun SheetChoiceChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  val colors = GitGoodTheme.colors
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(GitGoodRadii.sm),
    color = if (selected) colors.xpSoftFill else colors.card,
    border = BorderStroke(1.dp, if (selected) colors.xpSoftBorder else colors.border),
    modifier = Modifier.testTag(testTag),
  ) {
    Text(
      text = label,
      style = GitGoodTheme.typography.labelSm,
      color = if (selected) colors.xpHi else colors.inkSecondary,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
    )
  }
}
