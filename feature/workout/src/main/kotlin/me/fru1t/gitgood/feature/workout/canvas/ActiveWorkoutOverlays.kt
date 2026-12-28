package me.fru1t.gitgood.feature.workout.canvas

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.workout.entry.SetAttributesPopover
import me.fru1t.gitgood.feature.workout.entry.SetEntryOverlayState
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent
import me.fru1t.gitgood.feature.workout.entry.SetMetricEditorModal
import me.fru1t.gitgood.feature.workout.entry.SetNoteModal
import me.fru1t.gitgood.feature.workout.footer.ActiveSessionFooterDrawer
import me.fru1t.gitgood.feature.workout.footer.BackPauseConfirmationDialog
import me.fru1t.gitgood.feature.workout.footer.DiscardWorkoutConfirmationDialog
import me.fru1t.gitgood.feature.workout.footer.FooterUiEvent

/** System Back handlers guarding View 5 focus flow and closing active View 6/7 overlays cleanly. */
@Composable
internal fun ActiveWorkoutBackHandlers(
  state: ActiveWorkoutUiState,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
) {
  BackHandler(enabled = state.entryOverlay !is SetEntryOverlayState.None) {
    onEvent(ActiveWorkoutUiEvent.Entry(SetEntryUiEvent.Dismiss))
  }
  BackHandler(enabled = state.footerState.isDiscardConfirmVisible) {
    onEvent(ActiveWorkoutUiEvent.Footer(FooterUiEvent.DismissDiscardConfirm))
  }
  BackHandler(enabled = state.footerState.isDrawerOpen && !state.footerState.isDiscardConfirmVisible) {
    onEvent(ActiveWorkoutUiEvent.Footer(FooterUiEvent.CloseDrawer))
  }
  BackHandler(enabled = state.footerState.isPauseDialogVisible) {
    onEvent(ActiveWorkoutUiEvent.Footer(FooterUiEvent.DismissPauseDialog))
  }
  val shouldGuardRootBack = (state.loadState is UiLoadState.Success || state.isBlankSlateDraft) &&
    state.entryOverlay is SetEntryOverlayState.None &&
    !state.footerState.isDrawerOpen &&
    !state.footerState.isPauseDialogVisible &&
    !state.footerState.isDiscardConfirmVisible
  BackHandler(enabled = shouldGuardRootBack) {
    onEvent(ActiveWorkoutUiEvent.SystemBackPressed)
  }
}

/** Transient inline error/status banner displayed at top of the workout canvas. */
@Composable
internal fun WorkoutStatusBanner(
  message: String,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Surface(
    color = colors.elevated,
    contentColor = colors.inkPrimary,
    shape = RoundedCornerShape(GitGoodRadii.sm),
    border = BorderStroke(1.dp, colors.xpSoftBorder),
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 6.dp)
      .testTag("workout_status_banner"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = message,
        style = typography.labelSm,
        color = colors.inkPrimary,
        modifier = Modifier.weight(1f),
      )
      TextButton(
        onClick = { onEvent(ActiveWorkoutUiEvent.DismissStatusMessage) },
        modifier = Modifier.testTag("workout_status_dismiss"),
      ) { Text("Dismiss", style = typography.labelSm, color = colors.xpHi) }
    }
  }
}

/** Hosts View 6 (Drawer / Back Pause / Discard Dialogs) and View 7 (Metric / Attributes / Note) overlays. */
@Composable
internal fun ActiveWorkoutOverlayHost(
  state: ActiveWorkoutUiState,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
) {
  when (val overlay = state.entryOverlay) {
    SetEntryOverlayState.None -> Unit
    is SetEntryOverlayState.MetricEditor -> SetMetricEditorModal(
      state = overlay,
      onEvent = { onEvent(ActiveWorkoutUiEvent.Entry(it)) },
    )
    is SetEntryOverlayState.AttributesPopover -> SetAttributesPopover(
      state = overlay,
      onEvent = { onEvent(ActiveWorkoutUiEvent.Entry(it)) },
    )
    is SetEntryOverlayState.NoteEditor -> SetNoteModal(
      state = overlay,
      onEvent = { onEvent(ActiveWorkoutUiEvent.Entry(it)) },
    )
  }
  if (state.footerState.isDrawerOpen) {
    ActiveSessionFooterDrawer(
      state = state.footerState,
      onEvent = { onEvent(ActiveWorkoutUiEvent.Footer(it)) },
    )
  }
  if (state.footerState.isPauseDialogVisible) {
    BackPauseConfirmationDialog(
      onConfirmPause = { onEvent(ActiveWorkoutUiEvent.Footer(FooterUiEvent.PauseAndReturnToHub)) },
      onConfirmComplete = { onEvent(ActiveWorkoutUiEvent.Footer(FooterUiEvent.DoneClicked)) },
      onDismiss = { onEvent(ActiveWorkoutUiEvent.Footer(FooterUiEvent.DismissPauseDialog)) },
      isCommitting = state.footerState.isCommitting,
    )
  }
  if (state.footerState.isDiscardConfirmVisible) {
    DiscardWorkoutConfirmationDialog(
      onConfirmDiscard = { onEvent(ActiveWorkoutUiEvent.Footer(FooterUiEvent.ConfirmDiscardWorkout)) },
      onDismiss = { onEvent(ActiveWorkoutUiEvent.Footer(FooterUiEvent.DismissDiscardConfirm)) },
    )
  }
}
