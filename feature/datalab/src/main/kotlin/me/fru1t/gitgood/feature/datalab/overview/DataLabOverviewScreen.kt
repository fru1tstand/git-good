package me.fru1t.gitgood.feature.datalab.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.ConfirmationDialog
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
fun DataLabOverviewRoute(
  onNavigate: (NavRoute) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: DataLabOverviewViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val lifecycleOwner = LocalLifecycleOwner.current

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_START) {
        viewModel.onEvent(DataLabOverviewUiEvent.OnForeground)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is DataLabOverviewUiEffect.Navigate -> onNavigate(effect.route)
        DataLabOverviewUiEffect.NavigateBack -> onNavigateBack()
      }
    }
  }

  DataLabOverviewContentView(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun DataLabOverviewContentView(
  state: DataLabOverviewUiState,
  onEvent: (DataLabOverviewUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("datalab_overview_root"),
  ) {
    GitGoodTopHeader(
      title = "Data Lab Overview",
      onBackClick = { onEvent(DataLabOverviewUiEvent.BackClicked) },
      backButtonTestTag = "datalab_back_button",
      actions = {
        OutlinedButton(
          onClick = { onEvent(DataLabOverviewUiEvent.WorkoutHistoryClicked) },
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
          modifier = Modifier
            .defaultMinSize(minWidth = 1.dp, minHeight = 36.dp)
            .testTag("datalab_workout_history_button"),
        ) {
          Text(
            text = "Workout History",
            style = GitGoodTheme.typography.labelSm,
            maxLines = 1,
          )
        }
      },
    )

    state.catchUpErrorMessage?.let { err ->
      OverviewErrorBanner(
        message = "Catch-up issue: $err",
        actionLabel = "Retry",
        bannerTag = "datalab_catchup_error_banner",
        actionTag = "datalab_catchup_retry",
        onAction = { onEvent(DataLabOverviewUiEvent.RetryCatchUp) },
      )
    }

    state.actionErrorMessage?.let { err ->
      OverviewErrorBanner(
        message = err,
        actionLabel = "Dismiss",
        bannerTag = "datalab_action_error_banner",
        actionTag = "datalab_action_error_dismiss",
        onAction = { onEvent(DataLabOverviewUiEvent.DismissActionError) },
      )
    }

    StateHost(
      state = state.loadState,
      modifier = Modifier.fillMaxSize(),
      onRetry = { onEvent(DataLabOverviewUiEvent.RetryObserve) },
      emptyContent = { emptyState ->
        val emptyData = state.emptyContent
        if (emptyData != null) {
          DataLabOverviewBody(
            content = emptyData,
            emptyBannerMessage = emptyState.message,
            onEvent = onEvent,
          )
        } else {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(text = emptyState.message)
            Button(
              onClick = { onEvent(DataLabOverviewUiEvent.WorkoutHistoryClicked) },
              modifier = Modifier.testTag("datalab_empty_history_button"),
            ) {
              Text(text = emptyState.actionLabel ?: "Workout History")
            }
          }
        }
      },
    ) { content ->
      DataLabOverviewBody(
        content = content,
        emptyBannerMessage = null,
        onEvent = onEvent,
      )
    }
  }

  val deleteId = state.pendingDeleteChartId
  if (deleteId != null) {
    ConfirmationDialog(
      title = "Delete Custom Chart?",
      body = "Remove \"${state.pendingDeleteChartTitle.orEmpty()}\" from Data Lab and Today Hub?",
      confirmLabel = "Delete",
      isDestructive = true,
      tagPrefix = "datalab_delete_chart_dialog",
      onConfirm = { onEvent(DataLabOverviewUiEvent.ConfirmDeleteChart) },
      onDismiss = { onEvent(DataLabOverviewUiEvent.CancelDeleteChart) },
    )
  }
}

@Composable
private fun OverviewErrorBanner(
  message: String,
  actionLabel: String,
  bannerTag: String,
  actionTag: String,
  onAction: () -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 4.dp)
      .testTag(bannerTag),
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
        onClick = onAction,
        modifier = Modifier.testTag(actionTag),
      ) {
        Text(text = actionLabel)
      }
    }
  }
}

@Composable
private fun DataLabOverviewBody(
  content: DataLabOverviewContentUi,
  emptyBannerMessage: String?,
  onEvent: (DataLabOverviewUiEvent) -> Unit,
) {
  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("datalab_overview_list"),
    contentPadding = PaddingValues(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (emptyBannerMessage != null) {
      item(key = "empty_notice") {
        OutlinedCard(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("datalab_cold_start_banner"),
        ) {
          Text(
            text = emptyBannerMessage,
            modifier = Modifier.padding(12.dp),
          )
        }
      }
    }

    item(key = "recovery_entry") {
      RecoveryShortcutCard(onEvent = onEvent)
    }

    item(key = "nonagon_section") {
      NonagonSummarySection(
        vertices = content.nonagonVertices,
        pushPullRatioLabel = content.pushPullRatioLabel,
        posteriorQuadsRatioLabel = content.posteriorQuadsRatioLabel,
        onMuscleClick = { onEvent(DataLabOverviewUiEvent.MuscleClicked(it)) },
      )
    }

    item(key = "heatmap_section") {
      DualLayerHeatmapSection(
        activeLayer = content.heatmapLayer,
        playerVisualMode = content.playerVisualMode,
        muscles = content.heatmapMuscles,
        onEvent = onEvent,
      )
    }

    item(key = "contribution_section") {
      ContributionGraphSection(
        days = content.contributionDays,
        archivedRewindsCount = content.archivedRewindsCount,
        onDayClick = { onEvent(DataLabOverviewUiEvent.ContributionDayClicked(it)) },
        onPastRewindsClick = { onEvent(DataLabOverviewUiEvent.PastRewindsClicked) },
      )
    }

    item(key = "custom_charts_section") {
      CustomChartsSection(
        charts = content.savedCharts,
        pinnedChartIdsInOrder = content.pinnedChartIdsInOrder,
        onEvent = onEvent,
      )
    }

    item(key = "insights_section") {
      InsightsSection(
        insights = content.insights,
        totalCommitsCount = content.totalCommitsCount,
        onDismiss = { onEvent(DataLabOverviewUiEvent.DismissInsightClicked(it)) },
      )
    }

    item(key = "datalab_todo_notes") {
      DataLabOverviewTodoNotesSection()
    }
  }
}
