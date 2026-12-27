package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.displayName


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TemplateBuilderHeaderSummary(
  content: TemplateBuilderContent,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    OutlinedTextField(
      value = content.name,
      onValueChange = { onEvent(TemplateBuilderUiEvent.NameChanged(it)) },
      label = { Text(text = "Template Name") },
      singleLine = true,
      isError = content.nameError != null,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("template_builder_name_input"),
    )
    if (content.nameError != null) {
      Text(
        text = content.nameError,
        modifier = Modifier.testTag("template_builder_name_error"),
      )
    }

    Text(
      text = "Estimated Duration: ~${content.estimatedDurationMinutes} min",
      modifier = Modifier.testTag("template_builder_duration_preview"),
    )

    Text(text = "Targeted Muscles:")
    if (content.targetedMuscles.isEmpty()) {
      Text(text = "None yet")
    } else {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.testTag("template_builder_muscle_tags"),
      ) {
        content.targetedMuscles.forEach { muscle ->
          FilterChip(
            selected = true,
            onClick = {},
            label = { Text(text = muscle.displayName) },
          )
        }
      }
    }
  }
}
