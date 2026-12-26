package me.fru1t.gitgood.feature.history.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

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

/** Stateless Obsidian Forge UI for Commit Detail & Amend (`View 22`). */
@Composable
fun CommitDetailScreen(
  state: CommitDetailUiState,
  onEvent: (CommitDetailUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Scaffold(
    containerColor = colors.canvas,
    contentColor = colors.inkPrimary,
    modifier = modifier
      .fillMaxSize()
      .testTag("commit_detail_screen"),
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .background(colors.canvas)
        .padding(innerPadding),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          onClick = { onEvent(CommitDetailUiEvent.NavigateBackClicked) },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.card,
          border = BorderStroke(1.dp, colors.border),
          modifier = Modifier
            .size(38.dp)
            .testTag("commit_detail_back_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            GitGoodIcon(
              icon = GitGoodIconType.ARROW_BACK,
              contentDescription = "Back",
              tint = colors.inkPrimary,
              size = 18.dp,
            )
          }
        }
        Text(
          text = "Commit Detail",
          style = typography.titleLg,
          color = colors.inkPrimary,
          modifier = Modifier
            .weight(1f)
            .testTag("commit_detail_header_title"),
        )
      }
      HorizontalDivider(color = colors.border)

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
            .padding(horizontal = 14.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          if (content.isClosedSeason) {
            ObsidianCard(
              containerColor = colors.legendarySoftFill,
              borderColor = colors.legendarySoftBorder,
              contentPadding = PaddingValues(12.dp),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("commit_closed_season_notice"),
            ) {
              Text(
                text = "Closed Season (${content.seasonIdLabel}) — Amends & deletes update Lifetime XP only.",
                style = typography.labelSm,
                color = colors.legendaryHi,
              )
            }
          }

          val statusNotice = content.statusNotice
          if (statusNotice != null) {
            NoticeBannerCard(
              text = statusNotice,
              accent = colors.commit,
              bg = colors.commitSoftFill,
              border = colors.commitSoftBorder,
              onDismiss = { onEvent(CommitDetailUiEvent.DismissNotice) },
              modifier = Modifier.testTag("commit_status_notice"),
            )
          }

          val actionError = content.actionError
          if (actionError != null) {
            NoticeBannerCard(
              text = actionError,
              accent = colors.destructive,
              bg = colors.destructiveSoftFill,
              border = colors.destructiveSoftBorder,
              onDismiss = { onEvent(CommitDetailUiEvent.DismissError) },
              modifier = Modifier.testTag("commit_action_error_banner"),
            )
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

@Composable
private fun NoticeBannerCard(
  text: String,
  accent: androidx.compose.ui.graphics.Color,
  bg: androidx.compose.ui.graphics.Color,
  border: androidx.compose.ui.graphics.Color,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val typography = GitGoodTheme.typography
  ObsidianCard(
    containerColor = bg,
    borderColor = border,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = text,
        style = typography.labelSm,
        color = accent,
        modifier = Modifier.weight(1f),
      )
      TextButton(onClick = onDismiss) {
        Text(text = "Dismiss", style = typography.labelSm, color = accent)
      }
    }
  }
}
