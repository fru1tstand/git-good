package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.components.SetStatusTagPill
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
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
internal fun ReactivePresetButtonsRow(
  state: SetEntryOverlayState.MetricEditor,
  reactiveText: String,
  onSelectPreset: (Int) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val presets = buildReactivePresets(state, reactiveText)
  val currentVal = SetEntryValidator.parseReactiveValue(reactiveText, state.reactiveDimension)
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    presets.forEachIndexed { idx, preset ->
      val active = currentVal == preset.value
      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Surface(
          onClick = {
            focusManager.clearFocus()
            keyboardController?.hide()
            onSelectPreset(preset.value)
          },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = if (active) colors.xpSoftFill else colors.interactive.copy(alpha = 0.7f),
          border = BorderStroke(1.dp, if (active) colors.xp else colors.border),
          modifier = Modifier.weight(1f).heightIn(min = 36.dp).testTag("entry_rep_preset_$idx"),
        ) {
          Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text(
              text = preset.label,
              style = typography.monoBodyMd.copy(fontWeight = FontWeight.ExtraBold),
              color = if (active) colors.xpHi else colors.inkSecondary,
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun UnilateralSideInputColumn(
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
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = label,
      style = typography.monoLabelSm.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
      color = colors.inkSecondary,
      maxLines = 1,
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(2.dp),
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
          .padding(horizontal = 1.dp),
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
              fontSize = if (valueText.length >= 5) 16.sp else 19.sp,
              fontWeight = FontWeight.ExtraBold,
            ),
            focusRequester = sideFocusRequester,
            modifier = Modifier
              .widthIn(min = 34.dp, max = 48.dp)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SetMetricEditorHeader(state: SetEntryOverlayState.MetricEditor) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(
      text = state.exerciseName,
      style = typography.titleMd.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
      color = colors.inkPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.testTag("entry_metric_exercise_name"),
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
      itemVerticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Set ${state.setNumber}" + if (state.isCompleted) " · Completed" else "",
        style = typography.monoLabelSm.copy(fontWeight = FontWeight.SemiBold),
        color = colors.inkSecondary,
        modifier = Modifier.testTag("entry_metric_set_number"),
      )
      if (state.attributes.warmup) {
        SetStatusTagPill(
          label = "Warmup",
          accent = colors.warmup,
          modifier = Modifier.testTag("entry_metric_type_pill_warmup"),
        )
      }
      if (state.attributes.dropSet) {
        SetStatusTagPill(
          label = "Drop",
          accent = colors.dropset,
          modifier = Modifier.testTag("entry_metric_type_pill_drop"),
        )
      }
      if (state.attributes.failure) {
        SetStatusTagPill(
          label = "Failure",
          accent = colors.failure,
          modifier = Modifier.testTag("entry_metric_type_pill_failure"),
        )
      }
      if (state.attributes.restPause) {
        SetStatusTagPill(
          label = "Rest-Pause",
          accent = colors.modifier,
          modifier = Modifier.testTag("entry_metric_type_pill_rest_pause"),
        )
      }
      if (state.attributes.finisher) {
        SetStatusTagPill(
          label = "Finisher",
          accent = colors.modifier,
          modifier = Modifier.testTag("entry_metric_type_pill_finisher"),
        )
      }
    }
  }
}
