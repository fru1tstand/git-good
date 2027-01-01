package me.fru1t.gitgood.feature.workout.scrim

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.workout.entry.SetAttributesPopover
import me.fru1t.gitgood.feature.workout.entry.SetEntryOverlayState
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent
import me.fru1t.gitgood.feature.workout.entry.SetMetricEditorModal

@Composable
fun ExerciseScrimRoute(
  draftExerciseId: String,
  onDismiss: () -> Unit,
  onOpenStationPresetSheet: (StationSheetMode, String) -> Unit,
  onOpenExerciseEditor: (exerciseId: String, isMidWorkout: Boolean) -> Unit,
  onOpenBodyweightModal: (BodyweightCallerContext) -> Unit,
  onOpenSmartSwap: (draftSetId: String, defaultSameFamilyOnly: Boolean) -> Unit,
  onShowToast: (String) -> Unit,
  modifier: Modifier = Modifier,
  onGoToSessionEffort: () -> Unit = {},
  viewModel: ExerciseScrimViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(draftExerciseId) {
    viewModel.onEvent(ExerciseScrimUiEvent.LoadExercise(draftExerciseId))
  }

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        ExerciseScrimUiEffect.Dismissed -> onDismiss()
        is ExerciseScrimUiEffect.OpenStationPresetSheet ->
          onOpenStationPresetSheet(effect.mode, effect.draftExerciseId)
        is ExerciseScrimUiEffect.OpenExerciseEditor ->
          onOpenExerciseEditor(effect.exerciseId, effect.isMidWorkout)
        is ExerciseScrimUiEffect.OpenBodyweightModal -> onOpenBodyweightModal(effect.callerContext)
        is ExerciseScrimUiEffect.OpenSmartSwap ->
          onOpenSmartSwap(effect.draftSetId, effect.defaultSameFamilyOnly)
        is ExerciseScrimUiEffect.ShowToast -> onShowToast(effect.message)
      }
    }
  }

  ExerciseScrimScreenContent(
    state = state,
    onEvent = viewModel::onEvent,
    onGoToSessionEffort = onGoToSessionEffort,
    modifier = modifier,
  )
}

@Composable
fun ExerciseScrimScreenContent(
  state: ExerciseScrimUiState,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
  modifier: Modifier = Modifier,
  onGoToSessionEffort: () -> Unit = {},
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val successContent = (state.loadState as? UiLoadState.Success)?.data
  var dismissSignal by remember { mutableIntStateOf(0) }

  BackHandler(enabled = true) {
    if (successContent != null && successContent.activeSetOverlay !is SetEntryOverlayState.None) {
      onEvent(ExerciseScrimUiEvent.SetEntry(SetEntryUiEvent.Dismiss))
    } else {
      dismissSignal++
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    ModalScrimScaffold(
      dismissBehavior = ScrimDismissBehavior.SAVE,
      showDismissButton = false,
      dismissSignal = dismissSignal,
      onDismiss = { onEvent(ExerciseScrimUiEvent.DismissScrimClicked) },
      modifier = Modifier.testTag("exercise_scrim_root"),
      header = {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = successContent?.title ?: "Exercise Details",
              style = typography.titleLg,
              color = colors.inkPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            successContent?.customSectionTitle?.let { slotTitle ->
              Text(
                text = "Slot: $slotTitle",
                style = typography.monoLabelSm,
                color = colors.xpHi,
                modifier = Modifier.testTag("scrim_custom_section_title"),
              )
            }
          }
          if (successContent != null) {
            val replaceEnabled = successContent.firstIncompleteSetId != null
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
              Surface(
                onClick = { onEvent(ExerciseScrimUiEvent.ReplaceExerciseClicked) },
                enabled = replaceEnabled,
                shape = RoundedCornerShape(GitGoodRadii.sm),
                color = if (replaceEnabled) colors.xpSoftFill else colors.interactive.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, if (replaceEnabled) colors.xpSoftBorder else colors.border),
                modifier = Modifier
                  .padding(start = 8.dp)
                  .testTag("scrim_replace_button"),
              ) {
                Text(
                  text = "Replace",
                  style = typography.bodyMd.copy(fontWeight = FontWeight.Bold),
                  color = if (replaceEnabled) colors.xpHi else colors.inkMuted,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
              }
            }
          }
        }
      },
    ) {
      StateHost(
        state = state.loadState,
        onRetry = { onEvent(ExerciseScrimUiEvent.RetryLoad) },
      ) { content ->
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          content.bannerMessage?.let { msg ->
            ObsidianCard(
              containerColor = colors.card,
              borderColor = colors.xpSoftBorder,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
              modifier = Modifier.fillMaxWidth().testTag("scrim_banner"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(msg, style = typography.bodyMd, color = colors.inkPrimary, modifier = Modifier.weight(1f))
                if (content.pendingUndoToken != null) {
                  TextButton(
                    onClick = { onEvent(ExerciseScrimUiEvent.UndoDeleteSet) },
                    modifier = Modifier.testTag("scrim_undo_delete_button"),
                  ) { Text("Undo", style = typography.bodyMd.copy(fontWeight = FontWeight.Bold), color = colors.xpHi) }
                }
                TextButton(
                  onClick = { onEvent(ExerciseScrimUiEvent.ClearBanner) },
                  modifier = Modifier.testTag("scrim_banner_dismiss"),
                ) { Text("Dismiss", style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold), color = colors.inkSecondary) }
              }
            }
          }

          ScrimHeaderControlsSection(content = content, onEvent = onEvent)
          HorizontalDivider(color = colors.border)
          ScrimSetBuilderSection(
            content = content,
            onEvent = onEvent,
            onGoToSessionEffort = onGoToSessionEffort,
          )
          HorizontalDivider(color = colors.border)
          ScrimLowerContextSection(content = content, onEvent = onEvent)
        }
      }
    }

    when (val overlay = successContent?.activeSetOverlay ?: SetEntryOverlayState.None) {
      SetEntryOverlayState.None -> Unit
      is SetEntryOverlayState.MetricEditor -> SetMetricEditorModal(
        state = overlay,
        onEvent = { onEvent(ExerciseScrimUiEvent.SetEntry(it)) },
        onGoToSessionEffort = onGoToSessionEffort,
      )
      is SetEntryOverlayState.AttributesPopover -> SetAttributesPopover(
        state = overlay,
        onEvent = { onEvent(ExerciseScrimUiEvent.SetEntry(it)) },
      )
    }
  }
}
