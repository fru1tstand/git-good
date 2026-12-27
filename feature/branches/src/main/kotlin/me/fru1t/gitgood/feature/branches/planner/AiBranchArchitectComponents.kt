package me.fru1t.gitgood.feature.branches.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.branches.BranchOutputMode
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.displayLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ArchitectBriefCard(
  content: AiBranchArchitectContent,
  isSubmitting: Boolean,
  onEvent: (AiBranchArchitectUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("architect_brief_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "Privacy Notice: Only anonymized muscle freshness/neglect ratios, recovery flags, and catalog metadata are transmitted to Gemini. Zero PII or raw workout logs leave your device.",
        modifier = Modifier.testTag("architect_privacy_notice"),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Days / Templates: ${content.templateCount}",
          modifier = Modifier.testTag("architect_template_count_label"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedButton(
            onClick = { onEvent(AiBranchArchitectUiEvent.DecrementTemplateCount) },
            enabled = content.canDecrementTemplateCount,
            modifier = Modifier.testTag("architect_stepper_minus"),
          ) { Text(text = "-") }
          OutlinedButton(
            onClick = { onEvent(AiBranchArchitectUiEvent.IncrementTemplateCount) },
            enabled = content.canIncrementTemplateCount,
            modifier = Modifier.testTag("architect_stepper_plus"),
          ) { Text(text = "+") }
        }
      }

      Text(text = "Output Depth")
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = content.outputMode == BranchOutputMode.BRANCH_SKELETON,
          onClick = {
            onEvent(AiBranchArchitectUiEvent.OutputModeChanged(BranchOutputMode.BRANCH_SKELETON))
          },
          label = { Text(text = "Branch Skeleton") },
          modifier = Modifier.testTag("architect_mode_skeleton"),
        )
        FilterChip(
          selected = content.outputMode == BranchOutputMode.COMPLETE_BRANCH,
          onClick = {
            onEvent(AiBranchArchitectUiEvent.OutputModeChanged(BranchOutputMode.COMPLETE_BRANCH))
          },
          label = { Text(text = "Complete Branch") },
          modifier = Modifier.testTag("architect_mode_complete"),
        )
      }

      Text(text = "Catalog Scope")
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = content.catalogScope == CatalogScope.ENABLED_ONLY,
          onClick = {
            onEvent(AiBranchArchitectUiEvent.CatalogScopeChanged(CatalogScope.ENABLED_ONLY))
          },
          label = { Text(text = "Enabled Only") },
          modifier = Modifier.testTag("architect_scope_enabled_only"),
        )
        FilterChip(
          selected = content.catalogScope == CatalogScope.FULL_CATALOG_AND_WEB,
          onClick = {
            onEvent(AiBranchArchitectUiEvent.CatalogScopeChanged(CatalogScope.FULL_CATALOG_AND_WEB))
          },
          label = { Text(text = "Full Catalog + Web") },
          modifier = Modifier.testTag("architect_scope_full_web"),
        )
      }

      Text(text = "Focus Muscle Priorities (tap to toggle FOCUS)")
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        MajorMuscleGroup.entries.forEach { muscle ->
          val isFocused = content.focusOverrides[muscle] == FocusPriority.FOCUS
          FilterChip(
            selected = isFocused,
            onClick = { onEvent(AiBranchArchitectUiEvent.ToggleFocusMuscle(muscle)) },
            label = { Text(text = muscle.displayName) },
            modifier = Modifier.testTag("architect_focus_${muscle.name}"),
          )
        }
      }

      Text(text = "Equipment Constraints (empty = any)")
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        EquipmentType.entries.forEach { equip ->
          FilterChip(
            selected = equip in content.selectedEquipment,
            onClick = { onEvent(AiBranchArchitectUiEvent.ToggleEquipmentFilter(equip)) },
            label = { Text(text = equip.displayLabel()) },
            modifier = Modifier.testTag("architect_equip_${equip.name}"),
          )
        }
      }

      OutlinedTextField(
        value = content.goalPrompt,
        onValueChange = { onEvent(AiBranchArchitectUiEvent.GoalPromptChanged(it)) },
        label = { Text(text = "Goal & Split Prompt") },
        placeholder = { Text(text = "e.g., 4-day upper/lower with extra rear delts") },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("architect_goal_input"),
      )

      Button(
        onClick = { onEvent(AiBranchArchitectUiEvent.GenerateProposal) },
        enabled = !isSubmitting,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("architect_generate_button"),
      ) {
        Text(text = "Generate Branch Proposal")
      }
    }
  }
}
