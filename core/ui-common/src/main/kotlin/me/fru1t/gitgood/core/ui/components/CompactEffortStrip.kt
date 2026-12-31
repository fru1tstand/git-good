package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Holistic plain-English intensity tier for the discrete `0..6` Session Effort slider. */
fun effortIntensityLabel(effortValue: Float): String =
  EffortLevelSpec.resolve(effortValue.roundToInt()).label

/** Default percentage overload delta preview for an effort value on `0..6` centered at `2` (Maintaining). */
fun defaultOverloadDeltaPct(effortValue: Float): Float =
  EffortLevelSpec.resolve(effortValue.roundToInt()).overloadPercent

/** Default approximate RIR readout for an effort value on `0..6`. */
fun defaultEstimatedRir(effortValue: Float): Int =
  EffortLevelSpec.resolve(effortValue.roundToInt()).estimatedRir.roundToInt().coerceIn(0, 5)

/**
 * Discrete Session Effort (`0–6`) setup strip shared by View 5 (`Draft` top bar) and View 6
 * (Footer Drawer), collapsing into a dimmed one-line `Hold to Unlock` bar once [isLocked] is true.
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
  isLocked: Boolean = false,
  onLockAndApply: (() -> Unit)? = null,
  onDismissEffort: (() -> Unit)? = null,
  onUnlockEffort: (() -> Unit)? = null,
  tagPrefix: String = "effort_strip",
) {
  val discrete = EffortLevelSpec.clamp(effortValue.roundToInt())
  val spec = EffortLevelSpec.resolve(discrete)
  val intensityLabel = spec.label
  val deltaPct = overloadDeltaPct ?: spec.overloadPercent
  val deltaSign = if (deltaPct >= 0f) "+" else ""
  val deltaFormatted = String.format(Locale.US, "%s%.1f%%", deltaSign, deltaPct)

  AnimatedContent(
    targetState = isLocked,
    modifier = modifier.fillMaxWidth().testTag(tagPrefix),
    transitionSpec = {
      if (targetState) {
        // Immediate collapse when locking Effort so metric pop propagation starts immediately.
        EnterTransition.None togetherWith ExitTransition.None
      } else {
        (fadeIn(tween(180)) + expandVertically(tween(200)))
          .togetherWith(fadeOut(tween(140)) + shrinkVertically(tween(180)))
      }
    },
    label = "compact_effort_lock_transition",
  ) { locked ->
    if (locked) {
      LockedCompactEffortCard(
        intensityLabel = intensityLabel,
        deltaFormatted = deltaFormatted,
        onUnlockEffort = onUnlockEffort,
        tagPrefix = tagPrefix,
      )
    } else {
      UnlockedCompactEffortCard(
        spec = spec,
        deltaFormatted = deltaFormatted,
        estimatedRirOverride = estimatedRir,
        onEffortChange = onEffortChange,
        onEffortChangeFinished = if (onLockAndApply == null) onEffortChangeFinished else null,
        isFixedThreeSets = isFixedThreeSets,
        onToggleSetCountMode = onToggleSetCountMode,
        hasManualPins = hasManualPins,
        onResetManualPins = onResetManualPins,
        onLockAndApply = onLockAndApply,
        onDismissEffort = onDismissEffort,
        tagPrefix = tagPrefix,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnlockedCompactEffortCard(
  spec: EffortLevelSpec,
  deltaFormatted: String,
  estimatedRirOverride: Int?,
  onEffortChange: (Float) -> Unit,
  onEffortChangeFinished: (() -> Unit)?,
  isFixedThreeSets: Boolean,
  onToggleSetCountMode: () -> Unit,
  hasManualPins: Boolean,
  onResetManualPins: () -> Unit,
  onLockAndApply: (() -> Unit)?,
  onDismissEffort: (() -> Unit)?,
  tagPrefix: String,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val haptic = LocalHapticFeedback.current
  val discrete = spec.tick
  val isToFailure = spec.isToFailure

  var lastDiscrete by remember { mutableIntStateOf(discrete) }
  LaunchedEffect(discrete) { lastDiscrete = discrete }

  // Read strictly inside graphicsLayer so Robolectric waitForIdle() never loops on composition reads.
  val shakeOffsetState = if (isToFailure) {
    rememberInfiniteTransition(label = "effort_failure_shake").animateFloat(
      initialValue = -2.5f,
      targetValue = 2.5f,
      animationSpec = infiniteRepeatable(tween(85, easing = LinearEasing), RepeatMode.Reverse),
      label = "effort_failure_shake_dp",
    )
  } else {
    null
  }

  val bandAccent = when (discrete) {
    0 -> colors.deload
    1 -> colors.xp
    2 -> colors.commit
    3 -> colors.commitHi
    4 -> colors.resume
    5 -> colors.cardio
    else -> colors.destructive
  }
  val rirLabel = if (estimatedRirOverride != null && !isToFailure) {
    "~$estimatedRirOverride RIR"
  } else {
    spec.rirDisplayLabel
  }
  val summaryText = buildAnnotatedString {
    withStyle(SpanStyle(color = bandAccent, fontWeight = FontWeight.Bold)) { append(deltaFormatted) }
    withStyle(SpanStyle(color = colors.inkSecondary)) { append(" · ") }
    if (isToFailure) {
      withStyle(SpanStyle(color = colors.destructive, fontWeight = FontWeight.Bold)) { append(rirLabel) }
    } else {
      withStyle(SpanStyle(color = colors.inkSecondary)) { append(rirLabel) }
    }
  }

  ObsidianCard(
    modifier = Modifier.fillMaxWidth(),
    containerColor = colors.elevated,
    borderColor = if (isToFailure) colors.destructiveSoftBorder else colors.borderStrong,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
      EffortHeaderRow(
        intensityLabel = spec.label,
        bandAccent = bandAccent,
        shakeOffsetDp = shakeOffsetState?.value,
        tagPrefix = tagPrefix,
      )

      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Slider(
          value = discrete.toFloat(),
          onValueChange = { raw ->
            val snapped = EffortLevelSpec.clamp(raw.roundToInt())
            if (snapped != lastDiscrete) {
              lastDiscrete = snapped
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onEffortChange(snapped.toFloat())
          },
          onValueChangeFinished = onEffortChangeFinished,
          valueRange = EffortLevelSpec.MIN.toFloat()..EffortLevelSpec.MAX.toFloat(),
          steps = 5,
          colors = SliderDefaults.colors(
            thumbColor = bandAccent,
            activeTrackColor = bandAccent,
            inactiveTrackColor = colors.interactive,
            activeTickColor = colors.canvas.copy(alpha = 0.55f),
            inactiveTickColor = colors.inkMuted.copy(alpha = 0.55f),
          ),
          modifier = Modifier.fillMaxWidth().height(30.dp).testTag("${tagPrefix}_slider"),
        )
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = summaryText,
          style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
          modifier = Modifier.testTag("${tagPrefix}_summary"),
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          EffortActionPill(
            label = if (isFixedThreeSets) "Working sets: 3" else "Working sets: Auto",
            onClick = onToggleSetCountMode,
            containerColor = if (isFixedThreeSets) colors.interactive else colors.xpSoftFill,
            borderColor = if (isFixedThreeSets) colors.borderStrong else colors.xpSoftBorder,
            contentColor = if (isFixedThreeSets) colors.inkPrimary else colors.xpHi,
            modifier = Modifier.testTag("${tagPrefix}_set_mode_toggle"),
          )
          if (hasManualPins) {
            EffortActionPill(
              label = "↺ Reset Manual",
              onClick = onResetManualPins,
              containerColor = colors.xpSoftFill,
              borderColor = colors.xpSoftBorder,
              contentColor = colors.xpHi,
              modifier = Modifier.testTag("${tagPrefix}_reset_pins"),
            )
          }
        }
      }

      UnlockedEffortInstructionAndCta(
        onDismissEffort = onDismissEffort,
        onLockAndApply = onLockAndApply,
        tagPrefix = tagPrefix,
      )
    }
  }
}
