package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import me.fru1t.gitgood.feature.workout.entry.InlineMetricNumericField

/** View 8 — 2+2 large rest steppers (`−30s`, `−5s`, `+5s`, `+30s`) flanking [InlineMetricNumericField]. */
@Composable
internal fun ScrimRestStepperBlock(
  content: ExerciseScrimContent,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val restFocusRequester = remember { FocusRequester() }
  var restHadFocus by remember { mutableStateOf(false) }

  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = "REST TIMER (SECONDS)",
      style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
      color = colors.inkSecondary,
    )
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
      val stepWidth = if (maxWidth < 300.dp) 44.dp else 50.dp
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        RestStepButton(
          label = "−30s",
          width = stepWidth,
          onClick = { onEvent(ExerciseScrimUiEvent.StepRestSeconds(-30)) },
          tag = "scrim_rest_minus_30",
        )
        RestStepButton(
          label = "−5s",
          width = stepWidth,
          onClick = { onEvent(ExerciseScrimUiEvent.StepRestSeconds(-5)) },
          tag = "scrim_rest_minus_5",
        )
        Row(
          verticalAlignment = Alignment.Bottom,
          horizontalArrangement = Arrangement.Center,
          modifier = Modifier
            .weight(1f)
            .padding(horizontal = 2.dp),
        ) {
          InlineMetricNumericField(
            value = content.restInput,
            onValueChange = { onEvent(ExerciseScrimUiEvent.RestInputChanged(it)) },
            keyboardType = KeyboardType.Number,
            textStyle = typography.monoTitleLg.copy(
              fontSize = 24.sp,
              fontWeight = FontWeight.ExtraBold,
            ),
            placeholder = content.draftRestSeconds.toString(),
            focusRequester = restFocusRequester,
            onDone = { onEvent(ExerciseScrimUiEvent.CommitRestInput) },
            modifier = Modifier
              .widthIn(min = 42.dp, max = 58.dp)
              .onFocusChanged { focusState ->
                if (focusState.isFocused) {
                  restHadFocus = true
                } else if (restHadFocus) {
                  restHadFocus = false
                  onEvent(ExerciseScrimUiEvent.CommitRestInput)
                }
              }
              .testTag("scrim_rest_pill"),
          )
          Text(
            text = "s",
            style = typography.monoBodyMd.copy(fontWeight = FontWeight.Bold),
            color = colors.inkSecondary,
            modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
          )
        }
        RestStepButton(
          label = "+5s",
          width = stepWidth,
          onClick = { onEvent(ExerciseScrimUiEvent.StepRestSeconds(5)) },
          tag = "scrim_rest_plus_5",
        )
        RestStepButton(
          label = "+30s",
          width = stepWidth,
          onClick = { onEvent(ExerciseScrimUiEvent.StepRestSeconds(30)) },
          tag = "scrim_rest_plus_30",
        )
      }
    }
  }
}

@Composable
private fun RestStepButton(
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
      modifier = Modifier
        .width(width)
        .height(44.dp)
        .testTag(tag),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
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
