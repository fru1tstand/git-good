package me.fru1t.gitgood.feature.history.importwizard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
internal fun Step3WarmupHeaderCard(
  hasWarmups: Boolean,
  allEnabled: Boolean,
  totalCandidates: Int,
  selectedWarmups: Int,
  onSetAll: (Boolean) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("fitnotes_step3_warmup_header_card"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(text = "Inferred Warmup Sets [W] (< 65% Top Weight)")
        Text(
          text = "$selectedWarmups of $totalCandidates marked as [W] Warmup",
          modifier = Modifier.testTag("fitnotes_warmup_count_summary"),
        )
      }
      Switch(
        checked = allEnabled,
        onCheckedChange = onSetAll,
        enabled = hasWarmups,
        modifier = Modifier.testTag("fitnotes_warmup_global_toggle"),
      )
    }
  }
}

@Composable
internal fun WarmupExerciseGroupCard(
  exerciseName: String,
  rows: List<WarmupCandidateUi>,
  onToggleExerciseAll: (Boolean) -> Unit,
  onToggleRow: (String) -> Unit,
) {
  val allExerciseWarmups = rows.all { it.isWarmup }
  val exTag = FitNotesImportWizardUiMapper.sanitizeTag(exerciseName)

  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("fitnotes_warmup_group_$exTag"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "$exerciseName (${rows.count { it.isWarmup }}/${rows.size} [W])",
          modifier = Modifier.weight(1f),
        )
        Checkbox(
          checked = allExerciseWarmups,
          onCheckedChange = onToggleExerciseAll,
          modifier = Modifier.testTag("fitnotes_warmup_exercise_toggle_$exTag"),
        )
      }
      HorizontalDivider()
      rows.forEach { row ->
        val weightLabel = FitNotesImportWizardUiMapper.formatWeightDisplay(row.rawWeight, row.weightUnit)
        val topLabel = FitNotesImportWizardUiMapper.formatWeightDisplay(row.sessionTopWeight, row.weightUnit)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("fitnotes_warmup_row_${row.rowKey}"),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(text = "${row.localDate} · $weightLabel × ${row.reps}")
            Text(text = "Session top: $topLabel · Include as Warmup [W]")
          }
          Checkbox(
            checked = row.isWarmup,
            onCheckedChange = { onToggleRow(row.rowKey) },
            modifier = Modifier.testTag("fitnotes_warmup_set_toggle_${row.rowKey}"),
          )
        }
      }
    }
  }
}
