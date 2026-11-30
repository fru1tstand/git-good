package me.fru1t.gitgood.core.testing.usecase

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.debrief.DebriefInputPatch
import me.fru1t.gitgood.core.contracts.debrief.DebriefSnapshot
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.debrief.FinalizedReceipt
import me.fru1t.gitgood.core.contracts.debrief.MarkLootboxOpenedUseCase
import me.fru1t.gitgood.core.contracts.debrief.ObserveDebriefUseCase
import me.fru1t.gitgood.core.contracts.debrief.SaveDebriefInputUseCase
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures

@Singleton
class FakeObserveDebriefUseCase(
  initialSnapshot: DebriefSnapshot? = null,
) : ObserveDebriefUseCase {
  @Inject
  constructor() : this(null)

  val snapshotFlow = MutableStateFlow(initialSnapshot)
  val recordedObservations = mutableListOf<Pair<String, String>>()

  override fun observe(commitId: String, segmentId: String): Flow<DebriefSnapshot?> {
    recordedObservations.add(commitId to segmentId)
    return snapshotFlow.asStateFlow()
  }
}

@Singleton
class FakeSaveDebriefInputUseCase(
  var nextResult: AppResult<Unit> = AppResult.Ok(Unit),
) : SaveDebriefInputUseCase {
  @Inject
  constructor() : this(AppResult.Ok(Unit))

  val recordedSaves = mutableListOf<Pair<String, DebriefInputPatch>>()

  override suspend fun save(segmentId: String, patch: DebriefInputPatch): AppResult<Unit> {
    recordedSaves.add(segmentId to patch)
    return nextResult
  }
}

@Singleton
class FakeFinalizeSegmentUseCase(
  var nextResult: AppResult<FinalizedReceipt>? = null,
) : FinalizeSegmentUseCase {
  @Inject
  constructor() : this(null)

  val recordedSegmentIds = mutableListOf<String>()

  override suspend fun finalize(segmentId: String): AppResult<FinalizedReceipt> {
    recordedSegmentIds.add(segmentId)
    return nextResult ?: AppResult.Ok(
      FinalizedReceipt(
        commitId = "commit_1",
        segmentId = segmentId,
        localDate = SyntheticFixtures.DEFAULT_DATE,
        seasonId = SyntheticFixtures.DEFAULT_SEASON_ID,
      ),
    )
  }
}

@Singleton
class FakeMarkLootboxOpenedUseCase(
  var nextResult: AppResult<Unit> = AppResult.Ok(Unit),
) : MarkLootboxOpenedUseCase {
  @Inject
  constructor() : this(AppResult.Ok(Unit))

  val recordedSegmentIds = mutableListOf<String>()

  override suspend fun markOpened(segmentId: String): AppResult<Unit> {
    recordedSegmentIds.add(segmentId)
    return nextResult
  }
}
