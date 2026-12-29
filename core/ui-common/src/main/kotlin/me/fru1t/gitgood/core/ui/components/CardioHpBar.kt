package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * RPG HP/Stamina gauge for Cardio/Engine (`HP Lv.X`, `%`, segmented fill bar using
 * `accent.cardio`). Supports a compact corner mode for the Today Hero card and a full card mode.
 */
@Composable
fun CardioHpBar(
  seasonalLevel: Int,
  hpPercent: Int,
  modifier: Modifier = Modifier,
  lifetimeLevel: Int? = null,
  acuteLoad: Int? = null,
  weeklyCap: Int? = null,
  zoneLabel: String? = null,
  compact: Boolean = false,
  onClick: (() -> Unit)? = null,
  tagPrefix: String = "cardio_hp_bar",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val clampedPct = hpPercent.coerceIn(0, 100)
  val visualFraction by animateFloatAsState(
    targetValue = clampedPct / 100f,
    animationSpec = tween(durationMillis = 380),
    label = "cardio_hp_fill",
  )
  val fillBrush = Brush.horizontalGradient(listOf(colors.cardioDeep, colors.cardio))

  if (compact) {
    Column(
      modifier = modifier
        .widthIn(min = 114.dp)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .testTag(tagPrefix),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          GitGoodIcon(
            icon = GitGoodIconType.HEART,
            contentDescription = null,
            tint = colors.cardio,
            size = 11.dp,
          )
          Text(
            text = "HP Lv.$seasonalLevel",
            style = typography.monoMicro,
            color = colors.cardio,
            modifier = Modifier.testTag("${tagPrefix}_level"),
          )
        }
        Text(
          text = "$clampedPct%",
          style = typography.monoMicro,
          color = colors.roughDayInk,
          modifier = Modifier.testTag("${tagPrefix}_pct"),
        )
      }
      SegmentedHpTrack(
        fillFraction = visualFraction,
        fillBrush = fillBrush,
        segments = 4,
        height = 10.dp,
        cornerRadius = GitGoodRadii.xs,
      )
    }
    return
  }

  ObsidianCard(
    modifier = modifier.testTag(tagPrefix),
    onClick = onClick,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(14.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .size(32.dp)
              .clip(RoundedCornerShape(GitGoodRadii.sm))
              .background(colors.cardioSoftFill)
              .border(1.dp, colors.cardioSoftBorder, RoundedCornerShape(GitGoodRadii.sm)),
            contentAlignment = Alignment.Center,
          ) {
            GitGoodIcon(
              icon = GitGoodIconType.HEART,
              contentDescription = null,
              tint = colors.cardio,
              size = 16.dp,
            )
          }
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.Bottom,
            ) {
              Text(text = "Cardio Engine", style = typography.titleMd, color = colors.inkPrimary)
              Text(
                text = "Lv.$seasonalLevel",
                style = typography.monoLabelSm,
                color = colors.cardio,
                modifier = Modifier.testTag("${tagPrefix}_level"),
              )
              if (lifetimeLevel != null) {
                Text(
                  text = "(Life $lifetimeLevel)",
                  style = typography.monoMicro,
                  color = colors.inkMuted,
                )
              }
            }
            if (zoneLabel != null) {
              Text(
                text = zoneLabel,
                style = typography.labelSm,
                color = colors.inkSecondary,
              )
            }
          }
        }
        Column(horizontalAlignment = Alignment.End) {
          Text(
            text = "$clampedPct%",
            style = typography.monoTitleMd,
            color = colors.cardio,
            modifier = Modifier.testTag("${tagPrefix}_pct"),
          )
          if (acuteLoad != null && weeklyCap != null) {
            Text(
              text = "$acuteLoad/$weeklyCap",
              style = typography.monoMicro,
              color = colors.inkMuted,
            )
          }
        }
      }

      SegmentedHpTrack(
        fillFraction = visualFraction,
        fillBrush = fillBrush,
        segments = 5,
        height = 16.dp,
        cornerRadius = GitGoodRadii.sm,
      )
    }
  }
}

@Composable
private fun SegmentedHpTrack(
  fillFraction: Float,
  fillBrush: Brush,
  segments: Int,
  height: Dp,
  cornerRadius: Dp,
) {
  val colors = GitGoodTheme.colors
  val shape = RoundedCornerShape(cornerRadius)
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(height)
      .clip(shape)
      .background(Color(0xFF0A0D13))
      .border(1.dp, colors.cardioSoftBorder, shape)
      .padding(1.5.dp),
  ) {
    Box(
      modifier = Modifier
        .fillMaxHeight()
        .fillMaxWidth(fillFraction)
        .clip(RoundedCornerShape((cornerRadius - 2.dp).coerceAtLeast(2.dp)))
        .background(fillBrush),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .fillMaxHeight(0.4f)
          .background(Color.White.copy(alpha = 0.18f)),
      )
    }
    Row(modifier = Modifier.fillMaxSize()) {
      for (i in 0 until segments) {
        Spacer(modifier = Modifier.weight(1f))
        if (i < segments - 1) {
          Box(
            modifier = Modifier
              .width(1.dp)
              .fillMaxHeight()
              .background(Color.Black.copy(alpha = 0.38f)),
          )
        }
      }
    }
  }
}
