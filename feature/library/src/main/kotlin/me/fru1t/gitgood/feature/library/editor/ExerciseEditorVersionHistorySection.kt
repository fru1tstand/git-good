package me.fru1t.gitgood.feature.library.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
internal fun VersionHistorySection(
  content: ExerciseEditorContent,
  onEvent: (ExerciseEditorUiEvent) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    OutlinedButton(
      onClick = { onEvent(ExerciseEditorUiEvent.ToggleVersionHistory) },
      modifier = Modifier.fillMaxWidth().testTag("editor_version_history_toggle"),
    ) {
      Text(
        text = if (content.isVersionHistoryExpanded) {
          "Hide Version History (${content.versionHistory.size})"
        } else {
          "Show Version History (${content.versionHistory.size})"
        },
      )
    }
    if (content.isVersionHistoryExpanded) {
      Column(
        modifier = Modifier.testTag("editor_version_history_list"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        content.versionHistory.forEach { ver ->
          OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("editor_version_row_${ver.versionNum}")) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(text = "v${ver.versionNum} · ${ver.commitsCount} commits · Family: ${ver.familyName}")
              Text(text = "${ver.profileSummary} · Cost: ${ver.systemicCostFactor}")
              Text(text = ver.musclesSummary)
            }
          }
        }
      }
    }
  }
}
