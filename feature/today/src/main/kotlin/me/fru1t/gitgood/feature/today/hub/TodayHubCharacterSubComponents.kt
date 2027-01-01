package me.fru1t.gitgood.feature.today.hub

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.components.FloatingGeometricBackdrop
import me.fru1t.gitgood.core.ui.components.HudCornerReticles
import me.fru1t.gitgood.core.ui.components.NonagonRadar
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

internal val HUD_EASE = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
internal const val HUD_DURATION_MS = 520

@Composable
internal fun MuscleBalanceExpandableStrip(
  balancePercent: Int,
  shares: Map<MajorMuscleGroup, Float>,
  targetShares: Map<MajorMuscleGroup, Float>,
  readinessByMuscle: Map<MajorMuscleGroup, Float>,
  neglectedMuscles: Set<MajorMuscleGroup>,
  expanded: Boolean,
  dimmedForSkill: Boolean,
  onToggle: () -> Unit,
  onAxisClick: (MajorMuscleGroup) -> Unit,
  isBalanceEarlyData: Boolean = false,
  scrollOffsetPx: () -> Float = { 0f },
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val density = LocalDensity.current
  val cardAlpha by animateFloatAsState(
    targetValue = if (dimmedForSkill) 0.78f else 1f,
    animationSpec = tween(HUD_DURATION_MS, easing = HUD_EASE),
    label = "nonagon_card_alpha",
  )
  val expandProgress by animateFloatAsState(
    targetValue = if (expanded) 1f else 0f,
    animationSpec = tween(durationMillis = HUD_DURATION_MS, easing = HUD_EASE),
    label = "nonagon_expand_progress",
  )
  val detailAlpha = ((expandProgress - 0.40f) / 0.60f).coerceIn(0f, 1f)

  var containerCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
  var miniAnchorCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
  var containerWidthPx by remember { mutableFloatStateOf(0f) }
  var headerHeightPx by remember { mutableFloatStateOf(0f) }
  var miniCenterX by remember { mutableFloatStateOf(0f) }
  var miniCenterY by remember { mutableFloatStateOf(0f) }

  val shape = RoundedCornerShape(GitGoodRadii.lg)
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .graphicsLayer { alpha = cardAlpha }
      .clip(shape)
      .background(
        Brush.linearGradient(
          colors = listOf(
            colors.elevated.copy(alpha = 0.94f),
            colors.canvas.copy(alpha = 0.97f),
          ),
        ),
      )
      .border(
        width = 1.dp,
        color = when {
          expanded -> colors.xp.copy(alpha = 0.75f)
          dimmedForSkill -> colors.border.copy(alpha = 0.65f)
          else -> colors.xp.copy(alpha = 0.38f)
        },
        shape = shape,
      ),
  ) {
    FloatingGeometricBackdrop(
      cornerRadius = GitGoodRadii.lg,
      shapeCount = 6,
      seed = 108,
      scrollOffsetPx = scrollOffsetPx,
      modifier = Modifier.matchParentSize(),
    )
    HudCornerReticles(
      color = colors.xp.copy(alpha = 0.55f),
      modifier = Modifier.matchParentSize(),
    )

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(
          start = 14.dp,
          end = 14.dp,
          top = if (dimmedForSkill) 8.dp else 10.dp,
          bottom = if (expanded) 12.dp else if (dimmedForSkill) 8.dp else 10.dp,
        )
        .onGloballyPositioned { coords ->
          containerCoords = coords
          containerWidthPx = coords.size.width.toFloat()
          val anchor = miniAnchorCoords
          if (coords.isAttached && anchor != null && anchor.isAttached) {
            val pos = coords.localPositionOf(
              anchor,
              Offset(anchor.size.width / 2f, anchor.size.height / 2f),
            )
            miniCenterX = pos.x
            miniCenterY = pos.y
          }
        },
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .defaultMinSize(minHeight = 52.dp)
          .onGloballyPositioned { headerHeightPx = it.size.height.toFloat() }
          .clickable(onClick = onToggle)
          .testTag("today_muscle_balance_card"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          Text(
            text = "MUSCLE BALANCE",
            style = typography.titleMd.copy(
              fontWeight = FontWeight.Bold,
              letterSpacing = 0.5.sp,
            ),
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
              .weight(1f, fill = false)
              .testTag("today_muscle_balance_title"),
          )
          Box(
            modifier = Modifier
              .size(40.dp)
              .onGloballyPositioned { coords ->
                miniAnchorCoords = coords
                val container = containerCoords
                if (coords.isAttached && container != null && container.isAttached) {
                  val pos = container.localPositionOf(
                    coords,
                    Offset(coords.size.width / 2f, coords.size.height / 2f),
                  )
                  miniCenterX = pos.x
                  miniCenterY = pos.y
                }
              },
            contentAlignment = Alignment.Center,
          ) {
            if (expandProgress <= 0.001f) {
              NonagonRadar(
                shares = shares,
                targetShares = targetShares,
                mini = true,
                size = 40.dp,
                tagPrefix = "today_nonagon_mini",
              )
            }
          }
        }
        Column(horizontalAlignment = Alignment.End) {
          Text(
            text = if (balancePercent > 0) "$balancePercent%" else "—",
            style = typography.monoTitleLg,
            color = colors.xp,
          )
          Text(
            text = if (isBalanceEarlyData && balancePercent > 0) "EARLY DATA" else "BALANCE",
            style = typography.monoLabelSm,
            color = colors.inkMuted,
            modifier = Modifier.testTag("today_muscle_balance_caption"),
          )
        }
      }

      if (expandProgress > 0.001f) {
        val radarSizePx = with(density) { 236.dp.toPx() }
        val gapPx = with(density) { 8.dp.toPx() }
        val miniScale = 0.21f
        Layout(
          content = {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .testTag("today_nonagon_expanded"),
              contentAlignment = Alignment.Center,
            ) {
              NonagonRadar(
                shares = shares,
                targetShares = targetShares,
                readinessByMuscle = readinessByMuscle,
                neglectedMuscles = neglectedMuscles,
                mini = false,
                size = 236.dp,
                onAxisClick = onAxisClick,
                tagPrefix = "today_nonagon_full",
                detailAlpha = detailAlpha,
                modifier = Modifier.graphicsLayer {
                  val slotNaturalCenterX = containerWidthPx / 2f
                  val slotNaturalCenterY = headerHeightPx + gapPx + radarSizePx / 2f
                  val s = lerp(miniScale, 1f, expandProgress)
                  scaleX = s
                  scaleY = s
                  translationX = lerp(miniCenterX - slotNaturalCenterX, 0f, expandProgress)
                  translationY = lerp(miniCenterY - slotNaturalCenterY, 0f, expandProgress)
                  transformOrigin = TransformOrigin(
                    0.5f,
                    (radarSizePx / 2f) / size.height.coerceAtLeast(1f),
                  )
                },
              )
            }
          },
        ) { measurables, constraints ->
          val placeable = measurables.first().measure(constraints)
          val currentHeight = (placeable.height * expandProgress).roundToInt().coerceAtLeast(0)
          layout(placeable.width, currentHeight) {
            placeable.placeRelative(0, 0)
          }
        }
      }
    }
  }
}
