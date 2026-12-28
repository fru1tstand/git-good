package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.shortLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TemplateBuilderExerciseSheet(
  item: TemplateBuilderItemUi,
  index: Int,
  totalCount: Int,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val fieldColors = templateBuilderFieldColors()

  ModalScrimScaffold(
    title = item.title,
    onDismiss = { onEvent(TemplateBuilderUiEvent.CloseItemConfigSheet) },
    modifier = modifier.testTag("template_builder_exercise_sheet"),
  ) {
    if (item.isHiddenExercise) {
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.xs),
        color = colors.interactive,
        border = BorderStroke(1.dp, colors.borderStrong),
        modifier = Modifier.testTag("template_builder_sheet_hidden_badge_${item.localId}"),
      ) {
        Text(
          text = "Hidden in Quick Search",
          style = typography.monoMicro,
          color = colors.inkSecondary,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    }

    SheetStepperRow("Working Sets: ${item.targetSetCount}", "-1", "+1", item.targetSetCount > 1, "template_builder_sets_minus_${item.localId}", "template_builder_sets_plus_${item.localId}") {
      onEvent(TemplateBuilderUiEvent.ItemSetCountChanged(item.localId, it))
    }
    SheetStepperRow("Warmups: ${item.warmupSetCount}", "-W", "+W", item.warmupSetCount > 0, "template_builder_warmups_minus_${item.localId}", "template_builder_warmups_plus_${item.localId}") {
      onEvent(TemplateBuilderUiEvent.ItemWarmupCountChanged(item.localId, it))
    }

    val (minLabel, maxLabel, keyboardType) = when (item.reactiveDimension) {
      ReactiveDimension.REPS -> Triple("Min Reps", "Max Reps", KeyboardType.Number)
      ReactiveDimension.DURATION -> Triple("Min Duration (mm:ss)", "Max Duration (mm:ss)", KeyboardType.Ascii)
      ReactiveDimension.DISTANCE -> Triple("Min Distance (m)", "Max Distance (m)", KeyboardType.Number)
      ReactiveDimension.CYCLES -> Triple("Min Cycles", "Max Cycles", KeyboardType.Number)
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      SheetGoalField(item.reactiveGoalMinText, minLabel, item.reactiveRangeError != null, keyboardType, fieldColors, Modifier.weight(1f).testTag("template_builder_min_reps_${item.localId}")) {
        onEvent(TemplateBuilderUiEvent.ItemReactiveMinChanged(item.localId, it))
      }
      SheetGoalField(item.reactiveGoalMaxText, maxLabel, item.reactiveRangeError != null, keyboardType, fieldColors, Modifier.weight(1f).testTag("template_builder_max_reps_${item.localId}")) {
        onEvent(TemplateBuilderUiEvent.ItemReactiveMaxChanged(item.localId, it))
      }
    }
    item.reactiveRangeError?.let { err ->
      Text(
        text = err,
        style = typography.labelSm,
        color = colors.destructive,
        modifier = Modifier.testTag("template_builder_sheet_range_error_${item.localId}"),
      )
    }

    if (item.itemType == TemplateItemType.MUSCLE_SLOT) {
      Text(text = "Target Muscle", style = typography.labelSm, color = colors.inkSecondary)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        MajorMuscleGroup.entries.forEach { muscle ->
          SheetChoiceChip(
            label = muscle.displayName,
            selected = item.slotMajorMuscle == muscle,
            onClick = { onEvent(TemplateBuilderUiEvent.MuscleSlotMuscleChanged(item.localId, muscle)) },
            testTag = "template_builder_slot_muscle_${item.localId}_${muscle.name}",
          )
        }
      }
    }

    if (item.isSteadyStateCardio) {
      Text(text = "Target Cardio Zone", style = typography.labelSm, color = colors.inkSecondary)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SheetChoiceChip(
          label = "Auto",
          selected = item.targetZone == null,
          onClick = { onEvent(TemplateBuilderUiEvent.ItemTargetZoneChanged(item.localId, null)) },
          testTag = "template_builder_zone_${item.localId}_AUTO",
        )
        CardioZone.entries.forEach { zone ->
          SheetChoiceChip(
            label = zone.shortLabel(),
            selected = item.targetZone == zone,
            onClick = { onEvent(TemplateBuilderUiEvent.ItemTargetZoneChanged(item.localId, zone)) },
            testTag = "template_builder_zone_${item.localId}_${zone.name}",
          )
        }
      }
    }

    OutlinedTextField(
      value = item.customSectionTitle,
      onValueChange = { onEvent(TemplateBuilderUiEvent.ItemCustomTitleChanged(item.localId, it)) },
      label = { Text(text = "Custom Section Title (Optional)") },
      singleLine = true,
      colors = fieldColors,
      shape = RoundedCornerShape(GitGoodRadii.sm),
      modifier = Modifier.fillMaxWidth().testTag("template_builder_item_custom_title_${item.localId}"),
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val restLabel = if (item.restSecondsOverride != null) {
        "Rest Override: ${UnitFormatters.formatDuration(item.effectiveRestSeconds)}"
      } else {
        "Rest: ${UnitFormatters.formatDuration(item.effectiveRestSeconds)} (Default)"
      }
      OutlinedButton(
        onClick = { onEvent(TemplateBuilderUiEvent.ItemRestPickerOpened(item.localId)) },
        shape = RoundedCornerShape(GitGoodRadii.sm),
        border = BorderStroke(1.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = colors.interactive, contentColor = colors.inkPrimary),
        modifier = Modifier.testTag("template_builder_rest_button_${item.localId}"),
      ) { Text(text = restLabel, style = typography.monoLabelSm) }
      if (item.restSecondsOverride != null) {
        TextButton(onClick = { onEvent(TemplateBuilderUiEvent.ItemRestOverrideCleared(item.localId)) }) {
          Text(text = "Clear", style = typography.labelSm, color = colors.inkSecondary)
        }
      }
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      SheetButton("Move Up", enabled = index > 0, tag = "template_builder_move_up_${item.localId}") {
        onEvent(TemplateBuilderUiEvent.ItemMoveUp(item.localId))
      }
      SheetButton("Move Down", enabled = index < totalCount - 1, tag = "template_builder_move_down_${item.localId}") {
        onEvent(TemplateBuilderUiEvent.ItemMoveDown(item.localId))
      }
      if (item.isGroupedInSuperset || item.canPairWithNext) {
        SheetButton(
          label = if (item.isGroupedInSuperset) "Ungroup" else "Pair Superset",
          enabled = true,
          tag = "template_builder_superset_toggle_${item.localId}",
        ) {
          if (item.isGroupedInSuperset) {
            onEvent(TemplateBuilderUiEvent.ItemUngroupSuperset(item.localId))
          } else {
            onEvent(TemplateBuilderUiEvent.ItemToggleSupersetWithNext(item.localId))
          }
        }
      }
      OutlinedButton(
        onClick = { onEvent(TemplateBuilderUiEvent.ItemRemoved(item.localId)) },
        shape = RoundedCornerShape(GitGoodRadii.sm),
        border = BorderStroke(1.dp, colors.destructiveSoftBorder),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = colors.destructiveSoftFill, contentColor = colors.destructive),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        modifier = Modifier.testTag("template_builder_sheet_remove_${item.localId}"),
      ) { Text(text = "Remove", style = typography.labelSm.copy(fontWeight = FontWeight.Bold)) }
    }
  }
}

@Composable
private fun SheetStepperRow(
  label: String,
  minusLabel: String,
  plusLabel: String,
  minusEnabled: Boolean,
  minusTag: String,
  plusTag: String,
  onDelta: (Int) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = label, style = typography.monoBodyMd, color = colors.inkPrimary, modifier = Modifier.weight(1f))
    SheetButton(minusLabel, enabled = minusEnabled, tag = minusTag, isMono = true) { onDelta(-1) }
    SheetButton(plusLabel, enabled = true, tag = plusTag, isMono = true) { onDelta(1) }
  }
}

@Composable
private fun SheetButton(
  label: String,
  enabled: Boolean,
  tag: String,
  isMono: Boolean = false,
  onClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  OutlinedButton(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(GitGoodRadii.sm),
    border = BorderStroke(1.dp, colors.borderStrong),
    colors = ButtonDefaults.outlinedButtonColors(
      containerColor = if (isMono) colors.interactive else colors.card,
      contentColor = colors.inkPrimary,
    ),
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = if (isMono) 4.dp else 6.dp),
    modifier = Modifier.testTag(tag),
  ) { Text(text = label, style = if (isMono) typography.monoLabelSm else typography.labelSm) }
}

@Composable
private fun SheetGoalField(
  value: String,
  label: String,
  isError: Boolean,
  keyboardType: KeyboardType,
  fieldColors: androidx.compose.material3.TextFieldColors,
  modifier: Modifier = Modifier,
  onValueChange: (String) -> Unit,
) = OutlinedTextField(
  value = value,
  onValueChange = onValueChange,
  label = { Text(text = label) },
  singleLine = true,
  isError = isError,
  keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
  colors = fieldColors,
  shape = RoundedCornerShape(GitGoodRadii.sm),
  modifier = modifier,
)

@Composable
private fun SheetChoiceChip(label: String, selected: Boolean, onClick: () -> Unit, testTag: String) {
  val colors = GitGoodTheme.colors
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(GitGoodRadii.sm),
    color = if (selected) colors.xpSoftFill else colors.card,
    border = BorderStroke(1.dp, if (selected) colors.xpSoftBorder else colors.border),
    modifier = Modifier.testTag(testTag),
  ) {
    Text(
      text = label,
      style = GitGoodTheme.typography.labelSm,
      color = if (selected) colors.xpHi else colors.inkSecondary,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
    )
  }
}
