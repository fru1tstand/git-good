package me.fru1t.gitgood.feature.history.retro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.is500mErgDefault

/** Exercise & set builder card with mandatory `⋮` [RowOverflowFallbackMenu] parity (`View 23`). */
@Composable
internal fun RetroExerciseCard(
  exercise: RetroExerciseUi,
  exerciseIndex: Int,
  totalExercises: Int,
  onEvent: (RetroactiveLoggerUiEvent) -> Unit,
  modifier: Modifier = Modifier,
  unitSystem: UnitSystem = UnitSystem.IMPERIAL,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("retro_exercise_${exercise.localKey}"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = exercise.canonicalName,
          modifier = Modifier.weight(1f),
        )
        RowOverflowFallbackMenu(
          actions = listOf(
            OverflowMenuAction(id = "add_set", label = "+ Add Set"),
            OverflowMenuAction(id = "move_up", label = "Move Up", enabled = exerciseIndex > 0),
            OverflowMenuAction(
              id = "move_down",
              label = "Move Down",
              enabled = exerciseIndex < totalExercises - 1,
            ),
            OverflowMenuAction(id = "remove", label = "Remove Exercise", isDestructive = true),
          ),
          onActionClick = { action ->
            when (action.id) {
              "add_set" -> onEvent(RetroactiveLoggerUiEvent.AddSet(exercise.localKey))
              "move_up" -> onEvent(RetroactiveLoggerUiEvent.MoveExercise(exercise.localKey, -1))
              "move_down" -> onEvent(RetroactiveLoggerUiEvent.MoveExercise(exercise.localKey, 1))
              "remove" -> onEvent(RetroactiveLoggerUiEvent.RemoveExercise(exercise.localKey))
            }
          },
          tagPrefix = "retro_ex_${exercise.localKey}",
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        RirFeedback.entries.forEach { rir ->
          val selected = exercise.rirFeedback == rir
          FilterChip(
            selected = selected,
            onClick = {
              onEvent(
                RetroactiveLoggerUiEvent.ExerciseRirSelected(
                  exerciseKey = exercise.localKey,
                  rir = if (selected) null else rir,
                ),
              )
            },
            label = { Text(text = "RIR ${rir.name}") },
            modifier = Modifier.testTag("retro_rir_${exercise.localKey}_${rir.name}"),
          )
        }
      }

      exercise.sets.forEachIndexed { setIdx, set ->
        val anchorLabel = UnitFormatters.anchorUnitLabel(
          dimension = exercise.anchorDimension,
          inputUnit = set.stationSnapshot.inputUnit,
          unitSystem = unitSystem,
          is500mErg = exercise.equipmentType?.is500mErgDefault() == true,
        )
        val reactiveLabel = UnitFormatters.reactiveUnitLabel(
          dimension = exercise.reactiveDimension,
          unitSystem = unitSystem,
        ).replaceFirstChar { it.uppercase() }
        RetroSetRowEditor(
          exerciseKey = exercise.localKey,
          setIndex = setIdx,
          set = set,
          anchorLabel = anchorLabel,
          reactiveLabel = reactiveLabel,
          onEvent = onEvent,
        )
      }

      TextButton(
        onClick = { onEvent(RetroactiveLoggerUiEvent.AddSet(exercise.localKey)) },
        modifier = Modifier.testTag("retro_add_set_${exercise.localKey}"),
      ) {
        Text(text = "+ Add Set")
      }
    }
  }
}

@Composable
private fun RetroSetRowEditor(
  exerciseKey: String,
  setIndex: Int,
  set: RetroSetUi,
  anchorLabel: String,
  reactiveLabel: String,
  onEvent: (RetroactiveLoggerUiEvent) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("retro_set_${set.localKey}"),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "#${setIndex + 1}")
      OutlinedTextField(
        value = set.rawAnchorText,
        onValueChange = {
          onEvent(RetroactiveLoggerUiEvent.SetAnchorChanged(exerciseKey, set.localKey, it))
        },
        label = { Text(text = anchorLabel) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier
          .weight(1f)
          .testTag("retro_set_anchor_${set.localKey}"),
      )
      if (set.isUnilateralSplit) {
        OutlinedTextField(
          value = set.leftText,
          onValueChange = {
            onEvent(RetroactiveLoggerUiEvent.SetLeftChanged(exerciseKey, set.localKey, it))
          },
          label = { Text(text = "L") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier
            .weight(0.7f)
            .testTag("retro_set_left_${set.localKey}"),
        )
        OutlinedTextField(
          value = set.rightText,
          onValueChange = {
            onEvent(RetroactiveLoggerUiEvent.SetRightChanged(exerciseKey, set.localKey, it))
          },
          label = { Text(text = "R") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier
            .weight(0.7f)
            .testTag("retro_set_right_${set.localKey}"),
        )
      } else {
        OutlinedTextField(
          value = set.rawReactiveText,
          onValueChange = {
            onEvent(RetroactiveLoggerUiEvent.SetReactiveChanged(exerciseKey, set.localKey, it))
          },
          label = { Text(text = reactiveLabel) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier
            .weight(1f)
            .testTag("retro_set_reactive_${set.localKey}"),
        )
      }

      RowOverflowFallbackMenu(
        actions = listOf(
          OverflowMenuAction(id = "toggle_w", label = if (set.attributes.warmup) "Unmark [W]" else "Mark [W]"),
          OverflowMenuAction(id = "toggle_d", label = if (set.attributes.dropSet) "Unmark [D]" else "Mark [D]"),
          OverflowMenuAction(id = "toggle_f", label = if (set.attributes.failure) "Unmark [F]" else "Mark [F]"),
          OverflowMenuAction(id = "toggle_lr", label = if (set.isUnilateralSplit) "Merge L/R" else "Split L/R"),
          OverflowMenuAction(id = "duplicate", label = "Duplicate Set"),
          OverflowMenuAction(id = "delete", label = "Delete Set", isDestructive = true),
        ),
        onActionClick = { action ->
          when (action.id) {
            "toggle_w" -> onEvent(
              RetroactiveLoggerUiEvent.SetAttributeToggled(
                exerciseKey, set.localKey, RetroSetAttribute.WARMUP,
              ),
            )
            "toggle_d" -> onEvent(
              RetroactiveLoggerUiEvent.SetAttributeToggled(
                exerciseKey, set.localKey, RetroSetAttribute.DROP_SET,
              ),
            )
            "toggle_f" -> onEvent(
              RetroactiveLoggerUiEvent.SetAttributeToggled(
                exerciseKey, set.localKey, RetroSetAttribute.FAILURE,
              ),
            )
            "toggle_lr" -> onEvent(
              RetroactiveLoggerUiEvent.SetUnilateralSplitToggled(exerciseKey, set.localKey),
            )
            "duplicate" -> onEvent(RetroactiveLoggerUiEvent.DuplicateSet(exerciseKey, set.localKey))
            "delete" -> onEvent(RetroactiveLoggerUiEvent.DeleteSet(exerciseKey, set.localKey))
          }
        },
        tagPrefix = "retro_set_${set.localKey}",
      )
    }

    val tags = formatRetroTags(set.attributes)
    if (tags.isNotEmpty()) {
      Text(text = "Tags: ${tags.joinToString(" ")}")
    }
  }
}

private fun formatRetroTags(attributes: SetAttributes): List<String> = buildList {
  if (attributes.warmup) add("W")
  if (attributes.dropSet) add("D")
  if (attributes.failure) add("F")
  if (attributes.finisher) add("FIN")
  if (attributes.restPause) add("RP")
}
