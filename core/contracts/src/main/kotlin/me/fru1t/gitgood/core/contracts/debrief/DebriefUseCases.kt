package me.fru1t.gitgood.core.contracts.debrief

import kotlinx.coroutines.flow.Flow
import me.fru1t.gitgood.core.contracts.common.AppResult

/** Streams the live or finalized debrief state for a specific `(commitId, segmentId)` pair. */
interface ObserveDebriefUseCase {
  fun observe(
    commitId: String,
    segmentId: String,
  ): Flow<DebriefSnapshot?>
}

/** Immediately persists optional debrief inputs while a segment is `PENDING_DEBRIEF`. */
interface SaveDebriefInputUseCase {
  suspend fun save(
    segmentId: String,
    patch: DebriefInputPatch,
  ): AppResult<Unit>
}

/**
 * Executes single-pass atomic finalization for a `PENDING_DEBRIEF` segment: freezes set stimulus
 * using pre-finalization calibration, evaluates PRs/capacity/template completion, updates
 * calibration, appends delta-XP ledger entries, and optionally writes back template structure.
 */
interface FinalizeSegmentUseCase {
  suspend fun finalize(segmentId: String): AppResult<FinalizedReceipt>
}

/** Records that the user viewed or skipped the Loot Chest reveal animation (`lootboxOpened = true`). */
interface MarkLootboxOpenedUseCase {
  suspend fun markOpened(segmentId: String): AppResult<Unit>
}
