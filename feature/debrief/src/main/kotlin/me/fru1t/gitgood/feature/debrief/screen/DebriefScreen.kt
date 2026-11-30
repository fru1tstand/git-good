package me.fru1t.gitgood.feature.debrief.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.feature.debrief.components.CalibrationDiffDrawer
import me.fru1t.gitgood.feature.debrief.components.DebriefInputPhase
import me.fru1t.gitgood.feature.debrief.components.DebriefLootChestCard
import me.fru1t.gitgood.feature.debrief.components.DebriefSummarySection
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEffect
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiState
import me.fru1t.gitgood.feature.debrief.viewmodel.DebriefViewModel

/** Stateful Hilt-backed route for Post-Workout Debrief & Loot Chest (`View 12`). */
@Composable
fun DebriefRoute(
  onNavigateToTodayHub: () -> Unit,
  onNavigateToCommitDetail: (NavRoute.CommitDetail) -> Unit,
  onNavigateToMuscleDeepDive: (NavRoute.MuscleDeepDive) -> Unit,
  modifier: Modifier = Modifier,
  viewModel: DebriefViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        DebriefUiEffect.NavigateToTodayHub -> onNavigateToTodayHub()
        is DebriefUiEffect.NavigateToCommitDetail -> {
          onNavigateToCommitDetail(
            NavRoute.CommitDetail(
              commitId = effect.commitId,
              startInAmendMode = effect.startInAmendMode,
            ),
          )
        }
        is DebriefUiEffect.NavigateToMuscleDeepDive -> {
          onNavigateToMuscleDeepDive(
            NavRoute.MuscleDeepDive(
              muscleId = effect.muscleId,
              initialExerciseId = effect.initialExerciseId,
            ),
          )
        }
      }
    }
  }

  DebriefScreen(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

/** Stateless structural UI for Post-Workout Debrief & Loot Chest (`View 12`). */
@Composable
fun DebriefScreen(
  state: DebriefUiState,
  onEvent: (DebriefUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Scaffold(
    modifier = modifier
      .fillMaxSize()
      .testTag("debrief_screen"),
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      StateHost(
        state = state.loadState,
        modifier = Modifier.fillMaxSize(),
        onRetry = { onEvent(DebriefUiEvent.RetryLoad) },
        onEmptyAction = { onEvent(DebriefUiEvent.DoneClicked) },
      ) { content ->
        DebriefSuccessBody(
          content = content,
          onEvent = onEvent,
        )

        if (content.calibrationDiffDrawerOpen) {
          CalibrationDiffDrawer(
            content = content,
            onDismiss = { onEvent(DebriefUiEvent.CloseCalibrationDiffDrawer) },
          )
        }
      }
    }
  }
}

@Composable
private fun DebriefSuccessBody(
  content: DebriefContent,
  onEvent: (DebriefUiEvent) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(16.dp)
      .testTag("debrief_success_body"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = resolveHeaderTitle(content),
      modifier = Modifier.testTag("debrief_header_title"),
    )
    HorizontalDivider()

    if (content.finalizationStatus == FinalizationStatus.PENDING_DEBRIEF) {
      if (!content.isReadOnlyHistory) {
        DebriefInputPhase(content = content, onEvent = onEvent)
      } else {
        Text(
          text = "Segment is awaiting finalization.",
          modifier = Modifier.testTag("debrief_pending_readonly_notice"),
        )
        Button(
          onClick = { onEvent(DebriefUiEvent.DoneClicked) },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("debrief_done_button"),
        ) {
          Text(text = "Done")
        }
      }
    } else {
      DebriefLootChestCard(content = content, onEvent = onEvent)
      DebriefSummarySection(content = content, onEvent = onEvent)

      HorizontalDivider()
      FinalizedActionsFooter(content = content, onEvent = onEvent)
    }
  }
}

@Composable
private fun FinalizedActionsFooter(
  content: DebriefContent,
  onEvent: (DebriefUiEvent) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_finalized_actions"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    OutlinedButton(
      onClick = { onEvent(DebriefUiEvent.OpenCalibrationDiffDrawer) },
      modifier = Modifier
        .fillMaxWidth()
        .testTag("debrief_view_calibration_diff_button"),
    ) {
      Text(text = "View Calibration Diff")
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (content.isReadOnlyHistory) {
        OutlinedButton(
          onClick = { onEvent(DebriefUiEvent.AmendCommitClicked) },
          modifier = Modifier
            .weight(1f)
            .testTag("debrief_amend_commit_button"),
        ) {
          Text(text = "Amend Commit")
        }
      }

      Button(
        onClick = { onEvent(DebriefUiEvent.DoneClicked) },
        modifier = Modifier
          .weight(1f)
          .testTag("debrief_done_button"),
      ) {
        Text(text = "Done")
      }
    }
  }
}

private fun resolveHeaderTitle(content: DebriefContent): String = when {
  content.finalizationStatus == FinalizationStatus.PENDING_DEBRIEF -> "Post-Workout Debrief"
  content.launchMode == DebriefLaunchMode.PENDING_LOOTBOX -> "Pending Loot Chest"
  content.launchMode == DebriefLaunchMode.HISTORY_REPLAY -> "Debrief Replay"
  else -> "Workout Finalized"
}
