package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.CalibrationExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/**
 * Obsidian-styled modal drawer explaining `k_e` rep-dropoff slope shifts, `s_{e,m}` muscle
 * leverage scale deltas, clamp bands, and reference exercise re-anchor events.
 */
@Composable
internal fun CalibrationDiffDrawer(
  content: DebriefContent,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ModalScrimScaffold(
    title = "Calibration Diff",
    onDismiss = onDismiss,
    dismissBehavior = ScrimDismissBehavior.CLOSE,
    modifier = modifier.testTag("debrief_calibration_diff_drawer"),
  ) {
    Surface(
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = colors.canvas,
      border = BorderStroke(1.dp, colors.border),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        text = "k_e tunes rep-dropoff slope across 1–30r; s_{e,m} maps exercise leverage to each muscle's strength index. Per-session clamps guard against single-day noise.",
        style = typography.labelSm,
        color = colors.inkSecondary,
        modifier = Modifier.padding(10.dp),
      )
    }

    if (content.calibrationDiffItems.isEmpty()) {
      ObsidianCard(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("debrief_calib_empty"),
        containerColor = colors.canvas,
        contentPadding = PaddingValues(12.dp),
      ) {
        Text(
          text = "No calibration updates recorded for this segment.",
          style = typography.bodyMd,
          color = colors.inkSecondary,
        )
      }
    } else {
      content.calibrationDiffItems.forEach { item ->
        CalibrationExerciseDiffCard(item = item)
      }
    }

    HorizontalDivider(color = colors.border)

    ObsidianCard(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("debrief_calib_reanchor_section"),
      containerColor = colors.canvas,
      borderColor = colors.border,
      cornerRadius = GitGoodRadii.md,
      contentPadding = PaddingValues(12.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "REFERENCE EXERCISE RE-ANCHOR EVENTS",
          style = typography.monoMicro,
          color = colors.xpHi,
        )
        if (content.reanchorEvents.isEmpty()) {
          Text(
            text = "No Reference Exercise re-anchor events in this session.",
            style = typography.labelSm,
            color = colors.inkMuted,
          )
        } else {
          content.reanchorEvents.forEach { event ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = DebriefUiMapper.muscleLabel(event.muscleId),
                style = typography.monoLabelSm,
                color = colors.legendaryHi,
              )
              Text(
                text = "${event.oldReferenceName} → ${event.newReferenceName}",
                style = typography.monoLabelSm,
                color = colors.inkPrimary,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CalibrationExerciseDiffCard(item: CalibrationExerciseDiffUi) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_calib_exercise_${item.exerciseId}"),
    containerColor = colors.canvas,
    borderColor = colors.borderStrong,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = item.exerciseName,
          style = typography.bodyMd,
          color = colors.inkPrimary,
          modifier = Modifier.weight(1f),
        )
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.xs),
          color = colors.xpSoftFill,
          border = BorderStroke(1.dp, colors.xpSoftBorder),
          modifier = Modifier.testTag("debrief_calib_clamp_${item.exerciseId}"),
        ) {
          Text(
            text = item.clampBandLabel,
            style = typography.monoMicro,
            color = colors.xpHi,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }

      if (item.pinnedTupleKey.isNotEmpty()) {
        Text(
          text = "Pinned Tuple: ${item.pinnedTupleKey}",
          style = typography.monoMicro,
          color = colors.inkMuted,
        )
      }

      HorizontalDivider(color = colors.border.copy(alpha = 0.7f))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(text = "k_e (Slope)", style = typography.monoLabelSm, color = colors.inkSecondary)
        val deltaPart = item.keDeltaLabel?.let { " ($it)" }.orEmpty()
        Text(
          text = "${item.previousKeLabel} → ${item.newKeLabel}$deltaPart",
          style = typography.monoLabelSm,
          color = colors.inkPrimary,
        )
      }

      item.muscleScaleDeltas.forEach { scale ->
        val prevLabel = scale.previousSem?.let(DebriefUiMapper::formatDecimal3) ?: "Initial"
        val newLabel = DebriefUiMapper.formatDecimal3(scale.newSem)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("debrief_calib_sem_${item.exerciseId}_${scale.muscleId.name}"),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "s_{e,${DebriefUiMapper.muscleLabel(scale.muscleId)}}",
            style = typography.monoLabelSm,
            color = colors.xp,
          )
          Text(
            text = "$prevLabel → $newLabel",
            style = typography.monoLabelSm,
            color = colors.inkPrimary,
          )
        }
      }
    }
  }
}
