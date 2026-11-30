package me.fru1t.gitgood.core.testing.store

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import me.fru1t.gitgood.core.contracts.datalab.AnalyticsChartStore
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.testing.common.SnapshotCapableFake

/** In-memory [AnalyticsChartStore] managing custom chart configs and Today Hub pin ordering. */
@Singleton
class FakeAnalyticsChartStore(
  initialCharts: List<CustomChartConfig> = emptyList(),
) : AnalyticsChartStore, SnapshotCapableFake {
  @Inject
  constructor() : this(emptyList())

  private val chartsFlow = MutableStateFlow(initialCharts.associateBy { it.id })

  override fun observeAllCharts(): Flow<List<CustomChartConfig>> =
    chartsFlow.map { map -> map.values.sortedBy { it.title.lowercase() } }

  override fun observePinnedCharts(): Flow<List<CustomChartConfig>> =
    chartsFlow.map { map ->
      map.values
        .filter { it.pinnedToToday }
        .sortedWith(compareBy<CustomChartConfig> { it.pinOrder ?: Int.MAX_VALUE }.thenBy { it.id })
    }

  override suspend fun getChart(chartId: String): CustomChartConfig? = chartsFlow.value[chartId]

  override suspend fun upsertChart(chart: CustomChartConfig) {
    chartsFlow.value = chartsFlow.value + (chart.id to chart)
  }

  override suspend fun deleteChart(chartId: String) {
    chartsFlow.value = chartsFlow.value - chartId
  }

  override suspend fun updatePinOrder(orderedChartIds: List<String>) {
    val indexById = orderedChartIds.withIndex().associate { (index, id) -> id to index }
    chartsFlow.value = chartsFlow.value.mapValues { (id, config) ->
      val newOrder = indexById[id]
      if (newOrder != null) {
        config.copy(pinnedToToday = true, pinOrder = newOrder)
      } else {
        config.copy(pinnedToToday = false, pinOrder = null)
      }
    }
  }

  override fun captureSnapshot(): Any = Snapshot(chartsFlow.value)

  override fun restoreSnapshot(snapshot: Any) {
    chartsFlow.value = (snapshot as Snapshot).charts
  }

  private data class Snapshot(val charts: Map<String, CustomChartConfig>)
}
