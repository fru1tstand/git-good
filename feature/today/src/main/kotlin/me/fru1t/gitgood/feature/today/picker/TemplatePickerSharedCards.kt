package me.fru1t.gitgood.feature.today.picker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.CompactIconActionButton
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.ObsidianWorkoutSummaryCard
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
  ObsidianWorkoutSummaryCard(
    item = item,
    enabled = enabled,
    tagPrefix = tagPrefix,
    onClick = onClick,
    isHighlighted = isHighlighted,
    footerContent = footerContent,
    trailingContent = {
      rightPill?.invoke()
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = colors.commitSoftFill,
        border = BorderStroke(1.dp, colors.commitSoftBorder),
        modifier = Modifier
          .size(28.dp)
          .testTag("${tagPrefix}_launch_cue"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          GitGoodIcon(
            icon = GitGoodIconType.PLAY,
            contentDescription = null,
            tint = if (enabled) colors.commitHi else colors.inkMuted,
            size = 13.dp,
          )
        }
      }
      if (onEditClick != null) {
        CompactIconActionButton(
          icon = GitGoodIconType.EDIT,
          contentDescription = "Edit ${item.name}",
          onClick = onEditClick,
          tag = "${tagPrefix}_edit",
          enabled = enabled,
        )
      }
    },
  )
}
