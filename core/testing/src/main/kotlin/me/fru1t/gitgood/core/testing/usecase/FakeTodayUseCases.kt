package me.fru1t.gitgood.core.testing.usecase

import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.BodyweightSummary
import me.fru1t.gitgood.core.contracts.workout.BodyweightWriteReceipt
import me.fru1t.gitgood.core.contracts.workout.CharacterHubSummary
import me.fru1t.gitgood.core.contracts.workout.LogBodyweightUseCase
import me.fru1t.gitgood.core.contracts.workout.MuscleHubSummary
import me.fru1t.gitgood.core.contracts.workout.ObserveTemplatePickerUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveTodayHubUseCase
import me.fru1t.gitgood.core.contracts.workout.PendingDebriefRef
import me.fru1t.gitgood.core.contracts.workout.ResolveStaleDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.StaleAction
import me.fru1t.gitgood.core.contracts.workout.StaleResolution
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerState
import me.fru1t.gitgood.core.contracts.workout.TodayHubSnapshot
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures

@Singleton
class FakeObserveTodayHubUseCase(
  initialSnapshot: TodayHubSnapshot = defaultSnapshot(),
) : ObserveTodayHubUseCase {
  @Inject
  constructor() : this(defaultSnapshot())

  val snapshotFlow = MutableStateFlow(initialSnapshot)

  override fun observe(): Flow<TodayHubSnapshot> = snapshotFlow.asStateFlow()

  companion object {
    fun defaultSnapshot(): TodayHubSnapshot = TodayHubSnapshot(
      characterSummary = CharacterHubSummary(
        seasonalLevel = 1,
        seasonalXp = 0,
        seasonalXpToNext = 900,
        lifetimeLevel = 1,
        effectiveStreakDisplay = 0.0,
        freeRestAllowed = 1,
        freeRestRemaining = 1,
        muscleSummaries = MajorMuscleGroup.entries.map { muscle ->
          MuscleHubSummary(
            muscleId = muscle,
            capacity42d = 0.0,
            nonagonNormalizedScore = 0.0,
            acute7d = 0.0,
            freshness = 1.0,
            neglectState = NeglectState.NONE,
            isColdStart = true,
          )
        },
        cardioStaminaRatio = 0.0,
        playerVisualMode = PlayerVisualMode.MALE,
      ),
      bodyweightSummary = BodyweightSummary(),
    )
  }
}

@Singleton
class FakeResolveStaleDraftUseCase(
  var nextResult: AppResult<StaleResolution> = AppResult.Ok(
    StaleResolution.CommittedWithDebrief(
      pendingDebrief = PendingDebriefRef(
        commitId = "commit_stale_1",
        segmentId = "commit_stale_1_seg_0",
        localDate = SyntheticFixtures.DEFAULT_DATE,
        originType = OriginType.TEMPLATE,
      ),
    ),
  ),
) : ResolveStaleDraftUseCase {
  @Inject
  constructor() : this(
    nextResult = AppResult.Ok(StaleResolution.Discarded),
  )

  val recordedCalls = mutableListOf<Pair<String, StaleAction>>()

  override suspend fun resolve(draftId: String, action: StaleAction): AppResult<StaleResolution> {
    recordedCalls.add(draftId to action)
    return nextResult
  }
}

@Singleton
class FakeObserveTemplatePickerUseCase(
  initialState: TemplatePickerState = TemplatePickerState(),
) : ObserveTemplatePickerUseCase {
  @Inject
  constructor() : this(TemplatePickerState())

  val stateFlow = MutableStateFlow(initialState)

  override fun observe(): Flow<TemplatePickerState> = stateFlow.asStateFlow()
}

@Singleton
class FakeLogBodyweightUseCase(
  initialSummary: BodyweightSummary = BodyweightSummary(),
) : LogBodyweightUseCase {
  @Inject
  constructor() : this(BodyweightSummary())

  val summaryFlow = MutableStateFlow(initialSummary)
  var nextSaveResult: AppResult<BodyweightWriteReceipt>? = null
  var nextDeleteResult: AppResult<Unit> = AppResult.Ok(Unit)

  val recordedSaves = mutableListOf<BodyweightSaveCall>()
  val recordedDeletes = mutableListOf<String>()

  data class BodyweightSaveCall(
    val recordId: String?,
    val rawValue: Double,
    val unit: WeightUnit,
    val localDate: LocalDate,
  )

  override suspend fun save(
    recordId: String?,
    rawValue: Double,
    unit: WeightUnit,
    localDate: LocalDate,
  ): AppResult<BodyweightWriteReceipt> {
    recordedSaves.add(BodyweightSaveCall(recordId, rawValue, unit, localDate))
    nextSaveResult?.let { return it }
    val record = SyntheticFixtures.bodyweightRecord(
      id = recordId ?: "bw_${recordedSaves.size}",
      localDate = localDate,
      rawValue = rawValue,
      unit = unit,
    )
    val kg = SiConversions.weightToKg(rawValue, unit)
    summaryFlow.value = summaryFlow.value.copy(
      bwEffKg = kg,
      latest = record,
      todayCheckinLogged = true,
    )
    return AppResult.Ok(
      BodyweightWriteReceipt(
        record = record,
        awardedCheckinXp = 20,
        updatedBwEffKg = kg,
      ),
    )
  }

  override suspend fun delete(recordId: String): AppResult<Unit> {
    recordedDeletes.add(recordId)
    return nextDeleteResult
  }

  override fun observeSummary(): Flow<BodyweightSummary> = summaryFlow.asStateFlow()
}
