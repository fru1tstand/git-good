package me.fru1t.gitgood.feature.today.picker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
internal fun TemplatePickerBody(
  content: TemplatePickerContent,
  emptyNotice: String?,
  onEvent: (TemplatePickerUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("picker_list"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (content.activeDeload || content.injuredMuscleLabels.isNotEmpty()) {
      item(key = "recovery_flags") {
        OutlinedCard(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("picker_recovery_flags"),
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            if (content.activeDeload) {
              Text(text = "Deload Active: -40% sets / -10% anchor scaling applied")
            }
            if (content.injuredMuscleLabels.isNotEmpty()) {
              Text(text = "Injured exclusions: ${content.injuredMuscleLabels.joinToString(", ")}")
            }
          }
        }
      }
    }

    item(key = "effort_slider") {
      EffortSliderCard(
        effortSlider = content.effortSlider,
        targetLabel = content.effortTargetLabel,
        enabled = !content.isLaunching,
        onValueChange = { onEvent(TemplatePickerUiEvent.EffortSliderChanged(it)) },
      )
    }

    val launchError = content.launchError
    if (launchError != null) {
      item(key = "launch_error") {
        OutlinedCard(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("picker_launch_error"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(text = launchError, modifier = Modifier.weight(1f))
            TextButton(onClick = { onEvent(TemplatePickerUiEvent.DismissLaunchError) }) {
              Text(text = "Dismiss")
            }
          }
        }
      }
    }

    if (content.isLaunching) {
      item(key = "launching_indicator") {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("picker_launching_indicator"),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CircularProgressIndicator()
          Text(text = "Preparing workout draft…")
        }
      }
    }

    if (emptyNotice != null) {
      item(key = "empty_notice") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = emptyNotice,
            modifier = Modifier.testTag("picker_empty_notice"),
          )
          OutlinedButton(
            onClick = { onEvent(TemplatePickerUiEvent.CreateTemplateClicked) },
            enabled = !content.isLaunching,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("picker_create_template_button"),
          ) {
            Text(text = "Create Workout Template")
          }
        }
      }
    }

    val nextExpected = content.nextExpectedTemplate
    if (nextExpected != null) {
      item(key = "next_expected") {
        TemplateCard(
          badge = "Next Expected",
          item = nextExpected,
          enabled = !content.isLaunching,
          tagPrefix = "picker_next_expected",
          onClick = {
            onEvent(
              TemplatePickerUiEvent.TemplateSelected(
                templateId = nextExpected.templateId,
                isBranchTemplate = true,
              ),
            )
          },
        )
      }
    }

    val bestFit = content.bestFitTemplate
    if (bestFit != null) {
      item(key = "best_fit") {
        TemplateCard(
          badge = "Best Fit",
          item = bestFit,
          enabled = !content.isLaunching,
          tagPrefix = "picker_best_fit",
          onClick = {
            val isBranch = content.branchTemplates.any { it.templateId == bestFit.templateId }
            onEvent(
              TemplatePickerUiEvent.TemplateSelected(
                templateId = bestFit.templateId,
                isBranchTemplate = isBranch,
              ),
            )
          },
        )
      }
    }

    item(key = "quick_launch_paths") {
      QuickLaunchActionsCard(
        hasAnyCommitsForCopy = content.hasAnyCommitsForCopy,
        enabled = !content.isLaunching,
        onEvent = onEvent,
      )
    }

    if (content.branchTemplates.isNotEmpty()) {
      item(key = "branch_header") {
        Text(text = "Active Branch Templates")
      }
      items(content.branchTemplates, key = { "branch_${it.templateId}" }) { item ->
        TemplateCard(
          badge = item.cycleStatus?.name,
          item = item,
          enabled = !content.isLaunching,
          tagPrefix = "picker_template_${item.templateId}",
          onClick = {
            onEvent(
              TemplatePickerUiEvent.TemplateSelected(
                templateId = item.templateId,
                isBranchTemplate = true,
              ),
            )
          },
        )
      }
    }

    if (content.standaloneTemplates.isNotEmpty()) {
      item(key = "standalone_header") {
        Text(text = "Templates")
      }
      items(content.standaloneTemplates, key = { "standalone_${it.templateId}" }) { item ->
        TemplateCard(
          badge = null,
          item = item,
          enabled = !content.isLaunching,
          tagPrefix = "picker_template_${item.templateId}",
          onClick = {
            onEvent(
              TemplatePickerUiEvent.TemplateSelected(
                templateId = item.templateId,
                isBranchTemplate = false,
              ),
            )
          },
        )
      }
    }
  }
}

@Composable
private fun EffortSliderCard(
  effortSlider: Int,
  targetLabel: String,
  enabled: Boolean,
  onValueChange: (Int) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("picker_effort_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = targetLabel,
        modifier = Modifier.testTag("picker_effort_readout"),
      )
      Slider(
        value = effortSlider.toFloat(),
        onValueChange = { onValueChange(it.roundToInt().coerceIn(0, 10)) },
        valueRange = 0f..10f,
        steps = 9,
        enabled = enabled,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("picker_effort_slider"),
      )
    }
  }
}
