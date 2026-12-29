package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.workout.canvas.ActiveWorkoutSetRow
import me.fru1t.gitgood.feature.workout.canvas.CompletedCanvasSetRow
import me.fru1t.gitgood.feature.workout.canvas.CompletedWorkoutSetRow

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScrimSetBuilderSection(
  content: ExerciseScrimContent,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val exerciseItem = content.exerciseItem
  val completedSets = content.todayDraftSets.filter { it.isCompleted }
  val incompleteSets = content.todayDraftSets.filter { !it.isCompleted }
  val firstIncompleteId = incompleteSets.firstOrNull()?.setId
  var revealedDeleteSetId by remember(content.draftExerciseId) { mutableStateOf<String?>(null) }
  val rowCallbacks = remember(onEvent) { ScrimSetOverlayMapper.buildSetRowCallbacks(onEvent) }

  Column(
    modifier = Modifier.fillMaxWidth().testTag("scrim_set_builder"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (content.missingBodyweight) {
      ObsidianCard(
        containerColor = colors.legendarySoftFill,
        borderColor = colors.legendarySoftBorder,
        contentPadding = PaddingValues(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("scrim_missing_bw_banner"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Bodyweight missing for relative load.",
            style = typography.bodyMd,
            color = colors.legendaryHi,
            modifier = Modifier.weight(1f),
          )
          Button(
            onClick = { onEvent(ExerciseScrimUiEvent.OpenQuickBodyweight) },
            colors = ButtonDefaults.buttonColors(
              containerColor = colors.legendary,
              contentColor = colors.inkInverse,
            ),
            modifier = Modifier.testTag("scrim_log_bodyweight_button"),
          ) {
            Text(
              text = "Log Bodyweight",
              style = typography.bodyMd.copy(fontWeight = FontWeight.Bold),
            )
          }
        }
      }
    } else if (content.isBodyweightRelative && content.bwEffLabel != null) {
      Text(
        text = "Bodyweight_eff: ${content.bwEffLabel}",
        style = typography.monoLabelSm,
        color = colors.inkSecondary,
        modifier = Modifier.testTag("scrim_bw_eff_label"),
      )
    }

    if (content.showTier0Notice) {
      Text(
        text = "No baseline yet — log Set 1 to calibrate",
        style = typography.bodyMd,
        color = colors.inkSecondary,
        modifier = Modifier.testTag("scrim_tier0_notice"),
      )
    }

    if (completedSets.isNotEmpty() && exerciseItem != null) {
      Text(
        text = "COMPLETED (${completedSets.size})",
        style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
        color = colors.inkMuted,
      )
      completedSets.forEach { set ->
        CompletedWorkoutSetRow(
          row = CompletedCanvasSetRow(
            sectionId = content.draftExerciseId,
            set = set,
            exercise = exerciseItem,
            isAutoSuperset = false,
            supersetSlotIndex = 0,
          ),
          callbacks = rowCallbacks,
          unitSystem = content.unitSystem,
          showExerciseTitle = false,
          tagPrefix = "scrim_set",
        )
      }
    }

    Text(
      text = "INCOMPLETE (${incompleteSets.size})",
      style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
      color = colors.xp,
    )
    if (incompleteSets.isEmpty()) {
      ObsidianCard(
        containerColor = colors.card.copy(alpha = 0.65f),
        borderColor = colors.border,
        contentPadding = PaddingValues(12.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "All sets completed — add more below if needed.",
          style = typography.bodyMd,
          color = colors.inkSecondary,
        )
      }
    } else if (exerciseItem != null) {
      incompleteSets.forEachIndexed { idx, set ->
        ActiveWorkoutSetRow(
          sectionId = content.draftExerciseId,
          set = set,
          exercise = exerciseItem,
          isSupersetGroup = false,
          supersetSlotIndex = 0,
          isCurrentSet = set.setId == firstIncompleteId,
          canMoveUp = false,
          canMoveDown = false,
          callbacks = rowCallbacks,
          unitSystem = content.unitSystem,
          showTier0Hint = content.showTier0Notice && idx == 0 && set.plannedAnchor == null,
          isSwipeDeleteEnabled = true,
          isDeleteRevealed = revealedDeleteSetId == set.setId,
          onDeleteRevealChanged = { open ->
            revealedDeleteSetId = if (open) {
              set.setId
            } else if (revealedDeleteSetId == set.setId) {
              null
            } else {
              revealedDeleteSetId
            }
          },
          enableDragReorder = false,
          tagPrefix = "scrim_set",
        )
      }
    }

    Text(
      text = "QUICK-ADD SETS",
      style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
      color = colors.inkSecondary,
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.testTag("scrim_quick_add_row"),
    ) {
      content.quickAddPills.filter { it.visible }.forEach { pill ->
        OutlinedButton(
          onClick = { onEvent(ExerciseScrimUiEvent.QuickAddClicked(pill.type)) },
          enabled = pill.enabled,
          shape = RoundedCornerShape(GitGoodRadii.sm),
          border = BorderStroke(1.dp, colors.borderStrong),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.interactive,
            contentColor = colors.inkPrimary,
          ),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier
            .heightIn(min = 38.dp)
            .testTag("scrim_quick_add_${pill.type.name}"),
        ) {
          Text(
            text = "${pill.label} (${pill.previewSummary})",
            style = typography.monoBodyMd.copy(fontWeight = FontWeight.SemiBold),
          )
        }
      }
    }

    HorizontalDivider(color = colors.border)

    ScrimManualBuilderSection(content = content, onEvent = onEvent)
  }
}
