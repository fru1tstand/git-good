package me.fru1t.gitgood.feature.today.picker

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.WorkoutSetRange
import me.fru1t.gitgood.core.ui.components.WorkoutSortBy
import me.fru1t.gitgood.core.ui.components.WorkoutSortDirection
import me.fru1t.gitgood.core.ui.components.WorkoutsFilterDrawer
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val CANVAS_BG = 0xFF0B0E14

internal class TemplatePickerPreviewProvider : PreviewParameterProvider<TemplatePickerUiState> {
  override val values: Sequence<TemplatePickerUiState> = sequenceOf(
    pickerEmptyState(),
    pickerNormalRotationsState(),
    pickerDenseWorkoutsState(),
    pickerVibesState(),
  )
}

@Preview(name = "Template Picker States (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplatePickerStatesPhonePreview(
  @PreviewParameter(TemplatePickerPreviewProvider::class) state: TemplatePickerUiState,
) {
  GitGoodTheme {
    TemplatePickerScreenContent(state = state, onEvent = {})
  }
}

@Preview(name = "Template Picker Rotations Phone (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplatePickerRotationsPhonePreview() {
  GitGoodTheme {
    TemplatePickerScreenContent(state = pickerNormalRotationsState(), onEvent = {})
  }
}

@Preview(name = "Template Picker Empty Rotations (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplatePickerEmptyFoldedPreview() {
  GitGoodTheme {
    TemplatePickerScreenContent(state = pickerEmptyState(), onEvent = {})
  }
}

@Preview(name = "Template Picker Empty Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplatePickerEmptyUnfoldedPreview() {
  GitGoodTheme {
    TemplatePickerScreenContent(state = pickerEmptyState(), onEvent = {})
  }
}

@Preview(name = "Template Picker Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplatePickerFoldedPreview() {
  GitGoodTheme {
    TemplatePickerScreenContent(state = pickerDenseWorkoutsState(), onEvent = {})
  }
}

@Preview(name = "Template Picker Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplatePickerUnfoldedPreview() {
  GitGoodTheme {
    TemplatePickerScreenContent(state = pickerNormalRotationsState(), onEvent = {})
  }
}

@Preview(name = "Template Picker Vibes Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplatePickerVibesFoldedPreview() {
  GitGoodTheme {
    TemplatePickerScreenContent(state = pickerVibesState(), onEvent = {})
  }
}

@Preview(name = "Template Picker Vibes Phone (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplatePickerVibesPhonePreview() {
  GitGoodTheme {
    TemplatePickerScreenContent(state = pickerVibesState(), onEvent = {})
  }
}

@Preview(name = "Template Picker Vibes Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplatePickerVibesUnfoldedPreview() {
  GitGoodTheme {
    TemplatePickerScreenContent(state = pickerVibesState(), onEvent = {})
  }
}

@Preview(name = "Workouts Table Filter Drawer (390dp)", widthDp = 390, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun WorkoutsFilterDrawerPreview() {
  GitGoodTheme {
    Box(modifier = Modifier.padding(12.dp)) {
      WorkoutsFilterDrawer(
        sortBy = WorkoutSortBy.SETS_DESC,
        sortDirection = WorkoutSortDirection.DESC,
        setRangeFilter = WorkoutSetRange.STANDARD_13_18,
        onSortSelect = {},
        onSetRangeSelect = {},
      )
    }
  }
}
