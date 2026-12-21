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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.components.HoldFillButton
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Obsidian Forge planned SetRow featuring:
 * - `Current` ribbon & subtle `accent.xp` border on `isCurrentSet`
 * - Legendary glow/badge on `isPrFlagged`
 * - Implicit pin amber dots (`accent.legendary`) on pinned anchor/reactive (zero lock icons)
 * - Inline `[W][D][F]` colored pills + Live Adjustment chip
 * - Right-edge `[6]` [HoldFillButton] (`200ms` hold -> complete as planned, short tap -> View 7 entry)
 * - Swipe-left delete (5s undo) / swipe-right swap + mandatory `⋮` overflow fallback menu.
 */
@Composable
fun ActiveWorkoutSetRow(
  sectionId: String,
  set: ActiveDraftSetItem,
  exercise: ActiveDraftExerciseItem,
  isSupersetGroup: Boolean,
  supersetSlotIndex: Int,
  isCurrentSet: Boolean,
  unitSystem: UnitSystem,
  canMoveUp: Boolean,
  canMoveDown: Boolean,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
  isPrBursting: Boolean = false,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val dismissState = rememberSwipeToDismissBoxState()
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

  LaunchedEffect(dismissState.currentValue) {
    when (dismissState.currentValue) {
      SwipeToDismissBoxValue.EndToStart -> {
        onEvent(ActiveWorkoutUiEvent.DeleteSet(set.setId))
        dismissState.snapTo(SwipeToDismissBoxValue.Settled)
      }
      SwipeToDismissBoxValue.StartToEnd -> {
        onEvent(ActiveWorkoutUiEvent.SwapSetClicked(set.setId))
        dismissState.snapTo(SwipeToDismissBoxValue.Settled)
      }
      SwipeToDismissBoxValue.Settled -> Unit
    }
  }

  val rowShape = RoundedCornerShape(GitGoodRadii.md)
  val isPrAnticipation = set.isPrFlagged && !set.isCompleted
  val isBursting = isPrBursting || localPrBursting
  val prAnticipation = rememberPrAnticipationState(enabled = isPrAnticipation)
  val burstState = rememberPrCompletionBurstState(
    isBursting = isBursting,
    onFinished = {
      localPrBursting = false
      localPrBurstDone = true
    },
  )
  val supersetAccent = colors.supersetColor(supersetSlotIndex)
  val cardContainer = when {
    isPrAnticipation -> Color.Transparent
    isCurrentSet -> Color(0xFF151E2E)
    isSupersetGroup -> colors.softFill(supersetAccent, alpha = 0.06f)
    else -> colors.card
  }
  val cardBorderStroke = when {
    isPrAnticipation -> null
    isCurrentSet -> BorderStroke(1.dp, colors.xp.copy(alpha = 0.65f))
    else -> BorderStroke(1.dp, colors.border)
  }

  SwipeToDismissBox(
    state = dismissState,
    modifier = modifier.zIndex(if (isBursting) 30f else 0f).testTag("workout_set_${set.setId}"),
    backgroundContent = {
      Row(
        modifier = Modifier.fillMaxWidth().fillMaxHeight().clip(rowShape).background(colors.elevated)
          .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "⇄ Swap", style = typography.monoLabelSm, color = colors.xpHi)
        Text(text = "🗑 Delete", style = typography.monoLabelSm, color = colors.destructive)
      }
    },
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .graphicsLayer {
          if (isPrAnticipation) {
            translationX = prAnticipation.offsetXDp.value.dp.toPx()
            rotationZ = prAnticipation.rotationDeg.value
          }
        }
        .prAnticipationHalo(isPrAnticipation, prAnticipation.glowProgress, GitGoodRadii.md, colors.legendary),
    ) {
      Surface(
        shape = rowShape,
        color = cardContainer,
        contentColor = colors.inkPrimary,
        border = cardBorderStroke,
        modifier = Modifier
          .fillMaxWidth()
          .prAnticipationBorder(
            isPrAnticipation,
            prAnticipation.glowProgress,
            GitGoodRadii.md,
            colors.legendary,
            colors.legendaryHi,
          )
          .prRowCrackEffect(burstState.crackProgress, isBursting, GitGoodRadii.md, colors.legendaryHi),
      ) {
        val rowBgModifier = if (isPrAnticipation) {
          Modifier.clip(rowShape).background(Brush.horizontalGradient(PrAnticipationGradientColors))
        } else {
          Modifier
        }
        Row(
          modifier = Modifier.fillMaxWidth().then(rowBgModifier).height(IntrinsicSize.Min),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (isSupersetGroup) {
            Box(
              modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(supersetAccent),
            )
          }

          Column(
            modifier = Modifier
              .weight(1f)
              .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            if (isSupersetGroup || isPrAnticipation || set.wasSwapped) {
              SetRowHeaderBadges(
                set = set,
                isSupersetGroup = isSupersetGroup,
                supersetAccent = supersetAccent,
                isPrAnticipation = isPrAnticipation,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              SetRowMetricsAndMetaColumn(
                set = set,
                exercise = exercise,
                unitSystem = unitSystem,
                onEvent = onEvent,
                modifier = Modifier.weight(1f),
              )

              HoldFillButton(
                onHoldComplete = { onEvent(ActiveWorkoutUiEvent.CompleteSetAsPlanned(set.setId)) },
                onShortTap = { onEvent(ActiveWorkoutUiEvent.OpenCustomAchievedEntry(set.setId)) },
                holdDurationMs = 450L,
                containerColor = if (isPrAnticipation) colors.legendarySoftFill else colors.interactive,
                fillColor = if (isPrAnticipation) colors.legendary else colors.commit,
                borderColor = when {
                  isPrAnticipation -> colors.legendarySoftBorder
                  isCurrentSet -> colors.xpSoftBorder
                  else -> colors.borderStrong
                },
                contentColor = if (isPrAnticipation) colors.legendaryHi else colors.inkPrimary,
                cornerRadius = GitGoodRadii.sm,
                holdActionLabel = "Complete set as planned",
                shortTapActionLabel = "Custom achieved entry",
                modifier = Modifier.testTag("workout_set_${set.setId}_complete_box"),
              ) {
                Text(
                  text = ActiveWorkoutUiMapper.formatAchievedBoxLabel(set),
                  style = typography.monoTitleMd,
                  modifier = Modifier.padding(horizontal = 8.dp),
                )
              }

              SetRowOverflowMenu(
                set = set,
                sectionId = sectionId,
                canMoveUp = canMoveUp,
                canMoveDown = canMoveDown,
                onEvent = onEvent,
              )
            }

            val chip = set.liveAdjustmentChip
            if (chip != null && !set.isCompleted) {
              SetRowLiveAdjustmentChip(
                setId = set.setId,
                chip = chip,
                exercise = exercise,
                set = set,
                onEvent = onEvent,
              )
            }
          }
        }
      }

      if (isCurrentSet && !set.isCompleted) {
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
}
