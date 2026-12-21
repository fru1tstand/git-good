package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun FloatingTopRightControls(
  action: PrimaryWorkoutActionUi,
  pendingLootbox: PendingLootboxBannerUi?,
  squishRatio: Float = 0f,
  onSettingsClick: () -> Unit,
  onPrimaryClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val isIdle = action.derivedState == DerivedDraftState.IDLE && pendingLootbox == null
  val clampedSquish = if (isIdle) squishRatio.coerceIn(0f, 1f) else 0f
  val ctaHeight = if (isIdle) lerp(50.dp, 36.dp, clampedSquish) else 48.dp
  val ctaHorizontalPad = if (isIdle) lerp(18.dp, 14.dp, clampedSquish) else 16.dp
  val ctaVerticalPad = if (isIdle) lerp(8.dp, 4.dp, clampedSquish) else 6.dp
  val contentSpacing = if (isIdle) lerp(8.dp, 6.dp, clampedSquish) else 8.dp
  val contentScale = if (isIdle) 1f - (clampedSquish * (2f / 15f)) else 1f
  val ctaShape = RoundedCornerShape(GitGoodRadii.md)

  val style = when {
    action.derivedState == DerivedDraftState.STALE -> FloatingCtaStyle(
      bg = colors.xp,
      border = colors.xpHi,
      prefix = "»",
      title = "Fast-Forward",
      subtitle = "Paused >18h",
      subtitleTag = "today_primary_subtitle",
    )

    action.derivedState == DerivedDraftState.DRAFT ||
      action.derivedState == DerivedDraftState.ACTIVE ||
      action.derivedState == DerivedDraftState.PAUSED -> FloatingCtaStyle(
      bg = colors.resume,
      border = colors.resumeHi,
      prefix = "▶",
      title = "Resume",
      subtitle = action.timerReadout ?: "In Progress",
      subtitleTag = "today_primary_timer",
    )

    pendingLootbox != null -> FloatingCtaStyle(
      bg = colors.legendary,
      border = colors.legendaryHi,
      prefix = "✦",
      title = "Debrief",
      subtitle = "Open XP Box",
      subtitleTag = "today_primary_subtitle",
    )

    else -> FloatingCtaStyle(
      bg = colors.commit,
      border = colors.commitHi,
      prefix = "▶",
      title = "Start",
      subtitle = null,
      subtitleTag = "today_primary_subtitle",
    )
  }

  Row(
    modifier = modifier.testTag("today_primary_action_card"),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Surface(
      onClick = onSettingsClick,
      shape = ctaShape,
      color = colors.elevated,
      border = BorderStroke(1.dp, colors.borderStrong),
      shadowElevation = 6.dp,
      modifier = Modifier
        .size(40.dp)
        .testTag("today_spoke_settings"),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Text(text = "⚙", style = typography.titleMd, color = colors.inkSecondary)
      }
    }

    // Use clickable Box rather than M3 Surface(onClick) so 48dp minimum touch clamp does not block 50dp->36dp squish.
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .height(ctaHeight)
        .shadow(elevation = 8.dp, shape = ctaShape)
        .clip(ctaShape)
        .background(style.bg)
        .border(width = 1.dp, color = style.border, shape = ctaShape)
        .clickable(role = Role.Button, onClick = onPrimaryClick)
        .testTag("today_primary_workout_button"),
    ) {
      Row(
        modifier = Modifier
          .padding(horizontal = ctaHorizontalPad, vertical = ctaVerticalPad)
          .graphicsLayer {
            scaleX = contentScale
            scaleY = contentScale
          },
        horizontalArrangement = Arrangement.spacedBy(contentSpacing),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = style.prefix, style = typography.monoLabelSm, color = colors.inkInverse)
        Column(verticalArrangement = Arrangement.Center) {
          Text(
            text = style.title,
            style = typography.labelSm,
            color = colors.inkInverse,
            maxLines = 1,
            modifier = Modifier.testTag("today_primary_state_label"),
          )
          if (style.subtitle != null) {
            Text(
              text = style.subtitle,
              style = typography.monoMicro,
              color = colors.inkInverse.copy(alpha = 0.82f),
              maxLines = 1,
              modifier = Modifier.testTag(style.subtitleTag),
            )
          }
        }
      }
    }
  }
}

private data class FloatingCtaStyle(
  val bg: Color,
  val border: Color,
  val prefix: String,
  val title: String,
  val subtitle: String?,
  val subtitleTag: String,
)
