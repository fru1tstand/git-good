package me.fru1t.gitgood.feature.today.bodyweight

import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickBodyweightUiMapperTest {

  private val today = LocalDate.of(2027, 1, 2)

  @Test
  fun formatDateSubtitle_mapsTodayYesterdayAndFullWeekday() {
    assertEquals("Today", QuickBodyweightUiMapper.formatDateSubtitle(today, today))
    assertEquals("Yesterday", QuickBodyweightUiMapper.formatDateSubtitle(today.minusDays(1), today))

    val twoDaysAgo = today.minusDays(2)
    val expectedTwoDays = twoDaysAgo.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    assertEquals(expectedTwoDays, QuickBodyweightUiMapper.formatDateSubtitle(twoDaysAgo, today))

    val tenDaysAgo = today.minusDays(10)
    val expectedTenDays = tenDaysAgo.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    assertEquals(expectedTenDays, QuickBodyweightUiMapper.formatDateSubtitle(tenDaysAgo, today))
  }

  @Test
  fun buildThreeMonthTrendChart_zeroRecordsInWindow_returnsNullChartData() {
    val staleRecord = SyntheticFixtures.bodyweightRecord(
      id = "bw_old",
      localDate = today.minusDays(90),
      rawValue = 185.0,
      unit = WeightUnit.LB,
    )

    val emptyUi = QuickBodyweightUiMapper.buildThreeMonthTrendChart(
      records = listOf(staleRecord),
      selectedUnit = WeightUnit.LB,
      today = today,
    )

    assertNull(emptyUi.chartData)
    assertEquals(0, emptyUi.pointCount)
    assertFalse(emptyUi.hasSmoothedTrendLine)
  }

  @Test
  fun buildThreeMonthTrendChart_singleDistinctDate_deduplicatesSameDayAndUsesReferenceLine() {
    val singleDate = today.minusDays(4)
    val earlierMillis = singleDate.atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    val laterMillis = singleDate.atTime(20, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    val records = listOf(
      SyntheticFixtures.bodyweightRecord(
        id = "bw_am",
        localDate = singleDate,
        createdAtUtc = earlierMillis,
        rawValue = 180.0,
        unit = WeightUnit.LB,
      ),
      SyntheticFixtures.bodyweightRecord(
        id = "bw_pm",
        localDate = singleDate,
        createdAtUtc = laterMillis,
        rawValue = 182.0,
        unit = WeightUnit.LB,
      ),
    )

    val ui = QuickBodyweightUiMapper.buildThreeMonthTrendChart(
      records = records,
      selectedUnit = WeightUnit.LB,
      today = today,
    )

    assertEquals(1, ui.pointCount)
    assertFalse(ui.hasSmoothedTrendLine)
    val data = ui.chartData
    assertNotNull(data)
    data!!
    assertTrue(data.primaryCurve.isEmpty())
    assertEquals(2, data.referenceCurve.size)
    assertEquals(0f, data.referenceCurve[0].x, 0.001f)
    assertEquals(89f, data.referenceCurve[1].x, 0.001f)
    assertEquals(182.0f, data.referenceCurve[0].y, 0.01f)
    assertEquals(182.0f, data.referenceCurve[1].y, 0.01f)
    assertEquals(1, data.scatterPoints.size)
    assertEquals(85f, data.scatterPoints.single().x, 0.001f)
    assertEquals(182.0f, data.scatterPoints.single().y, 0.01f)
  }

  @Test
  fun buildThreeMonthTrendChart_multiDateWindow_avoidsTailRampAndConvertsUnits() {
    val d1 = today.minusDays(40)
    val d2 = today.minusDays(38)
    val d3 = today.minusDays(20)
    val records = listOf(
      SyntheticFixtures.bodyweightRecord(id = "bw_1", localDate = d1, rawValue = 180.0, unit = WeightUnit.LB),
      SyntheticFixtures.bodyweightRecord(id = "bw_2", localDate = d2, rawValue = 182.0, unit = WeightUnit.LB),
      SyntheticFixtures.bodyweightRecord(id = "bw_3", localDate = d3, rawValue = 184.0, unit = WeightUnit.LB),
    )

    val lbUi = QuickBodyweightUiMapper.buildThreeMonthTrendChart(records, WeightUnit.LB, today)
    assertEquals(3, lbUi.pointCount)
    assertTrue(lbUi.hasSmoothedTrendLine)
    val lbData = lbUi.chartData!!
    assertEquals("lb", lbData.yUnitLabel)
    assertEquals(3, lbData.primaryCurve.size)
    // Last point in primaryCurve stops at d3 (x = 69f), not extended to today (x = 89f) across >6d gap.
    assertEquals(69f, lbData.primaryCurve.last().x, 0.001f)
    assertEquals(181.0f, lbData.primaryCurve[1].y, 0.05f)
    assertEquals(184.0f, lbData.primaryCurve[2].y, 0.05f)
    assertEquals(3, lbData.scatterPoints.size)

    val kgUi = QuickBodyweightUiMapper.buildThreeMonthTrendChart(records, WeightUnit.KG, today)
    val kgData = kgUi.chartData!!
    assertEquals("kg", kgData.yUnitLabel)
    assertEquals(SiConversions.lbToKg(184.0).toFloat(), kgData.scatterPoints.last().y, 0.05f)
  }

  @Test
  fun buildThreeMonthTrendChart_active7dWindowAtToday_extendsCurveToToday() {
    val d1 = today.minusDays(4)
    val d2 = today.minusDays(2)
    val records = listOf(
      SyntheticFixtures.bodyweightRecord(id = "bw_1", localDate = d1, rawValue = 180.0, unit = WeightUnit.LB),
      SyntheticFixtures.bodyweightRecord(id = "bw_2", localDate = d2, rawValue = 182.0, unit = WeightUnit.LB),
    )

    val ui = QuickBodyweightUiMapper.buildThreeMonthTrendChart(records, WeightUnit.LB, today)
    val data = ui.chartData!!
    assertEquals(3, data.primaryCurve.size)
    assertEquals(89f, data.primaryCurve.last().x, 0.001f)
    assertEquals(181.0f, data.primaryCurve.last().y, 0.05f)
  }
}
