package me.fru1t.gitgood.core.database.store.history

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.character.LedgerFilter
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.QuarterlyRewindSummary
import me.fru1t.gitgood.core.contracts.character.XpTotalsSnapshot
import me.fru1t.gitgood.core.contracts.common.CursorPage
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.database.dao.ProgressionRecoveryDao
import me.fru1t.gitgood.core.model.AchievementProgress
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.SeasonId

/** Room-backed [LedgerStore] for append-only XP ledger rows, achievements, and rewinds. */
@Singleton
class LedgerStoreImpl @Inject constructor(
  private val progressionRecoveryDao: ProgressionRecoveryDao,
  private val transactionRunner: TransactionRunner,
  private val dispatchers: DispatcherProvider,
) : LedgerStore {

  override suspend fun getLedgerPage(
    filter: LedgerFilter,
    cursor: PageCursor?,
    limit: Int,
  ): CursorPage<LedgerEntry> = withContext(dispatchers.io) {
    val safeLimit = limit.coerceAtLeast(1)
    val rows = progressionRecoveryDao.getLedgerKeysetPage(
      bucket = filter.bucket,
      sourceType = filter.sourceType,
      muscleId = filter.muscleId,
      seasonId = filter.seasonId,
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

  override suspend fun appendEntries(entries: List<LedgerEntry>) {
    if (entries.isEmpty()) return
    withContext(dispatchers.io) {
      progressionRecoveryDao.insertLedgerEntries(entries.map { it.toEntity() })
    }
  }

  override suspend fun getEntriesForCommit(commitId: String): List<LedgerEntry> =
    withContext(dispatchers.io) {
      progressionRecoveryDao.getEntriesForCommit(commitId).map { it.toDomain() }
    }

  override suspend fun getTotalsByMuscleAndSeason(seasonId: SeasonId): XpTotalsSnapshot =
    withContext(dispatchers.io) {
      transactionRunner.inTransaction {
        val athleteLifetimeXp = progressionRecoveryDao.getAthleteLifetimeXp()
        val athleteSeasonalXp = progressionRecoveryDao.getAthleteSeasonalXp(seasonId)
        val muscleLifetimeXp = progressionRecoveryDao.getMuscleLifetimeXp()
          .associate { it.muscleId to it.totalXp }
        val muscleSeasonalXp = progressionRecoveryDao.getMuscleSeasonalXp(seasonId)
          .associate { it.muscleId to it.totalXp }
        XpTotalsSnapshot(
          seasonId = seasonId,
          athleteLifetimeXp = athleteLifetimeXp,
          athleteSeasonalXp = athleteSeasonalXp,
          muscleLifetimeXp = muscleLifetimeXp,
          muscleSeasonalXp = muscleSeasonalXp,
        )
      }
    }

  override fun observeAchievements(): Flow<List<AchievementProgress>> =
    progressionRecoveryDao.observeAchievements()
      .map { rows -> rows.map { it.toDomain() } }
      .flowOn(dispatchers.io)

  override suspend fun upsertAchievements(progress: List<AchievementProgress>) {
    if (progress.isEmpty()) return
    withContext(dispatchers.io) {
      progressionRecoveryDao.upsertAchievements(progress.map { it.toEntity() })
    }
  }

  override fun observeArchivedRewinds(): Flow<List<QuarterlyRewindSummary>> =
    progressionRecoveryDao.observeArchivedRewinds()
      .map { rows -> rows.map { it.toSummary() } }
      .flowOn(dispatchers.io)

  override fun observeRewind(seasonId: SeasonId): Flow<QuarterlyRewindSnapshot?> =
    progressionRecoveryDao.observeRewind(seasonId)
      .map { it?.toDomain() }
      .flowOn(dispatchers.io)

  override suspend fun upsertRewind(snapshot: QuarterlyRewindSnapshot) {
    withContext(dispatchers.io) {
      progressionRecoveryDao.upsertRewind(snapshot.toEntity())
    }
  }

  override suspend fun markRewindViewed(seasonId: SeasonId) {
    withContext(dispatchers.io) {
      progressionRecoveryDao.markRewindViewed(seasonId)
    }
  }
}
