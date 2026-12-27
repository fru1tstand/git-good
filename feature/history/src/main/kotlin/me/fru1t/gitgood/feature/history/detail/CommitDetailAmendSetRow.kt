package me.fru1t.gitgood.feature.history.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.SetAttributePills
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Single editable set row inside inline `git commit --amend` mode (`View 22`). */
@Composable
internal fun AmendSetRowEditor(
  segmentId: String,
  exerciseKey: String,
  setIndex: Int,
  totalSets: Int,
  set: AmendSetEditUi,
  onEvent: (CommitDetailUiEvent) -> Unit,
  anchorLabel: String = set.stationSnapshot.inputUnit.name,
  reactiveLabel: String = "Reps",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 2.dp)
      .testTag("amend_set_${set.localKey}"),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "#${setIndex + 1}",
        style = typography.monoLabelSm,
        color = colors.inkSecondary,
      )
      OutlinedTextField(
        value = set.rawAnchorText,
        onValueChange = {
          onEvent(CommitDetailUiEvent.AmendSetAnchorChanged(segmentId, exerciseKey, set.localKey, it))
        },
        label = { Text(text = anchorLabel, style = typography.monoMicro) },
        singleLine = true,
        colors = amendTextFieldColors(),
        shape = RoundedCornerShape(GitGoodRadii.sm),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier
          .weight(1f)
          .testTag("amend_set_anchor_${set.localKey}"),
      )
      if (set.isUnilateralSplit) {
        OutlinedTextField(
          value = set.leftText,
          onValueChange = {
            onEvent(CommitDetailUiEvent.AmendSetLeftChanged(segmentId, exerciseKey, set.localKey, it))
          },
          label = { Text(text = "L", style = typography.monoMicro) },
          singleLine = true,
          colors = amendTextFieldColors(),
          shape = RoundedCornerShape(GitGoodRadii.sm),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier
            .weight(0.7f)
            .testTag("amend_set_left_${set.localKey}"),
        )
        OutlinedTextField(
          value = set.rightText,
          onValueChange = {
            onEvent(CommitDetailUiEvent.AmendSetRightChanged(segmentId, exerciseKey, set.localKey, it))
          },
          label = { Text(text = "R", style = typography.monoMicro) },
          singleLine = true,
          colors = amendTextFieldColors(),
          shape = RoundedCornerShape(GitGoodRadii.sm),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier
            .weight(0.7f)
            .testTag("amend_set_right_${set.localKey}"),
        )
      } else {
        OutlinedTextField(
          value = set.rawReactiveText,
          onValueChange = {
            onEvent(CommitDetailUiEvent.AmendSetReactiveChanged(segmentId, exerciseKey, set.localKey, it))
          },
          label = { Text(text = reactiveLabel, style = typography.monoMicro) },
          singleLine = true,
          colors = amendTextFieldColors(),
          shape = RoundedCornerShape(GitGoodRadii.sm),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier
            .weight(1f)
            .testTag("amend_set_reactive_${set.localKey}"),
        )
      }
      RowOverflowFallbackMenu(
        actions = listOf(
          OverflowMenuAction(id = "toggle_w", label = if (set.attributes.warmup) "Unmark [W]" else "Mark [W]"),
          OverflowMenuAction(id = "toggle_d", label = if (set.attributes.dropSet) "Unmark [D]" else "Mark [D]"),
          OverflowMenuAction(id = "toggle_f", label = if (set.attributes.failure) "Unmark [F]" else "Mark [F]"),
          OverflowMenuAction(id = "toggle_lr", label = if (set.isUnilateralSplit) "Merge L/R" else "Split L/R"),
          OverflowMenuAction(id = "move_up", label = "Move Up", enabled = setIndex > 0),
          OverflowMenuAction(id = "move_down", label = "Move Down", enabled = setIndex < totalSets - 1),
          OverflowMenuAction(id = "delete", label = "Delete Set", isDestructive = true),
        ),
        onActionClick = { action ->
          when (action.id) {
            "toggle_w" -> onEvent(
              CommitDetailUiEvent.AmendSetAttributeToggled(
                segmentId, exerciseKey, set.localKey, AmendSetAttribute.WARMUP,
              ),
            )
            "toggle_d" -> onEvent(
              CommitDetailUiEvent.AmendSetAttributeToggled(
                segmentId, exerciseKey, set.localKey, AmendSetAttribute.DROP_SET,
              ),
            )
            "toggle_f" -> onEvent(
              CommitDetailUiEvent.AmendSetAttributeToggled(
                segmentId, exerciseKey, set.localKey, AmendSetAttribute.FAILURE,
              ),
            )
            "toggle_lr" -> onEvent(
              CommitDetailUiEvent.AmendSetUnilateralSplitToggled(segmentId, exerciseKey, set.localKey),
            )
            "move_up" -> onEvent(CommitDetailUiEvent.AmendMoveSet(segmentId, exerciseKey, set.localKey, -1))
            "move_down" -> onEvent(CommitDetailUiEvent.AmendMoveSet(segmentId, exerciseKey, set.localKey, 1))
            "delete" -> onEvent(CommitDetailUiEvent.AmendDeleteSet(segmentId, exerciseKey, set.localKey))
          }
        },
        tagPrefix = "amend_set_${set.localKey}",
      )
    }
    SetAttributePills(
      attributes = set.attributes,
      compact = true,
      showInactiveWdf = false,
    )
  }
}
