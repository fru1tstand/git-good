package me.fru1t.gitgood.core.testing.store

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.testing.common.SnapshotCapableFake

/** In-memory [DraftStore] participating in [me.fru1t.gitgood.core.testing.common.FakeTransactionRunner]. */
@Singleton
class FakeDraftStore(
  initialDraft: DraftAggregate? = null,
) : DraftStore, SnapshotCapableFake {
  @Inject
  constructor() : this(null)

  private val activeDraftFlow = MutableStateFlow(initialDraft)

  override fun observeActiveDraft(): Flow<DraftAggregate?> = activeDraftFlow.asStateFlow()

  override suspend fun getActiveDraft(): DraftAggregate? = activeDraftFlow.value

  override suspend fun upsertDraft(draft: DraftAggregate) {
    activeDraftFlow.value = draft
  }

  override suspend fun deleteDraft(draftId: String) {
    if (activeDraftFlow.value?.draft?.id == draftId) {
      activeDraftFlow.value = null
    }
  }

  fun clear() {
    activeDraftFlow.value = null
  }

  override fun captureSnapshot(): Any = Snapshot(activeDraftFlow.value)

  override fun restoreSnapshot(snapshot: Any) {
    activeDraftFlow.value = (snapshot as Snapshot).draft
  }

  private data class Snapshot(val draft: DraftAggregate?)
}
