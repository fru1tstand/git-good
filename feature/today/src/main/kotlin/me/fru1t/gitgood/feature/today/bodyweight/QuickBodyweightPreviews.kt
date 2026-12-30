package me.fru1t.gitgood.feature.today.bodyweight

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val CANVAS_BG = 0xFF0B0E14

@Preview(name = "Quick Bodyweight (390dp)", widthDp = 390, heightDp = 780, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun QuickBodyweightPhonePreview() {
  GitGoodTheme {
    QuickBodyweightModalContent(state = previewQuickBodyweightLogState(), onEvent = {})
  }
}

@Preview(name = "Quick Bodyweight Folded (344dp)", widthDp = 344, heightDp = 740, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun QuickBodyweightFoldedPreview() {
  GitGoodTheme {
    QuickBodyweightModalContent(state = previewQuickBodyweightLogState(), onEvent = {})
  }
}

@Preview(name = "Quick Bodyweight Edit (390dp)", widthDp = 390, heightDp = 780, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun QuickBodyweightEditPhonePreview() {
  GitGoodTheme {
    QuickBodyweightModalContent(state = previewQuickBodyweightEditState(), onEvent = {})
  }
}

private fun previewQuickBodyweightLogState(): QuickBodyweightUiState {
  val today = LocalDate.of(2026, 3, 22)
  return QuickBodyweightUiState(
    loadState = UiLoadState.Success(
      QuickBodyweightContent(
        isEditMode = false,
        callerContext = BodyweightCallerContext.TODAY_HUB,
        weightInput = "182.4",
        selectedUnit = WeightUnit.LB,
        selectedDate = today,
        dateInputText = today.toString(),
        today = today,
        bwEffLabel = "182.0 lb",
        bwEffSourceLabel = "7-day avg (4 readings)",
        hasPriorBodyweight = true,
        todayCheckinXpAvailable = true,
        callerContextNote = "Log bodyweight check-in (+20 XP once daily when dated today).",
      ),
    ),
  )
}

private fun previewQuickBodyweightEditState(): QuickBodyweightUiState {
  val today = LocalDate.of(2026, 3, 22)
  val recordDate = today.minusDays(2)
  return QuickBodyweightUiState(
    loadState = UiLoadState.Success(
      QuickBodyweightContent(
        isEditMode = true,
        editRecordId = "bw_preview_1",
        callerContext = BodyweightCallerContext.CHARACTER_SHEET,
        weightInput = "82.5",
        selectedUnit = WeightUnit.KG,
        selectedDate = recordDate,
        dateInputText = recordDate.toString(),
        today = today,
        bwEffLabel = "82.5 kg",
        bwEffSourceLabel = "Last reading",
        hasPriorBodyweight = true,
        todayCheckinXpAvailable = false,
        callerContextNote = "Manage bodyweight check-in.",
      ),
    ),
  )
}
