package me.fru1t.gitgood.feature.branches.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.displayName

@Composable
internal fun ArchitectProposalPreviewSection(
  proposal: BranchProposalUi,
  refinementPrompt: String,
  isSubmitting: Boolean,
  onEvent: (AiBranchArchitectUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("architect_proposal_preview"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = proposal.branchName,
          modifier = Modifier.testTag("architect_proposal_name"),
        )
        Text(text = "Mode: ${proposal.outputMode.name} · ${proposal.templates.size} Days")
        Text(text = proposal.rationale)
        if (proposal.proposedNewExerciseNames.isNotEmpty()) {
          Text(
            text = "New web-grounded exercises: ${proposal.proposedNewExerciseNames.joinToString(", ")}",
          )
        }
      }
    }

    proposal.templates.forEach { tpl ->
      val tagPrefix = "architect_preview_tpl_${tpl.index}"
      OutlinedCard(
        modifier = Modifier
          .fillMaxWidth()
          .testTag(tagPrefix),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(text = "Day ${tpl.index}: ${tpl.name}")
              Text(text = "${tpl.musclesLabel} · ${tpl.itemCountLabel}")
            }
            RowOverflowFallbackMenu(
              actions = listOf(
                OverflowMenuAction(id = "open_manual", label = "Open in Manual Builder"),
              ),
              onActionClick = { action ->
                if (action.id == "open_manual") {
                  onEvent(AiBranchArchitectUiEvent.OpenInManualBuilder)
                }
              },
              tagPrefix = tagPrefix,
              compact = true,
              compactHorizontalPadding = 4.dp,
            )
          }
          tpl.itemSummaries.forEach { summary ->
            Text(text = "• $summary")
          }
        }
      }
    }

    OutlinedCard(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("architect_nonagon_summary"),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(text = "Nonagon Balance Summary")
        HorizontalDivider()
        proposal.nonagonSummaryRows.forEach { row ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(text = row.muscle.displayName)
            Text(
              text = "Proj ${row.projectedPercentLabel} / Target ${row.targetPercentLabel} (${row.scoreLabel})",
            )
          }
        }
        if (proposal.suggestions.isNotEmpty()) {
          HorizontalDivider()
          proposal.suggestions.forEach { suggestion ->
            Text(text = "[${suggestion.severity.name}] ${suggestion.message}")
          }
        }
      }
    }

    OutlinedTextField(
      value = refinementPrompt,
      onValueChange = { onEvent(AiBranchArchitectUiEvent.RefinementPromptChanged(it)) },
      label = { Text(text = "Refinement Prompt") },
      placeholder = { Text(text = "e.g., reduce day 3 volume") },
      modifier = Modifier
        .fillMaxWidth()
        .testTag("architect_refinement_input"),
    )
    OutlinedButton(
      onClick = { onEvent(AiBranchArchitectUiEvent.RefineProposal) },
      enabled = !isSubmitting && refinementPrompt.isNotBlank(),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("architect_refine_button"),
    ) {
      Text(text = "Refine Proposal")
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = { onEvent(AiBranchArchitectUiEvent.OpenInManualBuilder) },
        enabled = !isSubmitting,
        modifier = Modifier
          .weight(1f)
          .testTag("architect_open_manual_button"),
      ) {
        Text(text = "Open in Manual Branch Builder")
      }
      Button(
        onClick = { onEvent(AiBranchArchitectUiEvent.SaveAndActivateBranch) },
        enabled = !isSubmitting,
        modifier = Modifier
          .weight(1f)
          .testTag("architect_save_activate_button"),
      ) {
        Text(text = if (isSubmitting) "Saving..." else "Save & Activate Branch")
      }
    }

    TextButton(
      onClick = { onEvent(AiBranchArchitectUiEvent.DiscardProposal) },
      enabled = !isSubmitting,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("architect_discard_button"),
    ) {
      Text(text = "Discard Proposal")
    }
  }
}
