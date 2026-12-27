package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.components.HoldFillButton
import me.fru1t.gitgood.core.ui.components.SetStatusTagPill
import me.fru1t.gitgood.core.ui.shortLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Compact dimmed `surface.completed` row inside the Unified Completed Block on View 5 (zero `⋮`). */
@Composable
fun CompletedWorkoutSetRow(
  row: CompletedCanvasSetRow,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
  unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  isPrBursting: Boolean = false,
  onPrBurstFinished: () -> Unit = {},
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val set = row.set
  val supersetAccent = colors.supersetColor(row.supersetSlotIndex)
  val effectiveZone = set.targetZone ?: row.exercise.targetZone
  val burstState = rememberPrCompletionBurstState(
    isBursting = isPrBursting,
    onFinished = onPrBurstFinished,
  )
  val talkBackActions = listOf(
    CustomAccessibilityAction("Un-complete set") {
      onEvent(ActiveWorkoutUiEvent.UncompleteSet(set.setId))
      true
    },
    CustomAccessibilityAction("Edit metrics") {
      onEvent(ActiveWorkoutUiEvent.OpenInlineMetricEditor(set.setId, focusAnchor = false))
      true
    },
    CustomAccessibilityAction("Attributes") {
      onEvent(ActiveWorkoutUiEvent.OpenAttributesPopover(set.setId))
      true
    },
  )

  Box(
    modifier = modifier
      .fillMaxWidth()
      .zIndex(if (isPrBursting) 30f else 0f),
  ) {
    Surface(
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = if (row.isAutoSuperset) colors.softFill(supersetAccent, alpha = 0.06f) else colors.completed,
      contentColor = colors.inkSecondary,
      border = BorderStroke(1.dp, colors.border.copy(alpha = 0.65f)),
      modifier = Modifier
        .fillMaxWidth()
        .semantics { customActions = talkBackActions }
        .prRowCrackEffect(
          crackProgress = burstState.crackProgress,
          active = isPrBursting,
          cornerRadius = GitGoodRadii.sm,
          highlightColor = colors.legendaryHi,
        )
        .testTag("workout_set_${set.setId}"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (row.isAutoSuperset) {
          Box(
            modifier = Modifier
              .width(3.dp)
              .fillMaxHeight()
              .background(supersetAccent)
              .testTag("workout_set_${set.setId}_superset_rail"),
          )
        }
        Column(
          modifier = Modifier
            .weight(1f)
            .padding(horizontal = 10.dp, vertical = 7.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = row.exercise.customSectionTitle ?: set.exerciseCanonicalName,
              style = typography.labelSm.copy(fontWeight = FontWeight.SemiBold),
              color = colors.inkSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier
                .weight(1f, fill = false)
                .clickable { onEvent(ActiveWorkoutUiEvent.ExerciseHeaderClicked(row.exercise.draftExerciseId)) },
            )
            if (effectiveZone != null) {
              SetStatusTagPill(
                label = effectiveZone.shortLabel(),
                accent = colors.cardio,
                modifier = Modifier
                  .semantics(mergeDescendants = true) {}
                  .testTag("workout_set_${set.setId}_zone_badge"),
              )
            }
            if (row.isAutoSuperset) {
              SetStatusTagPill(
                label = "SUPERSET",
                accent = supersetAccent,
                modifier = Modifier.testTag("workout_set_${set.setId}_superset_pill"),
              )
            }
            if (set.isPrFlagged) {
              Text(
                text = "🏆 PR",
                style = typography.monoMicro.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.legendaryHi,
                modifier = Modifier.testTag("workout_set_${set.setId}_pr_badge"),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier = Modifier
                .weight(1f)
                .clickable { onEvent(ActiveWorkoutUiEvent.OpenInlineMetricEditor(set.setId, focusAnchor = false)) },
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = ActiveWorkoutUiMapper.formatAnchorText(set, row.exercise, unitSystem),
                style = typography.monoBodyMd.copy(fontWeight = FontWeight.Bold),
                color = colors.inkSecondary,
                modifier = Modifier.testTag("workout_set_${set.setId}_anchor_metric"),
              )
              Text(text = "×", style = typography.monoMicro, color = colors.inkMuted)
              Text(
                text = ActiveWorkoutUiMapper.formatReactiveText(set, row.exercise),
                style = typography.monoBodyMd.copy(fontWeight = FontWeight.Bold),
                color = colors.inkSecondary,
                modifier = Modifier.testTag("workout_set_${set.setId}_reactive_metric"),
              )
            }

            SetInlineAttributePills(
              set = set,
              compact = true,
              onClick = { onEvent(ActiveWorkoutUiEvent.OpenAttributesPopover(set.setId)) },
            )

            HoldFillButton(
              onHoldComplete = { onEvent(ActiveWorkoutUiEvent.UncompleteSet(set.setId)) },
              onShortTap = { onEvent(ActiveWorkoutUiEvent.OpenInlineMetricEditor(set.setId, focusAnchor = false)) },
              holdDurationMs = 450L,
              resetFillOnComplete = false,
              containerColor = if (set.isPrFlagged) colors.legendarySoftFill else colors.commitSoftFill,
              fillColor = colors.destructive,
              borderColor = if (set.isPrFlagged) colors.legendarySoftBorder else colors.commitSoftBorder,
              contentColor = if (set.isPrFlagged) colors.legendaryHi else colors.commitHi,
              cornerRadius = GitGoodRadii.sm,
              holdActionLabel = "Hold to un-complete set",
              shortTapActionLabel = "Edit completed set",
              modifier = Modifier
                .widthIn(min = 42.dp)
                .height(28.dp)
                .testTag("workout_set_${set.setId}_complete_box"),
            ) {
              Text(
                text = ActiveWorkoutUiMapper.formatAchievedBoxLabel(set, row.exercise),
                style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(horizontal = 6.dp),
              )
            }
          }
        }
      }
    }
    if (isPrBursting) {
      PrCompletionBurstPill(
        setId = set.setId,
        burstProgress = burstState.burstProgress,
        modifier = Modifier
          .align(Alignment.TopCenter)
          .zIndex(30f),
      )
    }
  }
}
