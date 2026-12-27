package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun ExerciseSelectorEmptyView(
  emptyState: UiLoadState.Empty,
  hiddenMatchCount: Int,
  onEvent: (ExerciseSelectorUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      text = emptyState.message,
      style = typography.bodyMd,
      color = colors.inkSecondary,
      modifier = Modifier.testTag("selector_empty_message"),
    )
    if (hiddenMatchCount > 0) {
      Button(
        onClick = { onEvent(ExerciseSelectorUiEvent.ShowHiddenToggled) },
        shape = RoundedCornerShape(GitGoodRadii.sm),
        colors = ButtonDefaults.buttonColors(containerColor = colors.xp, contentColor = colors.inkInverse),
        modifier = Modifier.testTag("selector_empty_show_hidden_button"),
      ) {
        Text(text = "Show Hidden ($hiddenMatchCount)", style = typography.labelSm)
      }
    }
    OutlinedButton(
      onClick = { onEvent(ExerciseSelectorUiEvent.AddNewExerciseClicked) },
      shape = RoundedCornerShape(GitGoodRadii.sm),
      border = BorderStroke(1.dp, colors.borderStrong),
      colors = ButtonDefaults.outlinedButtonColors(
        containerColor = colors.interactive,
        contentColor = colors.inkPrimary,
      ),
      modifier = Modifier.testTag("selector_empty_add_new_button"),
    ) {
      Text(text = "+ Add New Exercise (with Gemini AI Assist)", style = typography.labelSm)
    }
  }
}
