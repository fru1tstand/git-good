package me.fru1t.gitgood.core.testing.store

import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.LedgerFilter
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.common.CursorPage
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.testing.common.SnapshotCapableFake

/**
 * In-memory [BodyweightStore] enforcing `(localDate DESC, createdAtUtc DESC, id DESC)` keyset
 * pagination and optional [LedgerStore] check-in verification.
 */
@Singleton
class FakeBodyweightStore(
  initialRecords: List<BodyweightRecord> = emptyList(),
  private val ledgerStore: LedgerStore? = null,
) : BodyweightStore, SnapshotCapableFake {
  @Inject
  constructor() : this(emptyList())

  private val recordsFlow = MutableStateFlow(initialRecords.associateBy { it.id })
  private val checkinDatesFlow = MutableStateFlow<Set<LocalDate>>(emptySet())

  fun markCheckinLogged(localDate: LocalDate, logged: Boolean = true) {
    checkinDatesFlow.value = if (logged) {
      checkinDatesFlow.value + localDate
    } else {
      checkinDatesFlow.value - localDate
    }
  }

  override fun observeLatest(): Flow<BodyweightRecord?> =
    recordsFlow.map { map ->
      map.values.maxWithOrNull(
        compareBy<BodyweightRecord> { it.localDate }
          .thenBy { it.createdAtUtc }
          .thenBy { it.id },
      )
    }

  override suspend fun getRecordsInWindow(
    fromDate: LocalDate,
    toDate: LocalDate,
  ): List<BodyweightRecord> =
    recordsFlow.value.values
      .filter { !it.localDate.isBefore(fromDate) && !it.localDate.isAfter(toDate) }
      .sortedWith(
        compareBy<BodyweightRecord> { it.localDate }
          .thenBy { it.createdAtUtc }
          .thenBy { it.id },
      )

  override suspend fun getBodyweightPage(
    cursor: PageCursor?,
    limit: Int,
  ): CursorPage<BodyweightRecord> =
    paginateKeysetDesc(
      items = recordsFlow.value.values,
      cursor = cursor,
      limit = limit,
      localDateOf = { it.localDate },
      createdAtUtcOf = { it.createdAtUtc },
      idOf = { it.id },
      mapper = { it },
    )

  override suspend fun upsertRecord(record: BodyweightRecord) {
    recordsFlow.value = recordsFlow.value + (record.id to record)
  }

  override suspend fun deleteRecord(recordId: String) {
    recordsFlow.value = recordsFlow.value - recordId
  }

  override suspend fun hasTodayCheckinLedger(localDate: LocalDate): Boolean {
    if (localDate in checkinDatesFlow.value) return true
    val store = ledgerStore ?: return false
    var cursor: PageCursor? = null
    while (true) {
      val page = store.getLedgerPage(
        filter = LedgerFilter(sourceType = LedgerSourceType.BODYWEIGHT_CHECKIN),
        cursor = cursor,
        limit = 50,
      )
      if (page.items.any { it.localDate == localDate && it.xpDelta > 0 }) {
        // Also check net XP for that day isn't reversed to 0
        val daySum = page.items.filter { it.localDate == localDate }.sumOf { it.xpDelta }
        if (daySum > 0) return true
      }
      if (!page.hasMore) break
      cursor = page.nextCursor
    }
    return false
  }

  override fun captureSnapshot(): Any = Snapshot(recordsFlow.value, checkinDatesFlow.value)

  override fun restoreSnapshot(snapshot: Any) {
    val snap = snapshot as Snapshot
    recordsFlow.value = snap.records
    checkinDatesFlow.value = snap.checkinDates
  }

  private data class Snapshot(
    val records: Map<String, BodyweightRecord>,
    val checkinDates: Set<LocalDate>,
  )
}
