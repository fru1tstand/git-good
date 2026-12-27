package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.components.HoldFillButton
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Obsidian Forge planned SetRow matching mock:
 * - Single horizontal row: Load × Boxed Reactive | `[W][D][F]` | Right-edge `HoldFillButton` (`n`)
 * - Swipe-left-to-delete only (5s undo); zero swipe-right-to-Swap and zero `⋮` button
 * - TalkBack `customActions` parity per ADR-016
 */
@Composable
fun ActiveWorkoutSetRow(
  sectionId: String,
  set: ActiveDraftSetItem,
  exercise: ActiveDraftExerciseItem,
  isSupersetGroup: Boolean,
  supersetSlotIndex: Int,
  isCurrentSet: Boolean,
  canMoveUp: Boolean,
  canMoveDown: Boolean,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
  unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  showTier0Hint: Boolean = false,
  isPrBursting: Boolean = false,
  isDraggedOverlay: Boolean = false,
  isSwipeDeleteEnabled: Boolean = true,
  isDeleteRevealed: Boolean = false,
  onDeleteRevealChanged: (Boolean) -> Unit = {},
  targetPropagationPrompt: TargetPropagationPromptUi? = null,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val wasIncompleteInitially = remember(set.setId) { !set.isCompleted }
  var localPrBursting by remember(set.setId) { mutableStateOf(false) }
  var localPrBurstDone by remember(set.setId) { mutableStateOf(false) }

  LaunchedEffect(set.setId, set.isCompleted, set.isPrFlagged) {
    if (wasIncompleteInitially && set.isCompleted && set.isPrFlagged) {
      if (!localPrBurstDone) localPrBursting = true
    } else {
      localPrBursting = false
      localPrBurstDone = false
    }
  }

  val rowShape = RoundedCornerShape(GitGoodRadii.md)
  val isPrAnticipation = set.isPrFlagged && !set.isCompleted
  val isBursting = isPrBursting || localPrBursting
  val prAnticipation = rememberPrAnticipationState(enabled = isPrAnticipation && !isDraggedOverlay)
  val burstState = rememberPrCompletionBurstState(
    isBursting = isBursting,
    onFinished = {
      localPrBursting = false
      localPrBurstDone = true
    },
  )
  val supersetAccent = colors.supersetColor(supersetSlotIndex)
  val cardContainer = when {
    isDraggedOverlay -> Color(0xFF1A2538)
    isPrAnticipation -> Color.Transparent
    isCurrentSet -> Color(0xFF151E2E)
    isSupersetGroup -> colors.softFill(supersetAccent, alpha = 0.06f)
    else -> colors.card
  }
  val cardBorderStroke = when {
    isDraggedOverlay -> BorderStroke(2.dp, colors.xp)
    isPrAnticipation -> null
    isCurrentSet -> BorderStroke(1.dp, colors.xp.copy(alpha = 0.65f))
    else -> BorderStroke(1.dp, colors.border)
  }
  val talkBackActions = buildSetRowTalkBackActions(sectionId, set, canMoveUp, canMoveDown, onEvent)
  val showZoneBadge = (set.targetZone ?: exercise.targetZone) != null
  val showLrBadge = exercise.defaultLoadMode == LoadMode.INDEPENDENT_PER_SIDE && !set.isUnilateralSplit

  Column(
    modifier = modifier
      .fillMaxWidth()
      .zIndex(if (isBursting) 30f else 0f)
      .semantics { customActions = talkBackActions }
      .testTag(if (isDraggedOverlay) "workout_set_${set.setId}_drag_overlay" else "workout_set_${set.setId}"),
  ) {
    SetRowSwipeRevealBox(
      setId = set.setId,
      enabled = isSwipeDeleteEnabled && !isDraggedOverlay,
      isRevealed = isDeleteRevealed && !isDraggedOverlay,
      onRevealChanged = onDeleteRevealChanged,
      onDeleteClick = { onEvent(ActiveWorkoutUiEvent.DeleteSet(set.setId)) },
      shape = rowShape,
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .graphicsLayer {
            if (isPrAnticipation && !isDraggedOverlay) {
              translationX = prAnticipation.offsetXDp.value.dp.toPx()
              rotationZ = prAnticipation.rotationDeg.value
            }
          }
          .prAnticipationHalo(
            isPrAnticipation && !isDraggedOverlay,
            prAnticipation.glowProgress,
            GitGoodRadii.md,
            colors.legendary,
          ),
      ) {
        Surface(
          shape = rowShape,
          color = cardContainer,
          contentColor = colors.inkPrimary,
          border = cardBorderStroke,
          shadowElevation = if (isDraggedOverlay) 14.dp else 0.dp,
          modifier = Modifier
            .fillMaxWidth()
            .prAnticipationBorder(
              isPrAnticipation && !isDraggedOverlay,
              prAnticipation.glowProgress,
              GitGoodRadii.md,
              colors.legendary,
              colors.legendaryHi,
            )
            .prRowCrackEffect(burstState.crackProgress, isBursting, GitGoodRadii.md, colors.legendaryHi),
        ) {
          val rowBgModifier = if (isPrAnticipation && !isDraggedOverlay) {
            Modifier.clip(rowShape).background(Brush.horizontalGradient(PrAnticipationGradientColors))
          } else {
            Modifier
          }
          Row(
            modifier = Modifier.fillMaxWidth().then(rowBgModifier).height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (isSupersetGroup) {
              Box(modifier = Modifier.width(3.dp).fillMaxHeight().background(supersetAccent))
            }
            Column(
              modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 7.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              if (isSupersetGroup || isPrAnticipation || set.wasSwapped || showZoneBadge || showLrBadge) {
                SetRowHeaderBadges(set, isSupersetGroup, supersetAccent, isPrAnticipation, exercise)
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                SetRowMetricsRow(
                  set = set,
                  exercise = exercise,
                  onEvent = onEvent,
                  unitSystem = unitSystem,
                  modifier = Modifier.weight(1f),
                )
                SetInlineAttributePills(
                  set = set,
                  onClick = { onEvent(ActiveWorkoutUiEvent.OpenAttributesPopover(set.setId)) },
                )
                HoldFillButton(
                  onHoldComplete = { onEvent(ActiveWorkoutUiEvent.CompleteSetAsPlanned(set.setId)) },
                  onShortTap = { onEvent(ActiveWorkoutUiEvent.OpenCustomAchievedEntry(set.setId)) },
                  holdDurationMs = 450L,
                  resetFillOnComplete = false,
                  containerColor = when {
                    isPrAnticipation -> colors.legendarySoftFill
                    isCurrentSet -> colors.xpSoftFill
                    else -> colors.interactive
                  },
                  fillColor = if (isPrAnticipation) colors.legendary else colors.commit,
                  borderColor = when {
                    isPrAnticipation -> colors.legendary
                    isCurrentSet -> colors.xp
                    else -> colors.borderStrong
                  },
                  contentColor = if (isPrAnticipation) colors.legendaryHi else colors.inkPrimary,
                  cornerRadius = GitGoodRadii.sm,
                  holdActionLabel = "Complete set as planned",
                  shortTapActionLabel = "Custom achieved entry",
                  modifier = Modifier.widthIn(min = 48.dp).height(42.dp).testTag("workout_set_${set.setId}_complete_box"),
                ) {
                  Text(
                    text = ActiveWorkoutUiMapper.formatAchievedBoxLabel(set, exercise),
                    style = typography.monoTitleMd.copy(fontWeight = FontWeight.ExtraBold),
                    modifier = Modifier.padding(horizontal = 8.dp),
                  )
                }
              }
              if (showTier0Hint && !set.isCompleted) {
                Text(
                  text = "No baseline yet — log Set 1 to calibrate",
                  style = typography.labelSm,
                  color = colors.inkSecondary,
                  modifier = Modifier.testTag("workout_set_${set.setId}_tier0_hint"),
                )
              }
              val chip = set.liveAdjustmentChip
              if (chip != null && !set.isCompleted) {
                SetRowLiveAdjustmentChip(set.setId, chip, exercise, set, onEvent, unitSystem = unitSystem)
              }
            }
          }
        }
        if (isCurrentSet && !set.isCompleted && !isDraggedOverlay) {
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.xs),
            color = colors.xp,
            border = BorderStroke(1.dp, Color(0xCCBAE6FD)),
            shadowElevation = 6.dp,
            modifier = Modifier
              .align(Alignment.TopEnd)
              .offset(x = 6.dp, y = (-8).dp)
              .zIndex(20f)
              .graphicsLayer { rotationZ = 5f }
              .testTag("workout_set_${set.setId}_current_ribbon"),
          ) {
            Text(
              text = "CURRENT",
              style = typography.monoMicro.copy(fontWeight = FontWeight.ExtraBold),
              color = colors.inkInverse,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.5.dp),
            )
          }
        }
        if (isBursting) {
          PrCompletionBurstPill(
            setId = set.setId,
            burstProgress = burstState.burstProgress,
            modifier = Modifier.align(Alignment.TopCenter).zIndex(30f),
          )
        }
      }
    }
    SetRowTargetPropagationDrawer(
      setId = set.setId,
      prompt = targetPropagationPrompt,
      visible = targetPropagationPrompt != null && !isDraggedOverlay,
      onApply = { onEvent(ActiveWorkoutUiEvent.ApplyTargetPropagation) },
      onClose = { onEvent(ActiveWorkoutUiEvent.DismissTargetPropagation) },
    )
  }
}
