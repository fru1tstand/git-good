package me.fru1t.gitgood.core.database.store.history

import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.database.dao.ProgressionRecoveryDao
import me.fru1t.gitgood.core.model.RecoveryWindow

/** Room-backed [RecoveryStore] for Deload, Injury, and Vacation recovery intervals. */
@Singleton
class RecoveryStoreImpl @Inject constructor(
  private val progressionRecoveryDao: ProgressionRecoveryDao,
  private val dispatchers: DispatcherProvider,
) : RecoveryStore {

  override fun observeAllWindows(): Flow<List<RecoveryWindow>> =
    progressionRecoveryDao.observeAllRecoveryWindows()
      .map { rows -> rows.map { it.toDomain() } }
      .flowOn(dispatchers.io)

  override suspend fun getWindowsOverlapping(
    fromDate: LocalDate,
    toDate: LocalDate,
  ): List<RecoveryWindow> = withContext(dispatchers.io) {
    progressionRecoveryDao.getRecoveryWindowsOverlapping(fromDate, toDate).map { it.toDomain() }
  }

  override suspend fun upsertWindow(window: RecoveryWindow) {
    withContext(dispatchers.io) {
      progressionRecoveryDao.upsertRecoveryWindow(window.toEntity())
    }
  }

  override suspend fun deleteWindow(windowId: String) {
    withContext(dispatchers.io) {
      progressionRecoveryDao.deleteRecoveryWindow(windowId)
    }
  }

  override suspend fun acknowledgeInjuryCheckin(
    windowId: String,
    localDate: LocalDate,
  ) {
    withContext(dispatchers.io) {
      progressionRecoveryDao.acknowledgeInjuryCheckin(windowId, localDate)
    }
  }
}
