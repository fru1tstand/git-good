package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Plain-English intensity tier for the discrete `0..10` Session Effort slider. */
fun effortIntensityLabel(effortValue: Float): String =
  when (effortValue.roundToInt().coerceIn(0, 10)) {
    in 0..2 -> "Recovery"
    in 3..5 -> "Steady"
    in 6..8 -> "Hard Push"
    9 -> "All-Out"
    else -> "To Failure"
  }

/** Default percentage overload delta preview for an effort value on `0..10` centered at `5.0`. */
fun defaultOverloadDeltaPct(effortValue: Float): Float =
  (effortValue.coerceIn(0f, 10f) - 5.0f) * 2.5f

/** Default approximate RIR readout for an effort value on `0..10`. */
fun defaultEstimatedRir(effortValue: Float): Int =
  ((10.0f - effortValue.coerceIn(0f, 10f)) * 0.5f).roundToInt().coerceIn(0, 5)

/**
 * Compact discrete Session Effort (`0–10`) control strip shared by View 5 (`Draft` top bar) and
 * View 6 (Footer Drawer).
 *
 * Displays the plain-English intensity band (shaking red `"To Failure"` at 10), inline `Sets: 3`
 * <-> `Sets: Auto` & conditional `↺ Auto` pills, discrete snapped `0..10` slider, and summary.
 */
@Composable
fun CompactEffortStrip(
  effortValue: Float,
  onEffortChange: (Float) -> Unit,
  isFixedThreeSets: Boolean,
  onToggleSetCountMode: () -> Unit,
  hasManualPins: Boolean,
  onResetManualPins: () -> Unit,
  modifier: Modifier = Modifier,
  onEffortChangeFinished: (() -> Unit)? = null,
  overloadDeltaPct: Float? = null,
  estimatedRir: Int? = null,
  tagPrefix: String = "effort_strip",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val haptic = LocalHapticFeedback.current
  val discrete = effortValue.coerceIn(0f, 10f).roundToInt()
  val clampedEffort = discrete.toFloat()
  val isToFailure = discrete == 10
  val intensityLabel = effortIntensityLabel(clampedEffort)
  val deltaPct = overloadDeltaPct ?: defaultOverloadDeltaPct(clampedEffort)
  val rir = estimatedRir ?: defaultEstimatedRir(clampedEffort)

  var lastDiscrete by remember { mutableIntStateOf(discrete) }
  LaunchedEffect(discrete) { lastDiscrete = discrete }

  // Read strictly inside graphicsLayer so Robolectric waitForIdle() never loops on composition reads.
  val shakeOffsetState = if (isToFailure) {
    rememberInfiniteTransition(label = "effort_failure_shake").animateFloat(
      initialValue = -2.5f,
      targetValue = 2.5f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 85, easing = LinearEasing),
        repeatMode = RepeatMode.Reverse,
      ),
      label = "effort_failure_shake_dp",
    )
  } else {
    null
  }

  val bandAccent = when (discrete) {
    in 0..2 -> colors.deload
    in 3..5 -> colors.commit
    in 6..8 -> colors.resume
    9 -> colors.cardio
    else -> colors.destructive
  }
  val deltaSign = if (deltaPct >= 0f) "+" else ""
  val deltaFormatted = String.format(Locale.US, "%s%.1f%%", deltaSign, deltaPct)
  val summaryText = buildAnnotatedString {
    withStyle(SpanStyle(color = bandAccent, fontWeight = FontWeight.Bold)) {
      append(deltaFormatted)
    }
    withStyle(SpanStyle(color = colors.inkSecondary)) {
      append(" · ")
    }
    if (isToFailure) {
      withStyle(SpanStyle(color = colors.destructive, fontWeight = FontWeight.Bold)) {
        append("To Failure")
      }
    } else {
      withStyle(SpanStyle(color = colors.inkSecondary)) {
        append("~$rir RIR")
      }
    }
  }

  ObsidianCard(
    modifier = modifier.fillMaxWidth().testTag(tagPrefix),
    containerColor = colors.elevated,
    borderColor = if (isToFailure) colors.destructiveSoftBorder else colors.borderStrong,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Session Effort",
            style = typography.bodyMd.copy(fontWeight = FontWeight.Bold),
            color = colors.inkPrimary,
            maxLines = 1,
          )
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.full),
            color = colors.softFill(bandAccent, alpha = 0.16f),
            border = BorderStroke(1.dp, colors.softBorder(bandAccent, alpha = 0.45f)),
            modifier = Modifier
              .graphicsLayer {
                if (shakeOffsetState != null) {
                  translationX = shakeOffsetState.value.dp.toPx()
                }
              }
              .semantics(mergeDescendants = true) {}
              .testTag("${tagPrefix}_intensity"),
          ) {
            Text(
              text = intensityLabel,
              style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
              color = bandAccent,
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (hasManualPins) {
            EffortActionPill(
              label = "↺ Auto",
              onClick = onResetManualPins,
              containerColor = colors.legendarySoftFill,
              borderColor = colors.legendarySoftBorder,
              contentColor = colors.legendaryHi,
              modifier = Modifier.testTag("${tagPrefix}_reset_pins"),
            )
          }
          EffortActionPill(
            label = if (isFixedThreeSets) "Sets: 3" else "Sets: Auto",
            onClick = onToggleSetCountMode,
            containerColor = if (isFixedThreeSets) colors.interactive else colors.xpSoftFill,
            borderColor = if (isFixedThreeSets) colors.borderStrong else colors.xpSoftBorder,
            contentColor = if (isFixedThreeSets) colors.inkPrimary else colors.xpHi,
            modifier = Modifier.testTag("${tagPrefix}_set_mode_toggle"),
          )
        }
      }

      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Slider(
          value = clampedEffort,
          onValueChange = { raw ->
            val snapped = raw.roundToInt().coerceIn(0, 10)
            if (snapped != lastDiscrete) {
              lastDiscrete = snapped
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onEffortChange(snapped.toFloat())
          },
          onValueChangeFinished = onEffortChangeFinished,
          valueRange = 0f..10f,
          steps = 9,
          colors = SliderDefaults.colors(
            thumbColor = bandAccent,
            activeTrackColor = bandAccent,
            inactiveTrackColor = colors.interactive,
            activeTickColor = colors.canvas.copy(alpha = 0.55f),
            inactiveTickColor = colors.inkMuted.copy(alpha = 0.55f),
          ),
          modifier = Modifier
            .fillMaxWidth()
            .height(30.dp)
            .testTag("${tagPrefix}_slider"),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = summaryText,
          style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
          modifier = Modifier.testTag("${tagPrefix}_summary"),
        )
        Text(
          text = if (hasManualPins) "● Pinned targets held" else "Tap any target to pin",
          style = typography.monoMicro,
          color = colors.inkMuted,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun EffortActionPill(
  label: String,
  onClick: () -> Unit,
  containerColor: Color,
  borderColor: Color,
  contentColor: Color,
  modifier: Modifier = Modifier,
) {
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Surface(
      onClick = onClick,
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = containerColor,
      border = BorderStroke(1.dp, borderColor),
      modifier = modifier,
    ) {
      Text(
        text = label,
        style = GitGoodTheme.typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
        color = contentColor,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      )
    }
  }
}
