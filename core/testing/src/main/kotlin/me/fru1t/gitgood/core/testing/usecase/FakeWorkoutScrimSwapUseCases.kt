package me.fru1t.gitgood.core.testing.usecase

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.ApplySwapUseCase
import me.fru1t.gitgood.core.contracts.workout.ExerciseScrimContext
import me.fru1t.gitgood.core.contracts.workout.GhostOverloadInput
import me.fru1t.gitgood.core.contracts.workout.GhostOverloadPreview
import me.fru1t.gitgood.core.contracts.workout.ObserveExerciseScrimUseCase
import me.fru1t.gitgood.core.contracts.workout.SwapCandidate
import me.fru1t.gitgood.core.contracts.workout.SwapFilters
import me.fru1t.gitgood.core.contracts.workout.SwapScope

@Singleton
class FakeObserveExerciseScrimUseCase(
  initialContext: ExerciseScrimContext? = null,
  var ghostPreviewResponse: GhostOverloadPreview = GhostOverloadPreview(),
) : ObserveExerciseScrimUseCase {
  @Inject
  constructor() : this(null, GhostOverloadPreview())

  val contextFlow = MutableStateFlow(initialContext)
  val recordedObserveCalls = mutableListOf<Pair<String, String?>>()
  val recordedGhostCalls = mutableListOf<Pair<String, GhostOverloadInput>>()

  override fun observe(
    draftExerciseId: String,
    pinnedTupleKey: String?,
  ): Flow<ExerciseScrimContext?> {
    recordedObserveCalls.add(draftExerciseId to pinnedTupleKey)
    return contextFlow.map { ctx ->
      if (ctx != null && ctx.draftExerciseId == draftExerciseId) ctx else contextFlow.value
    }
  }

  override suspend fun computeGhostPreview(
    draftExerciseId: String,
    input: GhostOverloadInput,
  ): GhostOverloadPreview {
    recordedGhostCalls.add(draftExerciseId to input)
    return ghostPreviewResponse
  }
}

@Singleton
class FakeApplySwapUseCase(
  var candidatesResult: AppResult<List<SwapCandidate>> = AppResult.Ok(emptyList()),
  var applyResult: AppResult<Unit> = AppResult.Ok(Unit),
) : ApplySwapUseCase {
  @Inject
  constructor() : this(AppResult.Ok(emptyList()), AppResult.Ok(Unit))

  val recordedCandidateQueries = mutableListOf<Pair<String, SwapFilters>>()
  val recordedApplies = mutableListOf<Triple<String, String, SwapScope>>()

  override suspend fun getRankedCandidates(
    draftSetId: String,
    filters: SwapFilters,
  ): AppResult<List<SwapCandidate>> {
    recordedCandidateQueries.add(draftSetId to filters)
    return candidatesResult
  }

  override suspend fun applySwap(
    draftSetId: String,
    replacementExerciseId: String,
    scope: SwapScope,
  ): AppResult<Unit> {
    recordedApplies.add(Triple(draftSetId, replacementExerciseId, scope))
    return applyResult
  }
}
