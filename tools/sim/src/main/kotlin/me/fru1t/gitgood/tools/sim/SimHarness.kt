package me.fru1t.gitgood.tools.sim

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import me.fru1t.gitgood.core.domain.analytics.RecomputeDerivedCacheUseCaseImpl
import me.fru1t.gitgood.core.domain.analytics.RunLazyCatchUpUseCaseImpl
import me.fru1t.gitgood.core.domain.finalization.FinalizeSegmentUseCaseImpl
import me.fru1t.gitgood.core.domain.finalization.FinishWorkoutUseCaseImpl
import me.fru1t.gitgood.core.domain.finalization.ObserveDebriefUseCaseImpl
import me.fru1t.gitgood.core.domain.management.LogBodyweightUseCaseImpl
import me.fru1t.gitgood.core.domain.workout.CommitCopyHelper
import me.fru1t.gitgood.core.domain.workout.CompleteSetHelper
import me.fru1t.gitgood.core.domain.workout.CompleteSetUseCaseImpl
import me.fru1t.gitgood.core.domain.workout.DeletedSetUndoBuffer
import me.fru1t.gitgood.core.domain.workout.LiveAdjustmentCache
import me.fru1t.gitgood.core.domain.workout.MutateDraftEffortPreviewHelper
import me.fru1t.gitgood.core.domain.workout.MutateDraftPlanningActions
import me.fru1t.gitgood.core.domain.workout.MutateDraftSetActions
import me.fru1t.gitgood.core.domain.workout.MutateDraftStructureActions
import me.fru1t.gitgood.core.domain.workout.MutateDraftTargetHelpers
import me.fru1t.gitgood.core.domain.workout.MutateDraftUseCaseImpl
import me.fru1t.gitgood.core.domain.workout.PendingDebriefCommitBuilder
import me.fru1t.gitgood.core.domain.workout.StartDraftTemplateBuilder
import me.fru1t.gitgood.core.domain.workout.StartDraftUseCaseImpl
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.common.FakeTransactionRunner
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.store.FakeAnalyticsChartStore
import me.fru1t.gitgood.core.testing.store.FakeBodyweightStore
import me.fru1t.gitgood.core.testing.store.FakeBranchTemplateStore
import me.fru1t.gitgood.core.testing.store.FakeCalibrationStore
import me.fru1t.gitgood.core.testing.store.FakeCommitStore
import me.fru1t.gitgood.core.testing.store.FakeDerivedCacheStore
import me.fru1t.gitgood.core.testing.store.FakeDraftStore
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakeLedgerStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.store.FakeRecoveryStore
import me.fru1t.gitgood.engine.calibration.CalibrationEngineImpl
import me.fru1t.gitgood.engine.capacity.CapacityEngineImpl
import me.fru1t.gitgood.engine.prediction.PredictionEngineImpl
import me.fru1t.gitgood.engine.xp.ledger.XpLedgerEngineImpl

/**
 * Pure-JVM simulation harness wiring the real `:core:domain` UseCases and `:engine:*`
 * implementations against `:core:testing` in-memory stores and a deterministic [FakeClockProvider].
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class SimHarness(
  val loadedSeed: LoadedSeedCatalog,
) {
  val clock = FakeClockProvider(initialZoneId = "UTC")
  val dispatchers = FakeDispatcherProvider(UnconfinedTestDispatcher())
  val timerController = FakeTimerServiceController()

  val exerciseStore = FakeExerciseStore(
    initialExercises = loadedSeed.exercises,
    initialVersions = loadedSeed.versions,
    initialFamilies = loadedSeed.families,
    initialPresets = loadedSeed.stationPresets,
    clock = clock,
  )
  val branchTemplateStore = FakeBranchTemplateStore()
  val draftStore = FakeDraftStore()
  val commitStore = FakeCommitStore()
  val ledgerStore = FakeLedgerStore()
  val bodyweightStore = FakeBodyweightStore()
  val recoveryStore = FakeRecoveryStore()
  val calibrationStore = FakeCalibrationStore()
  val derivedCacheStore = FakeDerivedCacheStore()
  val analyticsChartStore = FakeAnalyticsChartStore()
  val preferencesStore = FakePreferencesStore(
    UserPreferences(unitSystem = UnitSystem.METRIC),
  )

  val transactionRunner = FakeTransactionRunner(
    listOf(
      exerciseStore,
      branchTemplateStore,
      draftStore,
      commitStore,
      ledgerStore,
      bodyweightStore,
      recoveryStore,
      calibrationStore,
      derivedCacheStore,
      analyticsChartStore,
      preferencesStore,
    ),
  )

  val capacityEngine = CapacityEngineImpl()
  val predictionEngine = PredictionEngineImpl()
  val calibrationEngine = CalibrationEngineImpl()
  val xpLedgerEngine = XpLedgerEngineImpl()

  val liveAdjustmentCache = LiveAdjustmentCache()
  val deletedSetUndoBuffer = DeletedSetUndoBuffer()

  val recomputeDerivedCacheUseCase = RecomputeDerivedCacheUseCaseImpl(
    commitStore = commitStore,
    exerciseStore = exerciseStore,
    recoveryStore = recoveryStore,
    calibrationStore = calibrationStore,
    ledgerStore = ledgerStore,
    derivedCacheStore = derivedCacheStore,
    preferencesStore = preferencesStore,
    capacityEngine = capacityEngine,
    clockProvider = clock,
    dispatchers = dispatchers,
  )

  val finalizeSegmentUseCase = FinalizeSegmentUseCaseImpl(
    commitStore = commitStore,
    exerciseStore = exerciseStore,
    branchTemplateStore = branchTemplateStore,
    calibrationStore = calibrationStore,
    ledgerStore = ledgerStore,
    bodyweightStore = bodyweightStore,
    recoveryStore = recoveryStore,
    derivedCacheStore = derivedCacheStore,
    preferencesStore = preferencesStore,
    capacityEngine = capacityEngine,
    calibrationEngine = calibrationEngine,
    xpLedgerEngine = xpLedgerEngine,
    recomputeDerivedCacheUseCase = recomputeDerivedCacheUseCase,
    transactionRunner = transactionRunner,
    clockProvider = clock,
  )

  val runLazyCatchUpUseCase = RunLazyCatchUpUseCaseImpl(
    commitStore = commitStore,
    exerciseStore = exerciseStore,
    branchTemplateStore = branchTemplateStore,
    calibrationStore = calibrationStore,
    ledgerStore = ledgerStore,
    recoveryStore = recoveryStore,
    derivedCacheStore = derivedCacheStore,
    preferencesStore = preferencesStore,
    finalizeSegmentUseCase = finalizeSegmentUseCase,
    recomputeDerivedCacheUseCase = recomputeDerivedCacheUseCase,
    capacityEngine = capacityEngine,
    xpLedgerEngine = xpLedgerEngine,
    clockProvider = clock,
  )

  val logBodyweightUseCase = LogBodyweightUseCaseImpl(
    bodyweightStore = bodyweightStore,
    ledgerStore = ledgerStore,
    preferencesStore = preferencesStore,
    transactionRunner = transactionRunner,
    clockProvider = clock,
  )

  private val pendingDebriefCommitBuilder = PendingDebriefCommitBuilder(commitStore, clock)
  private val commitCopyHelper = CommitCopyHelper(pendingDebriefCommitBuilder)
  private val startDraftTemplateBuilder = StartDraftTemplateBuilder(predictionEngine)

  val startDraftUseCase = StartDraftUseCaseImpl(
    draftStore = draftStore,
    commitStore = commitStore,
    finalizeSegmentUseCase = finalizeSegmentUseCase,
    branchTemplateStore = branchTemplateStore,
    exerciseStore = exerciseStore,
    calibrationStore = calibrationStore,
    derivedCacheStore = derivedCacheStore,
    recoveryStore = recoveryStore,
    bodyweightStore = bodyweightStore,
    preferencesStore = preferencesStore,
    templateBuilder = startDraftTemplateBuilder,
    commitCopyHelper = commitCopyHelper,
    liveAdjustmentCache = liveAdjustmentCache,
    deletedSetUndoBuffer = deletedSetUndoBuffer,
    timerServiceController = timerController,
    transactionRunner = transactionRunner,
    clockProvider = clock,
    dispatcherProvider = dispatchers,
  )

  private val targetHelpers = MutateDraftTargetHelpers(
    exerciseStore = exerciseStore,
    commitStore = commitStore,
    calibrationStore = calibrationStore,
    derivedCacheStore = derivedCacheStore,
    recoveryStore = recoveryStore,
    bodyweightStore = bodyweightStore,
    capacityEngine = capacityEngine,
    predictionEngine = predictionEngine,
  )

  private val effortPreviewHelper = MutateDraftEffortPreviewHelper(
    targetHelpers = targetHelpers,
    predictionEngine = predictionEngine,
  )

  val mutateDraftUseCase = MutateDraftUseCaseImpl(
    draftStore = draftStore,
    preferencesStore = preferencesStore,
    setActions = MutateDraftSetActions(
      draftStore = draftStore,
      exerciseStore = exerciseStore,
      calibrationStore = calibrationStore,
      predictionEngine = predictionEngine,
      liveAdjustmentCache = liveAdjustmentCache,
      deletedSetUndoBuffer = deletedSetUndoBuffer,
      timerServiceController = timerController,
      transactionRunner = transactionRunner,
      clockProvider = clock,
    ),
    structureActions = MutateDraftStructureActions(
      draftStore = draftStore,
      exerciseStore = exerciseStore,
      preferencesStore = preferencesStore,
      targetHelpers = targetHelpers,
      transactionRunner = transactionRunner,
      clockProvider = clock,
    ),
    planningActions = MutateDraftPlanningActions(
      draftStore = draftStore,
      exerciseStore = exerciseStore,
      recoveryStore = recoveryStore,
      preferencesStore = preferencesStore,
      targetHelpers = targetHelpers,
      effortPreviewHelper = effortPreviewHelper,
      liveAdjustmentCache = liveAdjustmentCache,
      transactionRunner = transactionRunner,
      clockProvider = clock,
    ),
    targetHelpers = targetHelpers,
    liveAdjustmentCache = liveAdjustmentCache,
    deletedSetUndoBuffer = deletedSetUndoBuffer,
    timerServiceController = timerController,
    transactionRunner = transactionRunner,
    clockProvider = clock,
    dispatcherProvider = dispatchers,
  )

  private val completeSetHelper = CompleteSetHelper(
    commitStore = commitStore,
    calibrationStore = calibrationStore,
    bodyweightStore = bodyweightStore,
    capacityEngine = capacityEngine,
  )

  val completeSetUseCase = CompleteSetUseCaseImpl(
    draftStore = draftStore,
    exerciseStore = exerciseStore,
    commitStore = commitStore,
    predictionEngine = predictionEngine,
    completeSetHelper = completeSetHelper,
    liveAdjustmentCache = liveAdjustmentCache,
    timerServiceController = timerController,
    transactionRunner = transactionRunner,
    clockProvider = clock,
    dispatcherProvider = dispatchers,
  )

  val finishWorkoutUseCase = FinishWorkoutUseCaseImpl(
    draftStore = draftStore,
    commitStore = commitStore,
    exerciseStore = exerciseStore,
    bodyweightStore = bodyweightStore,
    branchTemplateStore = branchTemplateStore,
    finalizeSegmentUseCase = finalizeSegmentUseCase,
    timerServiceController = timerController,
    transactionRunner = transactionRunner,
    clockProvider = clock,
  )

  val observeDebriefUseCase = ObserveDebriefUseCaseImpl(
    commitStore = commitStore,
    branchTemplateStore = branchTemplateStore,
    ledgerStore = ledgerStore,
    xpLedgerEngine = xpLedgerEngine,
    exerciseStore = exerciseStore,
    derivedCacheStore = derivedCacheStore,
    preferencesStore = preferencesStore,
    capacityEngine = capacityEngine,
    calibrationStore = calibrationStore,
    bodyweightStore = bodyweightStore,
    dispatchers = dispatchers,
  )
}
