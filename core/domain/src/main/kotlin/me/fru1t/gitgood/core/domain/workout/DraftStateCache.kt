package me.fru1t.gitgood.core.domain.workout

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.model.DraftSet

/**
 * In-memory reactive store for non-destructive [LiveAdjustmentChip] suggestions on staged
 * working sets of the active workout draft.
 */
@Singleton
class LiveAdjustmentCache @Inject constructor() {
  private val chipsState = MutableStateFlow<Map<String, LiveAdjustmentChip>>(emptyMap())
  private val dismissedSetIds = LinkedHashSet<String>()

  val chipsFlow: StateFlow<Map<String, LiveAdjustmentChip>> = chipsState.asStateFlow()

  @Synchronized
  fun putChips(newChips: Map<String, LiveAdjustmentChip>) {
    if (newChips.isEmpty()) return
    chipsState.update { current ->
      val filtered = newChips.filterKeys { it !in dismissedSetIds }
      current + filtered
    }
  }

  @Synchronized
  fun removeChip(setId: String) {
    chipsState.update { it - setId }
  }

  @Synchronized
  fun dismissChip(setId: String) {
    dismissedSetIds.add(setId)
    chipsState.update { it - setId }
  }

  @Synchronized
  fun clearAll() {
    dismissedSetIds.clear()
    chipsState.value = emptyMap()
  }
}

/** Snapshot needed to restore a recently deleted [DraftSet] within the 5-second undo window. */
data class DeletedSetEntry(
  val tokenId: String,
  val draftId: String,
  val sectionId: String,
  val draftExerciseId: String,
  val originalIndexInExercise: Int,
  val set: DraftSet,
  val expiresAtUtcMillis: Long,
  val previousIsSetCountManuallyEdited: Boolean = false,
)

/**
 * In-memory 5-second undo buffer for [MutateDraftUseCase.deleteSetWithUndo] and
 * [MutateDraftUseCase.restoreDeletedSet].
 */
@Singleton
class DeletedSetUndoBuffer @Inject constructor() {
  private val entries = LinkedHashMap<String, DeletedSetEntry>()

  @Synchronized
  fun record(entry: DeletedSetEntry, nowUtcMillis: Long) {
    pruneExpired(nowUtcMillis)
    entries[entry.tokenId] = entry
  }

  @Synchronized
  fun consumeIfValid(tokenId: String, nowUtcMillis: Long): DeletedSetEntry? {
    pruneExpired(nowUtcMillis)
    return entries.remove(tokenId)
  }

  @Synchronized
  fun clearAll() {
    entries.clear()
  }

  private fun pruneExpired(nowUtcMillis: Long) {
    val iterator = entries.entries.iterator()
    while (iterator.hasNext()) {
      if (nowUtcMillis > iterator.next().value.expiresAtUtcMillis) {
        iterator.remove()
      }
    }
  }

  companion object {
    const val UNDO_WINDOW_MS: Long = 5_000L
  }
}
