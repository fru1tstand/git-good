package me.fru1t.gitgood.core.testing.store

import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.testing.common.SnapshotCapableFake

/** In-memory [RecoveryStore] supporting Deload, Injury, and Vacation recovery intervals. */
@Singleton
class FakeRecoveryStore(
  initialWindows: List<RecoveryWindow> = emptyList(),
) : RecoveryStore, SnapshotCapableFake {
  @Inject
  constructor() : this(emptyList())

  private val windowsFlow = MutableStateFlow(initialWindows.associateBy { it.id })

  override fun observeAllWindows(): Flow<List<RecoveryWindow>> =
    windowsFlow.map { map ->
      map.values.sortedWith(
        compareByDescending<RecoveryWindow> { it.startLocalDate }.thenBy { it.id },
      )
    }

  override suspend fun getWindowsOverlapping(
    fromDate: LocalDate,
    toDate: LocalDate,
  ): List<RecoveryWindow> =
    windowsFlow.value.values.filter { w ->
      !w.startLocalDate.isAfter(toDate) &&
        (w.endLocalDate == null || !w.endLocalDate!!.isBefore(fromDate))
    }

  override suspend fun upsertWindow(window: RecoveryWindow) {
    windowsFlow.value = windowsFlow.value + (window.id to window)
  }

  override suspend fun deleteWindow(windowId: String) {
    windowsFlow.value = windowsFlow.value - windowId
  }

  override suspend fun acknowledgeInjuryCheckin(windowId: String, localDate: LocalDate) {
    val existing = windowsFlow.value[windowId] ?: return
    windowsFlow.value = windowsFlow.value + (
      windowId to existing.copy(lastCheckinAcknowledgedLocalDate = localDate)
      )
  }

  override fun captureSnapshot(): Any = Snapshot(windowsFlow.value)

  override fun restoreSnapshot(snapshot: Any) {
    windowsFlow.value = (snapshot as Snapshot).windows
  }

  private data class Snapshot(val windows: Map<String, RecoveryWindow>)
}
