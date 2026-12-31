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
    draftStore, commitStore, finalizeSegmentUseCase, branchTemplateStore, exerciseStore,
    calibrationStore, derivedCacheStore, recoveryStore, bodyweightStore, preferencesStore,
    templateBuilder, commitCopyHelper, liveAdjustmentCache, deletedSetUndoBuffer,
    timerController, transactionRunner, clock, dispatchers,
  )

  val activeDraftMapperHelper = ActiveDraftMapperHelper(capacityEngine)
  val observeActiveDraftUseCase = ObserveActiveDraftUseCaseImpl(
    draftStore, exerciseStore, commitStore, calibrationStore, derivedCacheStore,
    recoveryStore, bodyweightStore, preferencesStore, activeDraftMapperHelper,
    liveAdjustmentCache, clock, dispatchers,
  )

  val completeSetHelper = CompleteSetHelper(
    commitStore, calibrationStore, bodyweightStore, capacityEngine,
  )

  val completeSetUseCase = CompleteSetUseCaseImpl(
    draftStore, exerciseStore, commitStore, preferencesStore, predictionEngine,
    completeSetHelper, liveAdjustmentCache, timerController, transactionRunner, clock, dispatchers,
  )

  val targetHelpers = MutateDraftTargetHelpers(
    exerciseStore, commitStore, calibrationStore, derivedCacheStore, recoveryStore,
    bodyweightStore, capacityEngine, predictionEngine,
  )

  val setActions = MutateDraftSetActions(
    draftStore, exerciseStore, calibrationStore, preferencesStore, predictionEngine,
    liveAdjustmentCache, deletedSetUndoBuffer, timerController, transactionRunner, clock,
  )

  val structureActions = MutateDraftStructureActions(
    draftStore, exerciseStore, preferencesStore, targetHelpers, transactionRunner, clock,
  )

  val effortPreviewHelper = MutateDraftEffortPreviewHelper(targetHelpers, predictionEngine)

  val planningActions = MutateDraftPlanningActions(
    draftStore, exerciseStore, recoveryStore, preferencesStore, targetHelpers,
    effortPreviewHelper, liveAdjustmentCache, transactionRunner, clock,
  )

  val mutateDraftUseCase = MutateDraftUseCaseImpl(
    draftStore, preferencesStore, setActions, structureActions, planningActions,
    targetHelpers, liveAdjustmentCache, deletedSetUndoBuffer, timerController,
    transactionRunner, clock, dispatchers,
  )

  val observeExerciseScrimUseCase = ObserveExerciseScrimUseCaseImpl(
    draftStore, exerciseStore, commitStore, calibrationStore, derivedCacheStore,
    recoveryStore, bodyweightStore, preferencesStore, capacityEngine, predictionEngine,
    liveAdjustmentCache, dispatchers,
  )

  val applySwapUseCase = ApplySwapUseCaseImpl(
    draftStore, exerciseStore, commitStore, calibrationStore, derivedCacheStore,
    recoveryStore, bodyweightStore, preferencesStore, capacityEngine, predictionEngine,
    liveAdjustmentCache, transactionRunner, clock, dispatchers,
  )

  val resolveStaleDraftUseCase = ResolveStaleDraftUseCaseImpl(
    draftStore, exerciseStore, branchTemplateStore, bodyweightStore, preferencesStore,
    commitCopyHelper, liveAdjustmentCache, deletedSetUndoBuffer, timerController,
    transactionRunner, clock, dispatchers,
  )

  val copyCommitToDraftUseCase = CopyCommitToDraftUseCaseImpl(
    draftStore, commitStore, branchTemplateStore, finalizeSegmentUseCase, commitCopyHelper,
    liveAdjustmentCache, deletedSetUndoBuffer, timerController, transactionRunner,
    clock, dispatchers,
  )

  suspend fun startBlankAndAddExercises(
    vararg exerciseIds: String,
    clearSeededSets: Boolean = true,
  ): List<String> {
    startDraftUseCase.start(LaunchSource.BlankSlate)
    val secIds = mutableListOf<String>()
    for (id in exerciseIds) {
      secIds.add(mutateDraftUseCase.addExerciseSection(id).getOrNull()!!)
    }
    if (clearSeededSets) {
      draftStore.getActiveDraft()?.let { current ->
        draftStore.upsertDraft(
          current.copy(
            sections = current.sections.map { sec ->
              sec.copy(exercises = sec.exercises.map { it.copy(sets = emptyList()) })
            },
          ),
        )
      }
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
        bodyweightFraction = 1.0,
        ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.BACK to 1.0, MajorMuscleGroup.BICEPS to 0.5)),
      ),
    )
  }
}
