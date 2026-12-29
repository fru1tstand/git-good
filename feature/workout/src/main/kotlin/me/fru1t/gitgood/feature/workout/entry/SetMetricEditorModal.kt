package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.NumpadMode
import me.fru1t.gitgood.core.ui.NumpadValidationResult
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.components.SetStatusTagPill
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * View 7 — Obsidian Forge Inline Entry & Custom Achieved modal.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetMetricEditorModal(
  state: SetEntryOverlayState.MetricEditor,
  onEvent: (SetEntryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val currentState by rememberUpdatedState(state)

  var anchorText by remember(state.setId, state.initialAnchorText) { mutableStateOf(state.initialAnchorText) }
  var reactiveText by remember(state.setId, state.initialReactiveText) { mutableStateOf(state.initialReactiveText) }
  var leftText by remember(state.setId, state.initialReactiveLeftText) { mutableStateOf(state.initialReactiveLeftText) }
  var rightText by remember(state.setId, state.initialReactiveRightText) { mutableStateOf(state.initialReactiveRightText) }
  var paceUnit by remember(state.setId, state.defaultPaceUnit) { mutableStateOf(state.defaultPaceUnit) }
  var selectedZone by remember(state.setId, state.targetZone) { mutableStateOf(state.targetZone) }
  var touchedAnchor by remember(state.setId) { mutableStateOf(false) }
  var touchedReactive by remember(state.setId) { mutableStateOf(false) }
  val pinnedTexts = remember(state.setId, state.initialPinnedValues) {
    mutableStateMapOf<MetricDimension, String>().apply { putAll(state.initialPinnedValues) }
  }
  var localError by remember(state.setId, state.validationError) { mutableStateOf(state.validationError) }

  val isShortfall = !state.isCompleted && !state.isWarmup && !state.isDropSet &&
    state.plannedReactive != null && run {
    val entered = if (state.isUnilateralSplit) {
      val l = SetEntryValidator.parseReactiveValue(leftText, state.reactiveDimension)
      val r = SetEntryValidator.parseReactiveValue(rightText, state.reactiveDimension)
      if (l != null && r != null) minOf(l, r) else null
    } else {
      SetEntryValidator.parseReactiveValue(reactiveText, state.reactiveDimension)
    }
    entered != null && entered < state.plannedReactive
  }

  fun submitMetrics(forceCompletion: Boolean) {
    when (
      val parsed = SetEntryValidator.validateAndBuildMetricSave(
        currentState, anchorText, reactiveText, leftText, rightText, pinnedTexts,
        paceUnit = paceUnit, targetZone = selectedZone, forceCustomCompletion = forceCompletion,
      )
    ) {
      is SetEntryValidator.ParsedMetricSave.Valid -> {
        localError = null
        onEvent(parsed.event)
      }
      is SetEntryValidator.ParsedMetricSave.Invalid -> localError = parsed.error
    }
  }

  fun submitSaveTarget() {
    when (
      val parsed = SetEntryValidator.validateAndBuildPlannedTarget(
        currentState, anchorText, reactiveText, leftText, rightText, pinnedTexts,
        touchedAnchor = touchedAnchor, touchedReactive = touchedReactive, paceUnit = paceUnit,
      )
    ) {
      is SetEntryValidator.ParsedPlannedTarget.Valid -> {
        localError = null
        onEvent(parsed.event)
      }
      is SetEntryValidator.ParsedPlannedTarget.Invalid -> localError = parsed.error
    }
  }

  fun stepAnchor(delta: Double) {
    touchedAnchor = true
    localError = null
    anchorText = NumpadValidator.step(
      current = anchorText,
      delta = delta,
      mode = SetEntryValidator.anchorNumpadMode(currentState.anchorDimension),
      allowNegativeLoad = currentState.allowNegativeAnchor,
    )
  }

  fun stepReactiveText(current: String, delta: Int): String = NumpadValidator.step(
    current = current,
    delta = delta.toDouble(),
    mode = SetEntryValidator.reactiveNumpadMode(currentState.reactiveDimension),
    allowNegativeLoad = false,
  )

  fun formatReactiveForInput(value: Int): String =
    if (currentState.reactiveDimension == ReactiveDimension.DURATION) {
      NumpadValidator.durationInputFromSeconds(value)
    } else {
      value.toString()
    }

  ModalScrimScaffold(
    onDismiss = { onEvent(SetEntryUiEvent.Dismiss) },
    dismissBehavior = ScrimDismissBehavior.CANCEL,
    dismissAsCloseIcon = true,
    dismissLabel = "Cancel",
    modifier = modifier.testTag("entry_metric_editor"),
    header = {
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
    },
    footer = {
      SetMetricEditorFooter(
        isCompleted = state.isCompleted,
        isShortfall = isShortfall,
        onSaveTarget = { submitSaveTarget() },
        onHoldToLog = { submitMetrics(forceCompletion = true) },
        onSaveCompleted = { submitMetrics(forceCompletion = false) },
        onDismiss = { onEvent(SetEntryUiEvent.Dismiss) },
      )
    },
  ) {
    MetricLoadStepperCard(
      state = state,
      anchorText = anchorText,
      paceUnit = paceUnit,
      onPaceUnitChanged = { newUnit ->
        if (newUnit != paceUnit) {
          val valid = NumpadValidator.validate(anchorText, NumpadMode.PACE_MM_SS, paceUnit = paceUnit)
          if (valid is NumpadValidationResult.Valid && valid.value > 0.0) {
            anchorText = NumpadValidator.paceInputFromSpeedMps(valid.value, newUnit)
          }
          paceUnit = newUnit
        }
      },
      onStep = { stepAnchor(it) },
      onAnchorTextChange = { touchedAnchor = true; localError = null; anchorText = it },
      onToggleAnchorSign = {
        touchedAnchor = true
        localError = null
        anchorText = NumpadValidator.toggleSign(anchorText, NumpadMode.ANCHOR_DECIMAL, currentState.allowNegativeAnchor)
      },
    )

    MetricReactiveStepperCard(
      state = state,
      reactiveText = reactiveText,
      leftText = leftText,
      rightText = rightText,
      isShortfall = isShortfall,
      onStepSingle = { touchedReactive = true; localError = null; reactiveText = stepReactiveText(reactiveText, it) },
      onSelectPreset = { touchedReactive = true; localError = null; reactiveText = formatReactiveForInput(it) },
      onReactiveTextChange = { touchedReactive = true; localError = null; reactiveText = it },
      onStepLeft = { touchedReactive = true; localError = null; leftText = stepReactiveText(leftText, it) },
      onStepRight = { touchedReactive = true; localError = null; rightText = stepReactiveText(rightText, it) },
      onLeftTextChange = { touchedReactive = true; localError = null; leftText = it },
      onRightTextChange = { touchedReactive = true; localError = null; rightText = it },
      onToggleLrSplit = { onEvent(SetEntryUiEvent.ToggleLrSplit(state.setId)) },
    )

    if (state.showTargetZoneSelector) {
      CardioTargetZoneRow(
        selectedZone = selectedZone,
        onSelectZone = { nextZone ->
          selectedZone = nextZone
          onEvent(SetEntryUiEvent.UpdateTargetZone(state.setId, nextZone))
        },
      )
    }

    if (localError != null) {
      Text(
        text = localError!!,
        style = typography.labelSm,
        color = colors.destructive,
        modifier = Modifier.testTag("entry_metric_error"),
      )
    }

    if (state.pinnedDimensions.isNotEmpty()) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        state.pinnedDimensions.forEach { dim ->
          OutlinedTextField(
            value = pinnedTexts[dim].orEmpty(),
            onValueChange = { pinnedTexts[dim] = it },
            label = { Text(SetEntryUiMapper.pinnedDimensionLabel(dim)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("entry_field_pinned_${dim.key}"),
          )
        }
      }
    }
  }
}
