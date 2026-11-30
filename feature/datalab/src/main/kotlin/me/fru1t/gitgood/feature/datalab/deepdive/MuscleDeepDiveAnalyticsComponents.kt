package me.fru1t.gitgood.feature.datalab.deepdive

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu

@Composable
internal fun ReferenceContendersCard(
  contenders: List<ContenderUi>,
  isManualOverride: Boolean,
  isSubmitting: Boolean,
  onEvent: (MuscleDeepDiveUiEvent) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_deepdive_contenders_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "Top 3 Reference Contenders (13w)")
        OutlinedButton(
          onClick = { onEvent(MuscleDeepDiveUiEvent.OpenCalibrationInspector(true)) },
          modifier = Modifier.testTag("datalab_deepdive_open_calibration"),
        ) {
          Text(text = "Inspect")
        }
      }

      if (isManualOverride) {
        OutlinedButton(
          onClick = { onEvent(MuscleDeepDiveUiEvent.ClearManualReferenceOverride) },
          enabled = !isSubmitting,
          modifier = Modifier.testTag("datalab_deepdive_clear_override"),
        ) {
          Text(text = "Clear Manual Reference Override")
        }
      }

      if (contenders.isEmpty()) {
        Text(text = "No reference anchor contenders in the last 13 weeks.")
      } else {
        contenders.forEach { contender ->
          OutlinedCard(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("datalab_deepdive_contender_${contender.exerciseId}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(text = contender.canonicalName)
                Text(
                  text = "${contender.qualifyingSessionCount} sessions • ${contender.totalWorkingSets} sets • ${contender.hysteresisLabel}",
                )
              }
              if (!contender.isCurrentReference || !contender.isManualOverride) {
                OutlinedButton(
                  onClick = {
                    onEvent(MuscleDeepDiveUiEvent.SetManualReferenceOverride(contender.exerciseId))
                  },
                  enabled = !isSubmitting,
                  modifier = Modifier.testTag("datalab_deepdive_set_ref_${contender.exerciseId}"),
                ) {
                  Text(text = "Set Ref")
                }
              }
              RowOverflowFallbackMenu(
                actions = buildList {
                  add(OverflowMenuAction("set_ref", "Set as Manual Reference", enabled = !isSubmitting))
                  if (contender.isManualOverride) {
                    add(OverflowMenuAction("clear_ref", "Clear Manual Override", enabled = !isSubmitting))
                  }
                  add(OverflowMenuAction("open_detail", "Open Exercise Detail"))
                },
                onActionClick = { action ->
                  when (action.id) {
                    "set_ref" -> onEvent(MuscleDeepDiveUiEvent.SetManualReferenceOverride(contender.exerciseId))
                    "clear_ref" -> onEvent(MuscleDeepDiveUiEvent.ClearManualReferenceOverride)
                    "open_detail" -> onEvent(MuscleDeepDiveUiEvent.SelectExercise(contender.exerciseId))
                  }
                },
                tagPrefix = "datalab_deepdive_contender_${contender.exerciseId}",
              )
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun RotationMixCard(slices: List<RotationSliceUi>) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_deepdive_rotation_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(text = "Exercise Rotation Mix")
      if (slices.isEmpty()) {
        Text(text = "No exercise stimulus recorded in selected window.")
      } else {
        slices.forEach { slice ->
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(text = slice.canonicalName)
              Text(text = slice.sharePctLabel)
            }
            LinearProgressIndicator(
              progress = { slice.shareFraction },
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun LrAsymmetryCard(asymmetry: LrAsymmetryUi?) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_deepdive_asymmetry_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(text = "L/R Unilateral Asymmetry")
      if (asymmetry == null) {
        Text(
          text = "No unilateral L/R sets logged yet",
          modifier = Modifier.testTag("datalab_deepdive_asymmetry_empty"),
        )
      } else {
        Text(text = asymmetry.summaryLabel)
        Text(text = asymmetry.deltaLabel)
      }
    }
  }
}

@Composable
internal fun DensityTrendCard(points: List<HeroSeriesPointUi>) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_deepdive_density_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(text = "Workout Density Trend (Tonnage / (elapsed + 0.75m))")
      if (points.isEmpty()) {
        Text(text = "No density data available.")
      } else {
        val latest = points.last()
        Text(text = "${points.size} sessions • Latest: ${latest.valueLabel} (${latest.dateLabel})")
      }
    }
  }
}

@Composable
internal fun TopExercisesCard(
  exercises: List<TopExerciseRowUi>,
  onEvent: (MuscleDeepDiveUiEvent) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_deepdive_top_exercises_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Top Exercises")
      if (exercises.isEmpty()) {
        Text(text = "No exercises logged for this muscle yet.")
      } else {
        exercises.forEach { ex ->
          OutlinedCard(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onEvent(MuscleDeepDiveUiEvent.SelectExercise(ex.exerciseId)) }
              .testTag("datalab_deepdive_top_ex_${ex.exerciseId}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(text = ex.canonicalName)
                val a1eSuffix = ex.latestA1eLabel?.let { " • Est 1RM $it" }.orEmpty()
                Text(text = "${ex.roleLabel} • ${ex.sessionCount} sessions$a1eSuffix")
              }
              RowOverflowFallbackMenu(
                actions = listOf(
                  OverflowMenuAction("open_detail", "Inspect Exercise"),
                  OverflowMenuAction("set_ref", "Set as Manual Reference"),
                ),
                onActionClick = { action ->
                  when (action.id) {
                    "open_detail" -> onEvent(MuscleDeepDiveUiEvent.SelectExercise(ex.exerciseId))
                    "set_ref" -> onEvent(MuscleDeepDiveUiEvent.SetManualReferenceOverride(ex.exerciseId))
                  }
                },
                tagPrefix = "datalab_deepdive_top_ex_${ex.exerciseId}",
              )
            }
          }
        }
      }
    }
  }
}
