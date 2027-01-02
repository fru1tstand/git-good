package me.fru1t.gitgood.feature.library.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.StatusPillBadge
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Read-only bottom scrim listing the 12 canonical [MeasurementProfile] presets (`Q8`). */
@Composable
fun MeasurementProfilesSheet(
  onProfileClick: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ModalScrimScaffold(
    title = "Measurement Profiles (${MeasurementProfile.STANDARD_PROFILES.size})",
    dismissBehavior = ScrimDismissBehavior.CLOSE,
    onDismiss = onDismiss,
    modifier = Modifier.testTag("library_profiles_sheet"),
  ) {
    Text(
      text = "Standard measurement pairings applied to catalog and custom exercises.",
      style = typography.bodyMd,
      color = colors.inkSecondary,
    )
    MeasurementProfile.STANDARD_PROFILES.forEach { profile ->
      ObsidianCard(
        onClick = { onProfileClick(profile.id) },
        containerColor = colors.card,
        borderColor = colors.border,
        cornerRadius = GitGoodRadii.md,
        contentPadding = PaddingValues(12.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("library_profile_row_${profile.id}"),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            StatusPillBadge(
              label = profile.id,
              containerColor = colors.xpSoftFill,
              borderColor = colors.xpSoftBorder,
              textColor = colors.xpHi,
            )
            Text(
              text = profile.name,
              style = typography.titleMd.copy(fontWeight = FontWeight.SemiBold),
              color = colors.inkPrimary,
              modifier = Modifier.weight(1f),
            )
          }
          val trackedSuffix = if (profile.pinnedTrackedDimensions.isNotEmpty()) {
            " · Tracked: ${profile.pinnedTrackedDimensions.joinToString(", ") { it.displayLabel() }}"
          } else {
            ""
          }
          Text(
            text = "Anchor: ${profile.anchorDimension.displayLabel()} · Reactive: ${profile.reactiveDimension.displayLabel()}$trackedSuffix",
            style = typography.monoLabelSm,
            color = colors.inkSecondary,
          )
        }
      }
    }
  }
}

private fun AnchorDimension.displayLabel(): String = when (this) {
  AnchorDimension.WEIGHT -> "Weight"
  AnchorDimension.PRESSURE -> "Pressure"
  AnchorDimension.INTENSITY -> "Intensity"
  AnchorDimension.REPS -> "Reps"
  AnchorDimension.DURATION -> "Duration"
  AnchorDimension.DISTANCE -> "Distance"
  AnchorDimension.SPEED -> "Speed"
  AnchorDimension.INCLINE -> "Incline"
  AnchorDimension.TEMPO -> "Tempo"
}

private fun MetricDimension.displayLabel(): String = when (this) {
  MetricDimension.WEIGHT -> "Weight"
  MetricDimension.PRESSURE -> "Pressure"
  MetricDimension.INTENSITY -> "Intensity"
  MetricDimension.REPS -> "Reps"
  MetricDimension.DURATION -> "Duration"
  MetricDimension.DISTANCE -> "Distance"
  MetricDimension.SPEED -> "Speed"
  MetricDimension.INCLINE -> "Incline"
  MetricDimension.TEMPO -> "Tempo"
  MetricDimension.CYCLES -> "Cycles"
}
