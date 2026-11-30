package me.fru1t.gitgood.core.testing.usecase

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.FinishWorkoutUseCase
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.ObserveActiveDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.PendingDebriefRef
import me.fru1t.gitgood.core.contracts.workout.SetCompletionReceipt
import me.fru1t.gitgood.core.contracts.workout.StartDraftUseCase
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures

@Singleton
class FakeStartDraftUseCase(
  var nextResult: AppResult<String> = AppResult.Ok("draft_1"),
) : StartDraftUseCase {
  @Inject
  constructor() : this(AppResult.Ok("draft_1"))

  val recordedStarts = mutableListOf<Pair<LaunchSource, Int>>()

  override suspend fun start(source: LaunchSource, effortSlider: Int): AppResult<String> {
    recordedStarts.add(source to effortSlider)
    return nextResult
  }
}

@Singleton
class FakeObserveActiveDraftUseCase(
  initialState: ActiveDraftState? = null,
) : ObserveActiveDraftUseCase {
  @Inject
  constructor() : this(null)

  val stateFlow = MutableStateFlow(initialState)

  override fun observe(): Flow<ActiveDraftState?> = stateFlow.asStateFlow()
}

@Singleton
class FakeCompleteSetUseCase : CompleteSetUseCase {
  @Inject
  constructor()

  var nextCompleteResult: AppResult<SetCompletionReceipt>? = null
  var nextUncompleteResult: AppResult<Unit> = AppResult.Ok(Unit)

  val recordedAsPlanned = mutableListOf<String>()
  val recordedCustom = mutableListOf<CustomSetCall>()
  val recordedUncompletes = mutableListOf<String>()

  data class CustomSetCall(
    val setId: String,
    val actualAnchor: Double?,
    val actualReactive: Int?,
    val actualReactiveLeft: Int?,
    val actualReactiveRight: Int?,
  )

  override suspend fun completeAsPlanned(setId: String): AppResult<SetCompletionReceipt> {
    recordedAsPlanned.add(setId)
    return nextCompleteResult ?: AppResult.Ok(
      SetCompletionReceipt(setId = setId, restSecondsToStart = 120),
    )
  }

  override suspend fun completeWithCustom(
    setId: String,
    actualAnchor: Double?,
    actualReactive: Int?,
    actualReactiveLeft: Int?,
    actualReactiveRight: Int?,
  ): AppResult<SetCompletionReceipt> {
    recordedCustom.add(
      CustomSetCall(setId, actualAnchor, actualReactive, actualReactiveLeft, actualReactiveRight),
    )
    return nextCompleteResult ?: AppResult.Ok(
      SetCompletionReceipt(setId = setId, restSecondsToStart = 120),
    )
  }

  override suspend fun uncomplete(setId: String): AppResult<Unit> {
    recordedUncompletes.add(setId)
    return nextUncompleteResult
  }
}

@Singleton
class FakeFinishWorkoutUseCase(
  var nextResult: AppResult<PendingDebriefRef> = AppResult.Ok(
    PendingDebriefRef(
      commitId = "commit_1",
      segmentId = "commit_1_seg_0",
      localDate = SyntheticFixtures.DEFAULT_DATE,
      originType = OriginType.TEMPLATE,
    ),
  ),
) : FinishWorkoutUseCase {
  @Inject
  constructor() : this(
    nextResult = AppResult.Ok(
      PendingDebriefRef(
        commitId = "commit_1",
        segmentId = "commit_1_seg_0",
        localDate = SyntheticFixtures.DEFAULT_DATE,
        originType = OriginType.TEMPLATE,
      ),
    ),
  )

  var callCount: Int = 0
    private set

  override suspend fun finish(): AppResult<PendingDebriefRef> {
    callCount += 1
    return nextResult
  }
}
