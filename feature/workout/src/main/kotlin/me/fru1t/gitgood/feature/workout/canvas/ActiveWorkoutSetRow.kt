package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.animation.core.Animatable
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
  callbacks: WorkoutSetRowCallbacks,
  modifier: Modifier = Modifier,
  isEffortLocked: Boolean = true,
  unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  showTier0Hint: Boolean = false,
  isPrBursting: Boolean = false,
  isDraggedOverlay: Boolean = false,
  isSwipeDeleteEnabled: Boolean = true,
  isDeleteRevealed: Boolean = false,
  onDeleteRevealChanged: (Boolean) -> Unit = {},
  targetPropagationPrompt: TargetPropagationPromptUi? = null,
  enableDragReorder: Boolean = true,
  anchorPopTrigger: Int = 0,
  reactivePopTrigger: Int = 0,
  tagPrefix: String = "workout_set",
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

  val rowHoldProgress = remember(set.setId) { Animatable(0f) }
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
  val talkBackActions = buildSetRowTalkBackActions(
    sectionId = sectionId, set = set,
    canMoveUp = enableDragReorder && canMoveUp, canMoveDown = enableDragReorder && canMoveDown,
    callbacks = callbacks, isEffortLocked = isEffortLocked,
  )
  val showZoneBadge = (set.targetZone ?: exercise.targetZone) != null
  val showLrBadge = exercise.defaultLoadMode == LoadMode.INDEPENDENT_PER_SIDE && !set.isUnilateralSplit
  val showE1rmPr = shouldShowE1rmHeaderPr(set.prTypes)

  Column(
    modifier = modifier
      .fillMaxWidth()
      .zIndex(if (isBursting) 30f else 0f)
      .semantics { customActions = talkBackActions }
      .testTag(if (isDraggedOverlay) "${tagPrefix}_${set.setId}_drag_overlay" else "${tagPrefix}_${set.setId}"),
  ) {
    SetRowSwipeRevealBox(
      setId = set.setId,
      enabled = isSwipeDeleteEnabled && !isDraggedOverlay,
      isRevealed = isDeleteRevealed && !isDraggedOverlay,
      onRevealChanged = onDeleteRevealChanged,
      onDeleteClick = { callbacks.onDeleteSet(set.setId) },
      shape = rowShape,
      tagPrefix = tagPrefix,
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
            Modifier.clip(rowShape)
          }
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .then(rowBgModifier)
              .plannedRowHoldFillSweep(
                progress = rowHoldProgress,
                fillColor = if (isPrAnticipation) colors.legendary else colors.commit,
                fillAlpha = if (isPrAnticipation) 0.42f else 0.38f,
              )
              .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (isSupersetGroup) {
              Box(modifier = Modifier.width(3.dp).fillMaxHeight().background(supersetAccent))
            }
            Column(
              modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 7.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              if (isSupersetGroup || showE1rmPr || set.wasSwapped || showZoneBadge || showLrBadge) {
                SetRowHeaderBadges(set, isSupersetGroup, supersetAccent, exercise, tagPrefix = tagPrefix)
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                SetRowMetricsRow(
                  set = set,
                  exercise = exercise,
                  callbacks = callbacks,
                  isEffortLocked = isEffortLocked,
                  unitSystem = unitSystem,
                  anchorPopTrigger = anchorPopTrigger,
                  reactivePopTrigger = reactivePopTrigger,
                  tagPrefix = tagPrefix,
                  modifier = Modifier.weight(1f),
                )
                SetInlineAttributePills(
                  set = set,
                  onClick = { callbacks.onOpenAttributes(set.setId) },
                  tagPrefix = tagPrefix,
                )
                HoldFillButton(
                  onHoldComplete = { callbacks.onCompleteAsPlanned(set.setId) },
                  onShortTap = { callbacks.onOpenCustomAchieved(set.setId) },
                  enabled = isEffortLocked,
                  holdDurationMs = 450L,
                  resetFillOnComplete = false,
                  drawInternalFill = false,
                  externalProgress = rowHoldProgress,
                  containerColor = when {
                    isPrAnticipation -> colors.legendarySoftFill
                    isCurrentSet -> colors.xpSoftFill
                    else -> colors.interactive
                  },
                  fillColor = if (isPrAnticipation) colors.legendary else colors.commit,
                  borderColor = if (isPrAnticipation) colors.legendary else if (isCurrentSet) colors.xp else colors.borderStrong,
                  contentColor = if (isPrAnticipation) colors.legendaryHi else colors.inkPrimary,
                  cornerRadius = GitGoodRadii.sm,
                  holdActionLabel = "Complete set as planned",
                  shortTapActionLabel = "Custom achieved entry",
                  modifier = Modifier.widthIn(min = 48.dp).height(42.dp).testTag("${tagPrefix}_${set.setId}_complete_box"),
                ) {
                  Text(
                    text = ActiveWorkoutUiMapper.formatAchievedBoxLabel(set, exercise, isEffortLocked),
                    style = typography.monoTitleMd.copy(fontWeight = FontWeight.ExtraBold),
                    modifier = Modifier.padding(horizontal = 8.dp),
                  )
                }
              }
              if (showTier0Hint && !set.isCompleted) {
                Text("No baseline yet — log Set 1 to calibrate", style = typography.labelSm, color = colors.inkSecondary, modifier = Modifier.testTag("${tagPrefix}_${set.setId}_tier0_hint"))
              }
              val chip = set.liveAdjustmentChip
              if (chip != null && !set.isCompleted) {
                SetRowLiveAdjustmentChip(
                  setId = set.setId,
                  chip = chip,
                  exercise = exercise,
                  set = set,
                  onApply = { callbacks.onApplyLiveAdjustment(set.setId) },
                  onDismiss = { callbacks.onDismissLiveAdjustment(set.setId) },
                  unitSystem = unitSystem,
                  tagPrefix = tagPrefix,
                )
              }
            }
          }
        }
        if (isCurrentSet && !set.isCompleted && !isDraggedOverlay) {
          CurrentSetRibbon(
            modifier = Modifier
              .align(Alignment.TopEnd)
              .testTag("${tagPrefix}_${set.setId}_current_ribbon"),
          )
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
      onApply = callbacks.onApplyTargetPropagation,
      onClose = callbacks.onDismissTargetPropagation,
      tagPrefix = tagPrefix,
    )
  }
}
