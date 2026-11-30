package me.fru1t.gitgood.feature.today.stale

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.ConfirmationDialog
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.StateHost

@Composable
fun StaleDraftRoute(
  onNavigateToDebrief: (NavRoute.Debrief) -> Unit,
  onNavigateToActiveWorkout: () -> Unit,
  onDismissToTodayHub: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: StaleDraftViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is StaleDraftUiEffect.NavigateToDebrief -> {
          onNavigateToDebrief(
            NavRoute.Debrief(
              commitId = effect.commitId,
              segmentId = effect.segmentId,
              mode = effect.mode,
            ),
          )
        }

        StaleDraftUiEffect.NavigateToActiveWorkout -> onNavigateToActiveWorkout()
        StaleDraftUiEffect.DismissToTodayHub -> onDismissToTodayHub()
      }
    }
  }

  StaleDraftModalContent(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun StaleDraftModalContent(
  state: StaleDraftUiState,
  onEvent: (StaleDraftUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  ModalScrimScaffold(
    title = "Resolve Stale Draft",
    onDismiss = { onEvent(StaleDraftUiEvent.DismissModal) },
    modifier = modifier.testTag("stale_draft_modal"),
  ) {
    StateHost(
      state = state.loadState,
      onRetry = { onEvent(StaleDraftUiEvent.RetryLoad) },
      onEmptyAction = { onEvent(StaleDraftUiEvent.DismissModal) },
    ) { content ->
      StaleDraftBody(
        content = content,
        onEvent = onEvent,
      )
    }
  }
}

@Composable
private fun StaleDraftBody(
  content: StaleDraftContent,
  onEvent: (StaleDraftUiEvent) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("stale_draft_body"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      text = content.originLocalDateLabel,
      modifier = Modifier.testTag("stale_draft_origin_date"),
    )
    Text(
      text = content.templateName ?: "Standalone / Blank Slate Workout",
      modifier = Modifier.testTag("stale_draft_template_name"),
    )
    Text(
      text = "Logged sets: ${content.loggedSetsCount} • Unlogged sets: ${content.unloggedSetsCount}",
      modifier = Modifier.testTag("stale_draft_set_counts"),
    )

    val inlineError = content.inlineError
    if (inlineError != null) {
      Text(
        text = inlineError,
        modifier = Modifier.testTag("stale_draft_inline_error"),
      )
    }

    if (content.isResolving) {
      CircularProgressIndicator(
        modifier = Modifier.testTag("stale_draft_resolving_indicator"),
      )
    }

    if (content.showCommitAndCopyRemaining) {
      Button(
        onClick = { onEvent(StaleDraftUiEvent.CommitLoggedAndCopyRemainingClicked) },
        enabled = !content.isResolving,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("stale_action_commit_and_copy"),
      ) {
        Text(text = "Commit Logged Sets & Copy Remaining Plan to Today")
      }
    }

    if (content.showCommitLoggedOnly) {
      OutlinedButton(
        onClick = { onEvent(StaleDraftUiEvent.CommitLoggedOnlyClicked) },
        enabled = !content.isResolving,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("stale_action_commit_only"),
      ) {
        Text(text = "Commit Logged Sets Only")
      }
    }

    if (content.showCarryForwardPlan) {
      Button(
        onClick = { onEvent(StaleDraftUiEvent.CarryForwardPlanClicked) },
        enabled = !content.isResolving,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("stale_action_carry_forward"),
      ) {
        Text(text = "Carry Forward Plan to Today")
      }
    }

    TextButton(
      onClick = { onEvent(StaleDraftUiEvent.DiscardClicked) },
      enabled = !content.isResolving,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("stale_action_discard"),
    ) {
      Text(text = "Discard Stale Draft")
    }
  }

  if (content.showDiscardConfirmation) {
    ConfirmationDialog(
      title = "Discard Stale Draft?",
      body = "Uncommitted sets in this draft will be permanently deleted.",
      confirmLabel = "Discard",
      dismissLabel = "Keep Draft",
      isDestructive = true,
      tagPrefix = "stale_discard_dialog",
      onConfirm = { onEvent(StaleDraftUiEvent.ConfirmDiscardClicked) },
      onDismiss = { onEvent(StaleDraftUiEvent.DismissDiscardConfirmation) },
    )
  }
}
