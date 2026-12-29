package me.fru1t.gitgood.feature.today.stale

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.ConfirmationDialog
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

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
  val colors = GitGoodTheme.colors

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(colors.canvas)
      .testTag("stale_draft_modal"),
  ) {
    GitGoodTopHeader(
      title = "Fast-Forward",
      onBackClick = { onEvent(StaleDraftUiEvent.DismissModal) },
      backButtonTestTag = "scrim_dismiss",
    )

    StateHost(
      state = state.loadState,
      modifier = Modifier.fillMaxSize(),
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
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 16.dp)
      .testTag("stale_draft_body"),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    FastForwardSnapshotCard(content = content)

    content.inlineError?.let { error ->
      ObsidianCard(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("stale_draft_inline_error"),
        containerColor = colors.legendarySoftFill,
        borderColor = colors.legendarySoftBorder,
        cornerRadius = GitGoodRadii.md,
        contentPadding = PaddingValues(12.dp),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          GitGoodIcon(
            icon = GitGoodIconType.WARNING,
            contentDescription = null,
            tint = colors.legendaryHi,
            size = 14.dp,
          )
          Text(
            text = error,
            style = typography.labelSm,
            color = colors.legendaryHi,
          )
        }
      }
    }

    if (content.isResolving) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("stale_draft_resolving_indicator"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CircularProgressIndicator(
          modifier = Modifier.size(18.dp),
          strokeWidth = 2.dp,
          color = colors.xp,
        )
        Text(
          text = "Resolving draft atomically…",
          style = typography.monoLabelSm,
          color = colors.inkSecondary,
        )
      }
    }

    FastForwardResolutionActions(
      content = content,
      onEvent = onEvent,
    )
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
