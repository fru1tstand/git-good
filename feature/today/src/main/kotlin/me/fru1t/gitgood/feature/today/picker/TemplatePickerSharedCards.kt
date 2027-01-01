package me.fru1t.gitgood.feature.today.picker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.MuscleSetChips
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun PickerRecoveryBanner(
  activeDeload: Boolean,
  injuredMuscleLabels: List<String>,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("picker_recovery_flags"),
    containerColor = colors.roughDaySurface,
    borderColor = if (activeDeload) colors.softBorder(colors.deload, 0.45f) else colors.softBorder(colors.injury, 0.45f),
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      if (activeDeload) {
        Text(
          text = "DELOAD ACTIVE · Sets scaled −40%, targets −10% in Draft.",
          style = typography.monoLabelSm,
          color = colors.xpHi,
        )
      }
      if (injuredMuscleLabels.isNotEmpty()) {
        Text(
          text = "INJURY GUARD · Protected exclusions: ${injuredMuscleLabels.joinToString(", ")}",
          style = typography.monoLabelSm,
          color = colors.legendaryHi,
        )
      }
    }
  }
}

@Composable
internal fun UnifiedWorkoutLaunchCard(
  item: TemplateCardUi,
  enabled: Boolean,
  tagPrefix: String,
  onClick: () -> Unit,
  onEditClick: (() -> Unit)? = null,
  rightPill: (@Composable () -> Unit)? = null,
  isHighlighted: Boolean = false,
  footerContent: (@Composable ColumnScope.() -> Unit)? = null,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val container = if (isHighlighted) colors.commitSoftFill else colors.card
  val border = when {
    item.isPreselected -> colors.xp
    isHighlighted -> colors.commitSoftBorder
    else -> colors.border
  }

  ObsidianCard(
    onClick = if (enabled) onClick else null,
    modifier = Modifier
      .fillMaxWidth()
      .testTag(tagPrefix),
    containerColor = container,
    borderColor = border,
    borderWidth = if (isHighlighted || item.isPreselected) 1.5.dp else 1.dp,
    cornerRadius = GitGoodRadii.md,
    contentPadding = if (footerContent == null) PaddingValues(12.dp) else PaddingValues(0.dp),
  ) {
    Column(
      modifier = if (footerContent == null) Modifier else Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (item.isPreselected) "${item.name} (Selected)" else item.name,
              style = typography.titleMd,
              color = colors.inkPrimary,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier
                .weight(1f, fill = false)
                .testTag("${tagPrefix}_name"),
            )
            if (item.hasMuscleSlots) {
              Surface(
                shape = RoundedCornerShape(GitGoodRadii.xs),
                color = colors.xpSoftFill,
                border = BorderStroke(1.dp, colors.xpSoftBorder),
              ) {
                Text(
                  text = "✦ Slot",
                  style = typography.monoLabelSm,
                  color = colors.xpHi,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }
          }
          Text(
            text = "${item.exerciseCount} exercises · ~${item.estimatedDurationMinutes} min",
            style = typography.monoLabelSm,
            color = colors.inkSecondary,
          )
        }
        if (rightPill != null || onEditClick != null) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            rightPill?.invoke()
            if (onEditClick != null) {
              PickerEditIconButton(
                onClick = onEditClick,
                contentDescription = "Edit ${item.name}",
                tag = "${tagPrefix}_edit",
                enabled = enabled,
              )
            }
          }
        }
      }

      if (item.muscleSetCounts.isNotEmpty()) {
        MuscleSetChips(
          counts = item.muscleSetCounts,
          tagPrefix = "${tagPrefix}_chip",
        )
      }
    }
    footerContent?.invoke(this)
  }
}

@Composable
internal fun PickerEditIconButton(
  onClick: () -> Unit,
  contentDescription: String,
  tag: String,
  enabled: Boolean = true,
) {
  val colors = GitGoodTheme.colors
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Surface(
      onClick = onClick,
      enabled = enabled,
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = Color.Transparent,
      modifier = Modifier
        .size(36.dp)
        .testTag(tag),
    ) {
      Box(contentAlignment = Alignment.Center) {
        GitGoodIcon(
          icon = GitGoodIconType.EDIT,
          contentDescription = contentDescription,
          tint = if (enabled) colors.inkSecondary else colors.inkMuted,
          size = 18.dp,
        )
      }
    }
  }
}

@Composable
internal fun StatusPillBadge(
  label: String,
  containerColor: Color,
  borderColor: Color,
  textColor: Color,
  leadingPrefix: String? = null,
  maxWidth: Dp? = null,
  enableMarquee: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val typography = GitGoodTheme.typography
  val sizeMod = if (maxWidth != null) Modifier.widthIn(max = maxWidth) else Modifier
  val textMod = if (enableMarquee) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier

  Surface(
    shape = RoundedCornerShape(GitGoodRadii.xs),
    color = containerColor,
    border = BorderStroke(1.dp, borderColor),
    modifier = modifier.then(sizeMod),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(3.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (leadingPrefix != null) {
        Text(
          text = leadingPrefix,
          style = typography.monoLabelSm,
          color = textColor,
          maxLines = 1,
          softWrap = false,
        )
      }
      Text(
        text = label,
        style = typography.monoLabelSm,
        color = textColor,
        maxLines = 1,
        softWrap = false,
        modifier = textMod,
      )
    }
  }
}
