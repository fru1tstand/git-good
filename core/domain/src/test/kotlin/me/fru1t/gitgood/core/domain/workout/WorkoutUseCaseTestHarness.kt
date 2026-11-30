package me.fru1t.gitgood.core.domain.workout

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.common.FakeTransactionRunner
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.store.FakeBodyweightStore
import me.fru1t.gitgood.core.testing.store.FakeBranchTemplateStore
import me.fru1t.gitgood.core.testing.store.FakeCalibrationStore
import me.fru1t.gitgood.core.testing.store.FakeCommitStore
import me.fru1t.gitgood.core.testing.store.FakeDerivedCacheStore
import me.fru1t.gitgood.core.testing.store.FakeDraftStore
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.store.FakeRecoveryStore
import me.fru1t.gitgood.core.testing.usecase.FakeFinalizeSegmentUseCase
import me.fru1t.gitgood.engine.capacity.CapacityEngineImpl
import me.fru1t.gitgood.engine.prediction.PredictionEngineImpl

/** Self-contained pure-JVM test harness wiring all workout UseCases against `:core:testing` fakes. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class WorkoutUseCaseTestHarness(
  testScheduler: TestCoroutineScheduler? = null,
  initialExercises: List<Pair<Exercise, ExerciseVersion>> = defaultCatalog(),
  initialFamilies: List<ExerciseFamily> = defaultFamilies(),
) {
  val clock = FakeClockProvider()
  val dispatchers = if (testScheduler != null) {
    FakeDispatcherProvider(UnconfinedTestDispatcher(testScheduler))
  } else {
    FakeDispatcherProvider()
  }
  val draftStore = FakeDraftStore()
  val commitStore = FakeCommitStore()
  val exerciseStore = FakeExerciseStore(
    initialExercises = initialExercises.map { it.first },
    initialVersions = initialExercises.map { it.second },
    initialFamilies = initialFamilies,
    clock = clock,
  )
  val branchTemplateStore = FakeBranchTemplateStore()
  val calibrationStore = FakeCalibrationStore()
  val derivedCacheStore = FakeDerivedCacheStore()
  val recoveryStore = FakeRecoveryStore()
  val bodyweightStore = FakeBodyweightStore()
  val preferencesStore = FakePreferencesStore()
  val timerController = FakeTimerServiceController()
  val finalizeSegmentUseCase = FakeFinalizeSegmentUseCase()

  val transactionRunner = FakeTransactionRunner(
    listOf(
      draftStore,
      commitStore,
      exerciseStore,
      branchTemplateStore,
      calibrationStore,
      derivedCacheStore,
      recoveryStore,
      bodyweightStore,
      preferencesStore,
    ),
  )

  val capacityEngine = CapacityEngineImpl()
  val predictionEngine = PredictionEngineImpl()
  val liveAdjustmentCache = LiveAdjustmentCache()
  val deletedSetUndoBuffer = DeletedSetUndoBuffer()

  val pendingDebriefCommitBuilder = PendingDebriefCommitBuilder(commitStore, clock)
  val commitCopyHelper = CommitCopyHelper(pendingDebriefCommitBuilder)
  val templateBuilder = StartDraftTemplateBuilder(predictionEngine)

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
    templateBuilder = templateBuilder,
    commitCopyHelper = commitCopyHelper,
    liveAdjustmentCache = liveAdjustmentCache,
    deletedSetUndoBuffer = deletedSetUndoBuffer,
    timerServiceController = timerController,
    transactionRunner = transactionRunner,
    clockProvider = clock,
    dispatcherProvider = dispatchers,
  )

  val activeDraftMapperHelper = ActiveDraftMapperHelper(capacityEngine)
  val observeActiveDraftUseCase = ObserveActiveDraftUseCaseImpl(
    draftStore = draftStore,
    exerciseStore = exerciseStore,
    commitStore = commitStore,
    calibrationStore = calibrationStore,
    derivedCacheStore = derivedCacheStore,
    recoveryStore = recoveryStore,
    bodyweightStore = bodyweightStore,
    preferencesStore = preferencesStore,
    mapperHelper = activeDraftMapperHelper,
    liveAdjustmentCache = liveAdjustmentCache,
    clockProvider = clock,
    dispatcherProvider = dispatchers,
  )

  val completeSetHelper = CompleteSetHelper(
    commitStore = commitStore,
    calibrationStore = calibrationStore,
    bodyweightStore = bodyweightStore,
    capacityEngine = capacityEngine,
  )

  val completeSetUseCase = CompleteSetUseCaseImpl(
    draftStore = draftStore,
    exerciseStore = exerciseStore,
    commitStore = commitStore,
    preferencesStore = preferencesStore,
    predictionEngine = predictionEngine,
    completeSetHelper = completeSetHelper,
    liveAdjustmentCache = liveAdjustmentCache,
    timerServiceController = timerController,
    transactionRunner = transactionRunner,
    clockProvider = clock,
    dispatcherProvider = dispatchers,
  )

  val targetHelpers = MutateDraftTargetHelpers(
    exerciseStore = exerciseStore,
    commitStore = commitStore,
    calibrationStore = calibrationStore,
    derivedCacheStore = derivedCacheStore,
    recoveryStore = recoveryStore,
    bodyweightStore = bodyweightStore,
    capacityEngine = capacityEngine,
    predictionEngine = predictionEngine,
  )

  val setActions = MutateDraftSetActions(
    draftStore = draftStore,
    exerciseStore = exerciseStore,
    calibrationStore = calibrationStore,
    preferencesStore = preferencesStore,
    predictionEngine = predictionEngine,
    liveAdjustmentCache = liveAdjustmentCache,
    deletedSetUndoBuffer = deletedSetUndoBuffer,
    timerServiceController = timerController,
    transactionRunner = transactionRunner,
    clockProvider = clock,
  )

  val structureActions = MutateDraftStructureActions(
    draftStore = draftStore,
    exerciseStore = exerciseStore,
    preferencesStore = preferencesStore,
    targetHelpers = targetHelpers,
    transactionRunner = transactionRunner,
    clockProvider = clock,
  )

  val mutateDraftUseCase = MutateDraftUseCaseImpl(
    draftStore = draftStore,
    setActions = setActions,
    structureActions = structureActions,
    targetHelpers = targetHelpers,
    liveAdjustmentCache = liveAdjustmentCache,
    deletedSetUndoBuffer = deletedSetUndoBuffer,
    timerServiceController = timerController,
    transactionRunner = transactionRunner,
    clockProvider = clock,
    dispatcherProvider = dispatchers,
  )

  val observeExerciseScrimUseCase = ObserveExerciseScrimUseCaseImpl(
    draftStore = draftStore,
    exerciseStore = exerciseStore,
    commitStore = commitStore,
    calibrationStore = calibrationStore,
    derivedCacheStore = derivedCacheStore,
    recoveryStore = recoveryStore,
    bodyweightStore = bodyweightStore,
    preferencesStore = preferencesStore,
    capacityEngine = capacityEngine,
    predictionEngine = predictionEngine,
    liveAdjustmentCache = liveAdjustmentCache,
    dispatcherProvider = dispatchers,
  )

  val applySwapUseCase = ApplySwapUseCaseImpl(
    draftStore = draftStore,
    exerciseStore = exerciseStore,
    commitStore = commitStore,
    calibrationStore = calibrationStore,
    derivedCacheStore = derivedCacheStore,
    recoveryStore = recoveryStore,
    bodyweightStore = bodyweightStore,
    preferencesStore = preferencesStore,
    capacityEngine = capacityEngine,
    predictionEngine = predictionEngine,
    liveAdjustmentCache = liveAdjustmentCache,
    transactionRunner = transactionRunner,
    clockProvider = clock,
    dispatcherProvider = dispatchers,
  )

  val resolveStaleDraftUseCase = ResolveStaleDraftUseCaseImpl(
    draftStore = draftStore,
    exerciseStore = exerciseStore,
    branchTemplateStore = branchTemplateStore,
    bodyweightStore = bodyweightStore,
    preferencesStore = preferencesStore,
    commitCopyHelper = commitCopyHelper,
    liveAdjustmentCache = liveAdjustmentCache,
    deletedSetUndoBuffer = deletedSetUndoBuffer,
    timerServiceController = timerController,
    transactionRunner = transactionRunner,
    clockProvider = clock,
    dispatcherProvider = dispatchers,
  )

  val copyCommitToDraftUseCase = CopyCommitToDraftUseCaseImpl(
    draftStore = draftStore,
    commitStore = commitStore,
    branchTemplateStore = branchTemplateStore,
    finalizeSegmentUseCase = finalizeSegmentUseCase,
    commitCopyHelper = commitCopyHelper,
    liveAdjustmentCache = liveAdjustmentCache,
    deletedSetUndoBuffer = deletedSetUndoBuffer,
    timerServiceController = timerController,
    transactionRunner = transactionRunner,
    clockProvider = clock,
    dispatcherProvider = dispatchers,
  )

  suspend fun startBlankAndAddExercises(vararg exerciseIds: String): List<String> {
    startDraftUseCase.start(LaunchSource.BlankSlate)
    val secIds = mutableListOf<String>()
    for (id in exerciseIds) {
      secIds.add(mutateDraftUseCase.addExerciseSection(id).getOrNull()!!)
    }
    return secIds
  }

  companion object {
    fun defaultFamilies(): List<ExerciseFamily> = listOf(
      SyntheticFixtures.exerciseFamily(id = "fam_press_1", name = "Synthetic Horizontal Press", reactiveDimension = ReactiveDimension.REPS),
      SyntheticFixtures.exerciseFamily(id = "fam_row_1", name = "Synthetic Row", reactiveDimension = ReactiveDimension.REPS),
    )

    fun defaultCatalog(): List<Pair<Exercise, ExerciseVersion>> = listOf(
      SyntheticFixtures.exerciseWithVersion(
        id = "ex_press_1",
        canonicalName = "Synthetic Bench Press",
        familyId = "fam_press_1",
        equipmentType = EquipmentType.BARBELL,
      ),
      SyntheticFixtures.exerciseWithVersion(
        id = "ex_press_db",
        canonicalName = "Synthetic Dumbbell Press",
        familyId = "fam_press_1",
        equipmentType = EquipmentType.DUMBBELL,
      ),
      SyntheticFixtures.exerciseWithVersion(
        id = "ex_row_1",
        canonicalName = "Synthetic Barbell Row",
        familyId = "fam_row_1",
        movementVerb = MovementVerb.ROW,
        equipmentType = EquipmentType.BARBELL,
        ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.BACK to 1.0, MajorMuscleGroup.BICEPS to 0.5)),
      ),
      SyntheticFixtures.exerciseWithVersion(
        id = "ex_pullup_bw",
        canonicalName = "Synthetic Assisted Pullup",
        familyId = "fam_row_1",
        movementVerb = MovementVerb.PULLDOWN,
        equipmentType = EquipmentType.BODYWEIGHT,
        isBodyweightRelative = true,
        ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.BACK to 1.0, MajorMuscleGroup.BICEPS to 0.5)),
      ),
    )
  }
}
