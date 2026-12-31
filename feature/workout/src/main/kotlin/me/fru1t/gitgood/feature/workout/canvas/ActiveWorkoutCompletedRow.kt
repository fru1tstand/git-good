package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.components.HoldFillButton
import me.fru1t.gitgood.core.ui.components.SetStatusTagPill
import me.fru1t.gitgood.core.ui.components.WorkoutSetMetricPair
import me.fru1t.gitgood.core.ui.shortLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Compact dimmed `surface.completed` row inside the Unified Completed Block on View 5 (zero `⋮`). */
@Composable
fun CompletedWorkoutSetRow(
  row: CompletedCanvasSetRow,
  callbacks: WorkoutSetRowCallbacks,
  modifier: Modifier = Modifier,
  unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  isPrBursting: Boolean = false,
  onPrBurstFinished: () -> Unit = {},
  showExerciseTitle: Boolean = true,
  tagPrefix: String = "workout_set",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val set = row.set
  val supersetAccent = colors.supersetColor(row.supersetSlotIndex)
  val effectiveZone = set.targetZone ?: row.exercise.targetZone
  val showE1rmPr = shouldShowE1rmHeaderPr(set.prTypes)
  val rowUndoProgress = remember(set.setId) { Animatable(0f) }
  var isHoldingUndo by remember(set.setId) { mutableStateOf(false) }
  val burstState = rememberPrCompletionBurstState(
    isBursting = isPrBursting,
    onFinished = onPrBurstFinished,
  )
  val talkBackActions = listOf(
    CustomAccessibilityAction("Un-complete set") {
      callbacks.onUncomplete(set.setId)
      true
    },
    CustomAccessibilityAction("Edit metrics") {
      callbacks.onOpenInlineMetricEditor(set.setId, false)
      true
    },
    CustomAccessibilityAction("Attributes") {
      callbacks.onOpenAttributes(set.setId)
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
        .testTag("${tagPrefix}_${set.setId}"),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(GitGoodRadii.sm))
          .completedRowUndoFillSweep(
            progress = rowUndoProgress,
            isHoldingUndo = isHoldingUndo,
            fillColor = if (set.isPrFlagged) colors.legendary else colors.commit,
            fillAlpha = if (set.isPrFlagged) 0.38f else 0.34f,
          )
          .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (row.isAutoSuperset) {
          Box(
            modifier = Modifier
              .width(3.dp)
              .fillMaxHeight()
              .background(supersetAccent)
              .testTag("${tagPrefix}_${set.setId}_superset_rail"),
          )
        }
        Column(
          modifier = Modifier
            .weight(1f)
            .padding(horizontal = 10.dp, vertical = 7.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (showExerciseTitle || effectiveZone != null || row.isAutoSuperset || showE1rmPr) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (showExerciseTitle) {
                Text(
                  text = row.exercise.customSectionTitle ?: set.exerciseCanonicalName,
                  style = typography.labelSm.copy(fontWeight = FontWeight.SemiBold),
                  color = colors.inkSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier
                    .weight(1f, fill = false)
                    .clickable(enabled = callbacks.onExerciseHeaderClick != null) {
                      callbacks.onExerciseHeaderClick?.invoke(row.exercise.draftExerciseId)
                    },
                )
              }
              if (effectiveZone != null) {
                SetStatusTagPill(
                  label = effectiveZone.shortLabel(),
                  accent = colors.cardio,
                  modifier = Modifier
                    .semantics(mergeDescendants = true) {}
                    .testTag("${tagPrefix}_${set.setId}_zone_badge"),
                )
              }
              if (row.isAutoSuperset) {
                SetStatusTagPill(
                  label = "SUPERSET",
                  accent = supersetAccent,
                  modifier = Modifier.testTag("${tagPrefix}_${set.setId}_superset_pill"),
                )
              }
              if (showE1rmPr) {
                SetStatusTagPill(
                  label = "e1RM PR",
                  accent = colors.legendaryHi,
                  modifier = Modifier.testTag("${tagPrefix}_${set.setId}_pr_badge"),
                )
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            WorkoutSetMetricPair(
              anchorValue = ActiveWorkoutUiMapper.formatAnchorValueOnly(set, row.exercise, unitSystem),
              anchorUnit = ActiveWorkoutUiMapper.formatAnchorUnitOnly(set, row.exercise, unitSystem),
              reactiveValue = ActiveWorkoutUiMapper.formatReactiveValueOnly(set, row.exercise),
              reactiveUnit = ActiveWorkoutUiMapper.formatReactiveUnitOnly(set, row.exercise),
              isAnchorPinned = set.isAnchorPinned,
              isReactivePinned = set.isReactivePinned,
              isAnchorPr = PrType.ANCHOR_AT_REACTIVE in set.prTypes,
              isReactivePr = PrType.REACTIVE_AT_ANCHOR in set.prTypes,
              isUnilateralSplit = set.isUnilateralSplit,
              isDimmed = true,
              anchorModifier = Modifier.testTag("${tagPrefix}_${set.setId}_anchor_metric"),
              reactiveModifier = Modifier.testTag("${tagPrefix}_${set.setId}_reactive_metric"),
              anchorPinDotModifier = Modifier.testTag("${tagPrefix}_${set.setId}_anchor_pin_dot"),
              reactivePinDotModifier = Modifier.testTag("${tagPrefix}_${set.setId}_reactive_pin_dot"),
              anchorPrModifier = Modifier.testTag("${tagPrefix}_${set.setId}_anchor_pr"),
              reactivePrModifier = Modifier.testTag("${tagPrefix}_${set.setId}_reactive_pr"),
              onAnchorClick = { callbacks.onOpenInlineMetricEditor(set.setId, true) },
              onReactiveClick = { callbacks.onOpenInlineMetricEditor(set.setId, false) },
              modifier = Modifier.weight(1f),
            )

            SetInlineAttributePills(
              set = set,
              compact = true,
              onClick = { callbacks.onOpenAttributes(set.setId) },
              tagPrefix = tagPrefix,
            )

            HoldFillButton(
              onHoldComplete = { callbacks.onUncomplete(set.setId) },
              onShortTap = { callbacks.onOpenInlineMetricEditor(set.setId, false) },
              holdDurationMs = 450L,
              resetFillOnComplete = false,
              drawInternalFill = false,
              externalProgress = rowUndoProgress,
              onHoldingChanged = { isHoldingUndo = it },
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
                .testTag("${tagPrefix}_${set.setId}_complete_box"),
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
