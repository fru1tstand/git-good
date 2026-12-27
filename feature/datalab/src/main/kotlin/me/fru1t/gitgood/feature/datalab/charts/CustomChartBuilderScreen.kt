package me.fru1t.gitgood.feature.datalab.charts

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.ui.ConfirmationDialog
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing

@Composable
fun CustomChartBuilderRoute(
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: CustomChartBuilderViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        CustomChartBuilderUiEffect.NavigateBack -> onNavigateBack()
      }
    }
  }

  CustomChartBuilderContentView(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun CustomChartBuilderContentView(
  state: CustomChartBuilderUiState,
  onEvent: (CustomChartBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("chart_builder_root"),
  ) {
    GitGoodTopHeader(
      title = "Custom Chart Builder",
      onBackClick = { onEvent(CustomChartBuilderUiEvent.CancelClicked) },
      backContentDescription = "Cancel",
      backButtonTestTag = "chart_builder_cancel",
      actions = {
        Button(
          onClick = { onEvent(CustomChartBuilderUiEvent.SaveClicked) },
          enabled = !state.isSaving,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier
            .defaultMinSize(minWidth = 1.dp, minHeight = 36.dp)
            .testTag("chart_builder_save"),
        ) {
          Text(text = "Save", maxLines = 1)
        }
      },
    )

    state.actionErrorMessage?.let { err ->
      OutlinedCard(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 4.dp)
          .testTag("chart_builder_error_banner"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = err, modifier = Modifier.weight(1f))
          TextButton(
            onClick = { onEvent(CustomChartBuilderUiEvent.DismissActionError) },
            modifier = Modifier.testTag("chart_builder_error_dismiss"),
          ) {
            Text(text = "Dismiss")
          }
        }
      }
    }

    StateHost(
      state = state.loadState,
      modifier = Modifier.fillMaxSize(),
      onRetry = { onEvent(CustomChartBuilderUiEvent.RetryLoad) },
    ) { content ->
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .testTag("chart_builder_form_list"),
        contentPadding = PaddingValues(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item(key = "title_and_axis") {
          ChartTitleAndAxisSection(content = content, onEvent = onEvent)
        }

        item(key = "primary_series") {
          SeriesEditorCard(
            title = "Primary Series (Y1 · Max 2 series total)",
            slot = SeriesSlot.PRIMARY,
            series = content.primarySeries,
            availableExercises = content.availableExercises,
            onEvent = onEvent,
          )
        }

        content.secondarySeries?.let { secondary ->
          item(key = "secondary_series") {
            SeriesEditorCard(
              title = "Secondary Series (Y2)",
              slot = SeriesSlot.SECONDARY,
              series = secondary,
              availableExercises = content.availableExercises,
              onEvent = onEvent,
            )
          }
        }

        item(key = "options_and_pin") {
          ChartOptionsSection(content = content, onEvent = onEvent)
        }

        item(key = "live_preview") {
          ChartPreviewSection(preview = content.preview)
        }

        if (content.isEditMode) {
          item(key = "delete_action") {
            OutlinedButton(
              onClick = { onEvent(CustomChartBuilderUiEvent.RequestDeleteClicked) },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("chart_builder_delete"),
            ) {
              Text(text = "Delete Chart")
            }
          }
        }
      }
    }
  }

  if (state.showDeleteConfirm) {
    ConfirmationDialog(
      title = "Delete Custom Chart?",
      body = "This removes the chart from Data Lab and Today Hub.",
      confirmLabel = "Delete",
      isDestructive = true,
      tagPrefix = "chart_builder_delete_dialog",
      onConfirm = { onEvent(CustomChartBuilderUiEvent.ConfirmDeleteClicked) },
      onDismiss = { onEvent(CustomChartBuilderUiEvent.DismissDeleteClicked) },
    )
  }
}
