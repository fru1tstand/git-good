package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Dashed drop-slot ghost + floating lifted card rendered in the overlay [Box] during hold-drag. */
@Composable
internal fun BoxScope.TemplateBuilderDragOverlayLayer(
  items: List<TemplateBuilderItemUi>,
  supersetSlotByGroupId: Map<String, Int>,
  controller: TemplateBuilderDragController,
) {
  val colors = GitGoodTheme.colors
  val drag = controller.dragState ?: return
  val draggedItem = items.firstOrNull { it.localId == drag.localId } ?: return
  val targetLocalId = items.getOrNull(drag.targetIdx)?.localId
  val ghostTargetY = ((targetLocalId?.let { controller.slotRootYs[it] } ?: drag.anchorCardRootY) -
    controller.containerRootTopY)
  val animatedGhostY by animateFloatAsState(
    targetValue = ghostTargetY,
    animationSpec = tween(durationMillis = DRAG_DISPLACEMENT_MS, easing = DragDisplacementEase),
    label = "tpl_drop_ghost_y",
  )

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = GitGoodSpacing.screenHorizontal)
      .height(COLLAPSED_CARD_HEIGHT)
      .zIndex(10f)
      .graphicsLayer { translationY = animatedGhostY }
      .clip(RoundedCornerShape(GitGoodRadii.md))
      .background(colors.xpSoftFill.copy(alpha = 0.45f))
      .drawBehind {
        val r = GitGoodRadii.md.toPx()
        drawRoundRect(
          color = colors.xp.copy(alpha = 0.6f),
          cornerRadius = CornerRadius(r, r),
          style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))),
        )
      }
      .testTag("template_builder_drop_ghost"),
  )

  val baseY = (controller.slotRootYs[drag.localId] ?: drag.anchorCardRootY) - controller.containerRootTopY
  CollapsedTemplateItemDragCard(
    item = draggedItem,
    isDragged = true,
    supersetSlotIndex = draggedItem.supersetGroupId?.let { supersetSlotByGroupId[it] } ?: 0,
    modifier = Modifier
      .padding(horizontal = GitGoodSpacing.screenHorizontal)
      .zIndex(30f)
      .graphicsLayer {
        translationY = baseY + drag.deltaY
        scaleX = 1.03f
        scaleY = 1.03f
      }
      .testTag("template_builder_drag_overlay"),
  )
}

@Composable
internal fun CollapsedTemplateItemDragCard(
  item: TemplateBuilderItemUi,
  isDragged: Boolean,
  supersetSlotIndex: Int,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val isSlot = item.itemType == TemplateItemType.MUSCLE_SLOT
  val muscle = item.slotMajorMuscle ?: MajorMuscleGroup.CHEST
  val shape = RoundedCornerShape(GitGoodRadii.md)
  val borderColor = if (isDragged) colors.xp else if (isSlot) colors.xpSoftBorder else colors.borderStrong

  Surface(
    shape = shape,
    color = if (isDragged) colors.elevated else if (isSlot) colors.xpSoftFill else colors.card,
    border = if (isSlot) null else BorderStroke(if (isDragged) 2.dp else 1.dp, borderColor),
    shadowElevation = if (isDragged) 14.dp else 0.dp,
    modifier = modifier
      .fillMaxWidth()
      .height(COLLAPSED_CARD_HEIGHT)
      .then(
        if (isSlot) {
          Modifier.drawBehind {
            val r = GitGoodRadii.md.toPx()
            drawRoundRect(
              color = borderColor,
              cornerRadius = CornerRadius(r, r),
              style = Stroke(width = if (isDragged) 2.dp.toPx() else 1.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
            )
          }
        } else {
          Modifier
        },
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        if (isSlot) {
          MuscleIcon(muscle = muscle, tint = colors.xpHi, size = 18.dp)
        } else if (item.isGroupedInSuperset) {
          Box(
            modifier = Modifier
              .size(width = 4.dp, height = 24.dp)
              .clip(RoundedCornerShape(GitGoodRadii.full))
              .background(colors.supersetColor(supersetSlotIndex)),
          )
        }
        Text(
          text = if (isSlot) "✦ ${muscle.displayName} Slot" else item.title,
          style = typography.titleMd.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
          color = if (isSlot) colors.xpHi else colors.inkPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
        )
        if (!isSlot) {
          Text(
            text = "(${item.targetSetCount} sets)",
            style = typography.monoLabelSm,
            color = colors.inkSecondary,
          )
        }
      }
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = colors.interactive,
        border = BorderStroke(1.dp, colors.borderStrong),
      ) {
        Text(
          text = "⋮⋮",
          style = typography.monoLabelSm,
          color = colors.inkMuted,
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
      }
    }
  }
}
