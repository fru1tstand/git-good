package me.fru1t.gitgood.feature.datalab.overview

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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.PlayerVisualMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NonagonSummarySection(
  vertices: List<NonagonVertexUi>,
  pushPullRatioLabel: String?,
  posteriorQuadsRatioLabel: String?,
  onMuscleClick: (MajorMuscleGroup) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_nonagon_section"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "9-Muscle Nonagon Skill Graph")
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = "Push/Pull: ${pushPullRatioLabel ?: "—"}",
          modifier = Modifier.testTag("datalab_nonagon_push_pull"),
        )
        Text(
          text = "Posterior/Quads: ${posteriorQuadsRatioLabel ?: "—"}",
          modifier = Modifier.testTag("datalab_nonagon_post_quads"),
        )
      }

      if (vertices.isEmpty()) {
        Text(
          text = "Cold-start Nonagon — tap any muscle once workouts are logged.",
          modifier = Modifier.testTag("datalab_nonagon_empty"),
        )
      } else {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          vertices.forEach { vertex ->
            OutlinedCard(
              onClick = { onMuscleClick(vertex.muscleId) },
              modifier = Modifier.testTag("datalab_nonagon_muscle_${vertex.muscleId.name}"),
            ) {
              Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(text = "${vertex.label}: ${vertex.scoreLabel}")
                Text(text = "${vertex.capacityLabel} · ${vertex.shareSummaryLabel}")
                if (!vertex.activeThresholdMet) {
                  Text(text = "Below active threshold")
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DualLayerHeatmapSection(
  activeLayer: HeatmapLayer,
  playerVisualMode: PlayerVisualMode,
  muscles: List<HeatmapMuscleUi>,
  onEvent: (DataLabOverviewUiEvent) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_heatmap_section"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "Dual-Layer Body Heatmap")
        TextButton(
          onClick = { onEvent(DataLabOverviewUiEvent.CyclePlayerVisualMode) },
          modifier = Modifier.testTag("datalab_stick_figure_toggle"),
        ) {
          Text(
            text = when (playerVisualMode) {
              PlayerVisualMode.MALE -> "Visual: Male"
              PlayerVisualMode.FEMALE -> "Visual: Female"
              PlayerVisualMode.STICK -> "Visual: Stick"
            },
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        LayerButton(
          label = "Capacity / Growth",
          selected = activeLayer == HeatmapLayer.CAPACITY_GROWTH,
          tag = "datalab_heatmap_layer_capacity",
          onClick = { onEvent(DataLabOverviewUiEvent.HeatmapLayerSelected(HeatmapLayer.CAPACITY_GROWTH)) },
          modifier = Modifier.weight(1f),
        )
        LayerButton(
          label = "Fatigue / Readiness",
          selected = activeLayer == HeatmapLayer.FATIGUE_READINESS,
          tag = "datalab_heatmap_layer_fatigue",
          onClick = { onEvent(DataLabOverviewUiEvent.HeatmapLayerSelected(HeatmapLayer.FATIGUE_READINESS)) },
          modifier = Modifier.weight(1f),
        )
      }

      if (muscles.isEmpty()) {
        Text(
          text = "Cold-start body map",
          modifier = Modifier.testTag("datalab_heatmap_empty"),
        )
      } else {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          muscles.forEach { item ->
            OutlinedCard(
              onClick = { onEvent(DataLabOverviewUiEvent.MuscleClicked(item.muscleId)) },
              modifier = Modifier.testTag("datalab_heatmap_muscle_${item.muscleId.name}"),
            ) {
              Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(text = item.label)
                Text(text = item.primaryValueLabel)
                Text(text = item.secondaryValueLabel)
                if (item.isInjuryFlagged) {
                  Text(text = "Injured")
                }
                if (item.neglectState != NeglectState.NONE) {
                  Text(text = "Neglect: ${item.neglectState.name}")
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LayerButton(
  label: String,
  selected: Boolean,
  tag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (selected) {
    Button(
      onClick = onClick,
      modifier = modifier.testTag(tag),
    ) {
      Text(text = label)
    }
  } else {
    OutlinedButton(
      onClick = onClick,
      modifier = modifier.testTag(tag),
    ) {
      Text(text = label)
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ContributionGraphSection(
  days: List<ContributionDayUi>,
  archivedRewindsCount: Int,
  onDayClick: (LocalDate) -> Unit,
  onPastRewindsClick: () -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_contribution_section"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "Exercise Contribution Graph")
        TextButton(
          onClick = onPastRewindsClick,
          modifier = Modifier.testTag("datalab_past_rewinds_button"),
        ) {
          Text(text = "Past Quarterly Rewinds ($archivedRewindsCount)")
        }
      }

      if (days.isEmpty()) {
        Text(
          text = "No workout contribution days yet.",
          modifier = Modifier.testTag("datalab_contribution_empty"),
        )
      } else {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          days.forEach { day ->
            OutlinedCard(
              onClick = { onDayClick(day.localDate) },
              modifier = Modifier.testTag("datalab_contribution_day_${day.dateLabel}"),
            ) {
              Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(text = day.dateLabel)
                Text(text = day.summaryLabel)
                if (day.recoveryModes.isNotEmpty()) {
                  Text(text = day.recoveryModes.joinToString { it.name })
                }
              }
            }
          }
        }
      }
    }
  }
}
