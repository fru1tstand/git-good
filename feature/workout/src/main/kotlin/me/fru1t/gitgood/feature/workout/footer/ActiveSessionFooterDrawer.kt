package me.fru1t.gitgood.feature.workout.footer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.TimerMode
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.components.CompactEffortStrip
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianActionButton
import me.fru1t.gitgood.core.ui.components.ObsidianActionButtonDefaults
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private val DrawerSlideUpEasing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private const val DRAWER_SLIDE_UP_MS = 240

/**
 * View 6 — Active Session Footer Drawer exposing [CompactEffortStrip] (`Session Effort 0–6`,
 * `Sets: 3 / Auto`, conditional `↺ Auto`), Rest/Stopwatch controls, and side-by-side
 * `Discard Workout` + `Finish Early`.
 */
@Composable
fun ActiveSessionFooterDrawer(
  state: FooterUiState,
  onEvent: (FooterUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val density = LocalDensity.current
  val slideOffsetPx = remember(density) { with(density) { 28.dp.toPx() } }
  val contentSlide = remember { Animatable(0f) }
  var sliderPosition by remember(state.effortSlider) {
    mutableFloatStateOf(state.effortSlider.toFloat())
  }

  LaunchedEffect(Unit) {
    contentSlide.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = DRAWER_SLIDE_UP_MS, easing = DrawerSlideUpEasing),
    )
  }

  ModalScrimScaffold(
    title = "Session Controls",
    onDismiss = { onEvent(FooterUiEvent.CloseDrawer) },
    dismissBehavior = ScrimDismissBehavior.CLOSE,
    modifier = modifier.testTag("workout_footer_drawer"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .graphicsLayer { translationY = (1f - contentSlide.value) * slideOffsetPx }
        .testTag("footer_drawer_content"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      CompactEffortStrip(
      effortValue = sliderPosition,
      onEffortChange = { sliderPosition = it },
      isFixedThreeSets = state.setCountMode == DraftSetCountMode.FIXED_3,
      onToggleSetCountMode = { onEvent(FooterUiEvent.ToggleSetCountMode) },
      hasManualPins = state.hasManualPins,
      onResetManualPins = { onEvent(FooterUiEvent.ResetManualPins) },
      isLocked = state.isEffortLocked,
      onLockAndApply = {
        onEvent(FooterUiEvent.LockAndApplyEffortGoal(EffortLevelSpec.clamp(sliderPosition.roundToInt())))
        onEvent(FooterUiEvent.CloseDrawer)
      },
      onDismissEffort = { onEvent(FooterUiEvent.DismissEffortCard) },
      onUnlockEffort = { onEvent(FooterUiEvent.UnlockEffortSlider) },
      tagPrefix = "footer_drawer_effort",
    )

    ObsidianCard(
      modifier = Modifier.fillMaxWidth(),
      containerColor = colors.card,
      borderColor = colors.border,
      contentPadding = PaddingValues(12.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f),
          ) {
            val restSelected = state.timerMode == TimerMode.REST_COUNTDOWN
            TimerModePill(
              icon = GitGoodIconType.TIMER,
              label = "Rest Timer",
              selected = restSelected,
              onClick = { onEvent(FooterUiEvent.SelectTimerMode(TimerMode.REST_COUNTDOWN)) },
              modifier = Modifier.testTag("footer_drawer_mode_rest"),
            )
            TimerModePill(
              icon = GitGoodIconType.STOPWATCH,
              label = "Stopwatch",
              selected = !restSelected,
              onClick = { onEvent(FooterUiEvent.SelectTimerMode(TimerMode.STOPWATCH)) },
              modifier = Modifier.testTag("footer_drawer_mode_stopwatch"),
            )
          }

          val isRestMode = state.timerMode == TimerMode.REST_COUNTDOWN
          val isRestActive = isRestMode && state.restRemainingMs != null
          Text(
            text = if (isRestMode) state.restRemainingFormatted else state.stopwatchFormatted,
            style = typography.monoTitleMd,
            color = if (isRestActive) colors.resume else colors.inkPrimary,
            modifier = Modifier.testTag(
              if (isRestMode) "footer_drawer_rest_readout" else "footer_drawer_stopwatch_readout",
            ),
          )
        }

        if (state.timerMode == TimerMode.REST_COUNTDOWN) {
          val restActive = state.restRemainingMs != null
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ObsidianActionButton(
              label = "−30s",
              onClick = { onEvent(FooterUiEvent.AdjustRestSeconds(-30)) },
              enabled = restActive,
              colors = ObsidianActionButtonDefaults.secondary(),
              cornerRadius = GitGoodRadii.sm,
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
              useMonospace = true,
              modifier = Modifier.weight(1f).testTag("footer_drawer_rest_minus_30"),
            )
            ObsidianActionButton(
              label = "+30s",
              onClick = { onEvent(FooterUiEvent.AdjustRestSeconds(30)) },
              enabled = restActive,
              colors = ObsidianActionButtonDefaults.secondary(),
              cornerRadius = GitGoodRadii.sm,
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
              useMonospace = true,
              modifier = Modifier.weight(1f).testTag("footer_drawer_rest_plus_30"),
            )
            ObsidianActionButton(
              label = "Skip",
              onClick = { onEvent(FooterUiEvent.SkipRest) },
              enabled = restActive,
              colors = ObsidianActionButtonDefaults.secondary(
                contentColor = colors.legendaryHi,
                borderColor = colors.legendarySoftBorder,
              ),
              cornerRadius = GitGoodRadii.sm,
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
              modifier = Modifier.weight(1f).testTag("footer_drawer_rest_skip"),
            )
          }
          if (!restActive) {
            ObsidianActionButton(
              label = "Start Manual Rest",
              onClick = { onEvent(FooterUiEvent.StartManualRest) },
              colors = ObsidianActionButtonDefaults.softAccent(
                containerColor = colors.resumeSoftFill,
                contentColor = colors.resumeHi,
                borderColor = colors.resumeSoftBorder,
              ),
              cornerRadius = GitGoodRadii.sm,
              modifier = Modifier.fillMaxWidth().testTag("footer_drawer_rest_start"),
            )
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ObsidianActionButton(
              label = if (state.stopwatchRunning) "Pause" else "Start",
              onClick = { onEvent(FooterUiEvent.ToggleStopwatch) },
              colors = ObsidianActionButtonDefaults.softAccent(
                containerColor = colors.xpSoftFill,
                contentColor = colors.xpHi,
                borderColor = colors.xpSoftBorder,
              ),
              cornerRadius = GitGoodRadii.sm,
              modifier = Modifier.weight(1f).testTag("footer_drawer_stopwatch_toggle"),
            )
            ObsidianActionButton(
              label = "Reset",
              onClick = { onEvent(FooterUiEvent.ResetStopwatch) },
              colors = ObsidianActionButtonDefaults.secondary(
                contentColor = colors.inkSecondary,
              ),
              cornerRadius = GitGoodRadii.sm,
              modifier = Modifier.weight(1f).testTag("footer_drawer_stopwatch_reset"),
            )
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ObsidianActionButton(
        label = "Discard Workout",
        onClick = { onEvent(FooterUiEvent.RequestDiscardWorkout) },
        colors = ObsidianActionButtonDefaults.destructiveSoft(),
        cornerRadius = GitGoodRadii.sm,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        modifier = Modifier.weight(1f).testTag("footer_drawer_discard"),
      )

      ObsidianActionButton(
        label = if (state.isCommitting) "Committing…" else "Finish Early",
        onClick = { onEvent(FooterUiEvent.FinishEarlyClicked) },
        enabled = state.canFinishEarly && !state.isCommitting,
        colors = ObsidianActionButtonDefaults.softAccent(
          containerColor = colors.commitSoftFill,
          contentColor = colors.commitHi,
          borderColor = colors.commitSoftBorder,
          disabledContainerColor = colors.card,
        ),
        cornerRadius = GitGoodRadii.sm,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        modifier = Modifier.weight(1f).testTag("footer_drawer_finish_early"),
      )
    }
    }
  }
}
