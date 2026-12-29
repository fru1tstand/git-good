package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

internal data class ReactivePresetOption(
  val label: String,
  val value: Int,
)

internal fun buildReactivePresets(
  state: SetEntryOverlayState.MetricEditor,
  reactiveText: String,
): List<ReactivePresetOption> = when {
  state.reactiveDimension == ReactiveDimension.DURATION && state.isSteadyStateCardio -> listOf(
    ReactivePresetOption("10m", 600),
    ReactivePresetOption("12m", 720),
    ReactivePresetOption("15m", 900),
    ReactivePresetOption("20m", 1200),
    ReactivePresetOption("30m", 1800),
  )
  state.reactiveDimension == ReactiveDimension.DURATION -> listOf(
    ReactivePresetOption("30s", 30),
    ReactivePresetOption("45s", 45),
    ReactivePresetOption("60s", 60),
    ReactivePresetOption("90s", 90),
    ReactivePresetOption("2m", 120),
  )
  state.reactiveDimension == ReactiveDimension.DISTANCE -> listOf(
    ReactivePresetOption("20m", 20),
    ReactivePresetOption("40m", 40),
    ReactivePresetOption("60m", 60),
    ReactivePresetOption("100m", 100),
    ReactivePresetOption("200m", 200),
  )
  else -> {
    val parsed = NumpadValidator.validate(reactiveText, SetEntryValidator.reactiveNumpadMode(state.reactiveDimension))
      .let { (it as? me.fru1t.gitgood.core.ui.NumpadValidationResult.Valid)?.value?.toInt() }
    val base = (state.plannedReactive ?: parsed ?: 8).coerceAtLeast(1)
    listOf(0, (base - 2).coerceAtLeast(1), (base - 1).coerceAtLeast(1), base, base + 2)
      .map { ReactivePresetOption(it.toString(), it) }
  }
}

@Composable
internal fun UnilateralSideCard(
  label: String,
  valueText: String,
  isDuration: Boolean,
  fineDelta: Int,
  fineLabel: String,
  onStep: (Int) -> Unit,
  onTextChange: (String) -> Unit,
  fieldTag: String,
  stepMinusTag: String,
  stepPlusTag: String,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val sideFocusRequester = remember { FocusRequester() }
  val keyboardController = LocalSoftwareKeyboardController.current
  val tapInteraction = remember { MutableInteractionSource() }
  ObsidianCard(
    modifier = modifier,
    containerColor = colors.card,
    borderColor = colors.border,
    borderWidth = 1.dp,
    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        text = label,
        style = typography.monoLabelSm.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
        color = colors.inkSecondary,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        StepperSquareButton(
          label = "−$fineLabel",
          onClick = { onStep(-fineDelta) },
          modifier = Modifier.testTag(stepMinusTag),
        )
        Box(
          modifier = Modifier
            .weight(1f)
            .padding(horizontal = 2.dp),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.clickable(
              interactionSource = tapInteraction,
              indication = null,
            ) {
              sideFocusRequester.requestFocus()
              keyboardController?.show()
            },
          ) {
            InlineMetricNumericField(
              value = valueText,
              onValueChange = onTextChange,
              keyboardType = KeyboardType.Number,
              allowColonTime = isDuration,
              textStyle = typography.monoTitleLg.copy(
                fontSize = if (valueText.length >= 5) 18.sp else typography.monoTitleLg.fontSize,
                fontWeight = FontWeight.ExtraBold,
              ),
              focusRequester = sideFocusRequester,
              modifier = Modifier
                .widthIn(min = 32.dp, max = 48.dp)
                .testTag(fieldTag),
            )
          }
        }
        StepperSquareButton(
          label = "+$fineLabel",
          onClick = { onStep(fineDelta) },
          modifier = Modifier.testTag(stepPlusTag),
        )
      }
    }
  }
}
