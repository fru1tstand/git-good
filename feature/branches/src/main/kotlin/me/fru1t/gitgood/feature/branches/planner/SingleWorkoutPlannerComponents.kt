package me.fru1t.gitgood.feature.branches.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.displayLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlannerConstraintsCard(
  content: SingleWorkoutPlannerContent,
  onEvent: (SingleWorkoutPlannerUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("planner_constraints_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(text = "Planning Constraints")

      Text(text = "Target Muscles (leave empty for Neglect/Freshness auto)")
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        MajorMuscleGroup.entries.forEach { muscle ->
          FilterChip(
            selected = muscle in content.selectedMuscles,
            onClick = { onEvent(SingleWorkoutPlannerUiEvent.ToggleMuscleFilter(muscle)) },
            label = { Text(text = muscle.displayName) },
            modifier = Modifier.testTag("planner_muscle_${muscle.name}"),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Duration Target: ${content.targetDurationMinutes} min",
          modifier = Modifier.testTag("planner_duration_label"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedButton(
            onClick = {
              onEvent(SingleWorkoutPlannerUiEvent.DurationChanged(content.targetDurationMinutes - 10))
            },
            enabled = content.targetDurationMinutes > SingleWorkoutPlannerUiMapper.MIN_DURATION_MINUTES,
            modifier = Modifier.testTag("planner_duration_minus"),
          ) { Text(text = "-10m") }
          OutlinedButton(
            onClick = {
              onEvent(SingleWorkoutPlannerUiEvent.DurationChanged(content.targetDurationMinutes + 10))
            },
            enabled = content.targetDurationMinutes < SingleWorkoutPlannerUiMapper.MAX_DURATION_MINUTES,
            modifier = Modifier.testTag("planner_duration_plus"),
          ) { Text(text = "+10m") }
        }
      }

      val clampedEffort = EffortLevelSpec.clamp(content.effortSlider)
      val effortSpec = EffortLevelSpec.resolve(clampedEffort)
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Effort Readiness: ${effortSpec.label} ($clampedEffort/${EffortLevelSpec.MAX})",
            modifier = Modifier.testTag("planner_effort_label"),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
              onClick = {
                onEvent(SingleWorkoutPlannerUiEvent.EffortSliderChanged(clampedEffort - 1))
              },
              enabled = clampedEffort > EffortLevelSpec.MIN,
              modifier = Modifier.testTag("planner_effort_minus"),
            ) { Text(text = "-") }
            OutlinedButton(
              onClick = {
                onEvent(SingleWorkoutPlannerUiEvent.EffortSliderChanged(clampedEffort + 1))
              },
              enabled = clampedEffort < EffortLevelSpec.MAX,
              modifier = Modifier.testTag("planner_effort_plus"),
            ) { Text(text = "+") }
          }
        }
        Slider(
          value = clampedEffort.toFloat(),
          onValueChange = { onEvent(SingleWorkoutPlannerUiEvent.EffortSliderChanged(it.roundToInt())) },
          valueRange = EffortLevelSpec.MIN.toFloat()..EffortLevelSpec.MAX.toFloat(),
          steps = 5,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("planner_effort_slider"),
        )
      }

      Text(text = "Catalog Scope")
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = content.catalogScope == CatalogScope.ENABLED_ONLY,
          onClick = { onEvent(SingleWorkoutPlannerUiEvent.CatalogScopeChanged(CatalogScope.ENABLED_ONLY)) },
          label = { Text(text = "Enabled Only") },
          modifier = Modifier.testTag("planner_scope_enabled_only"),
        )
        FilterChip(
          selected = content.catalogScope == CatalogScope.FULL_CATALOG_AND_WEB,
          onClick = {
            onEvent(SingleWorkoutPlannerUiEvent.CatalogScopeChanged(CatalogScope.FULL_CATALOG_AND_WEB))
          },
          label = { Text(text = "Full Catalog + Web") },
          modifier = Modifier.testTag("planner_scope_full_web"),
        )
      }

      Text(text = "Available Equipment (empty = any)")
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        EquipmentType.entries.forEach { equip ->
          FilterChip(
            selected = equip in content.selectedEquipment,
            onClick = { onEvent(SingleWorkoutPlannerUiEvent.ToggleEquipmentFilter(equip)) },
            label = { Text(text = equip.displayLabel()) },
            modifier = Modifier.testTag("planner_equip_${equip.name}"),
          )
        }
      }

      OutlinedTextField(
        value = content.refinementPrompt,
        onValueChange = { onEvent(SingleWorkoutPlannerUiEvent.RefinementPromptChanged(it)) },
        label = { Text(text = "AI Refinement Prompt (optional)") },
        placeholder = { Text(text = "e.g., swap barbell for dumbbells") },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("planner_refinement_input"),
      )

      Button(
        onClick = { onEvent(SingleWorkoutPlannerUiEvent.GenerateBothPlans) },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("planner_generate_both_button"),
      ) {
        Text(text = "Generate / Refresh Plans")
      }
    }
  }
}

@Composable
internal fun PlannedExerciseRowCard(
  row: PlannedExerciseRowUi,
  source: PlanSource,
  onEvent: (SingleWorkoutPlannerUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val lockLabel = if (row.isLocked) "Unlock" else "Lock"
  val tagPrefix = "planner_${source.name.lowercase()}_slot_${row.exerciseId}"
  val actions = listOf(
    OverflowMenuAction(id = "toggle_lock", label = lockLabel),
    OverflowMenuAction(id = "reroll_unlocked", label = "Reroll Unlocked"),
  )

  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag(tagPrefix),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        val lockBadge = if (row.isLocked) " [LOCKED]" else ""
        Text(text = "${row.canonicalName}$lockBadge")
        val targetPart = row.predictedTargetLabel?.let { " · $it" } ?: ""
        Text(text = "${row.setsAndRepRangeLabel}$targetPart · ${row.restLabel}")
        row.rationale?.let { Text(text = it) }
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(
          onClick = { onEvent(SingleWorkoutPlannerUiEvent.ToggleLockExercise(row.exerciseId)) },
          modifier = Modifier.testTag("${tagPrefix}_lock_button"),
        ) {
          Text(text = lockLabel)
        }
        RowOverflowFallbackMenu(
          actions = actions,
          onActionClick = { action ->
            when (action.id) {
              "toggle_lock" -> onEvent(SingleWorkoutPlannerUiEvent.ToggleLockExercise(row.exerciseId))
              "reroll_unlocked" -> onEvent(SingleWorkoutPlannerUiEvent.RerollUnlocked(source))
            }
          },
          tagPrefix = tagPrefix,
          compact = true,
          compactHorizontalPadding = 4.dp,
        )
      }
    }
  }
}

@Composable
internal fun SavePlanAsTemplateDialog(
  state: SavePlanAsTemplateDialogState,
  onNameChanged: (String) -> Unit,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  val isValid = state.templateName.isNotBlank()
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("planner_save_template_dialog"),
    title = { Text(text = "Save Plan as Template") },
    text = {
      OutlinedTextField(
        value = state.templateName,
        onValueChange = onNameChanged,
        label = { Text(text = "Template Name") },
        singleLine = true,
        isError = !isValid,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("planner_save_template_name_input"),
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        enabled = isValid,
        modifier = Modifier.testTag("planner_save_template_confirm"),
      ) {
        Text(text = "Save")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("planner_save_template_dismiss"),
      ) {
        Text(text = "Cancel")
      }
    },
  )
}
