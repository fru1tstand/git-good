package me.fru1t.gitgood.core.testing.usecase

import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.datalab.CalibrationInspectorState
import me.fru1t.gitgood.core.contracts.datalab.CatchUpSummary
import me.fru1t.gitgood.core.contracts.datalab.ChartSeriesData
import me.fru1t.gitgood.core.contracts.datalab.DataLabOverview
import me.fru1t.gitgood.core.contracts.datalab.DecayCurveData
import me.fru1t.gitgood.core.contracts.datalab.HeroChartSeries
import me.fru1t.gitgood.core.contracts.datalab.ManageRecoveryUseCase
import me.fru1t.gitgood.core.contracts.datalab.MuscleDeepDiveState
import me.fru1t.gitgood.core.contracts.datalab.ObserveDataLabUseCase
import me.fru1t.gitgood.core.contracts.datalab.PerExerciseAnalytics
import me.fru1t.gitgood.core.contracts.datalab.RecomputeDerivedCacheUseCase
import me.fru1t.gitgood.core.contracts.datalab.RecoveryManagerState
import me.fru1t.gitgood.core.contracts.datalab.RecoveryWindowDraft
import me.fru1t.gitgood.core.contracts.datalab.RunLazyCatchUpUseCase
import me.fru1t.gitgood.core.contracts.datalab.SubRegionBalanceView
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.model.SubRegionWindow

@Singleton
class FakeRunLazyCatchUpUseCase(
  var nextResult: AppResult<CatchUpSummary> = AppResult.Ok(CatchUpSummary()),
) : RunLazyCatchUpUseCase {
  @Inject
  constructor() : this(AppResult.Ok(CatchUpSummary()))

  var callCount: Int = 0
    private set

  override suspend fun runIfNeeded(): AppResult<CatchUpSummary> {
    callCount += 1
    return nextResult
  }
}

@Singleton
class FakeRecomputeDerivedCacheUseCase : RecomputeDerivedCacheUseCase {
  @Inject
  constructor()

  val recordedDates = mutableListOf<LocalDate>()

  override suspend fun recomputeFrom(fromLocalDate: LocalDate) {
    recordedDates.add(fromLocalDate)
  }
}

@Singleton
class FakeObserveDataLabUseCase(
  initialOverview: DataLabOverview = defaultOverview(),
  initialDeepDive: MuscleDeepDiveState = defaultDeepDive(MajorMuscleGroup.CHEST),
  initialPerExercise: PerExerciseAnalytics? = null,
) : ObserveDataLabUseCase {
  @Inject
  constructor() : this(
    initialOverview = defaultOverview(),
    initialDeepDive = defaultDeepDive(MajorMuscleGroup.CHEST),
    initialPerExercise = null,
  )

  val overviewFlow = MutableStateFlow(initialOverview)
  val deepDiveFlow = MutableStateFlow(initialDeepDive)
  val perExerciseFlow = MutableStateFlow(initialPerExercise)

  var nextUnitResult: AppResult<Unit> = AppResult.Ok(Unit)
  var nextSaveChartResult: AppResult<String> = AppResult.Ok("chart_1")
  var nextPreviewChartResult: AppResult<ChartSeriesData>? = null

  val recordedActions = mutableListOf<String>()

  override fun observeOverview(): Flow<DataLabOverview> = overviewFlow.asStateFlow()

  override fun observeMuscleDeepDive(
    muscleId: MajorMuscleGroup,
    window: SubRegionWindow,
    normalized: Boolean,
    timeframe: ChartTimeframe,
  ): Flow<MuscleDeepDiveState> {
    recordedActions.add("observeMuscleDeepDive($muscleId, $window, $normalized, $timeframe)")
    return deepDiveFlow.asStateFlow()
  }

  override fun observePerExerciseDetail(
    exerciseId: String,
    pinnedTupleKey: String?,
  ): Flow<PerExerciseAnalytics?> {
    recordedActions.add("observePerExerciseDetail($exerciseId, $pinnedTupleKey)")
    return perExerciseFlow.asStateFlow()
  }

  override suspend fun updateSubRegionTargets(
    muscleId: MajorMuscleGroup,
    sharesMap: Map<MuscleSubRegion, Double>,
  ): AppResult<Unit> {
    recordedActions.add("updateSubRegionTargets($muscleId)")
    return nextUnitResult
  }

  override suspend fun setManualReferenceOverride(
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
    exerciseId: String?,
  ): AppResult<Unit> {
    recordedActions.add("setManualReferenceOverride($muscleId, $unitClass, $exerciseId)")
    return nextUnitResult
  }

  override suspend fun previewCustomChart(config: CustomChartConfig): AppResult<ChartSeriesData> {
    recordedActions.add("previewCustomChart(${config.id})")
    return nextPreviewChartResult ?: AppResult.Ok(ChartSeriesData(config = config))
  }

  override suspend fun saveCustomChart(config: CustomChartConfig): AppResult<String> {
    recordedActions.add("saveCustomChart(${config.id})")
    return nextSaveChartResult
  }

  override suspend fun deleteCustomChart(chartId: String): AppResult<Unit> {
    recordedActions.add("deleteCustomChart($chartId)")
    return nextUnitResult
  }

  override suspend fun setChartPinned(chartId: String, pinned: Boolean): AppResult<Unit> {
    recordedActions.add("setChartPinned($chartId, $pinned)")
    return nextUnitResult
  }

  override suspend fun reorderPinnedCharts(orderedChartIds: List<String>): AppResult<Unit> {
    recordedActions.add("reorderPinnedCharts($orderedChartIds)")
    return nextUnitResult
  }

  override suspend fun dismissInsight(insightId: String): AppResult<Unit> {
    recordedActions.add("dismissInsight($insightId)")
    return nextUnitResult
  }

  companion object {
    fun defaultOverview(): DataLabOverview = DataLabOverview(
      nonagonVertices = emptyList(),
      heatmapMuscles = emptyList(),
      playerVisualMode = PlayerVisualMode.MALE,
    )

    fun defaultDeepDive(muscleId: MajorMuscleGroup): MuscleDeepDiveState = MuscleDeepDiveState(
      muscleId = muscleId,
      capacity42d = 0.0,
      acute7d = 0.0,
      freshness = 1.0,
      neglectRatio = 1.0,
      neglectState = NeglectState.NONE,
      coldStartSessionsCount = 0,
      isColdStart = true,
      heroSeries = HeroChartSeries(timeframe = ChartTimeframe.DAYS_90, isNormalized = true),
      decayCurve = DecayCurveData(),
      subRegionBalance = SubRegionBalanceView(
        muscleId = muscleId,
        window = SubRegionWindow.DAYS_42,
        rows = emptyList(),
        l1Error = 0.0,
      ),
      calibrationInspector = CalibrationInspectorState(
        muscleId = muscleId,
        anchorUnitClass = AnchorUnitClass.MASS_KG,
      ),
    )
  }
}

@Singleton
class FakeManageRecoveryUseCase(
  initialState: RecoveryManagerState = RecoveryManagerState(),
) : ManageRecoveryUseCase {
  @Inject
  constructor() : this(RecoveryManagerState())

  val stateFlow = MutableStateFlow(initialState)
  var nextUnitResult: AppResult<Unit> = AppResult.Ok(Unit)
  val recordedActions = mutableListOf<String>()

  override fun observeState(): Flow<RecoveryManagerState> = stateFlow.asStateFlow()

  override suspend fun saveWindow(draft: RecoveryWindowDraft): AppResult<Unit> {
    recordedActions.add("saveWindow(${draft.type})")
    return nextUnitResult
  }

  override suspend fun endWindowNow(windowId: String): AppResult<Unit> {
    recordedActions.add("endWindowNow($windowId)")
    return nextUnitResult
  }

  override suspend fun deleteWindow(windowId: String): AppResult<Unit> {
    recordedActions.add("deleteWindow($windowId)")
    return nextUnitResult
  }

  override suspend fun acknowledgeInjuryCheckin(windowId: String): AppResult<Unit> {
    recordedActions.add("acknowledgeInjuryCheckin($windowId)")
    return nextUnitResult
  }
}
