package me.fru1t.gitgood.core.testing.store

import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.model.CachedInsight
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.testing.common.SnapshotCapableFake

/** In-memory [DerivedCacheStore] backing [DerivedDailySnapshot] rows and [CachedInsight] findings. */
@Singleton
class FakeDerivedCacheStore(
  initialSnapshots: List<DerivedDailySnapshot> = emptyList(),
  initialInsights: List<CachedInsight> = emptyList(),
) : DerivedCacheStore, SnapshotCapableFake {
  @Inject
  constructor() : this(emptyList(), emptyList())

  private val snapshotsFlow = MutableStateFlow(
    initialSnapshots.associateBy { it.localDate to it.muscleId },
  )
  private val insightsFlow = MutableStateFlow(initialInsights)

  override fun observeDailySnapshots(
    fromDate: LocalDate,
    toDate: LocalDate,
  ): Flow<List<DerivedDailySnapshot>> =
    snapshotsFlow.map { map ->
      map.values
        .filter { !it.localDate.isBefore(fromDate) && !it.localDate.isAfter(toDate) }
        .sortedWith(compareBy<DerivedDailySnapshot> { it.localDate }.thenBy { it.muscleId.ordinal })
    }

  override suspend fun getLatestSnapshots(): List<DerivedDailySnapshot> {
    val all = snapshotsFlow.value.values
    val latestDate = all.maxOfOrNull { it.localDate } ?: return emptyList()
    return all
      .filter { it.localDate == latestDate }
      .sortedBy { it.muscleId.ordinal }
  }

  override suspend fun replaceSnapshotsFrom(
    fromDate: LocalDate,
    snapshots: List<DerivedDailySnapshot>,
  ) {
    val retained = snapshotsFlow.value.filterKeys { (date, _) -> date.isBefore(fromDate) }
    val inserted = snapshots.associateBy { it.localDate to it.muscleId }
    snapshotsFlow.value = retained + inserted
  }

  override fun observeInsights(): Flow<List<CachedInsight>> = insightsFlow.asStateFlow()

  override suspend fun replaceInsights(insights: List<CachedInsight>) {
    insightsFlow.value = insights
  }

  override suspend fun dismissInsight(insightId: String) {
    insightsFlow.value = insightsFlow.value.map { insight ->
      if (insight.id == insightId) insight.copy(dismissed = true) else insight
    }
  }

  override fun captureSnapshot(): Any = Snapshot(snapshotsFlow.value, insightsFlow.value)

  override fun restoreSnapshot(snapshot: Any) {
    val snap = snapshot as Snapshot
    snapshotsFlow.value = snap.snapshots
    insightsFlow.value = snap.insights
  }

  private data class Snapshot(
    val snapshots: Map<Pair<LocalDate, MajorMuscleGroup>, DerivedDailySnapshot>,
    val insights: List<CachedInsight>,
  )
}
