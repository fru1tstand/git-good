package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun BodyweightCornerChip(
  card: BodyweightCardUi,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
  onBadgeAnchorPositioned: (Offset) -> Unit = {},
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Box(
    modifier = modifier.onGloballyPositioned { coords ->
      onBadgeAnchorPositioned(coords.localToRoot(Offset(coords.size.width.toFloat(), 0f)))
    },
  ) {
    Surface(
      onClick = onClick,
      shape = RoundedCornerShape(GitGoodRadii.md),
      color = colors.canvas,
      border = BorderStroke(1.dp, if (!card.todayCheckinLogged) colors.commitSoftBorder else colors.border),
      modifier = Modifier
        .defaultMinSize(minHeight = 56.dp)
        .testTag("today_bodyweight_card"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = if (compact) 10.dp else 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f, fill = false),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = "BODYWEIGHT",
            style = typography.labelSm,
            color = colors.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = card.formattedBwEff ?: "Not logged",
            style = typography.monoTitleMd.copy(fontWeight = FontWeight.Bold),
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("today_bodyweight_value"),
          )
          card.sourceLabel?.let { source ->
            Text(
              text = source,
              style = typography.labelSm,
              color = colors.inkSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.testTag("today_bodyweight_source"),
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.interactive,
          border = BorderStroke(1.dp, colors.borderStrong),
          modifier = Modifier.size(if (compact) 32.dp else 36.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            GitGoodIcon(
              icon = GitGoodIconType.ADD,
              contentDescription = "Log bodyweight",
              tint = colors.commitHi,
              size = 18.dp,
            )
          }
        }
      }
    }

    if (!card.todayCheckinLogged) {
      val stickerShape = RoundedCornerShape(GitGoodRadii.full)
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .zIndex(2f)
          .graphicsLayer {
            rotationZ = 10f
            translationX = 8.dp.toPx()
            translationY = (-7).dp.toPx()
          }
          .shadow(elevation = 4.dp, shape = stickerShape)
          .clip(stickerShape)
          .background(Brush.horizontalGradient(listOf(colors.commit, colors.legendaryHi)))
          .border(1.dp, colors.inkPrimary.copy(alpha = 0.65f), stickerShape)
          .padding(horizontal = 7.dp, vertical = 2.dp)
          .testTag("today_bodyweight_xp_badge"),
      ) {
        Text(
          text = "+20 XP",
          style = typography.monoMicro,
          color = colors.inkInverse,
          maxLines = 1,
        )
      }
    }
  }
}
