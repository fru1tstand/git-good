package me.fru1t.gitgood.feature.workout.swap

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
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
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
fun SmartSwapRoute(
  onSwapCompleted: () -> Unit,
  onNavigateToExerciseEditor: (NavRoute.ExerciseEditor) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: SmartSwapViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        SmartSwapUiEffect.SwapCompleted -> onSwapCompleted()
        is SmartSwapUiEffect.Navigate -> {
          if (effect.route is NavRoute.ExerciseEditor) {
            onNavigateToExerciseEditor(effect.route)
          }
        }
        SmartSwapUiEffect.NavigateBack -> onDismiss()
      }
    }
  }

  SmartSwapScreenContent(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun SmartSwapScreenContent(
  state: SmartSwapUiState,
  onEvent: (SmartSwapUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(colors.canvas)
      .testTag("smart_swap_root"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "Smart Swap", style = typography.titleLg, color = colors.inkPrimary)
      TextButton(
        onClick = { onEvent(SmartSwapUiEvent.CloseClicked) },
        modifier = Modifier.testTag("swap_close_button"),
      ) {
        Text(text = "Cancel", style = typography.labelSm, color = colors.inkSecondary)
      }
    }
    HorizontalDivider(color = colors.border)

    val selectedCandidate = state.selectedCandidate
    if (state.step == SmartSwapStep.CONFIRMATION && selectedCandidate != null) {
      Column(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
      ) {
        SmartSwapConfirmationView(
          state = state,
          candidate = selectedCandidate,
          onEvent = onEvent,
        )
      }
    } else {
      SmartSwapSearchBar(
        sourceExerciseName = state.sourceExerciseName,
        searchQuery = state.searchQuery,
        onQueryChanged = { onEvent(SmartSwapUiEvent.SearchQueryChanged(it)) },
      )
      HorizontalDivider(color = colors.border)

      StateHost(
        state = state.loadState,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        onRetry = { onEvent(SmartSwapUiEvent.RetryLoad) },
        emptyContent = { emptyState ->
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            SmartSwapFilterControls(state = state, onEvent = onEvent)
            HorizontalDivider(color = colors.border)
            Text(
              text = emptyState.message,
              style = typography.bodyMd,
              color = colors.inkSecondary,
              modifier = Modifier.testTag("swap_empty_message"),
            )
            if (state.hasActiveFilters) {
              Button(
                onClick = { onEvent(SmartSwapUiEvent.ClearFiltersClicked) },
                shape = RoundedCornerShape(GitGoodRadii.sm),
                colors = ButtonDefaults.buttonColors(containerColor = colors.xp, contentColor = colors.inkInverse),
                modifier = Modifier.testTag("swap_empty_clear_filters"),
              ) { Text(text = "Clear Filters", style = typography.labelSm) }
            }
            if (!state.showHidden) {
              OutlinedButton(
                onClick = { onEvent(SmartSwapUiEvent.ShowHiddenToggled) },
                shape = RoundedCornerShape(GitGoodRadii.sm),
                border = BorderStroke(1.dp, colors.borderStrong),
                colors = ButtonDefaults.outlinedButtonColors(
                  containerColor = colors.interactive,
                  contentColor = colors.inkPrimary,
                ),
                modifier = Modifier.testTag("swap_empty_show_hidden"),
              ) { Text(text = "Show Hidden", style = typography.labelSm) }
            }
            OutlinedButton(
              onClick = { onEvent(SmartSwapUiEvent.CreateNewExerciseClicked) },
              shape = RoundedCornerShape(GitGoodRadii.sm),
              border = BorderStroke(1.dp, colors.xpSoftBorder),
              colors = ButtonDefaults.outlinedButtonColors(
                containerColor = colors.xpSoftFill,
                contentColor = colors.xpHi,
              ),
              modifier = Modifier.testTag("swap_empty_create_exercise"),
            ) { Text(text = "+ Create New Exercise", style = typography.labelSm) }
          }
        },
      ) { content ->
        LazyColumn(
          modifier = Modifier.fillMaxSize().testTag("swap_candidates_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          item(key = "filter_controls") {
            SmartSwapFilterControls(state = state, onEvent = onEvent)
          }
          items(content.candidates, key = { it.exerciseId }) { candidate ->
            SmartSwapCandidateCard(
              candidate = candidate,
              onClick = { onEvent(SmartSwapUiEvent.CandidateSelected(candidate.exerciseId)) },
            )
          }
        }
      }
    }
  }
}
