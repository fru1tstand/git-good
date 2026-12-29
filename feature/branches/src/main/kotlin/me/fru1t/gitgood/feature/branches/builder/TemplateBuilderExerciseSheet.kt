package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.components.InlineRestStepperBlock
import me.fru1t.gitgood.core.ui.components.displayName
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

  var restInput by remember(item.localId) { mutableStateOf(item.effectiveRestSeconds.toString()) }
  var hasEditedRest by remember(item.localId) { mutableStateOf(false) }

  LaunchedEffect(item.localId, item.effectiveRestSeconds) {
    val expected = item.effectiveRestSeconds.toString()
    if (restInput != expected) {
      restInput = expected
      hasEditedRest = false
    }
  }

  val commitPendingRest: () -> Unit = {
    if (item.itemType != TemplateItemType.MUSCLE_SLOT && hasEditedRest) {
      hasEditedRest = false
      val parsed = restInput.toIntOrNull()
      if (parsed != null) {
        onEvent(TemplateBuilderUiEvent.ItemRestOverrideSet(item.localId, parsed.coerceIn(0, 3600)))
      } else {
        restInput = item.effectiveRestSeconds.toString()
      }
    }
  }

  ModalScrimScaffold(
    onDismiss = {
      commitPendingRest()
      onEvent(TemplateBuilderUiEvent.CloseItemConfigSheet)
    },
    modifier = modifier.testTag("template_builder_exercise_sheet"),
    dismissBehavior = ScrimDismissBehavior.SAVE,
    header = {
      TemplateBuilderExerciseSheetHeader(
        title = item.title,
        localId = item.localId,
        index = index,
        totalCount = totalCount,
        onEvent = onEvent,
      )
    },
  ) {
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
      return@ModalScrimScaffold
    }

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

    TemplateBuilderSetAndGoalControls(item = item, onEvent = onEvent)

    if (item.isSteadyStateCardio) {
      TemplateBuilderZoneSelector(item = item, onEvent = onEvent)
    }

    InlineRestStepperBlock(
      restInput = restInput,
      placeholderSeconds = item.effectiveRestSeconds,
      onRestInputChange = { next ->
        restInput = next
        hasEditedRest = true
      },
      onStepSeconds = { delta ->
        val base = restInput.toIntOrNull() ?: item.effectiveRestSeconds
        val next = (base + delta).coerceIn(0, 3600)
        restInput = next.toString()
        hasEditedRest = false
        onEvent(TemplateBuilderUiEvent.ItemRestOverrideSet(item.localId, next))
      },
      onCommitInput = commitPendingRest,
      headerLabel = "REST TIMER (SECONDS)",
      trailingHeaderContent = {
        if (item.restSecondsOverride != null) {
          TextButton(
            onClick = {
              hasEditedRest = false
              onEvent(TemplateBuilderUiEvent.ItemRestOverrideCleared(item.localId))
            },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            modifier = Modifier
              .defaultMinSize(minHeight = 24.dp)
              .testTag("template_builder_rest_clear_${item.localId}"),
          ) {
            Text(text = "Clear", style = typography.labelSm, color = colors.inkSecondary)
          }
        } else {
          Text(
            text = "Default",
            style = typography.monoMicro,
            color = colors.inkMuted,
            modifier = Modifier.testTag("template_builder_rest_default_${item.localId}"),
          )
        }
      },
      tagPrefix = "template_builder_rest_${item.localId}",
    )

    TemplateBuilderSheetBottomActions(item = item, onEvent = onEvent)
  }
}
