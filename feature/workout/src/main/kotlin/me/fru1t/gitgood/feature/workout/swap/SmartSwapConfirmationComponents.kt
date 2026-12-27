package me.fru1t.gitgood.feature.workout.swap

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.SwapScope
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun SmartSwapConfirmationView(
  state: SmartSwapUiState,
  candidate: SwapCandidateRowUi,
  onEvent: (SmartSwapUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 16.dp)
      .testTag("swap_confirmation_step"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(text = "Confirm Swap", style = typography.titleLg, color = colors.inkPrimary)
    ObsidianCard(
      containerColor = colors.card,
      borderColor = colors.borderStrong,
      contentPadding = PaddingValues(14.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
          text = "Replacement: ${candidate.canonicalName}",
          style = typography.titleMd,
          color = colors.inkPrimary,
          modifier = Modifier.testTag("swap_confirm_candidate_name"),
        )
        Text(
          text = "${candidate.overlapLabel} · ${candidate.equipmentLabel}",
          style = typography.monoLabelSm,
          color = colors.commitHi,
        )
        Text(
          text = "Predicted Target: ${candidate.targetPreviewLabel}",
          style = typography.monoLabelSm,
          color = colors.xpHi,
          modifier = Modifier.testTag("swap_confirm_target_preview"),
        )
        if (candidate.isTier0NoBaseline) {
          Text(
            text = "No baseline yet — targets will start without historical calibration.",
            style = typography.labelSm,
            color = colors.inkSecondary,
            modifier = Modifier.testTag("swap_tier0_notice"),
          )
        }
        if (candidate.activeInjuryFlag) {
          Text(
            text = "Warning: Active Injury Flag on this exercise.",
            style = typography.labelSm,
            color = colors.injury,
            modifier = Modifier.testTag("swap_confirm_injury_warning"),
          )
        }
        Text(
          text = if (state.inheritsSupersetGroup) {
            "Superset Group: Will inherit active superset link"
          } else {
            "Superset Group: Standalone exercise section"
          },
          style = typography.labelSm,
          color = colors.inkSecondary,
          modifier = Modifier.testTag("swap_superset_indicator"),
        )
      }
    }

    HorizontalDivider(color = colors.border)
    Text(text = "CHOOSE SWAP SCOPE (REQUIRED)", style = typography.monoMicro, color = colors.inkSecondary)

    SwapScopeOptionRow(
      selected = state.selectedScope == SwapScope.THIS_SET_ONLY,
      title = "This Set Only",
      subtitle = "Updates only this staged set and preserves completed or remaining sets.",
      enabled = !state.isApplying,
      onClick = { onEvent(SmartSwapUiEvent.ScopeSelected(SwapScope.THIS_SET_ONLY)) },
      tag = "swap_scope_this_set",
    )

    SwapScopeOptionRow(
      selected = state.selectedScope == SwapScope.REMAINING_SETS,
      title = "Remaining Sets (in this exercise)",
      subtitle = "Applies to ${state.remainingUncompletedSetsCount} uncompleted set(s). Completed sets stay untouched.",
      enabled = !state.isApplying,
      onClick = { onEvent(SmartSwapUiEvent.ScopeSelected(SwapScope.REMAINING_SETS)) },
      tag = "swap_scope_remaining_sets",
    )

    val applyError = state.applyError
    if (applyError != null) {
      ObsidianCard(
        containerColor = colors.destructiveSoftFill,
        borderColor = colors.destructiveSoftBorder,
        contentPadding = PaddingValues(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("swap_apply_error"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = applyError, style = typography.labelSm, color = colors.destructive, modifier = Modifier.weight(1f))
          TextButton(onClick = { onEvent(SmartSwapUiEvent.DismissApplyError) }) {
            Text(text = "Dismiss", style = typography.labelSm, color = colors.inkPrimary)
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = { onEvent(SmartSwapUiEvent.BackToCandidatesClicked) },
        enabled = !state.isApplying,
        shape = RoundedCornerShape(GitGoodRadii.sm),
        border = BorderStroke(1.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = colors.interactive,
          contentColor = colors.inkPrimary,
        ),
        modifier = Modifier.weight(1f).testTag("swap_back_to_candidates_button"),
      ) { Text(text = "Back to Candidates", style = typography.labelSm) }

      Button(
        onClick = { onEvent(SmartSwapUiEvent.ConfirmSwapClicked) },
        enabled = state.selectedScope != null && !state.isApplying,
        shape = RoundedCornerShape(GitGoodRadii.sm),
        colors = ButtonDefaults.buttonColors(
          containerColor = colors.commit,
          contentColor = colors.inkInverse,
          disabledContainerColor = colors.interactive,
          disabledContentColor = colors.inkMuted,
        ),
        modifier = Modifier.weight(1f).testTag("swap_confirm_button"),
      ) { Text(text = if (state.isApplying) "Swapping…" else "Confirm Swap", style = typography.labelSm) }
    }
  }
}

@Composable
private fun SwapScopeOptionRow(
  selected: Boolean,
  title: String,
  subtitle: String,
  enabled: Boolean,
  onClick: () -> Unit,
  tag: String,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  ObsidianCard(
    containerColor = if (selected) colors.xpSoftFill else colors.card,
    borderColor = if (selected) colors.xp else colors.border,
    contentPadding = PaddingValues(12.dp),
    modifier = Modifier
      .fillMaxWidth()
      .selectable(
        selected = selected,
        enabled = enabled,
        role = Role.RadioButton,
        onClick = onClick,
      )
      .testTag(tag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      RadioButton(
        selected = selected,
        onClick = null,
        enabled = enabled,
        colors = RadioButtonDefaults.colors(
          selectedColor = colors.xp,
          unselectedColor = colors.inkMuted,
        ),
      )
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = title, style = typography.titleMd, color = colors.inkPrimary)
        Text(text = subtitle, style = typography.labelSm, color = colors.inkSecondary)
      }
    }
  }
}
