package me.fru1t.gitgood.core.database.store.analytics

import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.database.dao.CalibrationCacheDao
import me.fru1t.gitgood.core.model.CachedInsight
import me.fru1t.gitgood.core.model.DerivedDailySnapshot

/** Room-backed [DerivedCacheStore] for materialized daily snapshots and cached correlation insights. */
@Singleton
class DerivedCacheStoreImpl @Inject constructor(
  private val calibrationCacheDao: CalibrationCacheDao,
  private val dispatchers: DispatcherProvider,
) : DerivedCacheStore {

  override fun observeDailySnapshots(
    fromDate: LocalDate,
    toDate: LocalDate,
  ): Flow<List<DerivedDailySnapshot>> =
    calibrationCacheDao.observeDailySnapshots(fromDate, toDate)
      .map { rows -> rows.map { it.toDomain() } }
      .flowOn(dispatchers.io)

  override suspend fun getLatestSnapshots(): List<DerivedDailySnapshot> =
    withContext(dispatchers.io) {
      calibrationCacheDao.getLatestSnapshots().map { it.toDomain() }
    }

  override suspend fun replaceSnapshotsFrom(
    fromDate: LocalDate,
    snapshots: List<DerivedDailySnapshot>,
  ) {
    withContext(dispatchers.io) {
      calibrationCacheDao.replaceSnapshotsFrom(
        fromDate = fromDate,
        snapshots = snapshots.map { it.toEntity() },
      )
    }
  }

  override fun observeInsights(): Flow<List<CachedInsight>> =
    calibrationCacheDao.observeInsights()
      .map { rows -> rows.map { it.toDomain() } }
      .flowOn(dispatchers.io)

  override suspend fun replaceInsights(insights: List<CachedInsight>) {
    withContext(dispatchers.io) {
      calibrationCacheDao.replaceInsights(insights.map { it.toEntity() })
    }
  }

  override suspend fun dismissInsight(insightId: String) {
    withContext(dispatchers.io) {
      calibrationCacheDao.dismissInsight(insightId)
    }
  }
}
