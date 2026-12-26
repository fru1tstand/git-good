package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun ExerciseFamilyCard(
  family: ExerciseFamilyGroupUi,
  isExpanded: Boolean,
  enabled: Boolean,
  onToggleExpand: () -> Unit,
  onSelectVariant: (String) -> Unit,
  onToggleHidden: (ExerciseSelectorRowUi) -> Unit,
  onEdit: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    containerColor = colors.card,
    borderColor = if (family.isMuscleMatch) colors.xpSoftBorder else colors.border,
    contentPadding = PaddingValues(0.dp),
    modifier = modifier.fillMaxWidth().testTag("selector_family_${family.familyId}_card"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable(onClick = onToggleExpand)
          .padding(horizontal = 12.dp, vertical = 10.dp)
          .testTag("selector_family_${family.familyId}"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        family.primaryMuscle?.let { muscle ->
          MuscleIcon(muscle = muscle, tint = if (family.isMuscleMatch) colors.xpHi else colors.xp, size = 20.dp)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = family.familyName,
              style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
              color = colors.inkPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false).testTag("selector_family_${family.familyId}_name"),
            )
            if (family.isMuscleMatch) {
              Surface(
                shape = RoundedCornerShape(GitGoodRadii.xs),
                color = colors.commitSoftFill,
                border = BorderStroke(1.dp, colors.commitSoftBorder),
              ) {
                Text(
                  text = "MATCH",
                  style = typography.monoMicro,
                  color = colors.commitHi,
                  modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
              }
            }
            if (family.hasActiveInjury && !isExpanded) {
              Surface(
                shape = RoundedCornerShape(GitGoodRadii.xs),
                color = colors.legendarySoftFill,
                border = BorderStroke(1.dp, colors.legendarySoftBorder),
              ) {
                Text(text = "⚠", style = typography.monoMicro, color = colors.injury, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
              }
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = family.equipmentLabels.joinToString(" · "),
              style = typography.labelSm,
              color = colors.inkSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            if (family.totalCommitsCount > 0) {
              Text(text = "${family.totalCommitsCount} logs", style = typography.monoMicro, color = colors.xpHi)
            }
          }
        }
        GitGoodIcon(
          icon = GitGoodIconType.CHEVRON_DOWN,
          contentDescription = if (isExpanded) "Collapse variants" else "Expand variants",
          tint = colors.inkSecondary,
          size = 16.dp,
          modifier = Modifier.graphicsLayer { rotationZ = if (isExpanded) 0f else -90f },
        )
      }

      AnimatedVisibility(visible = isExpanded) {
        Column(modifier = Modifier.fillMaxWidth()) {
          HorizontalDivider(color = colors.border)
          family.variants.forEachIndexed { idx, variant ->
            if (idx > 0) {
              HorizontalDivider(color = colors.border.copy(alpha = 0.55f), modifier = Modifier.padding(horizontal = 12.dp))
            }
            ExerciseSelectorVariantRow(
              item = variant,
              enabled = enabled,
              onClick = { onSelectVariant(variant.exerciseId) },
              onToggleHidden = { onToggleHidden(variant) },
              onEdit = { onEdit(variant.exerciseId) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ExerciseSelectorVariantRow(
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

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(enabled = enabled, onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 9.dp)
      .testTag("selector_row_${item.exerciseId}"),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = if (item.isHidden) "${item.canonicalName} (Hidden)" else item.canonicalName,
          style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
          color = if (item.isHidden) colors.inkMuted else colors.inkPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false).testTag("selector_row_${item.exerciseId}_name"),
        )
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.xs),
          color = colors.interactive,
          border = BorderStroke(1.dp, colors.border),
        ) {
          Text(
            text = item.equipmentLabel,
            style = typography.monoMicro,
            color = colors.inkSecondary,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
          )
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text = "${item.primaryMusclesLabel} · ${item.movementVerbLabel}", style = typography.labelSm, color = colors.inkMuted)
        if (item.totalCommitsCount > 0) {
          Text(text = "${item.totalCommitsCount} logs", style = typography.monoMicro, color = colors.xpHi)
        }
      }
      if (item.hasActiveInjury) {
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.xs),
          color = colors.legendarySoftFill,
          border = BorderStroke(1.dp, colors.legendarySoftBorder),
          modifier = Modifier.testTag("selector_row_${item.exerciseId}_injury_badge"),
        ) {
          Text(
            text = "⚠ Active Injury Flag",
            style = typography.monoMicro,
            color = colors.injury,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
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
    )
  }
}
