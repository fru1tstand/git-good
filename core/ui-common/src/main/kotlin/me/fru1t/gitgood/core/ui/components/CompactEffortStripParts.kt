package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun EffortHeaderRow(
  intensityLabel: String,
  bandAccent: Color,
  shakeOffsetDp: Float?,
  tagPrefix: String,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      GitGoodIcon(
        icon = GitGoodIconType.EFFORT_AUTO,
        contentDescription = null,
        tint = colors.xpHi,
        size = 16.dp,
      )
      Text(
        text = "Session Effort",
        style = typography.bodyMd.copy(fontWeight = FontWeight.Bold),
        color = colors.inkPrimary,
        maxLines = 1,
        softWrap = false,
      )
    }
    Surface(
      shape = RoundedCornerShape(GitGoodRadii.full),
      color = colors.softFill(bandAccent, alpha = 0.16f),
      border = BorderStroke(1.dp, colors.softBorder(bandAccent, alpha = 0.45f)),
      modifier = Modifier
        .graphicsLayer { if (shakeOffsetDp != null) translationX = shakeOffsetDp.dp.toPx() }
        .semantics(mergeDescendants = true) {}
        .testTag("${tagPrefix}_intensity"),
    ) {
      Text(
        text = intensityLabel,
        style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
        color = bandAccent,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
      )
    }
  }
}

@Composable
internal fun UnlockedEffortInstructionAndCta(
  onDismissEffort: (() -> Unit)?,
  onLockAndApply: (() -> Unit)?,
  tagPrefix: String,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(5.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    GitGoodIcon(
      icon = GitGoodIconType.EFFORT_MANUAL,
      contentDescription = null,
      tint = colors.xp,
      size = 12.dp,
    )
    Text(
      text = "Edit any set metric to pin it — pinned metrics ignore Effort.",
      style = typography.labelSm,
      color = colors.inkSecondary,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }

  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedButton(
        onClick = { onDismissEffort?.invoke() },
        shape = RoundedCornerShape(GitGoodRadii.sm),
        border = BorderStroke(1.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.inkSecondary),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = Modifier.heightIn(min = 36.dp).testTag("${tagPrefix}_dismiss"),
      ) {
        Text(
          text = "Dismiss",
          style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
          maxLines = 1,
          softWrap = false,
        )
      }
      Button(
        onClick = { onLockAndApply?.invoke() },
        shape = RoundedCornerShape(GitGoodRadii.sm),
        colors = ButtonDefaults.buttonColors(
          containerColor = colors.commit,
          contentColor = colors.inkInverse,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        modifier = Modifier.weight(1f).heightIn(min = 36.dp).testTag("${tagPrefix}_lock_apply"),
      ) {
        Text(
          text = "Lock & Set Goal",
          style = typography.labelSm.copy(fontWeight = FontWeight.ExtraBold),
          maxLines = 1,
          softWrap = false,
        )
      }
    }
  }
}

@Composable
internal fun LockedCompactEffortCard(
  intensityLabel: String,
  deltaFormatted: String,
  onUnlockEffort: (() -> Unit)?,
  tagPrefix: String,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = modifier.fillMaxWidth().testTag("${tagPrefix}_locked"),
    containerColor = colors.card.copy(alpha = 0.72f),
    borderColor = colors.border,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        GitGoodIcon(
          icon = GitGoodIconType.EFFORT_AUTO,
          contentDescription = null,
          tint = colors.inkMuted,
          size = 14.dp,
        )
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
          Text(
            text = "Effort · $intensityLabel",
            style = typography.monoLabelSm.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
            color = colors.inkSecondary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "$deltaFormatted · Locked",
            style = typography.monoMicro,
            color = colors.inkMuted,
            maxLines = 1,
            softWrap = false,
          )
        }
      }
      HoldFillButton(
        onHoldComplete = { onUnlockEffort?.invoke() },
        holdDurationMs = 450L,
        resetFillOnComplete = true,
        containerColor = colors.interactive,
        fillColor = colors.xp,
        borderColor = colors.borderStrong,
        contentColor = colors.inkPrimary,
        cornerRadius = GitGoodRadii.sm,
        holdActionLabel = "Hold to unlock effort",
        modifier = Modifier
          .height(34.dp)
          .testTag("${tagPrefix}_hold_unlock"),
      ) {
        Text(
          text = "Hold to Unlock",
          style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
          maxLines = 1,
          softWrap = false,
          modifier = Modifier.padding(horizontal = 10.dp),
        )
      }
    }
  }
}

@Composable
internal fun EffortActionPill(
  label: String,
  onClick: () -> Unit,
  containerColor: Color,
  borderColor: Color,
  contentColor: Color,
  modifier: Modifier = Modifier,
) {
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Surface(
      onClick = onClick,
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = containerColor,
      border = BorderStroke(1.dp, borderColor),
      modifier = modifier,
    ) {
      Text(
        text = label,
        style = GitGoodTheme.typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
        color = contentColor,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
      )
    }
  }
}
