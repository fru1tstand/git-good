package me.fru1t.gitgood.feature.today.picker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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

  GitGoodTopHeader(
    title = "Start Workout",
    onBackClick = onClose,
    backButtonTestTag = "picker_close_button",
    showDivider = false,
    actions = {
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
}
