package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Shared `−30s / −5s / [input s] / +5s / +30s` inline rest timer stepper block.
 */
@Composable
fun InlineRestStepperBlock(
  restInput: String,
  placeholderSeconds: Int,
  onRestInputChange: (String) -> Unit,
  onStepSeconds: (Int) -> Unit,
  onCommitInput: () -> Unit,
  modifier: Modifier = Modifier,
  headerLabel: String = "REST TIMER (SECONDS)",
  trailingHeaderContent: (@Composable () -> Unit)? = null,
  tagPrefix: String = "inline_rest",
  inputTestTag: String = "${tagPrefix}_input",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val restFocusRequester = remember { FocusRequester() }
  var restHadFocus by remember { mutableStateOf(false) }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = headerLabel,
        style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
        color = colors.inkSecondary,
      )
      if (trailingHeaderContent != null) {
        trailingHeaderContent()
      }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
      val stepWidth = if (maxWidth < 300.dp) 44.dp else 50.dp
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        RestIntervalButton("−30s", stepWidth, { onStepSeconds(-30) }, "${tagPrefix}_minus_30")
        RestIntervalButton("−5s", stepWidth, { onStepSeconds(-5) }, "${tagPrefix}_minus_5")
        Row(
          verticalAlignment = Alignment.Bottom,
          horizontalArrangement = Arrangement.Center,
          modifier = Modifier
            .weight(1f)
            .padding(horizontal = 2.dp),
        ) {
          InlineNumericInputField(
            value = restInput,
            onValueChange = onRestInputChange,
            keyboardType = KeyboardType.Number,
            textStyle = typography.monoTitleLg.copy(fontSize = 24.sp, fontWeight = FontWeight.ExtraBold),
            placeholder = placeholderSeconds.toString(),
            focusRequester = restFocusRequester,
            onDone = onCommitInput,
            modifier = Modifier
              .widthIn(min = 42.dp, max = 58.dp)
              .onFocusChanged { focusState ->
                if (focusState.isFocused) {
                  restHadFocus = true
                } else if (restHadFocus) {
                  restHadFocus = false
                  onCommitInput()
                }
              }
              .testTag(inputTestTag),
          )
          Text(
            text = "s",
            style = typography.monoBodyMd.copy(fontWeight = FontWeight.Bold),
            color = colors.inkSecondary,
            modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
          )
        }
        RestIntervalButton("+5s", stepWidth, { onStepSeconds(5) }, "${tagPrefix}_plus_5")
        RestIntervalButton("+30s", stepWidth, { onStepSeconds(30) }, "${tagPrefix}_plus_30")
      }
    }
  }
}

@Composable
private fun RestIntervalButton(
  label: String,
  width: Dp,
  onClick: () -> Unit,
  tag: String,
) {
  val colors = GitGoodTheme.colors
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Surface(
      onClick = {
        focusManager.clearFocus()
        keyboardController?.hide()
        onClick()
      },
      shape = RoundedCornerShape(GitGoodRadii.md),
      color = colors.interactive,
      border = BorderStroke(1.dp, colors.borderStrong),
      modifier = Modifier.width(width).height(44.dp).testTag(tag),
    ) {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
        Text(
          text = label,
          style = GitGoodTheme.typography.monoBodyMd.copy(fontWeight = FontWeight.ExtraBold),
          color = colors.inkPrimary,
          maxLines = 1,
          softWrap = false,
        )
      }
    }
  }
}
