package me.fru1t.gitgood.feature.today.picker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun PickerTopHeader(
  activeDeload: Boolean,
  hasInjuries: Boolean,
  hasAnyCommitsForCopy: Boolean,
  isLaunching: Boolean,
  onClose: () -> Unit,
  onCopyPast: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(modifier = Modifier.fillMaxWidth()) {
    GitGoodTopHeader(
      title = "Start Workout",
      onBackClick = onClose,
      backIcon = GitGoodIconType.CLOSE,
      backContentDescription = "Close",
      backButtonTestTag = "picker_close_button",
      showDivider = false,
      leadingTitleContent = {
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.xs),
          color = colors.commitSoftFill,
          border = BorderStroke(1.dp, colors.commitSoftBorder),
          modifier = Modifier
            .size(22.dp)
            .testTag("picker_launch_header_cue"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            GitGoodIcon(
              icon = GitGoodIconType.PLAY,
              contentDescription = null,
              tint = colors.commitHi,
              size = 12.dp,
            )
          }
        }
      },
      actions = {
        if (hasAnyCommitsForCopy) {
          Surface(
            onClick = onCopyPast,
            enabled = !isLaunching,
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = colors.card,
            border = BorderStroke(1.dp, colors.borderStrong),
            modifier = Modifier
              .heightIn(min = 44.dp)
              .testTag("picker_copy_commit_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              GitGoodIcon(
                icon = GitGoodIconType.COPY,
                contentDescription = null,
                tint = colors.inkSecondary,
                size = 15.dp,
              )
              Text(
                text = "Copy Past",
                style = typography.monoLabelSm,
                color = colors.inkSecondary,
                maxLines = 1,
              )
            }
          }
        }
      },
    )

    if (activeDeload || hasInjuries) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(
            start = GitGoodSpacing.screenHorizontal,
            end = GitGoodSpacing.screenHorizontal,
            bottom = 8.dp,
          ),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (activeDeload) {
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.full),
            color = colors.softFill(colors.deload, 0.18f),
            border = BorderStroke(1.dp, colors.softBorder(colors.deload, 0.50f)),
            modifier = Modifier.testTag("picker_deload_badge"),
          ) {
            Text(
              text = "Deload",
              style = typography.monoLabelSm,
              color = colors.xpHi,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }
        if (hasInjuries) {
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.full),
            color = colors.softFill(colors.injury, 0.18f),
            border = BorderStroke(1.dp, colors.softBorder(colors.injury, 0.50f)),
            modifier = Modifier.testTag("picker_guard_badge"),
          ) {
            Text(
              text = "Guard",
              style = typography.monoLabelSm,
              color = colors.legendaryHi,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }
      }
    }
  }
}
