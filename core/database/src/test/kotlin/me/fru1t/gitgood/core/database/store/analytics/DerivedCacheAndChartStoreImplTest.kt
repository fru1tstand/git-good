package me.fru1t.gitgood.core.database.store.analytics

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.model.CachedInsight
import me.fru1t.gitgood.core.model.ChartAxisMode
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.model.ChartSeriesSpec
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DerivedCacheAndChartStoreImplTest {
  private lateinit var db: GitGoodDatabase
  private lateinit var derivedCacheStore: DerivedCacheStoreImpl
  private lateinit var chartStore: AnalyticsChartStoreImpl

  @Before
  fun setup() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, GitGoodDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val dispatchers = FakeDispatcherProvider()
    derivedCacheStore = DerivedCacheStoreImpl(db.calibrationCacheDao(), dispatchers)
    chartStore = AnalyticsChartStoreImpl(db.calibrationCacheDao(), dispatchers)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun replaceSnapshotsFromPreservesEarlierDatesAndInsightDismissalWorks() = runBlocking {
    val d1 = LocalDate.of(2026, 2, 1)
    val d2 = LocalDate.of(2026, 2, 2)
    val d3 = LocalDate.of(2026, 2, 3)

    val s1 = snapshot(d1, MajorMuscleGroup.CHEST, load = 100.0)
    val s2 = snapshot(d2, MajorMuscleGroup.CHEST, load = 200.0)
    val s3 = snapshot(d3, MajorMuscleGroup.CHEST, load = 300.0)
    derivedCacheStore.replaceSnapshotsFrom(d1, listOf(s1, s2, s3))

    assertEquals(listOf(s1, s2, s3), derivedCacheStore.observeDailySnapshots(d1, d3).first())
    assertEquals(listOf(s3), derivedCacheStore.getLatestSnapshots())

    // Replacing from d2 keeps d1 (< d2) untouched and removes d3 (>= d2).
    val s2Updated = snapshot(d2, MajorMuscleGroup.CHEST, load = 250.0)
    val s2Back = snapshot(d2, MajorMuscleGroup.BACK, load = 150.0)
    derivedCacheStore.replaceSnapshotsFrom(d2, listOf(s2Updated, s2Back))

    val afterReplace = derivedCacheStore.observeDailySnapshots(d1, d3).first()
    assertEquals(listOf(s1, s2Back, s2Updated), afterReplace)
    assertEquals(listOf(s2Back, s2Updated), derivedCacheStore.getLatestSnapshots())

    val i1 = CachedInsight(
      id = "ins_1",
      ruleId = "sleep_vs_capacity",
      title = "Higher capacity after rest",
      summary = "+8% load tolerance after 1 rest day",
      bucketAN = 12,
      bucketBN = 14,
      metricDelta = 0.08,
      dismissed = false,
      computedAtUtc = 2_000L,
    )
    val i2 = i1.copy(id = "ins_2", ruleId = "deload_rebound", computedAtUtc = 1_000L)
    derivedCacheStore.replaceInsights(listOf(i1, i2))
    assertEquals(listOf(i1, i2), derivedCacheStore.observeInsights().first())

    derivedCacheStore.dismissInsight("ins_1")
    val afterDismiss = derivedCacheStore.observeInsights().first().associateBy { it.id }
    assertTrue(afterDismiss["ins_1"]!!.dismissed)
    assertFalse(afterDismiss["ins_2"]!!.dismissed)

    // Replacing insights replaces previous list.
    val i3 = i1.copy(id = "ins_3", computedAtUtc = 3_000L)
    derivedCacheStore.replaceInsights(listOf(i3))
    assertEquals(listOf(i3), derivedCacheStore.observeInsights().first())
  }

  @Test
  fun chartCrudObservePinnedChartsAndUpdatePinOrderWork() = runBlocking {
    val c1 = chart(id = "chart_1", title = "Chest MSI", pinned = true, pinOrder = 1)
    val c2 = chart(id = "chart_2", title = "Bodyweight", pinned = true, pinOrder = 0)
    val c3 = chart(id = "chart_3", title = "Back Volume", pinned = false, pinOrder = null)

    chartStore.upsertChart(c1)
    chartStore.upsertChart(c2)
    chartStore.upsertChart(c3)

    assertEquals(c1, chartStore.getChart("chart_1"))
    assertNull(chartStore.getChart("missing"))
    assertEquals(
      listOf("chart_3", "chart_2", "chart_1"),
      chartStore.observeAllCharts().first().map { it.id },
    )
    assertEquals(
      listOf("chart_2", "chart_1"),
      chartStore.observePinnedCharts().first().map { it.id },
    )

    // Reorder pins to [chart_3, chart_1]; chart_2 becomes unpinned.
    chartStore.updatePinOrder(listOf("chart_3", "chart_1"))
    val pinnedAfterReorder = chartStore.observePinnedCharts().first()
    assertEquals(listOf("chart_3", "chart_1"), pinnedAfterReorder.map { it.id })
    assertEquals(listOf(0, 1), pinnedAfterReorder.map { it.pinOrder })
    val unpinnedC2 = chartStore.getChart("chart_2")!!
    assertFalse(unpinnedC2.pinnedToToday)
    assertNull(unpinnedC2.pinOrder)

    chartStore.deleteChart("chart_1")
    assertNull(chartStore.getChart("chart_1"))
    assertEquals(listOf("chart_3"), chartStore.observePinnedCharts().first().map { it.id })
  }

  private fun snapshot(
    date: LocalDate,
    muscle: MajorMuscleGroup,
    load: Double,
  ): DerivedDailySnapshot = DerivedDailySnapshot(
    localDate = date,
    muscleId = muscle,
    dailyLoad = load,
    capacity42d = load * 0.25,
    acute7d = load * 0.5,
    freshness = 0.8,
    neglectRatio = 1.0,
    dailySystemicLoad = load,
    dailyXp = 40,
    commitCount = 1,
    activeRecoveryMask = 0,
    subRegionL1Error = 0.05,
    subRegionWatermark = 0.0,
  )

  private fun chart(
    id: String,
    title: String,
    pinned: Boolean,
    pinOrder: Int?,
  ): CustomChartConfig = CustomChartConfig(
    id = id,
    title = title,
    axisMode = ChartAxisMode.SINGLE,
    primarySeries = ChartSeriesSpec(
      metric = ChartMetric.CAPACITY,
      scopeType = ChartScopeType.MUSCLE,
      scopeId = MajorMuscleGroup.CHEST.name,
    ),
    secondarySeries = null,
    timeframe = ChartTimeframe.DAYS_90,
    useViewTimeNormalized = false,
    pinnedToToday = pinned,
    pinOrder = pinOrder,
  )
}
