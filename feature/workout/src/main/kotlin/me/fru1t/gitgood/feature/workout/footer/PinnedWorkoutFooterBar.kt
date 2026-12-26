package me.fru1t.gitgood.feature.workout.footer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.contracts.workout.TimerMode
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * View 6 — Pinned Floating Obsidian Footer pill (`Elapsed` · `Rest/Stopwatch` · `Progress`)
 * with reversible green `DONE!` squish CTA when `state.showDoneButton == true`.
 */
@Composable
fun PinnedWorkoutFooterBar(
  state: FooterUiState,
  onEvent: (FooterUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val pillBorder = when {
    state.isPaused -> colors.resume.copy(alpha = 0.65f)
    state.isDrawerOpen -> colors.xp
    else -> colors.borderStrong
  }
  val isLiveActive = !state.isPaused && state.completedSets > 0
  val liveDotAlpha = rememberFooterLiveDotAlpha(isLive = isLiveActive)
  val statusDotColor = when {
    state.isPaused -> colors.resume
    state.completedSets == 0 -> colors.inkMuted
    else -> colors.commit
  }

  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 10.dp)
      .then(if (state.showDoneButton) Modifier.height(IntrinsicSize.Min) else Modifier),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Surface(
      shape = RoundedCornerShape(GitGoodRadii.lg),
      color = colors.elevated,
      contentColor = colors.inkPrimary,
      border = BorderStroke(1.dp, pillBorder),
      shadowElevation = 12.dp,
      modifier = Modifier
        .weight(1f)
        .heightIn(min = 54.dp)
        .testTag("workout_footer_bar")
        .clickable { onEvent(FooterUiEvent.OpenDrawer) },
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .size(6.dp)
                .graphicsLayer { alpha = liveDotAlpha.value }
                .clip(CircleShape)
                .background(statusDotColor)
                .testTag("workout_footer_status_dot"),
            )
            Text(
              text = if (state.isPaused) "PAUSED" else "ELAPSED",
              style = typography.monoMicro,
              color = colors.inkSecondary,
              textAlign = TextAlign.Center,
              maxLines = 1,
            )
          }
          Text(
            text = state.elapsedFormatted,
            style = typography.monoTitleMd.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold),
            color = colors.inkPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.testTag("workout_footer_elapsed"),
          )
        }

        FooterVerticalDivider()

        val isRestActive = state.timerMode == TimerMode.REST_COUNTDOWN && state.restRemainingMs != null
        val secondaryHeader = when (state.timerMode) {
          TimerMode.REST_COUNTDOWN -> if (isRestActive) "REST" else "REST IDLE"
          TimerMode.STOPWATCH -> "STOPWATCH"
        }
        val secondaryValue = when (state.timerMode) {
          TimerMode.REST_COUNTDOWN -> if (isRestActive) state.restRemainingFormatted else "00:00"
          TimerMode.STOPWATCH -> state.stopwatchFormatted
        }
        Column(
          modifier = Modifier.weight(1f),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = secondaryHeader,
            style = typography.monoMicro,
            color = colors.inkSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
          )
          Text(
            text = secondaryValue,
            style = typography.monoTitleMd.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold),
            color = if (isRestActive) colors.resume else colors.inkSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.testTag("workout_footer_secondary_timer"),
          )
        }

        FooterVerticalDivider()

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(2.dp),
          modifier = Modifier.weight(1f),
        ) {
          Text(
            text = "PROGRESS",
            style = typography.monoMicro,
            color = colors.inkSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
          )
          Text(
            text = "${state.completedSets}/${state.totalSets} sets · ${state.completedReps}r",
            style = typography.monoBodyMd.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            color = colors.inkPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("workout_footer_progress"),
          )
        }
      }
    }

    AnimatedVisibility(
      visible = state.showDoneButton,
      enter = fadeIn() + expandHorizontally(expandFrom = Alignment.End),
      exit = fadeOut() + shrinkHorizontally(shrinkTowards = Alignment.End),
    ) {
      Button(
        onClick = { onEvent(FooterUiEvent.DoneClicked) },
        enabled = !state.isCommitting,
        shape = RoundedCornerShape(GitGoodRadii.lg),
        colors = ButtonDefaults.buttonColors(
          containerColor = colors.commit,
          contentColor = colors.inkInverse,
          disabledContainerColor = colors.commitSoftFill,
          disabledContentColor = colors.inkMuted,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = Modifier
          .fillMaxHeight()
          .heightIn(min = 54.dp)
          .testTag("workout_footer_done_button"),
      ) {
        Text(
          text = if (state.isCommitting) "Saving…" else "DONE! ✓",
          style = typography.titleMd.copy(fontWeight = FontWeight.ExtraBold),
        )
      }
    }
  }
}

@Composable
private fun FooterVerticalDivider() {
  Box(
    modifier = Modifier
      .padding(horizontal = 4.dp)
      .width(1.dp)
      .height(26.dp)
      .background(GitGoodTheme.colors.border),
  )
}

private val FooterPulseEasing = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)
private val FooterOneFloatState: State<Float> = mutableFloatStateOf(1f)

@Composable
private fun rememberFooterLiveDotAlpha(isLive: Boolean): State<Float> {
  if (!isLive) return FooterOneFloatState
  val infinite = rememberInfiniteTransition(label = "footer_live_dot")
  return infinite.animateFloat(
    initialValue = 1f,
    targetValue = 0.45f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1000, easing = FooterPulseEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "footer_live_dot_alpha",
  )
}
