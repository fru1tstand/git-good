package me.fru1t.gitgood.feature.workout.canvas

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.workout.footer.PinnedWorkoutFooterBar

/**
 * Stateful route wrapper for View 5 (Active Workout Canvas), hosting View 6 (Footer/Drawer/Back Dialog)
 * and View 7 (Inline Entry/Attributes/Note). Headerless focus screen on `surface.canvas`.
 */
@Composable
fun ActiveWorkoutScreen(
  onNavigate: (NavRoute) -> Unit,
  modifier: Modifier = Modifier,
  onOpenExerciseScrim: (String) -> Unit = {},
  scrollToEffortNonce: Int = 0,
  selectedExerciseIdFlow: Flow<String?> = emptyFlow(),
  onConsumeSelectedExerciseId: () -> Unit = {},
  bodyweightSavedFlow: Flow<Boolean?> = emptyFlow(),
  onConsumeBodyweightSaved: () -> Unit = {},
  viewModel: ActiveWorkoutViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val listState = rememberLazyListState()
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  LaunchedEffect(scrollToEffortNonce) {
    if (scrollToEffortNonce > 0) {
      listState.animateScrollToItem(1)
    }
  }

  val notificationLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    viewModel.onEvent(ActiveWorkoutUiEvent.NotificationPermissionResult(granted))
  }

  LaunchedEffect(selectedExerciseIdFlow) {
    selectedExerciseIdFlow.collect { exerciseId ->
      if (!exerciseId.isNullOrBlank()) {
        viewModel.onEvent(ActiveWorkoutUiEvent.OnExerciseSelected(exerciseId))
        onConsumeSelectedExerciseId()
      }
    }
  }

  LaunchedEffect(bodyweightSavedFlow) {
    bodyweightSavedFlow.collect { saved ->
      if (saved == true) {
        viewModel.onEvent(ActiveWorkoutUiEvent.RetryObserve)
        onConsumeBodyweightSaved()
      }
    }
  }

  LaunchedEffect(viewModel, context) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is ActiveWorkoutUiEffect.NavigateTo -> onNavigate(effect.route)
        is ActiveWorkoutUiEffect.OpenExerciseScrim -> onOpenExerciseScrim(effect.draftExerciseId)
        is ActiveWorkoutUiEffect.ScrollToSet -> {
          val idx = computeFlatListKeys(uiState).indexOf("set_${effect.setId}")
          if (idx >= 0) listState.animateScrollToItem(idx)
        }
        is ActiveWorkoutUiEffect.ShowUndoDeleteSnackbar -> {
          scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val res = snackbarHostState.showSnackbar(
              message = effect.message,
              actionLabel = "Undo",
              duration = SnackbarDuration.Short,
            )
            if (res == SnackbarResult.ActionPerformed) {
              viewModel.onEvent(ActiveWorkoutUiEvent.UndoDeleteSet)
            } else {
              viewModel.onEvent(ActiveWorkoutUiEvent.DismissUndoDelete)
            }
          }
        }
        ActiveWorkoutUiEffect.RequestNotificationPermission -> {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
              context,
              Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        }
      }
    }
  }

  ActiveWorkoutContent(
    state = uiState,
    onEvent = viewModel::onEvent,
    listState = listState,
    snackbarHostState = snackbarHostState,
    modifier = modifier,
  )
}

/** Stateless, previewable, and Robolectric-testable View 5–7 container. */
@Composable
fun ActiveWorkoutContent(
  state: ActiveWorkoutUiState,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
  listState: LazyListState = rememberLazyListState(),
  snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
  ActiveWorkoutBackHandlers(state = state, onEvent = onEvent)

  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val scope = rememberCoroutineScope()
  val success = (state.loadState as? UiLoadState.Success)?.data
  val isCurrentSetVisible by remember(success?.nextUncompletedSetId, listState) {
    derivedStateOf {
      val nextId = success?.nextUncompletedSetId ?: return@derivedStateOf true
      val key = "set_$nextId"
      listState.layoutInfo.visibleItemsInfo.any { it.key == key }
    }
  }

  Box(modifier = modifier.fillMaxSize().testTag("workout_canvas_root")) {
    Surface(
      modifier = Modifier.fillMaxSize(),
      color = colors.canvas,
      contentColor = colors.inkPrimary,
    ) {
      Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        if (state.statusMessage != null) {
          WorkoutStatusBanner(message = state.statusMessage, onEvent = onEvent)
        }
        StateHost(
          state = state.loadState,
          modifier = Modifier.weight(1f).fillMaxWidth(),
          onRetry = { onEvent(ActiveWorkoutUiEvent.RetryObserve) },
          onEmptyAction = {
            if (state.isBlankSlateDraft) {
              onEvent(ActiveWorkoutUiEvent.AddExerciseClicked)
            } else {
              onEvent(ActiveWorkoutUiEvent.ReturnToHubWhenMissing)
            }
          },
          emptyContent = if (state.isBlankSlateDraft) {
            { empty ->
              BlankSlateWorkoutContent(
                message = empty.message,
                footerState = state.footerState,
                onEvent = onEvent,
              )
            }
          } else {
            null
          },
        ) { content ->
          ActiveWorkoutSetList(content = content, state = state, listState = listState, onEvent = onEvent)
        }
      }
    }

    Column(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .navigationBarsPadding(),
    ) {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.testTag("workout_snackbar_host"),
      )
      if (state.loadState is UiLoadState.Success || state.isBlankSlateDraft) {
        val showJump = success?.nextUncompletedSetId != null &&
          !isCurrentSetVisible &&
          !state.footerState.showDoneButton &&
          !state.footerState.isDrawerOpen
        if (showJump) {
          Box(
            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
            contentAlignment = Alignment.Center,
          ) {
            Surface(
              onClick = { onEvent(ActiveWorkoutUiEvent.JumpToCurrentSetClicked) },
              shape = RoundedCornerShape(GitGoodRadii.full),
              color = colors.elevated,
              border = BorderStroke(1.dp, colors.xpSoftBorder),
              shadowElevation = 8.dp,
              modifier = Modifier.testTag("workout_jump_to_current_set"),
            ) {
              Text(
                text = "↑ Jump to current set",
                style = typography.monoLabelSm,
                color = colors.xpHi,
                modifier = Modifier.padding(PaddingValues(horizontal = 14.dp, vertical = 7.dp)),
              )
            }
          }
        }
        PinnedWorkoutFooterBar(
          state = state.footerState,
          onEvent = { onEvent(ActiveWorkoutUiEvent.Footer(it)) },
        )
      }
    }

    ActiveWorkoutOverlayHost(
      state = state,
      onEvent = onEvent,
      onGoToSessionEffort = { scope.launch { listState.animateScrollToItem(1) } },
    )
  }
}
