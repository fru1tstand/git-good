package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

/**
 * Compact Obsidian Forge muscle skill badge used on Today HUD and Post-Workout Debrief.
 *
 * Displays [MuscleIcon], bold Seasonal level + muted `/Lifetime` sub-number (or [scoreLabel]),
 * readiness/neglect color styling from [ReadinessStyle], and an animated bottom readiness/XP bar.
 */
@Composable
fun SkillBadge(
  muscle: MajorMuscleGroup,
  seasonalLevel: Int,
  modifier: Modifier = Modifier,
  lifetimeLevel: Int? = null,
  scoreLabel: String? = null,
  readinessPct: Float = 100f,
  isNeglected: Boolean = false,
  progressFraction: Float = (readinessPct / 100f).coerceIn(0f, 1f),
  deltaXpLabel: String? = null,
  isExpanded: Boolean = false,
  onClick: (() -> Unit)? = null,
  tagPrefix: String = "skill_badge_${muscle.name.lowercase()}",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val style = ReadinessStyle.from(readinessPct = readinessPct, isNeglected = isNeglected)
  val animatedProgress by animateFloatAsState(
    targetValue = if (isNeglected) 0f else progressFraction.coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 320),
    label = "skill_badge_progress_${muscle.name}",
  )

  val containerColor = if (isNeglected) colors.canvas else Color(0xFF121824)
  val borderColor = when {
    isExpanded -> colors.xp
    isNeglected -> colors.neglectedStroke
    else -> style.stroke.copy(alpha = 0.45f)
  }

  ObsidianCard(
    modifier = modifier.testTag(tagPrefix),
    onClick = onClick,
    containerColor = containerColor,
    borderColor = borderColor,
    borderWidth = if (isExpanded) 1.5.dp else 1.dp,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f, fill = false),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .size(24.dp)
              .clip(RoundedCornerShape(GitGoodRadii.xs))
              .background(style.fill)
              .border(1.dp, style.stroke, RoundedCornerShape(GitGoodRadii.xs)),
            contentAlignment = Alignment.Center,
          ) {
            MuscleIcon(
              muscle = muscle,
              tint = if (isNeglected) colors.neglectedInk else style.stroke,
              size = 14.dp,
            )
          }
          Text(
            text = muscle.displayName,
            style = typography.labelSm,
            color = if (isNeglected) colors.neglectedInk else colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (deltaXpLabel != null) {
          Text(
            text = deltaXpLabel,
            style = typography.monoLabelSm,
            color = colors.xpHi,
            modifier = Modifier.testTag("${tagPrefix}_delta"),
          )
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
      ) {
        Text(
          text = "Lv.$seasonalLevel",
          style = typography.monoTitleMd,
          color = if (isNeglected) colors.neglectedInk else colors.inkPrimary,
          modifier = Modifier.testTag("${tagPrefix}_level"),
        )
        if (lifetimeLevel != null) {
          Text(
            text = "/$lifetimeLevel",
            style = typography.monoLabelSm,
            color = colors.inkSecondary,
            modifier = Modifier.testTag("${tagPrefix}_lifetime"),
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
          text = scoreLabel ?: style.bandLabel,
          style = typography.monoLabelSm,
          color = style.ink,
          modifier = Modifier.testTag("${tagPrefix}_status"),
        )
      }
    }
  }
}
