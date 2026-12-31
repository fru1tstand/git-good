package me.fru1t.gitgood.feature.character.overlay

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SubRegionCallerView
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.StateHost

@Composable
fun SubRegionOverlayRoute(
  onClose: (SubRegionCallerView) -> Unit,
  onNavigateToDeepDive: (NavRoute.MuscleDeepDive) -> Unit,
  modifier: Modifier = Modifier,
  viewModel: SubRegionOverlayViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is SubRegionOverlayUiEffect.CloseToCaller -> onClose(effect.callerView)
        is SubRegionOverlayUiEffect.NavigateToDeepDive -> onNavigateToDeepDive(effect.route)
      }
    }
  }

  SubRegionOverlayContentView(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun SubRegionOverlayContentView(
  state: SubRegionOverlayUiState,
  onEvent: (SubRegionOverlayUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  var dismissSignal by remember { mutableIntStateOf(0) }

  BackHandler(enabled = true) {
    dismissSignal++
  }

  ModalScrimScaffold(
    onDismiss = { onEvent(SubRegionOverlayUiEvent.CloseClicked) },
    dismissBehavior = ScrimDismissBehavior.CLOSE,
    dismissLabel = "Close",
    dismissSignal = dismissSignal,
    modifier = modifier.testTag("subregion_overlay_root"),
    header = {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "${state.muscleLabel} Sub-Regions",
          modifier = Modifier.testTag("subregion_overlay_title"),
        )
        Text(
          text = "From: ${callerLabel(state.callerView)}",
          modifier = Modifier.testTag("subregion_caller_label"),
        )
      }
    },
    footer = {
      Button(
        onClick = { onEvent(SubRegionOverlayUiEvent.OpenMuscleDeepDiveClicked) },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("subregion_open_deepdive"),
      ) {
        Text(text = "Open Muscle Deep-Dive")
      }
    },
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("subregion_window_switcher"),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      SubRegionWindow.entries.forEach { window ->
        FilterChip(
          selected = state.selectedWindow == window,
          onClick = { onEvent(SubRegionOverlayUiEvent.WindowSelected(window)) },
          label = { Text(text = windowLabel(window)) },
          modifier = Modifier.testTag("subregion_window_${window.name}"),
        )
      }
    }

    StateHost(
      state = state.loadState,
      onRetry = { onEvent(SubRegionOverlayUiEvent.RetryObserve) },
    ) { content ->
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "L1 Error: ${content.l1ErrorLabel}",
            modifier = Modifier.testTag("subregion_l1_error"),
          )
          Text(
            text = if (content.recentBalanceBonusEarned) {
              "Balance Bonus: Earned"
            } else {
              "Balance Bonus: Pending"
            },
            modifier = Modifier.testTag("subregion_balance_bonus"),
          )
        }

        content.rows.forEach { row ->
          OutlinedCard(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("subregion_row_${row.subRegion.name}"),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(text = row.label)
                if (row.isBonusOnly) {
                  Text(
                    text = "Bonus (0%)",
                    modifier = Modifier.testTag("subregion_bonus_badge_${row.subRegion.name}"),
                  )
                } else {
                  Text(text = "Delta ${row.deltaPercentLabel}")
                }
              }
              Text(
                text = if (row.isBonusOnly) {
                  "Bonus work: ${row.actualPercentLabel} (0% target · non-penalized)"
                } else {
                  "Actual ${row.actualPercentLabel} / Target ${row.targetPercentLabel}"
                },
              )
              LinearProgressIndicator(
                progress = { row.actualFraction },
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }
      }
    }
  }
}

private fun windowLabel(window: SubRegionWindow): String = when (window) {
  SubRegionWindow.DAYS_7 -> "7d"
  SubRegionWindow.DAYS_42 -> "42d"
  SubRegionWindow.SEASON -> "Season"
}

private fun callerLabel(callerView: SubRegionCallerView): String = when (callerView) {
  SubRegionCallerView.TODAY_HUB -> "Today Hub"
  SubRegionCallerView.CHARACTER_SHEET -> "Character Sheet"
}
