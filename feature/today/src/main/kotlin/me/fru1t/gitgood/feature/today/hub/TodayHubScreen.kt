package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SettingsSection
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.components.LocalWormholeTransitionController
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.WormholeTransitionKind
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
fun TodayHubRoute(
  onNavigate: (NavRoute) -> Unit,
  modifier: Modifier = Modifier,
  returnedBodyweightCheckinXp: Int? = null,
  onConsumeBodyweightCheckinXp: () -> Unit = {},
  viewModel: TodayHubViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val lifecycleOwner = LocalLifecycleOwner.current
  val wormholeController = LocalWormholeTransitionController.current

  LaunchedEffect(returnedBodyweightCheckinXp, viewModel) {
    val xp = returnedBodyweightCheckinXp ?: return@LaunchedEffect
    onConsumeBodyweightCheckinXp()
    viewModel.onEvent(TodayHubUiEvent.BodyweightCheckinXpReturned(xp))
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_START) {
        viewModel.onEvent(TodayHubUiEvent.OnForeground)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(viewModel, wormholeController) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is TodayHubUiEffect.Navigate -> {
          val wormholeKind = effect.wormholeKind ?: resolveTodayWormholeKind(effect.route)
          if (wormholeKind != null && wormholeController != null) {
            wormholeController.trigger(wormholeKind) { onNavigate(effect.route) }
          } else {
            onNavigate(effect.route)
          }
        }
      }
    }
  }

  TodayHubContentView(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

private fun resolveTodayWormholeKind(route: NavRoute): WormholeTransitionKind? = when (route) {
  is NavRoute.TemplatePicker -> WormholeTransitionKind.START_WORKOUT
  NavRoute.ActiveWorkout -> WormholeTransitionKind.RESUME_WORKOUT
  is NavRoute.StaleDraftModal -> WormholeTransitionKind.FAST_FORWARD
  is NavRoute.Debrief -> if (route.mode == DebriefLaunchMode.PENDING_LOOTBOX) {
    WormholeTransitionKind.DEBRIEF
  } else {
    null
  }
  else -> null
}

@Composable
fun TodayHubContentView(
  state: TodayHubUiState,
  onEvent: (TodayHubUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(colors.canvas)
      .testTag("today_hub_root"),
  ) {
    val catchUpError = state.catchUpErrorMessage
    if (catchUpError != null) {
      ObsidianCard(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 4.dp)
          .testTag("today_catchup_error_banner"),
        containerColor = colors.legendarySoftFill,
        borderColor = colors.legendarySoftBorder,
        cornerRadius = GitGoodRadii.md,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Catch-up issue: $catchUpError",
            style = typography.bodyMd,
            color = colors.legendaryHi,
            modifier = Modifier.weight(1f),
          )
          TextButton(
            onClick = { onEvent(TodayHubUiEvent.RetryCatchUp) },
            modifier = Modifier
              .heightIn(min = 44.dp)
              .testTag("today_catchup_retry"),
          ) {
            Text(
              text = "Retry",
              style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
              color = colors.xpHi,
            )
          }
        }
      }
    }

    val actionError = state.actionErrorMessage
    if (actionError != null) {
      ObsidianCard(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 4.dp)
          .testTag("today_action_error_banner"),
        containerColor = colors.destructiveSoftFill,
        borderColor = colors.destructiveSoftBorder,
        cornerRadius = GitGoodRadii.md,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = actionError,
            style = typography.bodyMd,
            color = colors.inkPrimary,
            modifier = Modifier.weight(1f),
          )
          TextButton(
            onClick = { onEvent(TodayHubUiEvent.DismissActionError) },
            modifier = Modifier
              .heightIn(min = 44.dp)
              .testTag("today_action_error_dismiss"),
          ) {
            Text(
              text = "Dismiss",
              style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
              color = colors.xpHi,
            )
          }
        }
      }
    }

    StateHost(
      state = state.loadState,
      modifier = Modifier.fillMaxSize(),
      onRetry = { onEvent(TodayHubUiEvent.RetryObserve) },
      emptyContent = { emptyState ->
        val content = state.emptyContent
        if (content != null) {
          TodayHubBody(
            content = content,
            emptyMessage = emptyState.message,
            heldXpBaseline = state.heldBodyweightXpBaseline,
            pendingXpAward = state.pendingBodyweightXpAward,
            onEvent = onEvent,
          )
        } else {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(text = emptyState.message, style = typography.bodyMd, color = colors.inkSecondary)
            Button(
              onClick = { onEvent(TodayHubUiEvent.PrimaryWorkoutActionClicked) },
              colors = ButtonDefaults.buttonColors(
                containerColor = colors.commit,
                contentColor = colors.inkInverse,
              ),
              shape = RoundedCornerShape(GitGoodRadii.md),
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("today_empty_start_workout"),
            ) {
              Text(text = emptyState.actionLabel ?: "Start Workout", style = typography.titleMd)
            }
          }
        }
      },
      errorContent = { errorState ->
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = errorState.message,
            style = typography.bodyMd,
            color = colors.inkPrimary,
            modifier = Modifier.testTag("today_error_message"),
          )
          Button(
            onClick = { onEvent(TodayHubUiEvent.RetryObserve) },
            colors = ButtonDefaults.buttonColors(
              containerColor = colors.xp,
              contentColor = colors.inkInverse,
            ),
            shape = RoundedCornerShape(GitGoodRadii.md),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("state_error_retry"),
          ) {
            Text(text = errorState.retryLabel ?: "Retry", style = typography.titleMd)
          }
          OutlinedButton(
            onClick = {
              onEvent(
                TodayHubUiEvent.SpokeClicked(
                  NavRoute.Settings(focusSection = SettingsSection.DATA_PORTABILITY),
                ),
              )
            },
            border = BorderStroke(1.dp, colors.borderStrong),
            shape = RoundedCornerShape(GitGoodRadii.md),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("today_error_restore_settings"),
          ) {
            Text(
              text = "Restore in Settings",
              style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
              color = colors.inkPrimary,
            )
          }
        }
      },
    ) { content ->
      TodayHubBody(
        content = content,
        emptyMessage = null,
        heldXpBaseline = state.heldBodyweightXpBaseline,
        pendingXpAward = state.pendingBodyweightXpAward,
        onEvent = onEvent,
      )
    }
  }
}
