package me.fru1t.gitgood.feature.today.bodyweight

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import me.fru1t.gitgood.core.model.BodyweightEff
import me.fru1t.gitgood.core.model.BodyweightEffSource
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.ui.components.LineChartAxisTick
import me.fru1t.gitgood.core.ui.components.LineChartPoint
import me.fru1t.gitgood.core.ui.components.LineChartScatterPoint
import me.fru1t.gitgood.core.ui.components.LineChartScatterStyle
import me.fru1t.gitgood.core.ui.components.ObsidianLineChartData

internal data class BodyweightTrendChartUi(
  val chartData: ObsidianLineChartData?,
  val pointCount: Int,
  val hasSmoothedTrendLine: Boolean,
)

internal object QuickBodyweightTrendChartMapper {

  fun buildThreeMonthTrendChart(
    records: List<BodyweightRecord>,
    selectedUnit: WeightUnit,
    today: LocalDate,
  ): BodyweightTrendChartUi {
    val windowStart = today.minusDays(TREND_WINDOW_SPAN_DAYS)
    val latestComparator = compareBy<BodyweightRecord> { it.createdAtUtc }.thenBy { it.id }
    val deduped = records
      .asSequence()
      .filter { !it.localDate.isBefore(windowStart) && !it.localDate.isAfter(today) }
      .groupBy { it.localDate }
      .values
      .map { dayRecords -> dayRecords.maxWith(latestComparator) }
      .sortedBy { it.localDate }

    if (deduped.isEmpty()) {
      return BodyweightTrendChartUi(
        chartData = null,
        pointCount = 0,
        hasSmoothedTrendLine = false,
      )
    }

    fun dateToX(date: LocalDate): Float = ChronoUnit.DAYS.between(windowStart, date).toFloat()
    fun kgToSelected(kg: Double): Float = SiConversions.kgToWeight(kg, selectedUnit).toFloat()
    fun recordToSelected(record: BodyweightRecord): Float =
      kgToSelected(SiConversions.weightToKg(record.rawValue, record.unit))

    val xTicks = buildMonthTicks(windowStart, today, ::dateToX)
    val unitLabel = selectedUnit.name.lowercase()
    val semanticDesc = "3-month bodyweight trend in $unitLabel"

    if (deduped.size == 1) {
      val only = deduped.single()
      val y = recordToSelected(only)
      return BodyweightTrendChartUi(
        chartData = ObsidianLineChartData(
          xMin = 0f,
          xMax = TREND_X_MAX,
          yUnitLabel = unitLabel,
          xTicks = xTicks,
          referenceCurve = listOf(LineChartPoint(0f, y), LineChartPoint(TREND_X_MAX, y)),
          scatterPoints = listOf(
            LineChartScatterPoint(dateToX(only.localDate), y, LineChartScatterStyle.ACCENT),
          ),
          semanticDescription = semanticDesc,
        ),
        pointCount = 1,
        hasSmoothedTrendLine = false,
      )
    }

    val primaryCurve = buildList {
      deduped.forEach { rec ->
        BodyweightEff.compute(rec.localDate, records)?.let { eff ->
          add(LineChartPoint(dateToX(rec.localDate), kgToSelected(eff.bwEffKg)))
        }
      }
      val lastLoggedDate = deduped.last().localDate
      if (
        lastLoggedDate.isBefore(today) &&
        ChronoUnit.DAYS.between(lastLoggedDate, today) <= 6L
      ) {
        val todayEff = BodyweightEff.compute(today, records)
        if (todayEff != null && todayEff.source == BodyweightEffSource.TRAILING_7D_AVERAGE) {
          add(LineChartPoint(TREND_X_MAX, kgToSelected(todayEff.bwEffKg)))
        }
      }
    }

    val scatterPoints = deduped.mapIndexed { idx, rec ->
      val style = if (idx == deduped.lastIndex) {
        LineChartScatterStyle.ACCENT
      } else {
        LineChartScatterStyle.HOLLOW
      }
      LineChartScatterPoint(dateToX(rec.localDate), recordToSelected(rec), style)
    }

    return BodyweightTrendChartUi(
      chartData = ObsidianLineChartData(
        xMin = 0f,
        xMax = TREND_X_MAX,
        yUnitLabel = unitLabel,
        xTicks = xTicks,
        primaryCurve = primaryCurve,
        scatterPoints = scatterPoints,
        semanticDescription = semanticDesc,
      ),
      pointCount = deduped.size,
      hasSmoothedTrendLine = true,
    )
  }

  private fun buildMonthTicks(
    windowStart: LocalDate,
    today: LocalDate,
    dateToX: (LocalDate) -> Float,
  ): List<LineChartAxisTick> {
    val monthFormatter = DateTimeFormatter.ofPattern("MMM", Locale.getDefault())
    val firstOfMonths = buildList {
      var monthStart = windowStart.withDayOfMonth(1)
      if (!monthStart.isAfter(windowStart)) {
        monthStart = monthStart.plusMonths(1)
      }
      while (!monthStart.isAfter(today)) {
        add(LineChartAxisTick(dateToX(monthStart), monthStart.format(monthFormatter)))
        monthStart = monthStart.plusMonths(1)
      }
    }
    return buildList {
      val firstTickX = firstOfMonths.firstOrNull()?.value ?: Float.MAX_VALUE
      if (firstTickX >= MIN_START_TICK_GAP_DAYS) {
        add(LineChartAxisTick(0f, windowStart.format(monthFormatter)))
      }
      addAll(firstOfMonths)
    }
  }

  private const val TREND_WINDOW_SPAN_DAYS: Long = 89L
  private const val TREND_X_MAX: Float = 89f
  private const val MIN_START_TICK_GAP_DAYS: Float = 15f
}
