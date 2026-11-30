package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.feature.debrief.contract.CalibrationExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/** Modal drawer displaying per-exercise `s_{e,m}`, `k_e`, clamp bands, and reference re-anchors. */
@Composable
internal fun CalibrationDiffDrawer(
  content: DebriefContent,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  ModalScrimScaffold(
    title = "Calibration Diff",
    onDismiss = onDismiss,
    modifier = modifier.testTag("debrief_calibration_diff_drawer"),
  ) {
    if (content.calibrationDiffItems.isEmpty()) {
      Text(
        text = "No calibration updates recorded for this segment.",
        modifier = Modifier.testTag("debrief_calib_empty"),
      )
    } else {
      content.calibrationDiffItems.forEach { item ->
        CalibrationExerciseDiffCard(item = item)
      }
    }

    HorizontalDivider()
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("debrief_calib_reanchor_section"),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(text = "Reference Exercise Re-Anchor Events")
      if (content.reanchorEvents.isEmpty()) {
        Text(text = "No Reference Exercise re-anchor events in this session.")
      } else {
        content.reanchorEvents.forEach { event ->
          Text(
            text = "${DebriefUiMapper.muscleLabel(event.muscleId)}: " +
              "${event.oldReferenceName} -> ${event.newReferenceName}",
          )
        }
      }
    }
  }
}

@Composable
private fun CalibrationExerciseDiffCard(item: CalibrationExerciseDiffUi) {
  Surface(
    tonalElevation = 1.dp,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_calib_exercise_${item.exerciseId}"),
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(text = item.exerciseName)
      if (item.pinnedTupleKey.isNotEmpty()) {
        Text(text = "Pinned: ${item.pinnedTupleKey}")
      }
      Text(
        text = "Clamp Band: ${item.clampBandLabel}",
        modifier = Modifier.testTag("debrief_calib_clamp_${item.exerciseId}"),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(text = "k_e")
        Text(text = "${item.previousKeLabel} -> ${item.newKeLabel}")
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
          Text(text = "s_{e,${DebriefUiMapper.muscleLabel(scale.muscleId)}}")
          Text(text = "$prevLabel -> $newLabel")
        }
      }
    }
  }
}
