package me.fru1t.gitgood.feature.today.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

/** Flanking muscle badge showing seasonal/lifetime level, icon, muscle label, and readiness bar. */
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
  selectedAccentColor: Color = GitGoodTheme.colors.xp,
  selectedContainerColor: Color? = null,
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

  val containerColor = when {
    isSelected && selectedContainerColor != null -> selectedContainerColor
    isNeglected -> colors.canvas
    else -> Color(0xFF121824)
  }
  val borderColor = when {
    isSelected -> selectedAccentColor
    isNeglected -> Color(0xFF252E3D)
    else -> style.stroke.copy(alpha = 0.45f)
  }
  val glowModifier = if (!isNeglected || isSelected) {
    val glowColor = if (isSelected) selectedAccentColor else style.stroke
    Modifier.drawBehind {
      val radius = GitGoodRadii.md.toPx()
      val spread = 2.dp.toPx()
      drawRoundRect(
        color = glowColor.copy(alpha = if (isSelected) 0.20f else 0.12f),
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
      .defaultMinSize(minHeight = 50.dp)
      .then(glowModifier)
      .testTag(tagPrefix),
    onClick = if (enabled) onClick else null,
    containerColor = containerColor,
    borderColor = borderColor,
    borderWidth = if (isSelected) 1.5.dp else 1.dp,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(
      horizontal = if (compact) 8.dp else 10.dp,
      vertical = 6.dp,
    ),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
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
            .border(
              1.dp,
              if (isSelected) selectedAccentColor else style.stroke,
              RoundedCornerShape(GitGoodRadii.sm),
            ),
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
              style = typography.monoTitleMd.copy(fontWeight = FontWeight.ExtraBold, lineHeight = 18.sp),
              color = if (isNeglected) colors.neglectedInk else colors.inkPrimary,
              maxLines = 1,
              modifier = Modifier.testTag("${tagPrefix}_level"),
            )
            Text(
              text = "/$lifetimeLevel",
              style = typography.monoLabelSm.copy(lineHeight = 14.sp),
              color = colors.inkMuted,
              maxLines = 1,
              modifier = Modifier.testTag("${tagPrefix}_lifetime"),
            )
          }
          Text(
            text = label,
            style = typography.labelSm.copy(lineHeight = 14.sp),
            color = when {
              isSelected -> colors.inkPrimary
              isNeglected -> colors.neglectedInk
              else -> colors.inkSecondary
            },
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
          style = typography.monoLabelSm.copy(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold),
          color = style.ink,
          maxLines = 1,
          modifier = Modifier.testTag("${tagPrefix}_status"),
        )
      }
    }
  }
}
