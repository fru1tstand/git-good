package me.fru1t.gitgood.feature.today.picker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
internal fun QuickLaunchActionsCard(
  hasAnyCommitsForCopy: Boolean,
  enabled: Boolean,
  onEvent: (TemplatePickerUiEvent) -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Button(
      onClick = { onEvent(TemplatePickerUiEvent.BlankSlateClicked) },
      enabled = enabled,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("picker_blank_slate_button"),
    ) {
      Text(text = "Blank Slate")
    }
    OutlinedButton(
      onClick = { onEvent(TemplatePickerUiEvent.PlanWithAiLocalClicked) },
      enabled = enabled,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("picker_plan_ai_local_button"),
    ) {
      Text(text = "Plan with AI / Local")
    }
    if (hasAnyCommitsForCopy) {
      OutlinedButton(
        onClick = { onEvent(TemplatePickerUiEvent.CopyCommitClicked) },
        enabled = enabled,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("picker_copy_commit_button"),
      ) {
        Text(text = "Copy Commit")
      }
    }
  }
}

@Composable
internal fun TemplateCard(
  badge: String?,
  item: TemplateCardUi,
  enabled: Boolean,
  tagPrefix: String,
  onClick: () -> Unit,
) {
  OutlinedCard(
    onClick = onClick,
    enabled = enabled,
    modifier = Modifier
      .fillMaxWidth()
      .testTag(tagPrefix),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = if (item.isPreselected) "${item.name} (Selected)" else item.name,
          modifier = Modifier.testTag("${tagPrefix}_name"),
        )
        if (badge != null) {
          Text(text = badge)
        }
      }
      Text(text = "${item.musclesLabel} • ${item.exerciseCount} exercises • ~${item.estimatedDurationMinutes} min")
      if (item.hasMuscleSlots) {
        Text(text = "Includes auto-fill Muscle Slots")
      }
    }
  }
}
