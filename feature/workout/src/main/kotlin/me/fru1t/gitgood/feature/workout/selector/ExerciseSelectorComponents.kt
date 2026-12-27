package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExerciseFamilyCard(
  family: ExerciseFamilyGroupUi,
  isExpanded: Boolean,
  isHiddenRevealed: Boolean = false,
  showFamilySlotAction: Boolean = false,
  enabled: Boolean,
  onToggleExpand: () -> Unit,
  onToggleRevealHidden: () -> Unit = {},
  onSelectFamilySlot: () -> Unit = {},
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
            if (family.hiddenCount > 0 && !isHiddenRevealed) {
              Surface(
                shape = RoundedCornerShape(GitGoodRadii.xs),
                color = colors.interactive,
                border = BorderStroke(1.dp, colors.borderStrong),
                modifier = Modifier.testTag("selector_family_${family.familyId}_hidden_badge"),
              ) {
                Text(
                  text = "+${family.hiddenCount} hidden",
                  style = typography.monoMicro,
                  color = colors.inkMuted,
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
        if (showFamilySlotAction) {
          Surface(
            onClick = onSelectFamilySlot,
            shape = RoundedCornerShape(GitGoodRadii.xs),
            color = colors.xpSoftFill,
            border = BorderStroke(1.dp, colors.xpSoftBorder),
            modifier = Modifier.testTag("selector_family_${family.familyId}_slot_btn"),
          ) {
            Text(
              text = "Slot",
              style = typography.monoMicro.copy(fontWeight = FontWeight.Bold),
              color = colors.xpHi,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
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
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          HorizontalDivider(color = colors.border)
          val displayedVariants = if (isHiddenRevealed) {
            family.variants + family.hiddenVariants
          } else {
            family.variants
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            displayedVariants.forEach { variant ->
              ExerciseSelectorVariantChip(
                item = variant,
                enabled = enabled,
                onClick = { onSelectVariant(variant.exerciseId) },
                onToggleHidden = { onToggleHidden(variant) },
                onEdit = { onEdit(variant.exerciseId) },
              )
            }
            if (family.hiddenCount > 0) {
              Surface(
                onClick = onToggleRevealHidden,
                shape = RoundedCornerShape(GitGoodRadii.full),
                color = if (isHiddenRevealed) colors.xpSoftFill else colors.interactive,
                border = BorderStroke(1.dp, if (isHiddenRevealed) colors.xpSoftBorder else colors.borderStrong),
                modifier = Modifier.testTag("selector_family_${family.familyId}_reveal_hidden"),
              ) {
                Text(
                  text = if (isHiddenRevealed) "Hide ${family.hiddenCount} hidden" else "+${family.hiddenCount} hidden",
                  style = typography.monoLabelSm,
                  color = if (isHiddenRevealed) colors.xpHi else colors.inkSecondary,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ExerciseSelectorVariantChip(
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
      horizontalArrangement = Arrangement.spacedBy(2.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier
          .clickable(enabled = enabled, onClick = onClick)
          .padding(start = 10.dp, top = 6.dp, bottom = 6.dp, end = 4.dp)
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
            Text(
              text = "⚠",
              style = typography.monoMicro,
              color = colors.injury,
              modifier = Modifier.testTag("selector_row_${item.exerciseId}_injury_badge"),
            )
          }
        }
        val meta = buildList {
          add(item.equipmentLabel)
          if (item.totalCommitsCount > 0) add("${item.totalCommitsCount} logs")
        }.joinToString(" · ")
        Text(text = meta, style = typography.monoMicro, color = colors.inkMuted)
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
}
