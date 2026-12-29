package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MuscleCreditTier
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
    borderColor = colors.border,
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
          MuscleIcon(
            muscle = muscle,
            tint = if (family.focusTier == MuscleCreditTier.PRIMARY) colors.xpHi else colors.xp,
            size = 20.dp,
          )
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
            if (family.hasActiveInjury && !isExpanded) {
              Surface(
                shape = RoundedCornerShape(GitGoodRadii.xs),
                color = colors.legendarySoftFill,
                border = BorderStroke(1.dp, colors.legendarySoftBorder),
              ) {
                Box(modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                  GitGoodIcon(
                    icon = GitGoodIconType.WARNING,
                    contentDescription = "Active injury",
                    tint = colors.injury,
                    size = 11.dp,
                  )
                }
              }
            }
          }
          Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.testTag("selector_family_${family.familyId}_subtitle"),
          ) {
            val count = family.variants.size
            Text(
              text = if (count == 1) "1 variant" else "$count variants",
              style = typography.labelSm,
              color = colors.inkSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            CompactLogCount(
              count = family.totalCommitsCount,
              textStyle = typography.monoLabelSm,
              color = colors.xpHi,
              iconSize = 12.dp,
              dotStyle = typography.labelSm,
            )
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
          modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 0.dp, bottom = 10.dp),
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
            itemVerticalAlignment = Alignment.CenterVertically,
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
              CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                Surface(
                  onClick = onToggleRevealHidden,
                  shape = RoundedCornerShape(GitGoodRadii.md),
                  color = if (isHiddenRevealed) colors.xpSoftFill.copy(alpha = 0.30f) else colors.completed,
                  border = BorderStroke(
                    1.dp,
                    if (isHiddenRevealed) colors.xpSoftBorder.copy(alpha = 0.50f) else colors.border.copy(alpha = 0.65f),
                  ),
                  modifier = Modifier.testTag("selector_family_${family.familyId}_reveal_hidden"),
                ) {
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  ) {
                    Text(
                      text = if (isHiddenRevealed) "−${family.hiddenCount}" else "+${family.hiddenCount}",
                      style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
                      color = if (isHiddenRevealed) colors.inkSecondary else colors.inkMuted,
                      maxLines = 1,
                    )
                    Text(
                      text = "hidden",
                      style = typography.monoMicro,
                      color = if (isHiddenRevealed) colors.inkMuted else colors.inkMuted.copy(alpha = 0.75f),
                      maxLines = 1,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
