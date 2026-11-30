package me.fru1t.gitgood.core.database.store.history

import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.common.CursorPage
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.database.dao.ProgressionRecoveryDao
import me.fru1t.gitgood.core.model.BodyweightRecord

/** Room-backed [BodyweightStore] implementation with keyset pagination. */
@Singleton
class BodyweightStoreImpl @Inject constructor(
  private val progressionRecoveryDao: ProgressionRecoveryDao,
  private val dispatchers: DispatcherProvider,
) : BodyweightStore {

  override fun observeLatest(): Flow<BodyweightRecord?> =
    progressionRecoveryDao.observeLatestBodyweight()
      .map { it?.toDomain() }
      .flowOn(dispatchers.io)

  override suspend fun getRecordsInWindow(
    fromDate: LocalDate,
    toDate: LocalDate,
  ): List<BodyweightRecord> = withContext(dispatchers.io) {
    progressionRecoveryDao.getBodyweightRecordsInWindow(fromDate, toDate).map { it.toDomain() }
  }

  override suspend fun getBodyweightPage(
    cursor: PageCursor?,
    limit: Int,
  ): CursorPage<BodyweightRecord> = withContext(dispatchers.io) {
    val safeLimit = limit.coerceAtLeast(1)
    val rows = progressionRecoveryDao.getBodyweightKeysetPage(
      cursorDate = cursor?.localDate,
      cursorCreatedAt = cursor?.createdAtUtc,
      cursorId = cursor?.id,
      limit = safeLimit + 1,
    )
    val hasMore = rows.size > safeLimit
    val pageEntities = rows.take(safeLimit)
    val nextCursor = if (hasMore) {
      val last = pageEntities.last()
      PageCursor(last.localDate, last.createdAtUtc, last.id)
    } else {
      null
    }
    CursorPage(
      items = pageEntities.map { it.toDomain() },
      nextCursor = nextCursor,
      hasMore = hasMore,
    )
  }

  override suspend fun upsertRecord(record: BodyweightRecord) {
    withContext(dispatchers.io) {
      progressionRecoveryDao.upsertBodyweightRecord(record.toEntity())
    }
  }

  override suspend fun deleteRecord(recordId: String) {
    withContext(dispatchers.io) {
      progressionRecoveryDao.deleteBodyweightRecord(recordId)
    }
  }

  override suspend fun hasTodayCheckinLedger(localDate: LocalDate): Boolean =
    withContext(dispatchers.io) {
      progressionRecoveryDao.hasTodayCheckinLedger(localDate)
    }
}
