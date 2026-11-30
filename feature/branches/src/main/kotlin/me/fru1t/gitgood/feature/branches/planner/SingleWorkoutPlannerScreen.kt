package me.fru1t.gitgood.feature.branches.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.StateHost

@Composable
fun SingleWorkoutPlannerRoute(
  onNavigate: (NavRoute) -> Unit,
  onTemplateSaved: (templateId: String) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: SingleWorkoutPlannerViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is SingleWorkoutPlannerUiEffect.Navigate -> onNavigate(effect.route)
        is SingleWorkoutPlannerUiEffect.TemplateSaved -> onTemplateSaved(effect.templateId)
        SingleWorkoutPlannerUiEffect.NavigateBack -> onBack()
      }
    }
  }

  SingleWorkoutPlannerScreenContent(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun SingleWorkoutPlannerScreenContent(
  state: SingleWorkoutPlannerUiState,
  onEvent: (SingleWorkoutPlannerUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("planner_root"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TextButton(
        onClick = { onEvent(SingleWorkoutPlannerUiEvent.BackClicked) },
        modifier = Modifier.testTag("planner_back_button"),
      ) {
        Text(text = "Back")
      }
      Text(text = "Competing Workout Planner")
      Text(text = "")
    }
    HorizontalDivider()

    val actionError = state.actionError
    if (actionError != null) {
      PlannerBannerCard(
        message = actionError,
        tag = "planner_action_error",
        onDismiss = { onEvent(SingleWorkoutPlannerUiEvent.DismissActionError) },
      )
    }

    val statusMessage = state.statusMessage
    if (statusMessage != null) {
      PlannerBannerCard(
        message = statusMessage,
        tag = "planner_status_message",
        onDismiss = { onEvent(SingleWorkoutPlannerUiEvent.DismissStatusMessage) },
      )
    }

    StateHost(
      state = state.loadState,
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
      onRetry = { onEvent(SingleWorkoutPlannerUiEvent.RetryInitialLoad) },
    ) { content ->
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .testTag("planner_scroll_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item(key = "constraints") {
          PlannerConstraintsCard(
            content = content,
            onEvent = onEvent,
          )
        }

        item(key = "display_mode") {
          PlannerDisplayModeSelector(
            selectedMode = content.displayMode,
            onSelect = { onEvent(SingleWorkoutPlannerUiEvent.DisplayModeChanged(it)) },
          )
        }

        item(key = "competing_plans") {
          CompetingPlansContainer(
            content = content,
            isSubmitting = state.isSubmitting,
            onEvent = onEvent,
          )
        }
      }
    }
  }

  val dialogState = state.saveTemplateDialog
  if (dialogState != null) {
    SavePlanAsTemplateDialog(
      state = dialogState,
      onNameChanged = { onEvent(SingleWorkoutPlannerUiEvent.SaveTemplateNameChanged(it)) },
      onConfirm = { onEvent(SingleWorkoutPlannerUiEvent.ConfirmSaveAsTemplate) },
      onDismiss = { onEvent(SingleWorkoutPlannerUiEvent.DismissSaveAsTemplate) },
    )
  }
}

@Composable
private fun PlannerBannerCard(
  message: String,
  tag: String,
  onDismiss: () -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 6.dp)
      .testTag(tag),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = message, modifier = Modifier.weight(1f))
      TextButton(onClick = onDismiss) {
        Text(text = "Dismiss")
      }
    }
  }
}

@Composable
private fun PlannerDisplayModeSelector(
  selectedMode: PlannerDisplayMode,
  onSelect: (PlannerDisplayMode) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("planner_display_mode_row"),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    val labels = mapOf(
      PlannerDisplayMode.SIDE_BY_SIDE to "Side-by-Side",
      PlannerDisplayMode.LOCAL_ONLY to "Local Only",
      PlannerDisplayMode.AI_ONLY to "Gemini AI",
    )
    PlannerDisplayMode.entries.forEach { mode ->
      FilterChip(
        selected = selectedMode == mode,
        onClick = { onSelect(mode) },
        label = { Text(text = labels[mode] ?: mode.name) },
        modifier = Modifier.testTag("planner_mode_${mode.name}"),
      )
    }
  }
}

@Composable
private fun CompetingPlansContainer(
  content: SingleWorkoutPlannerContent,
  isSubmitting: Boolean,
  onEvent: (SingleWorkoutPlannerUiEvent) -> Unit,
) {
  when (content.displayMode) {
    PlannerDisplayMode.LOCAL_ONLY -> {
      LocalPlanPanelCard(
        localPlanState = content.localPlanState,
        isSubmitting = isSubmitting,
        onEvent = onEvent,
      )
    }

    PlannerDisplayMode.AI_ONLY -> {
      GeminiPlanPanelCard(
        geminiState = content.geminiPlanState,
        isSubmitting = isSubmitting,
        onEvent = onEvent,
      )
    }

    PlannerDisplayMode.SIDE_BY_SIDE -> {
      BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (maxWidth >= 600.dp) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("planner_side_by_side_row"),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
          ) {
            LocalPlanPanelCard(
              localPlanState = content.localPlanState,
              isSubmitting = isSubmitting,
              onEvent = onEvent,
              modifier = Modifier.weight(1f),
            )
            GeminiPlanPanelCard(
              geminiState = content.geminiPlanState,
              isSubmitting = isSubmitting,
              onEvent = onEvent,
              modifier = Modifier.weight(1f),
            )
          }
        } else {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("planner_side_by_side_column"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            LocalPlanPanelCard(
              localPlanState = content.localPlanState,
              isSubmitting = isSubmitting,
              onEvent = onEvent,
            )
            GeminiPlanPanelCard(
              geminiState = content.geminiPlanState,
              isSubmitting = isSubmitting,
              onEvent = onEvent,
            )
          }
        }
      }
    }
  }
}
