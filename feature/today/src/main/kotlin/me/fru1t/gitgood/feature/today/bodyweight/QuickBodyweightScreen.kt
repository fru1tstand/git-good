package me.fru1t.gitgood.feature.today.bodyweight

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
fun QuickBodyweightRoute(
  onBodyweightSaved: (recordId: String, awardedCheckinXp: Int) -> Unit,
  onDismiss: (BodyweightCallerContext) -> Unit,
  onShowToast: (String) -> Unit,
  modifier: Modifier = Modifier,
  viewModel: QuickBodyweightViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is QuickBodyweightUiEffect.ShowCheckinXpToast -> {
          onShowToast("+${effect.xpAwarded} XP Bodyweight Check-In")
        }

        is QuickBodyweightUiEffect.SaveCompleted -> {
          onBodyweightSaved(effect.recordId, effect.awardedCheckinXp)
        }

        is QuickBodyweightUiEffect.Dismissed -> {
          onDismiss(effect.callerContext)
        }
      }
    }
  }

  QuickBodyweightModalContent(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun QuickBodyweightModalContent(
  state: QuickBodyweightUiState,
  onEvent: (QuickBodyweightUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val title = when (val load = state.loadState) {
    is UiLoadState.Success -> if (load.data.isEditMode) "Edit Bodyweight" else "Log Bodyweight"
    else -> "Log Bodyweight"
  }
  var dismissSignal by remember { mutableIntStateOf(0) }

  BackHandler(enabled = true) {
    dismissSignal++
  }

  ModalScrimScaffold(
    title = title,
    dismissBehavior = ScrimDismissBehavior.CANCEL,
    dismissAsCloseIcon = true,
    dismissLabel = "Cancel",
    dismissSignal = dismissSignal,
    onDismiss = { onEvent(QuickBodyweightUiEvent.DismissClicked) },
    modifier = modifier.testTag("bodyweight_modal"),
  ) {
    StateHost(
      state = state.loadState,
      onRetry = { onEvent(QuickBodyweightUiEvent.RetryLoad) },
    ) { content ->
      QuickBodyweightForm(
        content = content,
        onEvent = onEvent,
      )
    }
  }
}

@Composable
private fun QuickBodyweightForm(
  content: QuickBodyweightContent,
  onEvent: (QuickBodyweightUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("bodyweight_form"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    QuickBodyweightTrendCard(content = content)

    BodyweightInputCard(
      content = content,
      onEvent = onEvent,
    )

    content.weightError?.let { error ->
      Text(
        text = error,
        style = typography.labelSm,
        color = colors.destructive,
        modifier = Modifier.testTag("bodyweight_weight_error"),
      )
    }

    DateControlCard(
      content = content,
      onEvent = onEvent,
    )

    content.dateError?.let { error ->
      Text(
        text = error,
        style = typography.labelSm,
        color = colors.destructive,
        modifier = Modifier.testTag("bodyweight_date_error"),
      )
    }

    content.saveError?.let { error ->
      ObsidianCard(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("bodyweight_save_error"),
        containerColor = colors.destructiveSoftFill,
        borderColor = colors.destructiveSoftBorder,
        cornerRadius = GitGoodRadii.sm,
        contentPadding = PaddingValues(10.dp),
      ) {
        Text(text = error, style = typography.labelSm, color = colors.destructive)
      }
    }

    Button(
      onClick = { onEvent(QuickBodyweightUiEvent.SaveClicked) },
      enabled = !content.isSaving,
      shape = RoundedCornerShape(GitGoodRadii.md),
      colors = ButtonDefaults.buttonColors(
        containerColor = colors.commit,
        contentColor = colors.inkInverse,
        disabledContainerColor = colors.interactive,
        disabledContentColor = colors.inkMuted,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .height(48.dp)
        .testTag("bodyweight_save_button"),
    ) {
      Text(
        text = if (content.isSaving) "Logging…" else "Log",
        style = typography.titleMd,
      )
    }
  }
}
