package me.fru1t.gitgood.feature.today.hub

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

private val DEFAULT_SILHOUETTE_WIDTH = 104.dp
private val DEFAULT_SILHOUETTE_HEIGHT = 186.dp

/**
 * Dashed elbow leader lines connecting the 6 flanking major muscle [FlankSkillBadge]s
 * (Left: Chest, Shoulders, Legs; Right: Back, Arms, Core) to their regions on the
 * centered [TodayHubBodySilhouette].
 */
@Composable
internal fun HudConnectorLines(
  musclesById: Map<MajorMuscleGroup, MuscleNodeUi>,
  armsNode: MuscleNodeUi,
  modifier: Modifier = Modifier,
  silhouetteWidth: Dp = DEFAULT_SILHOUETTE_WIDTH,
  silhouetteHeight: Dp = DEFAULT_SILHOUETTE_HEIGHT,
) {
  fun strokeColor(node: MuscleNodeUi?) = ReadinessStyle.from(
    readinessPct = node?.freshnessPct ?: 100f,
    isNeglected = node?.neglectState == NeglectState.NEGLECTED,
  ).stroke.copy(alpha = 0.48f)

  val chestC = strokeColor(musclesById[MajorMuscleGroup.CHEST])
  val shouldersC = strokeColor(musclesById[MajorMuscleGroup.SHOULDERS])
  val legsC = strokeColor(musclesById[MajorMuscleGroup.LEGS])
  val backC = strokeColor(musclesById[MajorMuscleGroup.BACK])
  val armsC = strokeColor(armsNode)
  val coreC = strokeColor(musclesById[MajorMuscleGroup.CORE])

  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val bodyW = silhouetteWidth.toPx()
    val bodyH = silhouetteHeight.toPx()
    val bodyLeft = (w - bodyW) / 2f
    val bodyRight = bodyLeft + bodyW
    val bodyTop = (h - bodyH) / 2f
    val elbowInset = 5.dp.toPx()
    val minRun = 6.dp.toPx()
    val xmLeft = (bodyLeft - elbowInset).coerceAtLeast(minRun)
    val xmRight = (bodyRight + elbowInset).coerceAtMost(w - minRun)

    val yTop = h * 0.15f
    val yMid = h * 0.50f
    val yBot = h * 0.85f

    val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
    val style = Stroke(width = 1.2.dp.toPx(), pathEffect = dash)

    fun bodyPoint(sx: Float, sy: Float): Offset = Offset(
      x = bodyLeft + bodyW * sx,
      y = bodyTop + bodyH * sy,
    )

    fun elbow(color: Color, x0: Float, y0: Float, xm: Float, target: Offset) {
      val path = Path().apply {
        moveTo(x0, y0)
        lineTo(xm, y0)
        lineTo(target.x, target.y)
      }
      drawPath(path, color = color, style = style)
    }

    // Left column: Chest (top), Shoulders (mid), Legs (bottom)
    elbow(chestC, 0f, yTop, xmLeft, bodyPoint(0.36f, 0.28f))
    elbow(shouldersC, 0f, yMid, xmLeft, bodyPoint(0.22f, 0.27f))
    elbow(legsC, 0f, yBot, xmLeft, bodyPoint(0.38f, 0.72f))

    // Right column: Back (top), Arms (mid), Core (bottom)
    elbow(backC, w, yTop, xmRight, bodyPoint(0.68f, 0.30f))
    elbow(armsC, w, yMid, xmRight, bodyPoint(0.82f, 0.37f))
    elbow(coreC, w, yBot, xmRight, bodyPoint(0.60f, 0.48f))
  }
}

@Composable
internal fun FlankSkillBadge(
  iconMuscle: MajorMuscleGroup,
  label: String,
  tagPrefix: String,
  node: MuscleNodeUi?,
  isSelected: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
  compact: Boolean = false,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val readinessPct = node?.freshnessPct ?: 100f
  val isNeglected = node?.neglectState == NeglectState.NEGLECTED
  val seasonalLevel = node?.seasonalLevel ?: 1
  val lifetimeLevel = node?.lifetimeLevel ?: 1
  val style = ReadinessStyle.from(readinessPct = readinessPct, isNeglected = isNeglected)
  val animatedProgress by animateFloatAsState(
    targetValue = if (isNeglected) 0f else (readinessPct / 100f).coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 320),
    label = "flank_skill_progress_$tagPrefix",
  )

  val containerColor = if (isNeglected) colors.canvas else Color(0xFF121824)
  val borderColor = when {
    isSelected -> colors.xp
    isNeglected -> Color(0xFF252E3D)
    else -> style.stroke.copy(alpha = 0.45f)
  }
  val glowModifier = if (!isNeglected) {
    Modifier.drawBehind {
      val radius = GitGoodRadii.md.toPx()
      val spread = 2.dp.toPx()
      drawRoundRect(
        color = style.stroke.copy(alpha = 0.12f),
        topLeft = Offset(-spread, -spread),
        size = Size(size.width + spread * 2f, size.height + spread * 2f),
        cornerRadius = CornerRadius(radius + spread),
      )
    }
  } else {
    Modifier
  }

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .defaultMinSize(minHeight = 76.dp)
      .then(glowModifier)
      .testTag(tagPrefix),
    onClick = if (enabled) onClick else null,
    containerColor = containerColor,
    borderColor = borderColor,
    borderWidth = if (isSelected) 1.5.dp else 1.dp,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(
      horizontal = if (compact) 8.dp else 10.dp,
      vertical = 8.dp,
    ),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        val iconBoxSize = if (compact) 24.dp else 28.dp
        Box(
          modifier = Modifier
            .size(iconBoxSize)
            .clip(RoundedCornerShape(GitGoodRadii.sm))
            .background(style.fill)
            .border(1.dp, style.stroke, RoundedCornerShape(GitGoodRadii.sm)),
          contentAlignment = Alignment.Center,
        ) {
          MuscleIcon(
            muscle = iconMuscle,
            tint = if (isNeglected) colors.neglectedInk else style.stroke,
            size = 16.dp,
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(1.dp),
            verticalAlignment = Alignment.Bottom,
          ) {
            Text(
              text = "$seasonalLevel",
              style = typography.monoTitleMd.copy(fontWeight = FontWeight.ExtraBold),
              color = if (isNeglected) colors.neglectedInk else colors.inkPrimary,
              maxLines = 1,
              modifier = Modifier.testTag("${tagPrefix}_level"),
            )
            Text(
              text = "/$lifetimeLevel",
              style = typography.monoLabelSm,
              color = colors.inkMuted,
              maxLines = 1,
              modifier = Modifier.testTag("${tagPrefix}_lifetime"),
            )
          }
          Text(
            text = label,
            style = typography.labelSm,
            color = if (isNeglected) colors.neglectedInk else colors.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier
            .weight(1f)
            .height(5.dp)
            .clip(RoundedCornerShape(GitGoodRadii.full))
            .background(colors.elevated),
        ) {
          val fillFraction = if (isNeglected) 0f else animatedProgress.coerceAtLeast(0.04f)
          Box(
            modifier = Modifier
              .fillMaxHeight()
              .fillMaxWidth(fillFraction)
              .clip(RoundedCornerShape(GitGoodRadii.full))
              .background(style.stroke),
          )
        }
        Text(
          text = if (isNeglected) "—" else "${readinessPct.roundToInt()}%",
          style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
          color = style.ink,
          maxLines = 1,
          modifier = Modifier.testTag("${tagPrefix}_status"),
        )
      }
    }
  }
}
