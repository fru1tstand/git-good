package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.PaceUnit
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Flanked Load / Pace / Duration / Intensity stepper card for View 7 Metric Editor. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MetricLoadStepperCard(
  state: SetEntryOverlayState.MetricEditor,
  anchorText: String,
  paceUnit: PaceUnit,
  onPaceUnitChanged: (PaceUnit) -> Unit,
  onStep: (Double) -> Unit,
  onAnchorTextChange: (String) -> Unit,
  onToggleAnchorSign: () -> Unit = {},
  onOpenNumpad: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val isTimeAnchor = state.anchorDimension == AnchorDimension.DURATION ||
    state.anchorDimension == AnchorDimension.SPEED
  val fineStep = if (isTimeAnchor && state.incrementStep <= 2.5) {
    if (state.anchorDimension == AnchorDimension.SPEED) 5.0 else 15.0
  } else {
    state.incrementStep
  }
  val largeStep = if (isTimeAnchor) {
    if (state.anchorDimension == AnchorDimension.SPEED) 30.0 else 60.0
  } else {
    state.largeIncrementStep
  }
  val stepSuffix = if (isTimeAnchor) "s" else ""
  val stepLabel = "${NumpadValidator.formatNumber(fineStep)}$stepSuffix"
  val anchorFocusRequester = remember { FocusRequester() }
  val unitDisplay = if (state.anchorDimension == AnchorDimension.SPEED) {
    paceUnit.shortLabel
  } else {
    state.anchorUnitLabel
  }

  ObsidianCard(
    modifier = modifier.fillMaxWidth(),
    containerColor = colors.card,
    borderColor = colors.border,
    borderWidth = 1.dp,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${state.anchorDimension.name} ($unitDisplay)",
          style = typography.monoLabelSm.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
          color = colors.inkSecondary,
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (state.isBodyweightRelative) {
            Text(
              text = SetEntryUiMapper.formatBodyweightFractionBadge(state.bodyweightFraction),
              style = typography.monoMicro,
              color = colors.xpHi,
              modifier = Modifier.testTag("entry_bw_fraction_badge"),
            )
          }
          if (state.allowNegativeAnchor) {
            SmallChipButton(
              label = "±",
              onClick = onToggleAnchorSign,
              modifier = Modifier.testTag("entry_load_sign_toggle"),
            )
          }
          SmallChipButton(
            label = if (isTimeAnchor) "Pad" else "Keypad",
            onClick = onOpenNumpad,
            modifier = Modifier.testTag("entry_open_numpad_anchor"),
          )
        }
      }

      if (state.anchorDimension == AnchorDimension.SPEED) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          PaceUnit.entries.forEach { unit ->
            val selected = unit == paceUnit
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
              Surface(
                onClick = {
                  focusManager.clearFocus()
                  keyboardController?.hide()
                  onPaceUnitChanged(unit)
                },
                shape = RoundedCornerShape(GitGoodRadii.full),
                color = if (selected) colors.xpSoftFill else colors.interactive,
                border = BorderStroke(1.dp, if (selected) colors.xp else colors.border),
                modifier = Modifier.testTag("entry_pace_unit_${unit.name}"),
              ) {
                Text(
                  text = unit.label,
                  style = typography.monoLabelSm,
                  color = if (selected) colors.xpHi else colors.inkSecondary,
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                )
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (largeStep != null && largeStep != fineStep) {
          val lgLabel = "${NumpadValidator.formatNumber(largeStep)}$stepSuffix"
          StepperSquareButton(
            label = "−$lgLabel",
            onClick = { onStep(-largeStep) },
            compact = true,
            modifier = Modifier.testTag("entry_load_large_minus"),
          )
        }
        StepperSquareButton(
          label = "−$stepLabel",
          onClick = { onStep(-fineStep) },
          modifier = Modifier.testTag("entry_load_minus"),
        )
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .weight(1f)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
          InlineMetricNumericField(
            value = anchorText,
            onValueChange = onAnchorTextChange,
            keyboardType = KeyboardType.Decimal,
            allowNegative = state.allowNegativeAnchor,
            allowColonTime = isTimeAnchor,
            textStyle = typography.monoDisplayLg.copy(
              fontSize = 30.sp,
              fontWeight = FontWeight.ExtraBold,
            ),
            focusRequester = anchorFocusRequester,
            modifier = Modifier
              .widthIn(min = 56.dp, max = if (isTimeAnchor) 104.dp else 88.dp)
              .testTag("entry_field_anchor"),
          )
          Text(
            text = unitDisplay,
            style = typography.labelSm,
            color = colors.inkSecondary,
          )
        }
        StepperSquareButton(
          label = "+$stepLabel",
          onClick = { onStep(fineStep) },
          modifier = Modifier.testTag("entry_load_plus"),
        )
        if (largeStep != null && largeStep != fineStep) {
          val lgLabel = "${NumpadValidator.formatNumber(largeStep)}$stepSuffix"
          StepperSquareButton(
            label = "+$lgLabel",
            onClick = { onStep(largeStep) },
            compact = true,
            modifier = Modifier.testTag("entry_load_large_plus"),
          )
        }
      }
    }
  }
}
