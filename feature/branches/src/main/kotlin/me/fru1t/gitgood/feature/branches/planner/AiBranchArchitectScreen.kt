package me.fru1t.gitgood.feature.branches.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.branches.BranchProposal
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.StateHost

@Composable
fun AiBranchArchitectRoute(
  onNavigate: (NavRoute) -> Unit,
  onBranchSavedAndActivated: (branchId: String) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  onOpenProposalInManualBuilder: ((BranchProposal, NavRoute.ManualBranchBuilder) -> Unit)? = null,
  viewModel: AiBranchArchitectViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is AiBranchArchitectUiEffect.Navigate -> onNavigate(effect.route)
        is AiBranchArchitectUiEffect.OpenProposalInManualBuilder -> {
          if (onOpenProposalInManualBuilder != null) {
            onOpenProposalInManualBuilder(effect.proposal, effect.route)
          } else {
            onNavigate(effect.route)
          }
        }
        is AiBranchArchitectUiEffect.BranchSavedAndActivated -> {
          onBranchSavedAndActivated(effect.branchId)
        }
        AiBranchArchitectUiEffect.NavigateBack -> onBack()
      }
    }
  }

  AiBranchArchitectScreenContent(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun AiBranchArchitectScreenContent(
  state: AiBranchArchitectUiState,
  onEvent: (AiBranchArchitectUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("architect_root"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TextButton(
        onClick = { onEvent(AiBranchArchitectUiEvent.BackClicked) },
        modifier = Modifier.testTag("architect_back_button"),
      ) {
        Text(text = "Back")
      }
      Text(text = "AI Branch Architect")
      Text(text = "")
    }
    HorizontalDivider()

    val actionError = state.actionError
    if (actionError != null) {
      OutlinedCard(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp)
          .testTag("architect_action_error"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = actionError, modifier = Modifier.weight(1f))
          TextButton(onClick = { onEvent(AiBranchArchitectUiEvent.DismissActionError) }) {
            Text(text = "Dismiss")
          }
        }
      }
    }

    StateHost(
      state = state.loadState,
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
      onRetry = { onEvent(AiBranchArchitectUiEvent.RetryLoad) },
    ) { content ->
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .testTag("architect_scroll_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        val authWarning = content.authConfigWarning
        if (authWarning != null) {
          item(key = "auth_warning") {
            ArchitectAuthWarningBanner(
              message = authWarning,
              onConfigureClick = { onEvent(AiBranchArchitectUiEvent.ConfigureGeminiClicked) },
            )
          }
        }

        item(key = "brief_form") {
          ArchitectBriefCard(
            content = content,
            isSubmitting = state.isSubmitting,
            onEvent = onEvent,
          )
        }

        item(key = "proposal_section") {
          StateHost(
            state = content.proposalState,
            onRetry = { onEvent(AiBranchArchitectUiEvent.RetryGeneration) },
            loadingContent = {
              OutlinedCard(
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("architect_loading_card"),
              ) {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  CircularProgressIndicator()
                  Text(text = "Generating ${content.templateCount}-day branch proposal...")
                  OutlinedButton(
                    onClick = { onEvent(AiBranchArchitectUiEvent.CancelGeneration) },
                    modifier = Modifier.testTag("architect_cancel_button"),
                  ) {
                    Text(text = "Cancel")
                  }
                }
              }
            },
            errorContent = { errorState ->
              ArchitectErrorBannerCard(
                errorInfo = content.lastErrorInfo,
                fallbackMessage = errorState.message,
                onRetry = { onEvent(AiBranchArchitectUiEvent.RetryGeneration) },
                onConfigureGemini = { onEvent(AiBranchArchitectUiEvent.ConfigureGeminiClicked) },
                onOpenManualBuilder = { onEvent(AiBranchArchitectUiEvent.OpenBlankManualBuilder) },
              )
            },
          ) { proposal ->
            ArchitectProposalPreviewSection(
              proposal = proposal,
              refinementPrompt = content.refinementPrompt,
              isSubmitting = state.isSubmitting,
              onEvent = onEvent,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ArchitectAuthWarningBanner(
  message: String,
  onConfigureClick: () -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("architect_auth_warning_banner"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = message, modifier = Modifier.weight(1f))
      TextButton(
        onClick = onConfigureClick,
        modifier = Modifier.testTag("architect_warning_settings_button"),
      ) {
        Text(text = "Settings")
      }
    }
  }
}

@Composable
private fun ArchitectErrorBannerCard(
  errorInfo: ArchitectErrorInfo?,
  fallbackMessage: String,
  onRetry: () -> Unit,
  onConfigureGemini: () -> Unit,
  onOpenManualBuilder: () -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("architect_error_banner"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = errorInfo?.title ?: "Generation Error",
        modifier = Modifier.testTag("architect_error_title"),
      )
      Text(
        text = errorInfo?.message ?: fallbackMessage,
        modifier = Modifier.testTag("architect_error_message"),
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
          onClick = onRetry,
          modifier = Modifier.testTag("architect_retry_button"),
        ) {
          Text(text = "Retry")
        }
        if (errorInfo?.isAuthError == true) {
          OutlinedButton(
            onClick = onConfigureGemini,
            modifier = Modifier.testTag("architect_error_settings_button"),
          ) {
            Text(text = "Configure Gemini")
          }
        }
        OutlinedButton(
          onClick = onOpenManualBuilder,
          modifier = Modifier.testTag("architect_error_manual_builder_button"),
        ) {
          Text(text = "Manual Builder")
        }
      }
    }
  }
}
