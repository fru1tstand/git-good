package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.rememberResponsiveSquareStepperSize
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Unilateral `L [🔗] R` discrete reactive entry card for View 7 (`MetricEditor`). */
@Composable
internal fun UnilateralReactiveCard(
  state: SetEntryOverlayState.MetricEditor,
  leftText: String,
  rightText: String,
  isDuration: Boolean,
  fineDelta: Int,
  fineLabel: String,
  isLrChained: Boolean,
  isTier0Uncalibrated: Boolean,
  isReactiveManual: Boolean,
  onStepLeft: (Int) -> Unit,
  onStepRight: (Int) -> Unit,
  onLeftTextChange: (String) -> Unit,
  onRightTextChange: (String) -> Unit,
  onToggleLrChain: () -> Unit,
  onSelectReactiveEffort: () -> Unit,
  onSelectReactiveManual: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val chainHeight = rememberResponsiveSquareStepperSize()

  ObsidianCard(
    modifier = modifier.fillMaxWidth().testTag("entry_lr_unified_card"),
    containerColor = colors.card,
    borderColor = colors.border,
    borderWidth = 1.dp,
    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      UnilateralReactiveHeaderRow(
        unitLabel = state.reactiveUnitLabel,
        isCompleted = state.isCompleted,
        isWarmup = state.isWarmup,
        isTier0Uncalibrated = isTier0Uncalibrated,
        isReactiveManual = isReactiveManual,
        onSelectReactiveEffort = onSelectReactiveEffort,
        onSelectReactiveManual = onSelectReactiveManual,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
      ) {
        UnilateralSideInputColumn(
          label = "LEFT ${state.reactiveUnitLabel.uppercase()}",
          valueText = leftText,
          isDuration = isDuration,
          fineDelta = fineDelta,
          fineLabel = fineLabel,
          onStep = onStepLeft,
          onTextChange = onLeftTextChange,
          fieldTag = "entry_field_left",
          stepMinusTag = "entry_left_minus",
          stepPlusTag = "entry_left_plus",
          modifier = Modifier.weight(1f),
        )
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
          Surface(
            onClick = {
              focusManager.clearFocus()
              keyboardController?.hide()
              onToggleLrChain()
            },
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = if (isLrChained) colors.xpSoftFill else colors.interactive,
            border = BorderStroke(1.dp, if (isLrChained) colors.xpSoftBorder else colors.borderStrong),
            modifier = Modifier
              .size(width = 30.dp, height = chainHeight)
              .testTag("entry_lr_chain_toggle"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              GitGoodIcon(
                icon = if (isLrChained) GitGoodIconType.LINK else GitGoodIconType.LINK_OFF,
                contentDescription = if (isLrChained) "Unchain L and R" else "Chain L and R",
                tint = if (isLrChained) colors.xpHi else colors.inkSecondary,
                size = 16.dp,
              )
            }
          }
        }
        UnilateralSideInputColumn(
          label = "RIGHT ${state.reactiveUnitLabel.uppercase()}",
          valueText = rightText,
          isDuration = isDuration,
          fineDelta = fineDelta,
          fineLabel = fineLabel,
          onStep = onStepRight,
          onTextChange = onRightTextChange,
          fieldTag = "entry_field_right",
          stepMinusTag = "entry_right_minus",
          stepPlusTag = "entry_right_plus",
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}
