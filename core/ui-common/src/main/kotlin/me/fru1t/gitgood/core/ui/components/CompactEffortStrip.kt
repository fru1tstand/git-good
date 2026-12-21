package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Plain-English intensity tier for the `0..10` Session Effort slider. */
fun effortIntensityLabel(effortValue: Float): String {
  val clamped = effortValue.coerceIn(0f, 10f)
  return when {
    clamped < 3.0f -> "Recovery"
    clamped < 6.0f -> "Steady"
    clamped < 8.5f -> "Hard Push"
    else -> "All-Out"
  }
}

/** Default percentage overload delta preview for an effort value on `0..10` centered at `5.0`. */
fun defaultOverloadDeltaPct(effortValue: Float): Float =
  (effortValue.coerceIn(0f, 10f) - 5.0f) * 2.5f

/** Default approximate RIR readout for an effort value on `0..10`. */
fun defaultEstimatedRir(effortValue: Float): Int =
  ((10.0f - effortValue.coerceIn(0f, 10f)) * 0.5f).roundToInt().coerceIn(0, 5)

/**
 * Compact Session Effort (`0–10`) control strip shared by View 5 (`Draft` top bar) and
 * View 6 (Footer Drawer).
 *
 * Displays the plain-English intensity band, `+X.X% · ~Y RIR` summary, 1-tap `Sets: 3` <->
 * `Sets: Auto` toggle pill, and a conditional `↺ Auto` reset pill visible only when manual
 * field pins exist.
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
  val clampedEffort = effortValue.coerceIn(0f, 10f)
  val intensityLabel = effortIntensityLabel(clampedEffort)
  val deltaPct = overloadDeltaPct ?: defaultOverloadDeltaPct(clampedEffort)
  val rir = estimatedRir ?: defaultEstimatedRir(clampedEffort)

  val bandAccent = when (intensityLabel) {
    "Recovery" -> colors.deload
    "Steady" -> colors.commit
    "Hard Push" -> colors.resume
    else -> colors.cardio
  }
  val deltaSign = if (deltaPct >= 0f) "+" else ""
  val summaryText = String.format(Locale.US, "%s%.1f%% · ~%d RIR", deltaSign, deltaPct, rir)

  ObsidianCard(
    modifier = modifier.fillMaxWidth().testTag(tagPrefix),
    containerColor = colors.elevated,
    borderColor = colors.borderStrong,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Session Effort",
            style = typography.labelSm,
            color = colors.inkPrimary,
          )
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.full),
            color = colors.softFill(bandAccent, alpha = 0.16f),
            border = BorderStroke(1.dp, colors.softBorder(bandAccent, alpha = 0.42f)),
            modifier = Modifier
              .semantics(mergeDescendants = true) {}
              .testTag("${tagPrefix}_intensity"),
          ) {
            Text(
              text = intensityLabel,
              style = typography.micro,
              color = bandAccent,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }
        Text(
          text = summaryText,
          style = typography.monoLabelSm,
          color = colors.inkSecondary,
          modifier = Modifier.testTag("${tagPrefix}_summary"),
        )
      }

      Slider(
        value = clampedEffort,
        onValueChange = onEffortChange,
        onValueChangeFinished = onEffortChangeFinished,
        valueRange = 0f..10f,
        colors = SliderDefaults.colors(
          thumbColor = bandAccent,
          activeTrackColor = bandAccent,
          inactiveTrackColor = colors.interactive,
        ),
        modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_slider"),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        EffortActionPill(
          label = if (isFixedThreeSets) "Sets: 3" else "Sets: Auto",
          onClick = onToggleSetCountMode,
          containerColor = if (isFixedThreeSets) colors.interactive else colors.xpSoftFill,
          borderColor = if (isFixedThreeSets) colors.borderStrong else colors.xpSoftBorder,
          contentColor = if (isFixedThreeSets) colors.inkPrimary else colors.xpHi,
          modifier = Modifier.testTag("${tagPrefix}_set_mode_toggle"),
        )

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
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(GitGoodRadii.full),
    color = containerColor,
    border = BorderStroke(1.dp, borderColor),
    modifier = modifier,
  ) {
    Text(
      text = label,
      style = GitGoodTheme.typography.monoLabelSm,
      color = contentColor,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
    )
  }
}
