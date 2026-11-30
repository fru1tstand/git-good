package me.fru1t.gitgood.feature.today.picker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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

@Composable
fun TemplatePickerRoute(
  onNavigateToActiveWorkout: () -> Unit,
  onNavigate: (NavRoute) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: TemplatePickerViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        TemplatePickerUiEffect.NavigateToActiveWorkout -> onNavigateToActiveWorkout()
        is TemplatePickerUiEffect.Navigate -> onNavigate(effect.route)
        TemplatePickerUiEffect.NavigateBack -> onNavigateBack()
      }
    }
  }

  TemplatePickerScreenContent(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun TemplatePickerScreenContent(
  state: TemplatePickerUiState,
  onEvent: (TemplatePickerUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("template_picker_root"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "Start Workout")
      TextButton(
        onClick = { onEvent(TemplatePickerUiEvent.CloseClicked) },
        modifier = Modifier.testTag("picker_close_button"),
      ) {
        Text(text = "Close")
      }
    }
    HorizontalDivider()

    StateHost(
      state = state.loadState,
      modifier = Modifier.fillMaxSize(),
      onRetry = { onEvent(TemplatePickerUiEvent.RetryLoad) },
      emptyContent = { emptyState ->
        val content = state.emptyContent
        if (content != null) {
          TemplatePickerBody(
            content = content,
            emptyNotice = emptyState.message,
            onEvent = onEvent,
          )
        } else {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(text = emptyState.message)
            Button(
              onClick = { onEvent(TemplatePickerUiEvent.BlankSlateClicked) },
              modifier = Modifier.testTag("picker_blank_slate_button"),
            ) {
              Text(text = "Blank Slate")
            }
          }
        }
      },
    ) { content ->
      TemplatePickerBody(
        content = content,
        emptyNotice = null,
        onEvent = onEvent,
      )
    }
  }
}
