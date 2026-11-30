package me.fru1t.gitgood.core.testing.store

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import me.fru1t.gitgood.core.contracts.character.LedgerFilter
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.QuarterlyRewindSummary
import me.fru1t.gitgood.core.contracts.character.XpTotalsSnapshot
import me.fru1t.gitgood.core.contracts.common.CursorPage
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.AchievementProgress
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.testing.common.SnapshotCapableFake

/**
 * In-memory [LedgerStore] enforcing exact `(localDate DESC, createdAtUtc DESC, id DESC)` keyset
 * pagination and `countsTowardSeasonal` summation semantics.
 */
@Singleton
class FakeLedgerStore(
  initialEntries: List<LedgerEntry> = emptyList(),
  initialAchievements: List<AchievementProgress> = emptyList(),
  initialRewinds: List<QuarterlyRewindSnapshot> = emptyList(),
) : LedgerStore, SnapshotCapableFake {
  @Inject
  constructor() : this(emptyList())

  private val entriesFlow = MutableStateFlow(initialEntries)
  private val achievementsFlow = MutableStateFlow(initialAchievements.associateBy { it.achievementId })
  private val rewindsFlow = MutableStateFlow(initialRewinds.associateBy { it.seasonId })

  val allEntries: List<LedgerEntry>
    get() = entriesFlow.value

  override suspend fun getLedgerPage(
    filter: LedgerFilter,
    cursor: PageCursor?,
    limit: Int,
  ): CursorPage<LedgerEntry> {
    val filtered = entriesFlow.value.filter { entry ->
      (filter.bucket == null || entry.bucket == filter.bucket) &&
        (filter.sourceType == null || entry.sourceType == filter.sourceType) &&
        (filter.muscleId == null || entry.muscleId == filter.muscleId) &&
        (filter.seasonId == null || entry.seasonId == filter.seasonId)
    }
    return paginateKeysetDesc(
      items = filtered,
      cursor = cursor,
      limit = limit,
      localDateOf = { it.localDate },
      createdAtUtcOf = { it.createdAtUtc },
      idOf = { it.id },
      mapper = { it },
    )
  }

  override suspend fun appendEntries(entries: List<LedgerEntry>) {
    if (entries.isEmpty()) return
    entriesFlow.value = entriesFlow.value + entries
  }

  override suspend fun getEntriesForCommit(commitId: String): List<LedgerEntry> =
    entriesFlow.value.filter { it.commitId == commitId }

  override suspend fun getTotalsByMuscleAndSeason(seasonId: SeasonId): XpTotalsSnapshot {
    val entries = entriesFlow.value
    val athleteLifetime = entries.sumOf { it.xpDelta }
    val athleteSeasonal = entries
      .filter { it.seasonId == seasonId && it.countsTowardSeasonal }
      .sumOf { it.xpDelta }

    val muscleLifetime = LinkedHashMap<MajorMuscleGroup, Int>()
    val muscleSeasonal = LinkedHashMap<MajorMuscleGroup, Int>()
    for (entry in entries) {
      val muscle = entry.muscleId ?: continue
      if (entry.bucket != XpBucket.A) continue
      muscleLifetime[muscle] = (muscleLifetime[muscle] ?: 0) + entry.xpDelta
      if (entry.seasonId == seasonId && entry.countsTowardSeasonal) {
        muscleSeasonal[muscle] = (muscleSeasonal[muscle] ?: 0) + entry.xpDelta
      }
    }

    return XpTotalsSnapshot(
      seasonId = seasonId,
      athleteLifetimeXp = athleteLifetime,
      athleteSeasonalXp = athleteSeasonal,
      muscleLifetimeXp = muscleLifetime,
      muscleSeasonalXp = muscleSeasonal,
    )
  }

  override fun observeAchievements(): Flow<List<AchievementProgress>> =
    achievementsFlow.map { map -> map.values.sortedBy { it.achievementId.ordinal } }

  override suspend fun upsertAchievements(progress: List<AchievementProgress>) {
    if (progress.isEmpty()) return
    achievementsFlow.value = achievementsFlow.value + progress.associateBy { it.achievementId }
  }

  override fun observeArchivedRewinds(): Flow<List<QuarterlyRewindSummary>> =
    rewindsFlow.map { map ->
      map.values
        .sortedByDescending { it.seasonId }
        .map { snap ->
          QuarterlyRewindSummary(
            seasonId = snap.seasonId,
            startLocalDate = snap.startLocalDate,
            endLocalDate = snap.endLocalDate,
            finalSeasonalAthleteLevel = snap.finalSeasonalAthleteLevel,
            totalCommits = snap.totalCommits,
            viewed = snap.viewed,
          )
        }
    }

  override fun observeRewind(seasonId: SeasonId): Flow<QuarterlyRewindSnapshot?> =
    rewindsFlow.map { it[seasonId] }

  override suspend fun upsertRewind(snapshot: QuarterlyRewindSnapshot) {
    rewindsFlow.value = rewindsFlow.value + (snapshot.seasonId to snapshot)
  }

  override suspend fun markRewindViewed(seasonId: SeasonId) {
    val existing = rewindsFlow.value[seasonId] ?: return
    rewindsFlow.value = rewindsFlow.value + (seasonId to existing.copy(viewed = true))
  }

  override fun captureSnapshot(): Any = Snapshot(
    entries = entriesFlow.value,
    achievements = achievementsFlow.value,
    rewinds = rewindsFlow.value,
  )

  override fun restoreSnapshot(snapshot: Any) {
    val snap = snapshot as Snapshot
    entriesFlow.value = snap.entries
    achievementsFlow.value = snap.achievements
    rewindsFlow.value = snap.rewinds
  }

  private data class Snapshot(
    val entries: List<LedgerEntry>,
    val achievements: Map<AchievementId, AchievementProgress>,
    val rewinds: Map<SeasonId, QuarterlyRewindSnapshot>,
  )
}
