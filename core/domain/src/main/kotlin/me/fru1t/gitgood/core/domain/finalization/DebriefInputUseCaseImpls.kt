package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.debrief.DebriefInputPatch
import me.fru1t.gitgood.core.contracts.debrief.MarkLootboxOpenedUseCase
import me.fru1t.gitgood.core.contracts.debrief.SaveDebriefInputUseCase
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.model.OriginType

/**
 * Immediately persists optional Debrief inputs (`RIR` pills, 5-tier sentiment, debrief note,
 * and `updateTemplateRequested`) while a segment remains `PENDING_DEBRIEF`. Never alters `[F]` flags.
 */
class SaveDebriefInputUseCaseImpl @Inject constructor(
  private val commitStore: CommitStore,
) : SaveDebriefInputUseCase {

  override suspend fun save(
    segmentId: String,
    patch: DebriefInputPatch,
  ): AppResult<Unit> {
    val pendingRef = commitStore.getPendingDebriefSegments()
      .firstOrNull { it.segmentId == segmentId }

    if (pendingRef == null) {
      val existing = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))
        .any { agg -> agg.segments.any { it.segment.id == segmentId } }
      return if (existing) {
        AppResult.Err(
          AppError.InvariantBlocked(
            code = "SEGMENT_ALREADY_FINALIZED",
            reason = "Debrief inputs cannot be modified after segment finalization.",
          ),
        )
      } else {
        AppResult.Err(AppError.NotFound("CommitSegment", segmentId))
      }
    }

    val safePatch = if (pendingRef.originType != OriginType.TEMPLATE && patch.updateTemplateRequested == true) {
      patch.copy(updateTemplateRequested = false)
    } else {
      patch
    }

    commitStore.updateSegmentDebriefInput(segmentId, safePatch)
    return AppResult.Ok(Unit)
  }
}

/** Records that the user viewed or skipped the Loot Chest reveal animation (`lootboxOpened = true`). */
class MarkLootboxOpenedUseCaseImpl @Inject constructor(
  private val commitStore: CommitStore,
) : MarkLootboxOpenedUseCase {

  override suspend fun markOpened(segmentId: String): AppResult<Unit> {
    val exists = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))
      .any { agg -> agg.segments.any { it.segment.id == segmentId } }
    if (!exists) {
      return AppResult.Err(AppError.NotFound("CommitSegment", segmentId))
    }
    commitStore.markLootboxOpened(segmentId)
    return AppResult.Ok(Unit)
  }
}
