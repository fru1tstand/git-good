package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.ui.components.FlankedNumericStepper
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun TemplateBuilderExerciseCardControls(
  item: TemplateBuilderItemUi,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  var setsInput by remember(item.localId) { mutableStateOf(item.targetSetCount.toString()) }
  var warmupsInput by remember(item.localId) { mutableStateOf(item.warmupSetCount.toString()) }
  var restInput by remember(item.localId) { mutableStateOf(item.effectiveRestSeconds.toString()) }

  LaunchedEffect(item.localId, item.targetSetCount) {
    if (setsInput.toIntOrNull() != item.targetSetCount) setsInput = item.targetSetCount.toString()
  }
  LaunchedEffect(item.localId, item.warmupSetCount) {
    if (warmupsInput.toIntOrNull() != item.warmupSetCount) warmupsInput = item.warmupSetCount.toString()
  }
  LaunchedEffect(item.localId, item.effectiveRestSeconds) {
    if (restInput.toIntOrNull() != item.effectiveRestSeconds) restInput = item.effectiveRestSeconds.toString()
  }

  val typography = GitGoodTheme.typography
  val stepperInputStyle = typography.monoTitleMd.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
  val stepperButtonStyle = typography.monoTitleMd.copy(fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    InlineStepperLabelRow(label = "Warmup sets") {
      FlankedNumericStepper(
        value = warmupsInput,
        onValueChange = { raw ->
          warmupsInput = raw
          raw.toIntOrNull()?.let { parsed ->
            onEvent(TemplateBuilderUiEvent.ItemWarmupCountSet(item.localId, parsed))
          }
        },
        onDecrement = { onEvent(TemplateBuilderUiEvent.ItemWarmupCountChanged(item.localId, -1)) },
        onIncrement = { onEvent(TemplateBuilderUiEvent.ItemWarmupCountChanged(item.localId, 1)) },
        decrementLabel = "−1",
        incrementLabel = "+1",
        decrementEnabled = (warmupsInput.toIntOrNull() ?: item.warmupSetCount) > 0,
        incrementEnabled = (warmupsInput.toIntOrNull() ?: item.warmupSetCount) < 10,
        placeholder = item.warmupSetCount.toString(),
        compact = true,
        buttonSize = 40.dp,
        inputMinWidth = 36.dp,
        inputMaxWidth = 50.dp,
        fillCenterSpace = false,
        inputTextStyle = stepperInputStyle,
        buttonTextStyle = stepperButtonStyle,
        onDone = {
          if (warmupsInput.toIntOrNull() == null) warmupsInput = item.warmupSetCount.toString()
        },
        minusTestTag = "template_builder_warmups_minus_${item.localId}",
        plusTestTag = "template_builder_warmups_plus_${item.localId}",
        inputTestTag = "template_builder_warmups_input_${item.localId}",
      )
    }

    InlineStepperLabelRow(label = "Working sets") {
      FlankedNumericStepper(
        value = setsInput,
        onValueChange = { raw ->
          setsInput = raw
          raw.toIntOrNull()?.takeIf { it >= 1 }?.let { parsed ->
            onEvent(TemplateBuilderUiEvent.ItemSetCountSet(item.localId, parsed))
          }
        },
        onDecrement = { onEvent(TemplateBuilderUiEvent.ItemSetCountChanged(item.localId, -1)) },
        onIncrement = { onEvent(TemplateBuilderUiEvent.ItemSetCountChanged(item.localId, 1)) },
        decrementLabel = "−1",
        incrementLabel = "+1",
        decrementEnabled = (setsInput.toIntOrNull() ?: item.targetSetCount) > 1,
        incrementEnabled = (setsInput.toIntOrNull() ?: item.targetSetCount) < 20,
        placeholder = item.targetSetCount.toString(),
        compact = true,
        buttonSize = 40.dp,
        inputMinWidth = 36.dp,
        inputMaxWidth = 50.dp,
        fillCenterSpace = false,
        inputTextStyle = stepperInputStyle,
        buttonTextStyle = stepperButtonStyle,
        onDone = {
          if ((setsInput.toIntOrNull() ?: 0) < 1) setsInput = item.targetSetCount.toString()
        },
        minusTestTag = "template_builder_sets_minus_${item.localId}",
        plusTestTag = "template_builder_sets_plus_${item.localId}",
        inputTestTag = "template_builder_sets_input_${item.localId}",
      )
    }

    ReactiveGoalRangeRow(item = item, onEvent = onEvent)

    InlineRestRow(
      item = item,
      restInput = restInput,
      onRestInputChange = { raw ->
        restInput = raw
        raw.toIntOrNull()?.let { parsed ->
          onEvent(TemplateBuilderUiEvent.ItemRestOverrideSet(item.localId, parsed.coerceIn(0, 3600)))
        }
      },
      onNormalizeRestInput = {
        val parsed = restInput.toIntOrNull()
        restInput = parsed?.coerceIn(0, 3600)?.toString() ?: item.effectiveRestSeconds.toString()
      },
      onStepSeconds = { delta ->
        val base = restInput.toIntOrNull() ?: item.effectiveRestSeconds
        val next = (base + delta).coerceIn(0, 3600)
        restInput = next.toString()
        onEvent(TemplateBuilderUiEvent.ItemRestOverrideSet(item.localId, next))
      },
      onClearOverride = { onEvent(TemplateBuilderUiEvent.ItemRestOverrideCleared(item.localId)) },
    )

    if (item.isSteadyStateCardio) {
      CardioZoneRow(item = item, onEvent = onEvent)
    }

    if (item.itemType == TemplateItemType.EXACT_EXERCISE) {
      TemplateBuilderStationNotesSection(item = item, onEvent = onEvent)
    }
  }
}

@Composable
private fun InlineStepperLabelRow(
  label: String,
  control: @Composable () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = typography.bodyMd.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
      color = colors.inkSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    control()
  }
}
