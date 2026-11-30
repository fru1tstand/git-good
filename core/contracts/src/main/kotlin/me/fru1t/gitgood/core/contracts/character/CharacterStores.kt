package me.fru1t.gitgood.core.contracts.character

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.common.CursorPage
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.model.AchievementProgress
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpBucket

/** Filter parameters for paginated XP ledger queries (`View 26`). */
@Serializable
data class LedgerFilter(
  val bucket: XpBucket? = null,
  val sourceType: LedgerSourceType? = null,
  val muscleId: MajorMuscleGroup? = null,
  val seasonId: SeasonId? = null,
)

/** Aggregated XP totals derived strictly from append-only [LedgerEntry] sums. */
@Serializable
data class XpTotalsSnapshot(
  val seasonId: SeasonId,
  val athleteLifetimeXp: Int = 0,
  val athleteSeasonalXp: Int = 0,
  val muscleLifetimeXp: Map<MajorMuscleGroup, Int> = emptyMap(),
  val muscleSeasonalXp: Map<MajorMuscleGroup, Int> = emptyMap(),
)

/** Summary row for an archived [QuarterlyRewindSnapshot] (`View 26` & `View 27`). */
@Serializable
data class QuarterlyRewindSummary(
  val seasonId: SeasonId,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val startLocalDate: LocalDate,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val endLocalDate: LocalDate,
  val finalSeasonalAthleteLevel: Int,
  val totalCommits: Int,
  val viewed: Boolean,
)

/** Persistence port for append-only XP ledger entries, achievements, and quarterly rewinds. */
interface LedgerStore {
  suspend fun getLedgerPage(
    filter: LedgerFilter = LedgerFilter(),
    cursor: PageCursor? = null,
    limit: Int = 50,
  ): CursorPage<LedgerEntry>

  suspend fun appendEntries(entries: List<LedgerEntry>)

  suspend fun getEntriesForCommit(commitId: String): List<LedgerEntry>

  suspend fun getTotalsByMuscleAndSeason(seasonId: SeasonId): XpTotalsSnapshot

  fun observeAchievements(): Flow<List<AchievementProgress>>

  suspend fun upsertAchievements(progress: List<AchievementProgress>)

  fun observeArchivedRewinds(): Flow<List<QuarterlyRewindSummary>>

  fun observeRewind(seasonId: SeasonId): Flow<QuarterlyRewindSnapshot?>

  suspend fun upsertRewind(snapshot: QuarterlyRewindSnapshot)

  suspend fun markRewindViewed(seasonId: SeasonId)
}

/** Persistence port for immutable-`localDate` [BodyweightRecord] logs (`View 4` & `View 26`). */
interface BodyweightStore {
  fun observeLatest(): Flow<BodyweightRecord?>

  suspend fun getRecordsInWindow(
    fromDate: LocalDate,
    toDate: LocalDate,
  ): List<BodyweightRecord>

  suspend fun getBodyweightPage(
    cursor: PageCursor? = null,
    limit: Int = 50,
  ): CursorPage<BodyweightRecord>

  suspend fun upsertRecord(record: BodyweightRecord)

  suspend fun deleteRecord(recordId: String)

  suspend fun hasTodayCheckinLedger(localDate: LocalDate): Boolean
}
