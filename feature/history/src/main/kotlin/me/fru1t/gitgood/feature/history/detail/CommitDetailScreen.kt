package me.fru1t.gitgood.feature.history.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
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
      val successContent = (state.loadState as? UiLoadState.Success)?.data
      val headerTitle = when {
        successContent == null -> "Workout"
        successContent.isAmendMode -> successContent.amendHeaderTitleLabel
        else -> successContent.headerTitleLabel
      }
      BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val headerTitleStyle = if (maxWidth <= 360.dp) {
          typography.titleMd.copy(fontWeight = FontWeight.Bold)
        } else {
          typography.titleLg.copy(fontSize = 18.sp)
        }
        GitGoodTopHeader(
          title = headerTitle,
          titleStyle = headerTitleStyle,
          onBackClick = { onEvent(CommitDetailUiEvent.NavigateBackClicked) },
          backButtonTestTag = "commit_detail_back_button",
          titleTestTag = "commit_detail_header_title",
          actions = {
            if (successContent != null && !successContent.isAmendMode) {
              CommitDetailHeaderOverflowMenu(
                content = successContent,
                onEvent = onEvent,
              )
            }
          },
        )
      }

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
            .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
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
            CommitDetailReadBody(content = content)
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
