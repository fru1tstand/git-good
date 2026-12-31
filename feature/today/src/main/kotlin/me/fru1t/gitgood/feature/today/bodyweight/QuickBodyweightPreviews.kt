package me.fru1t.gitgood.feature.today.bodyweight

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import java.time.LocalDate
import java.time.ZoneOffset
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.workout.BodyweightSummary
import me.fru1t.gitgood.core.model.BodyweightEffSource
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.SiConversions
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

@Preview(name = "Quick Bodyweight Empty (390dp)", widthDp = 390, heightDp = 780, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun QuickBodyweightEmptyPhonePreview() {
  GitGoodTheme {
    QuickBodyweightModalContent(state = previewQuickBodyweightEmptyState(), onEvent = {})
  }
}

private fun previewQuickBodyweightLogState(): QuickBodyweightUiState {
  val today = LocalDate.of(2027, 1, 2)
  val records = listOf(
    previewRecord("bw_p1", today.minusDays(82), 185.2, WeightUnit.LB),
    previewRecord("bw_p2", today.minusDays(68), 184.6, WeightUnit.LB),
    previewRecord("bw_p3", today.minusDays(51), 183.9, WeightUnit.LB),
    previewRecord("bw_p4", today.minusDays(34), 183.4, WeightUnit.LB),
    previewRecord("bw_p5", today.minusDays(18), 182.8, WeightUnit.LB),
    previewRecord("bw_p6", today.minusDays(6), 182.3, WeightUnit.LB),
    previewRecord("bw_p7", today.minusDays(3), 181.9, WeightUnit.LB),
    previewRecord("bw_p8", today.minusDays(1), 182.4, WeightUnit.LB),
  )
  val summary = BodyweightSummary(
    bwEffKg = SiConversions.lbToKg(182.2),
    bwEffSource = BodyweightEffSource.TRAILING_7D_AVERAGE,
    trailing7dSampleCount = 3,
    latest = records.last(),
    todayCheckinLogged = false,
    preferredWeightUnit = WeightUnit.LB,
  )
  return QuickBodyweightUiState(
    loadState = UiLoadState.Success(
      QuickBodyweightUiMapper.buildInitialContent(
        summary = summary,
        editRecord = null,
        callerContext = BodyweightCallerContext.TODAY_HUB,
        today = today,
        recentRecords = records,
      ),
    ),
  )
}

private fun previewQuickBodyweightEditState(): QuickBodyweightUiState {
  val today = LocalDate.of(2027, 1, 2)
  val recordDate = today.minusDays(2)
  val editRecord = previewRecord("bw_preview_1", recordDate, 82.5, WeightUnit.KG)
  val summary = BodyweightSummary(
    bwEffKg = 82.5,
    bwEffSource = BodyweightEffSource.MOST_RECENT_FALLBACK,
    trailing7dSampleCount = 1,
    latest = editRecord,
    todayCheckinLogged = false,
    preferredWeightUnit = WeightUnit.KG,
  )
  return QuickBodyweightUiState(
    loadState = UiLoadState.Success(
      QuickBodyweightUiMapper.buildInitialContent(
        summary = summary,
        editRecord = editRecord,
        callerContext = BodyweightCallerContext.CHARACTER_SHEET,
        today = today,
        recentRecords = listOf(editRecord),
      ),
    ),
  )
}

private fun previewQuickBodyweightEmptyState(): QuickBodyweightUiState {
  val today = LocalDate.of(2027, 1, 2)
  return QuickBodyweightUiState(
    loadState = UiLoadState.Success(
      QuickBodyweightUiMapper.buildInitialContent(
        summary = BodyweightSummary(preferredWeightUnit = WeightUnit.LB),
        editRecord = null,
        callerContext = BodyweightCallerContext.TODAY_HUB,
        today = today,
        recentRecords = emptyList(),
      ),
    ),
  )
}

private fun previewRecord(
  id: String,
  localDate: LocalDate,
  rawValue: Double,
  unit: WeightUnit,
): BodyweightRecord {
  val epochMs = localDate.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
  return BodyweightRecord(
    id = id,
    timestampUtc = epochMs,
    createdAtUtc = epochMs,
    utcOffsetMinutes = 0,
    ianaZoneId = "UTC",
    localDate = localDate,
    rawValue = rawValue,
    unit = unit,
  )
}
