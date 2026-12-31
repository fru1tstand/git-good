package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import me.fru1t.gitgood.core.model.EffectiveLoad
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.ui.NumpadMode
import me.fru1t.gitgood.core.ui.NumpadValidationResult
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.PaceUnit
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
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
  isAnchorManual: Boolean = false,
  onResetAnchorToEffort: () -> Unit = {},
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
  val liveEffLabel = if (state.isBodyweightRelative &&
    state.bwEffKg != null &&
    state.anchorDimension == AnchorDimension.WEIGHT
  ) {
    val parsedAnchor = if (anchorText.isBlank()) 0.0 else {
      (NumpadValidator.validate(anchorText, NumpadMode.ANCHOR_DECIMAL, state.allowNegativeAnchor) as? NumpadValidationResult.Valid)?.value
    }
    parsedAnchor?.let { raw ->
      val effKg = EffectiveLoad.computeTotal(
        rawInputSi = SiConversions.inputToSi(raw, state.stationSnapshot.inputUnit),
        pulleyRatio = state.stationSnapshot.pulleyRatio,
        implementCount = state.stationSnapshot.implementCount,
        baseWeightSi = state.stationSnapshot.baseWeightSi,
        bodyweightFraction = state.bodyweightFraction,
        bwEffKg = state.bwEffKg,
      )
      "(${UnitFormatters.formatWeight(effKg, state.unitSystem)})"
    }
  } else null
  val bwPrefix = if (state.bodyweightFraction >= 0.999) {
    "BW"
  } else {
    "${(state.bodyweightFraction * 100.0).let { kotlin.math.round(it).toInt() }.coerceIn(1, 99)}% BW"
  }

  ObsidianCard(
    modifier = modifier.fillMaxWidth(),
    containerColor = colors.card,
    borderColor = colors.border,
    borderWidth = 1.dp,
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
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
          MetricEffortStatusBadge(
            isCompleted = state.isCompleted,
            isTier0Uncalibrated = state.predictionTier == 0 && state.plannedAnchor == null,
            isManual = isAnchorManual,
            onResetToEffort = onResetAnchorToEffort,
            tagPrefix = "entry_anchor",
          )
          if (state.allowNegativeAnchor) {
            SmallChipButton(
              icon = GitGoodIconType.PLUS_MINUS,
              contentDescription = "Toggle sign",
              onClick = onToggleAnchorSign,
              modifier = Modifier.testTag("entry_load_sign_toggle"),
            )
          }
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
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (largeStep != null && largeStep != fineStep) {
          val lgLabel = "${NumpadValidator.formatNumber(largeStep)}$stepSuffix"
          StepperSquareButton(
            label = "−$lgLabel",
            onClick = { onStep(-largeStep) },
            modifier = Modifier.testTag("entry_load_large_minus"),
          )
        }
        StepperSquareButton(
          label = "−$stepLabel",
          onClick = { onStep(-fineStep) },
          modifier = Modifier.testTag("entry_load_minus"),
        )
        BoxWithConstraints(
          modifier = Modifier.weight(1f),
          contentAlignment = Alignment.Center,
        ) {
          val fontSizing = resolveAnchorFontSizing(
            anchorText = anchorText,
            isBodyweightRelative = state.isBodyweightRelative,
            bodyweightFraction = state.bodyweightFraction,
            isWeightDimension = state.anchorDimension == AnchorDimension.WEIGHT,
            unitDisplay = unitDisplay,
            availableWidthDp = maxWidth.value,
          )
          val anchorTransform = remember(
            state.isBodyweightRelative,
            state.bodyweightFraction,
            state.anchorDimension,
            unitDisplay,
            colors.inkSecondary,
            fontSizing.bwPrefixSp,
            fontSizing.unitSp,
          ) {
            AnchorUnitVisualTransformation(
              isBodyweightRelative = state.isBodyweightRelative,
              bodyweightFraction = state.bodyweightFraction,
              anchorDimension = state.anchorDimension,
              unitDisplay = unitDisplay,
              unitColor = colors.inkSecondary,
              bwPrefixFontSize = fontSizing.bwPrefixSp,
              unitFontSize = fontSizing.unitSp,
            )
          }
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val tapInteraction = remember { MutableInteractionSource() }
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier
                .padding(vertical = 2.dp)
                .clickable(
                  interactionSource = tapInteraction,
                  indication = null,
                ) {
                  anchorFocusRequester.requestFocus()
                  keyboardController?.show()
                },
            ) {
              InlineMetricNumericField(
                value = anchorText,
                onValueChange = onAnchorTextChange,
                keyboardType = KeyboardType.Decimal,
                allowNegative = state.allowNegativeAnchor,
                allowColonTime = isTimeAnchor,
                placeholder = if (state.isBodyweightRelative && state.anchorDimension == AnchorDimension.WEIGHT) bwPrefix else "—",
                visualTransformation = anchorTransform,
                textStyle = typography.monoDisplayLg.copy(
                  fontSize = fontSizing.numberSp,
                  fontWeight = FontWeight.ExtraBold,
                ),
                focusRequester = anchorFocusRequester,
                modifier = Modifier
                  .widthIn(min = 56.dp, max = if (isTimeAnchor) 120.dp else 148.dp)
                  .testTag("entry_field_anchor"),
              )
            }
            liveEffLabel?.let { eff ->
              Text(
                text = eff,
                style = typography.monoMicro,
                color = colors.inkMuted,
                modifier = Modifier
                  .padding(top = 2.dp)
                  .testTag("entry_bw_eff_hint"),
              )
            }
          }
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
            modifier = Modifier.testTag("entry_load_large_plus"),
          )
        }
      }
    }
  }
}
