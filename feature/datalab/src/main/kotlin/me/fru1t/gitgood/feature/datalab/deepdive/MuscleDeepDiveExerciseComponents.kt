package me.fru1t.gitgood.feature.datalab.deepdive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.MathFormulaText

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExerciseSearchAndPickerCard(
  searchQuery: String,
  options: List<ExerciseSearchOptionUi>,
  selectedExerciseId: String?,
  onEvent: (MuscleDeepDiveUiEvent) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_deepdive_exercise_picker_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Select Exercise")
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { onEvent(MuscleDeepDiveUiEvent.ExerciseSearchQueryChanged(it)) },
        label = { Text(text = "Search exercises") },
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("datalab_deepdive_exercise_search"),
      )

      if (options.isEmpty()) {
        Text(
          text = "No matching exercises for this muscle.",
          modifier = Modifier.testTag("datalab_deepdive_exercise_search_empty"),
        )
      } else {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          options.forEach { opt ->
            val selected = opt.exerciseId == selectedExerciseId
            val tag = "datalab_deepdive_exercise_option_${opt.exerciseId}"
            if (selected) {
              Button(
                onClick = { onEvent(MuscleDeepDiveUiEvent.SelectExercise(opt.exerciseId)) },
                modifier = Modifier.testTag(tag),
              ) { Text(text = "${opt.canonicalName} (${opt.roleLabel})") }
            } else {
              OutlinedButton(
                onClick = { onEvent(MuscleDeepDiveUiEvent.SelectExercise(opt.exerciseId)) },
                modifier = Modifier.testTag(tag),
              ) { Text(text = "${opt.canonicalName} (${opt.roleLabel})") }
            }
          }
        }
      }
    }
  }
}

// TODO(datalab-station-curves): Render shared PredictionCurveChart (Station Input + Total Effective Load) with HoloDeckTabBar tabs for each StationPreset used on this exercise.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PerExerciseDetailSection(
  detail: PerExerciseDetailUi?,
  onEvent: (MuscleDeepDiveUiEvent) -> Unit,
) {
  if (detail == null) {
    OutlinedCard(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("datalab_deepdive_exercise_detail_empty"),
    ) {
      Text(
        text = "Select an exercise to view e1RM, PRs, commit history, and calibration.",
        modifier = Modifier.padding(12.dp),
      )
    }
    return
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_deepdive_exercise_detail"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = detail.canonicalName,
          modifier = Modifier.testTag("datalab_deepdive_exercise_title"),
        )
        Text(text = detail.metadataLabel)
        detail.latestA1eLabel?.let { MathFormulaText(text = "Latest A_{1,e} (Est. 1RM): $it") }

        Text(text = "Pinned Tuple Filter")
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          detail.availablePinnedTuples.forEachIndexed { index, tupleKey ->
            val label = tupleKey.ifEmpty { "Default" }
            val tag = "datalab_deepdive_tuple_$index"
            if (tupleKey == detail.selectedPinnedTupleKey) {
              Button(
                onClick = { onEvent(MuscleDeepDiveUiEvent.SelectPinnedTuple(tupleKey)) },
                modifier = Modifier.testTag(tag),
              ) { Text(text = label) }
            } else {
              OutlinedButton(
                onClick = { onEvent(MuscleDeepDiveUiEvent.SelectPinnedTuple(tupleKey)) },
                modifier = Modifier.testTag(tag),
              ) { Text(text = label) }
            }
          }
        }
      }
    }

    OutlinedCard(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("datalab_deepdive_exercise_calibration_card"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = "Exercise Calibration")
          OutlinedButton(
            onClick = { onEvent(MuscleDeepDiveUiEvent.OpenCalibrationInspector(true)) },
            modifier = Modifier.testTag("datalab_deepdive_exercise_open_inspector"),
          ) {
            Text(text = "Inspector")
          }
        }
        val cal = detail.calibrationRow
        if (cal == null) {
          Text(text = "No calibration parameters recorded yet for this muscle.")
        } else {
          MathFormulaText(text = "k_e: ${cal.keLabel} • s_{e,m}: ${cal.semLabel}")
          Text(text = "Samples: ${cal.sessionCount} sessions • Confidence: ${cal.confidenceLabel} (${cal.clampLabel})")
        }
      }
    }

    OutlinedCard(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("datalab_deepdive_exercise_trends"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(text = "Est. 1RM & Volume Trends")
        val latest1Rm = detail.est1RmTrend.lastOrNull()
        val latestVol = detail.volumeTrend.lastOrNull()
        Text(
          text = latest1Rm?.let { "Est. 1RM (${detail.est1RmTrend.size} pts): ${it.valueLabel} on ${it.dateLabel}" }
            ?: "Est. 1RM: No data",
        )
        Text(
          text = latestVol?.let { "Volume (${detail.volumeTrend.size} pts): ${it.valueLabel} on ${it.dateLabel}" }
            ?: "Volume: No data",
        )
      }
    }

    OutlinedCard(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("datalab_deepdive_exercise_prs"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(text = "PR Table (1RM–15RM)")
        if (detail.prTable.isEmpty()) {
          Text(text = "No PR records yet.")
        } else {
          detail.prTable.forEach { pr ->
            val effSuffix = if (pr.effectiveLoadLabel.isNotEmpty()) " (Eff ${pr.effectiveLoadLabel})" else ""
            Text(text = "${pr.repLabel}: ${pr.bestAnchorLabel}$effSuffix • ${pr.dateLabel}")
          }
        }
      }
    }

    OutlinedCard(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("datalab_deepdive_exercise_history"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(text = "Commit History")
        if (detail.commitHistory.isEmpty()) {
          Text(text = "No logged sessions for this pinned tuple.")
        } else {
          detail.commitHistory.forEach { day ->
            Text(text = "${day.dateLabel}: ${day.setsSummary}")
          }
        }
      }
    }

    OutlinedCard(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("datalab_deepdive_exercise_versions"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(text = "Version History")
        detail.versionHistory.forEach { ver ->
          Text(text = "v${ver.versionNum} (${ver.systemicCostLabel}): ${ver.ratiosSummary}")
        }
      }
    }
  }
}
