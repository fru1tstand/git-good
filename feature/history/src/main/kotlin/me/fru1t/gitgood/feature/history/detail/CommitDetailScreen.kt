package me.fru1t.gitgood.feature.history.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.StateHost

/** Stateful Hilt-backed route for Commit Detail & Amend (`View 22`). */
@Composable
fun CommitDetailRoute(
  onNavigate: (NavRoute) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  selectedExerciseIdFlow: Flow<String?> = emptyFlow(),
  onConsumeSelectedExerciseId: () -> Unit = {},
  viewModel: CommitDetailViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(selectedExerciseIdFlow) {
    selectedExerciseIdFlow.collect { exerciseId ->
      if (!exerciseId.isNullOrBlank()) {
        viewModel.onEvent(CommitDetailUiEvent.OnExerciseSelected(exerciseId))
        onConsumeSelectedExerciseId()
      }
    }
  }

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is CommitDetailUiEffect.Navigate -> onNavigate(effect.route)
        CommitDetailUiEffect.NavigateBack -> onNavigateBack()
      }
    }
  }

  CommitDetailScreen(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

/** Stateless structural UI for Commit Detail & Amend (`View 22`). */
@Composable
fun CommitDetailScreen(
  state: CommitDetailUiState,
  onEvent: (CommitDetailUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Scaffold(
    modifier = modifier
      .fillMaxSize()
      .testTag("commit_detail_screen"),
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Commit Detail",
          modifier = Modifier.testTag("commit_detail_header_title"),
        )
        TextButton(
          onClick = { onEvent(CommitDetailUiEvent.NavigateBackClicked) },
          modifier = Modifier.testTag("commit_detail_back_button"),
        ) {
          Text(text = "Back")
        }
      }
      HorizontalDivider()

      StateHost(
        state = state.loadState,
        modifier = Modifier.weight(1f),
        onRetry = { onEvent(CommitDetailUiEvent.RetryLoad) },
        onEmptyAction = { onEvent(CommitDetailUiEvent.NavigateBackClicked) },
      ) { content ->
        Column(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          if (content.isClosedSeason) {
            OutlinedCard(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("commit_closed_season_notice"),
            ) {
              Text(
                text = "Closed Season (${content.seasonIdLabel}) — Amends & deletes update Lifetime XP only.",
                modifier = Modifier.padding(10.dp),
              )
            }
          }

          val statusNotice = content.statusNotice
          if (statusNotice != null) {
            OutlinedCard(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("commit_status_notice"),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(text = statusNotice, modifier = Modifier.weight(1f))
                TextButton(onClick = { onEvent(CommitDetailUiEvent.DismissNotice) }) {
                  Text(text = "Dismiss")
                }
              }
            }
          }

          val actionError = content.actionError
          if (actionError != null) {
            OutlinedCard(
              modifier = Modifier
                .fillMaxWidth()
                .testTag("commit_action_error_banner"),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(text = actionError, modifier = Modifier.weight(1f))
                TextButton(onClick = { onEvent(CommitDetailUiEvent.DismissError) }) {
                  Text(text = "Dismiss")
                }
              }
            }
          }

          val amendDraft = content.amendDraft
          if (content.isAmendMode && amendDraft != null) {
            CommitDetailAmendBody(
              content = content,
              draft = amendDraft,
              onEvent = onEvent,
            )
          } else {
            CommitDetailReadBody(
              content = content,
              onEvent = onEvent,
            )
          }
        }

        if (content.showDeleteConfirmDialog) {
          DeleteCommitConfirmationDialog(
            isClosedSeason = content.isClosedSeason,
            onConfirm = { onEvent(CommitDetailUiEvent.ConfirmDeleteCommit) },
            onDismiss = { onEvent(CommitDetailUiEvent.DismissDeleteDialog) },
          )
        }

        if (content.showCopyConflictDialog) {
          CopyCommitConflictDialog(
            onResumeCurrentWorkout = { onEvent(CommitDetailUiEvent.ResumeExistingDraftClicked) },
            onDiscardAndCopy = { onEvent(CommitDetailUiEvent.ConfirmDiscardAndCopy) },
            onDismiss = { onEvent(CommitDetailUiEvent.DismissCopyConflictDialog) },
          )
        }
      }
    }
  }
}
