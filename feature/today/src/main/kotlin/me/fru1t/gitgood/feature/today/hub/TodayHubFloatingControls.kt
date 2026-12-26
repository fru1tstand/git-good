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
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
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
  val buttonHeight = if (isIdle) lerp(44.dp, 38.dp, clampedSquish) else 44.dp
  val ctaHorizontalPad = if (isIdle) lerp(16.dp, 13.dp, clampedSquish) else 13.dp
  val ctaVerticalPad = if (isIdle) lerp(6.dp, 4.dp, clampedSquish) else 4.dp
  val contentSpacing = if (isIdle) lerp(7.dp, 5.dp, clampedSquish) else 7.dp
  val contentScale = if (isIdle) 1f - (clampedSquish * 0.08f) else 1f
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
      icon = GitGoodIconType.PLAY,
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
      icon = GitGoodIconType.PLAY,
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
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
      Surface(
        onClick = onSettingsClick,
        shape = ctaShape,
        color = colors.elevated,
        border = BorderStroke(1.dp, colors.borderStrong),
        shadowElevation = 6.dp,
        modifier = Modifier
          .size(buttonHeight)
          .testTag("today_spoke_settings"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          GitGoodIcon(
            icon = GitGoodIconType.SETTINGS,
            contentDescription = "Settings",
            tint = colors.inkPrimary,
            size = if (isIdle && clampedSquish > 0.5f) 18.dp else 20.dp,
          )
        }
      }
    }

    // Use clickable Box rather than M3 Surface(onClick) so scroll-squish height interpolation
    // stays exact (44dp -> 38dp) and matches the Settings button height.
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .height(buttonHeight)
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
        if (style.icon != null) {
          GitGoodIcon(
            icon = style.icon,
            contentDescription = null,
            tint = colors.inkInverse,
            size = 14.dp,
          )
        } else if (style.prefix != null) {
          Text(
            text = style.prefix,
            style = typography.monoBodyMd.copy(fontWeight = FontWeight.Bold),
            color = colors.inkInverse,
          )
        }
        Column(verticalArrangement = Arrangement.Center) {
          Text(
            text = style.title,
            style = if (isIdle) {
              typography.titleMd.copy(fontWeight = FontWeight.Bold)
            } else {
              typography.bodyMd.copy(fontWeight = FontWeight.Bold, lineHeight = 16.sp)
            },
            color = colors.inkInverse,
            maxLines = 1,
            modifier = Modifier.testTag("today_primary_state_label"),
          )
          if (style.subtitle != null) {
            Text(
              text = style.subtitle,
              style = typography.monoLabelSm.copy(lineHeight = 14.sp),
              color = colors.inkInverse.copy(alpha = 0.85f),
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
  val title: String,
  val subtitle: String?,
  val subtitleTag: String,
  val icon: GitGoodIconType? = null,
  val prefix: String? = null,
)
