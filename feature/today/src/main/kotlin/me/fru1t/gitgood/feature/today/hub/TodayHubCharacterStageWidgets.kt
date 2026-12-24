package me.fru1t.gitgood.feature.today.hub

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

private val DEFAULT_SILHOUETTE_WIDTH = 104.dp
private val DEFAULT_SILHOUETTE_HEIGHT = 186.dp

/**
 * Dashed elbow leader lines connecting the 6 flanking major muscle [FlankSkillBadge]s
 * (Left: Chest, Shoulders, Legs; Right: Back, Biceps, Core) to their regions on the
 * centered [TodayHubBodySilhouette].
 */
@Composable
internal fun HudConnectorLines(
  musclesById: Map<MajorMuscleGroup, MuscleNodeUi>,
  modifier: Modifier = Modifier,
  silhouetteWidth: Dp = DEFAULT_SILHOUETTE_WIDTH,
  silhouetteHeight: Dp = DEFAULT_SILHOUETTE_HEIGHT,
) {
  fun strokeColor(group: MajorMuscleGroup) = ReadinessStyle.from(
    readinessPct = musclesById[group]?.freshnessPct ?: 100f,
    isNeglected = musclesById[group]?.neglectState == NeglectState.NEGLECTED,
  ).stroke.copy(alpha = 0.48f)

  val chestC = strokeColor(MajorMuscleGroup.CHEST)
  val shouldersC = strokeColor(MajorMuscleGroup.SHOULDERS)
  val legsC = strokeColor(MajorMuscleGroup.LEGS)
  val backC = strokeColor(MajorMuscleGroup.BACK)
  val bicepsC = strokeColor(MajorMuscleGroup.BICEPS)
  val coreC = strokeColor(MajorMuscleGroup.CORE)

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

    // Right column: Back (top), Biceps (mid), Core (bottom)
    elbow(backC, w, yTop, xmRight, bodyPoint(0.68f, 0.30f))
    elbow(bicepsC, w, yMid, xmRight, bodyPoint(0.82f, 0.37f))
    elbow(coreC, w, yBot, xmRight, bodyPoint(0.60f, 0.48f))
  }
}

@Composable
internal fun FlankSkillBadge(
  group: MajorMuscleGroup,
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
  val style = ReadinessStyle.from(readinessPct = readinessPct, isNeglected = isNeglected)
  val animatedProgress by animateFloatAsState(
    targetValue = if (isNeglected) 0f else (readinessPct / 100f).coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 320),
    label = "flank_skill_progress_${group.name}",
  )
  val tagPrefix = "today_muscle_${group.name}"

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .defaultMinSize(minHeight = 78.dp)
      .testTag(tagPrefix),
    onClick = if (enabled) onClick else null,
    containerColor = style.fill,
    borderColor = if (isSelected) colors.xp else style.stroke.copy(alpha = 0.68f),
    borderWidth = if (isSelected) 1.5.dp else 1.dp,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(
      horizontal = if (compact) 8.dp else 11.dp,
      vertical = 9.dp,
    ),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        MuscleIcon(
          muscle = group,
          tint = if (isNeglected) colors.neglectedInk else style.stroke,
          size = if (compact) 18.dp else 20.dp,
        )
        Text(
          text = group.displayName,
          style = if (compact) {
            typography.labelSm.copy(fontWeight = FontWeight.Bold)
          } else {
            typography.bodyMd.copy(fontWeight = FontWeight.SemiBold)
          },
          color = if (isNeglected) colors.neglectedInk else colors.inkPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
      ) {
        Text(
          text = "Lv.$seasonalLevel",
          style = if (compact) {
            typography.monoTitleMd.copy(fontWeight = FontWeight.Bold)
          } else {
            typography.monoTitleLg
          },
          color = if (isNeglected) colors.neglectedInk else colors.inkPrimary,
          maxLines = 1,
          modifier = Modifier.testTag("${tagPrefix}_level"),
        )
        Text(
          text = if (isNeglected) "—" else "${readinessPct.toInt()}%",
          style = typography.monoLabelSm,
          color = style.ink,
          maxLines = 1,
          modifier = Modifier.testTag("${tagPrefix}_status"),
        )
      }

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(6.dp)
          .clip(RoundedCornerShape(GitGoodRadii.full))
          .background(colors.canvas),
      ) {
        Box(
          modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(animatedProgress)
            .clip(RoundedCornerShape(GitGoodRadii.full))
            .background(style.stroke),
        )
      }
    }
  }
}
