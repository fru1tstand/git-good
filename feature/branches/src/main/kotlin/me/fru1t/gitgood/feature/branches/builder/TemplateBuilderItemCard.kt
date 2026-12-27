package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.shortLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TemplateBuilderItemCard(
  item: TemplateBuilderItemUi,
  index: Int,
  totalCount: Int,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val menuActions = listOf(
    OverflowMenuAction(id = "move_up", label = "Move Up", enabled = index > 0),
    OverflowMenuAction(id = "move_down", label = "Move Down", enabled = index < totalCount - 1),
    OverflowMenuAction(
      id = "superset",
      label = if (item.isGroupedInSuperset) "Ungroup Superset" else "Pair Superset with Next",
      enabled = item.isGroupedInSuperset || item.canPairWithNext,
    ),
    OverflowMenuAction(id = "rest", label = "Edit Rest Override"),
    OverflowMenuAction(id = "remove", label = "Remove", isDestructive = true),
  )

  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("template_builder_item_${item.localId}"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "#${index + 1} · ${item.title}",
            modifier = Modifier.testTag("template_builder_item_title_${item.localId}"),
          )
          Text(text = item.subtitle)
          if (item.isHiddenExercise) {
            Text(
              text = "Hidden in Quick Search",
              modifier = Modifier.testTag("template_builder_hidden_badge_${item.localId}"),
            )
          }
          if (item.supersetGroupId != null) {
            Text(
              text = "Superset: ${item.supersetGroupId}",
              modifier = Modifier.testTag("template_builder_superset_badge_${item.localId}"),
            )
          }
        }
        RowOverflowFallbackMenu(
          actions = menuActions,
          onActionClick = { action ->
            when (action.id) {
              "move_up" -> onEvent(TemplateBuilderUiEvent.ItemMoveUp(item.localId))
              "move_down" -> onEvent(TemplateBuilderUiEvent.ItemMoveDown(item.localId))
              "superset" -> {
                if (item.isGroupedInSuperset) {
                  onEvent(TemplateBuilderUiEvent.ItemUngroupSuperset(item.localId))
                } else {
                  onEvent(TemplateBuilderUiEvent.ItemToggleSupersetWithNext(item.localId))
                }
              }
              "rest" -> onEvent(TemplateBuilderUiEvent.ItemRestPickerOpened(item.localId))
              "remove" -> onEvent(TemplateBuilderUiEvent.ItemRemoved(item.localId))
            }
          },
          tagPrefix = "template_builder_item_${item.localId}",
        )
      }

      if (item.itemType == TemplateItemType.MUSCLE_SLOT) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          MajorMuscleGroup.entries.forEach { muscle ->
            FilterChip(
              selected = item.slotMajorMuscle == muscle,
              onClick = {
                onEvent(TemplateBuilderUiEvent.MuscleSlotMuscleChanged(item.localId, muscle))
              },
              label = { Text(text = muscle.displayName) },
              modifier = Modifier.testTag("template_builder_slot_muscle_${item.localId}_${muscle.name}"),
            )
          }
        }
      }

      if (item.isSteadyStateCardio) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(text = "Target Cardio Zone")
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            FilterChip(
              selected = item.targetZone == null,
              onClick = { onEvent(TemplateBuilderUiEvent.ItemTargetZoneChanged(item.localId, null)) },
              label = { Text(text = "Auto") },
              modifier = Modifier.testTag("template_builder_zone_${item.localId}_AUTO"),
            )
            CardioZone.entries.forEach { zone ->
              FilterChip(
                selected = item.targetZone == zone,
                onClick = { onEvent(TemplateBuilderUiEvent.ItemTargetZoneChanged(item.localId, zone)) },
                label = { Text(text = zone.shortLabel()) },
                modifier = Modifier.testTag("template_builder_zone_${item.localId}_${zone.name}"),
              )
            }
          }
        }
      }

      OutlinedTextField(
        value = item.customSectionTitle,
        onValueChange = {
          onEvent(TemplateBuilderUiEvent.ItemCustomTitleChanged(item.localId, it))
        },
        label = { Text(text = "Custom Section Title (Optional)") },
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("template_builder_item_custom_title_${item.localId}"),
      )

      TemplateBuilderItemSetControls(item = item, onEvent = onEvent)

      HorizontalDivider()
      Text(text = "Planned Sets:")
      item.plannedSetRows.forEach { row ->
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("template_builder_planned_row_${item.localId}_${row.rowIndex}"),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = "${row.label} · ${row.goalLabel}")
          TextButton(
            onClick = {
              onEvent(TemplateBuilderUiEvent.ItemSetWarmupToggled(item.localId, row.rowIndex))
            },
          ) {
            Text(text = if (row.isWarmup) "[W] Warmup" else "Working")
          }
        }
      }
    }
  }
}
