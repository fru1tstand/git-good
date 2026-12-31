package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Flanked Achieved Reactive (Reps / mm:ss Duration / Distance / Cycles or L/R) card. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MetricReactiveStepperCard(
  state: SetEntryOverlayState.MetricEditor,
  reactiveText: String,
  leftText: String,
  rightText: String,
  reactiveMinText: String,
  reactiveMaxText: String,
  isLrChained: Boolean,
  effortPreviewLine: String?,
  onStepSingle: (Int) -> Unit,
  onSelectPreset: (Int) -> Unit,
  onReactiveTextChange: (String) -> Unit,
  onStepLeft: (Int) -> Unit,
  onStepRight: (Int) -> Unit,
  onLeftTextChange: (String) -> Unit,
  onRightTextChange: (String) -> Unit,
  onReactiveMinChange: (String) -> Unit,
  onReactiveMaxChange: (String) -> Unit,
  onToggleLrChain: () -> Unit = {},
  onToggleLrSplit: () -> Unit = {},
  isReactiveManual: Boolean = false,
  onSelectReactiveEffort: () -> Unit = {},
  onSelectReactiveManual: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val isDuration = state.reactiveDimension == ReactiveDimension.DURATION
  val fineDelta = if (isDuration) 15 else 1
  val fineLabel = if (isDuration) "15s" else ""
  val isTier0Uncalibrated = state.predictionTier == 0 && state.plannedAnchor == null
  val keyboardController = LocalSoftwareKeyboardController.current

  if (!state.isCompleted && !state.isWarmup && !state.isEffortLocked && !isReactiveManual) {
    SetMetricReactiveRangeSection(
      state = state,
      reactiveMinText = reactiveMinText,
      reactiveMaxText = reactiveMaxText,
      isReactiveManual = false,
      isTier0Uncalibrated = isTier0Uncalibrated,
      effortPreviewLine = effortPreviewLine,
      onMinChange = onReactiveMinChange,
      onMaxChange = onReactiveMaxChange,
      onSelectReactiveEffort = onSelectReactiveEffort,
      onSelectReactiveManual = onSelectReactiveManual,
      onToggleLrSplit = onToggleLrSplit,
      modifier = modifier,
    )
    return
  }

  if (state.isUnilateralSplit) {
    UnilateralReactiveCard(
      state = state,
      leftText = leftText,
      rightText = rightText,
      isDuration = isDuration,
      fineDelta = fineDelta,
      fineLabel = fineLabel,
      isLrChained = isLrChained,
      isTier0Uncalibrated = isTier0Uncalibrated,
      isReactiveManual = isReactiveManual,
      onStepLeft = onStepLeft,
      onStepRight = onStepRight,
      onLeftTextChange = onLeftTextChange,
      onRightTextChange = onRightTextChange,
      onToggleLrChain = onToggleLrChain,
      onSelectReactiveEffort = onSelectReactiveEffort,
      onSelectReactiveManual = onSelectReactiveManual,
      modifier = modifier,
    )
    return
  }

  val reactiveFocusRequester = remember { FocusRequester() }
  val headerTitle = when (state.reactiveDimension) {
    ReactiveDimension.REPS -> "ACHIEVED REPS"
    ReactiveDimension.DURATION -> "DURATION (MM:SS)"
    ReactiveDimension.DISTANCE -> "DISTANCE (M)"
    ReactiveDimension.CYCLES -> "CYCLES"
  }

  ObsidianCard(
    modifier = modifier.fillMaxWidth(),
    containerColor = colors.card,
    borderColor = colors.border,
    borderWidth = 1.dp,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = headerTitle,
          style = typography.monoLabelSm.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
          color = colors.inkSecondary,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
          itemVerticalAlignment = Alignment.CenterVertically,
        ) {
          MetricEffortStatusBadge(
            isCompleted = state.isCompleted,
            isTier0Uncalibrated = isTier0Uncalibrated,
            isManual = isReactiveManual,
            onSelectEffort = onSelectReactiveEffort,
            onSelectManual = onSelectReactiveManual,
            tagPrefix = "entry_reactive",
            isWarmup = state.isWarmup,
            showNoBaselineWhenTier0 = false,
          )
          if (state.supportsLrSplit) {
            SmallChipButton(
              label = "L/R Split",
              onClick = onToggleLrSplit,
              modifier = Modifier.testTag("entry_lr_split_toggle"),
            )
          }
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (isDuration) {
          StepperSquareButton(
            label = "−1m",
            onClick = { onStepSingle(-60) },
            modifier = Modifier.testTag("entry_reps_large_minus"),
          )
        }
        StepperSquareButton(
          label = "−$fineLabel",
          onClick = { onStepSingle(-fineDelta) },
          modifier = Modifier.testTag("entry_reps_minus"),
        )
        Box(
          modifier = Modifier.weight(1f),
          contentAlignment = Alignment.Center,
        ) {
          val tapInteraction = remember { MutableInteractionSource() }
          Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
              .padding(horizontal = 2.dp, vertical = 2.dp)
              .clickable(
                interactionSource = tapInteraction,
                indication = null,
              ) {
                reactiveFocusRequester.requestFocus()
                keyboardController?.show()
              },
          ) {
            InlineMetricNumericField(
              value = reactiveText,
              onValueChange = onReactiveTextChange,
              keyboardType = KeyboardType.Number,
              allowColonTime = isDuration,
              textStyle = typography.monoDisplayLg.copy(
                fontSize = if (reactiveText.length >= 5) 26.sp else 30.sp,
                fontWeight = FontWeight.ExtraBold,
              ),
              focusRequester = reactiveFocusRequester,
              modifier = Modifier
                .widthIn(min = 48.dp, max = if (isDuration) 92.dp else 68.dp)
                .testTag("entry_field_reactive"),
            )
            if (state.plannedReactive != null) {
              val plannedFormatted = if (isDuration) {
                UnitFormatters.formatDurationMmSs(state.plannedReactive)
              } else {
                state.plannedReactive.toString()
              }
              Text(
                text = "/ $plannedFormatted",
                style = typography.monoBodyMd,
                color = colors.inkMuted,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
              )
            }
          }
        }
        StepperSquareButton(
          label = "+$fineLabel",
          onClick = { onStepSingle(fineDelta) },
          modifier = Modifier.testTag("entry_reps_plus"),
        )
        if (isDuration) {
          StepperSquareButton(
            label = "+1m",
            onClick = { onStepSingle(60) },
            modifier = Modifier.testTag("entry_reps_large_plus"),
          )
        }
      }

      ReactivePresetButtonsRow(
        state = state,
        reactiveText = reactiveText,
        onSelectPreset = onSelectPreset,
      )
    }
  }
}
