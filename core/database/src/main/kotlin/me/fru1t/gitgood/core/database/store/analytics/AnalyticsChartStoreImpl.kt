package me.fru1t.gitgood.core.database.store.analytics

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.AnalyticsChartStore
import me.fru1t.gitgood.core.database.dao.CalibrationCacheDao
import me.fru1t.gitgood.core.model.CustomChartConfig

/** Room-backed [AnalyticsChartStore] managing custom chart configs and Today Hub pin ordering. */
@Singleton
class AnalyticsChartStoreImpl @Inject constructor(
  private val calibrationCacheDao: CalibrationCacheDao,
  private val dispatchers: DispatcherProvider,
) : AnalyticsChartStore {

  override fun observeAllCharts(): Flow<List<CustomChartConfig>> =
    calibrationCacheDao.observeAllCharts()
      .map { rows -> rows.map { it.toDomain() } }
      .flowOn(dispatchers.io)

  override fun observePinnedCharts(): Flow<List<CustomChartConfig>> =
    calibrationCacheDao.observePinnedCharts()
      .map { rows -> rows.map { it.toDomain() } }
      .flowOn(dispatchers.io)

  override suspend fun getChart(chartId: String): CustomChartConfig? =
    withContext(dispatchers.io) {
      calibrationCacheDao.getChart(chartId)?.toDomain()
    }

  override suspend fun upsertChart(chart: CustomChartConfig) {
    withContext(dispatchers.io) {
      calibrationCacheDao.upsertChart(chart.toEntity())
    }
  }

  override suspend fun deleteChart(chartId: String) {
    withContext(dispatchers.io) {
      calibrationCacheDao.deleteChart(chartId)
    }
  }

  override suspend fun updatePinOrder(orderedChartIds: List<String>) {
    withContext(dispatchers.io) {
      calibrationCacheDao.updatePinOrder(orderedChartIds)
    }
  }
}
