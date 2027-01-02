package me.fru1t.gitgood.core.domain.finalization

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.datalab.RecomputeDerivedCacheUseCase
import me.fru1t.gitgood.core.model.Draft
import me.fru1t.gitgood.core.model.DraftExercise
import me.fru1t.gitgood.core.model.DraftSection
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.common.FakeTransactionRunner
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.gateway.FakeGeminiGateway
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.store.FakeBodyweightStore
import me.fru1t.gitgood.core.testing.store.FakeBranchTemplateStore
import me.fru1t.gitgood.core.testing.store.FakeCalibrationStore
import me.fru1t.gitgood.core.testing.store.FakeCommitStore
import me.fru1t.gitgood.core.testing.store.FakeDerivedCacheStore
import me.fru1t.gitgood.core.testing.store.FakeDraftStore
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakeLedgerStore
import me.fru1t.gitgood.core.testing.store.FakeRecoveryStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftSectionAggregate
import me.fru1t.gitgood.engine.calibration.CalibrationEngineImpl
import me.fru1t.gitgood.engine.capacity.CapacityEngineImpl
import me.fru1t.gitgood.engine.prediction.PredictionEngineImpl
import me.fru1t.gitgood.engine.xp.ledger.XpLedgerEngineImpl

internal class RecordingRecomputeDerivedCacheUseCase : RecomputeDerivedCacheUseCase {
  val recordedFromDates = mutableListOf<LocalDate>()
  override suspend fun recomputeFrom(fromLocalDate: LocalDate) {
    recordedFromDates += fromLocalDate
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class FinalizationTestHarness(
  testScheduler: TestCoroutineScheduler? = null,
) {
  val clock = FakeClockProvider()
  val dispatchers = if (testScheduler != null) {
    FakeDispatcherProvider(UnconfinedTestDispatcher(testScheduler))
  } else {
    FakeDispatcherProvider()
  }
  val draftStore = FakeDraftStore()
  val commitStore = FakeCommitStore()
  val exerciseStore = FakeExerciseStore()
  val branchTemplateStore = FakeBranchTemplateStore()
  val calibrationStore = FakeCalibrationStore()
  val ledgerStore = FakeLedgerStore()
  val bodyweightStore = FakeBodyweightStore(ledgerStore = ledgerStore)
  val recoveryStore = FakeRecoveryStore()
  val derivedCacheStore = FakeDerivedCacheStore()
  val preferencesStore = FakePreferencesStore()
  val timerController = FakeTimerServiceController()
  val geminiGateway = FakeGeminiGateway()
  val recomputeUseCase = RecordingRecomputeDerivedCacheUseCase()

  val transactionRunner = FakeTransactionRunner(
    listOf(
      draftStore,
      commitStore,
      exerciseStore,
      branchTemplateStore,
      calibrationStore,
      ledgerStore,
      bodyweightStore,
      recoveryStore,
      derivedCacheStore,
      preferencesStore,
    ),
  )

  val capacityEngine = CapacityEngineImpl()
  val calibrationEngine = CalibrationEngineImpl()
  val predictionEngine = PredictionEngineImpl()
  val xpLedgerEngine = XpLedgerEngineImpl()

  val finalizeUseCase = FinalizeSegmentUseCaseImpl(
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
    recomputeDerivedCacheUseCase = recomputeUseCase,
    transactionRunner = transactionRunner,
    clockProvider = clock,
  )

  val finishUseCase = FinishWorkoutUseCaseImpl(
    draftStore = draftStore,
    commitStore = commitStore,
    exerciseStore = exerciseStore,
    bodyweightStore = bodyweightStore,
    branchTemplateStore = branchTemplateStore,
    finalizeSegmentUseCase = finalizeUseCase,
    timerServiceController = timerController,
    transactionRunner = transactionRunner,
    clockProvider = clock,
  )

  val saveDebriefUseCase = SaveDebriefInputUseCaseImpl(commitStore)
  val markLootboxOpenedUseCase = MarkLootboxOpenedUseCaseImpl(commitStore)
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

  val manageBranchUseCase = ManageBranchCycleUseCaseImpl(
    branchTemplateStore = branchTemplateStore,
    exerciseStore = exerciseStore,
    preferencesStore = preferencesStore,
    transactionRunner = transactionRunner,
    clockProvider = clock,
  )

  val observeBranchesHubUseCase = ObserveBranchesHubUseCaseImpl(
    branchTemplateStore = branchTemplateStore,
    exerciseStore = exerciseStore,
    preferencesStore = preferencesStore,
    draftStore = draftStore,
    dispatchers = dispatchers,
  )

  val observeTemplatePickerUseCase = ObserveTemplatePickerUseCaseImpl(
    branchTemplateStore = branchTemplateStore,
    exerciseStore = exerciseStore,
    recoveryStore = recoveryStore,
    derivedCacheStore = derivedCacheStore,
    commitStore = commitStore,
    preferencesStore = preferencesStore,
    clockProvider = clock,
    dispatchers = dispatchers,
    ledgerStore = ledgerStore,
    xpLedgerEngine = xpLedgerEngine,
  )

  val planWorkoutUseCase = PlanWorkoutUseCaseImpl(
    predictionEngine = predictionEngine,
    geminiGateway = geminiGateway,
    exerciseStore = exerciseStore,
    derivedCacheStore = derivedCacheStore,
    recoveryStore = recoveryStore,
    calibrationStore = calibrationStore,
    commitStore = commitStore,
    preferencesStore = preferencesStore,
    clockProvider = clock,
  )

  suspend fun seedDefaultCatalog() {
    val chestFam = exerciseStore.createFamily(
      "Synthetic Press",
      MajorMuscleGroup.CHEST,
      me.fru1t.gitgood.core.model.ReactiveDimension.REPS,
    )
    val legFam = exerciseStore.createFamily(
      "Synthetic Squat",
      MajorMuscleGroup.LEGS,
      me.fru1t.gitgood.core.model.ReactiveDimension.REPS,
    )
    val backFam = exerciseStore.createFamily(
      "Synthetic Row",
      MajorMuscleGroup.BACK,
      me.fru1t.gitgood.core.model.ReactiveDimension.REPS,
    )

    val (bench, benchVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_press_1",
      canonicalName = "Synthetic Barbell Bench",
      familyId = chestFam.id,
      ratios = MajorSubregionRatios(
        majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.TRICEPS to 0.5),
      ),
    )
    val (squat, squatVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_squat_1",
      canonicalName = "Synthetic Barbell Squat",
      movementVerb = MovementVerb.COMPOUND,
      equipmentType = EquipmentType.BARBELL,
      familyId = legFam.id,
      ratios = MajorSubregionRatios(
        majorWeights = mapOf(MajorMuscleGroup.LEGS to 1.0, MajorMuscleGroup.CORE to 0.25),
      ),
    )
    val (row, rowVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_row_1",
      canonicalName = "Synthetic Cable Row",
      movementVerb = MovementVerb.ROW,
      equipmentType = EquipmentType.CABLE,
      familyId = backFam.id,
      ratios = MajorSubregionRatios(
        majorWeights = mapOf(MajorMuscleGroup.BACK to 1.0, MajorMuscleGroup.BICEPS to 0.5),
      ),
    )
    exerciseStore.upsertExerciseAndVersion(bench, benchVer)
    exerciseStore.upsertExerciseAndVersion(squat, squatVer)
    exerciseStore.upsertExerciseAndVersion(row, rowVer)
  }

  fun customDraft(
    draftId: String = "draft_custom",
    originType: OriginType = OriginType.TEMPLATE,
    originLocalDate: LocalDate = clock.currentLocalDate(),
    workoutTemplateId: String? = "tpl_upper_1",
    branchId: String? = "branch_1",
    exerciseId: String = "ex_press_1",
    exerciseVersionId: String = "ex_press_1_v1",
    repsList: List<Int> = listOf(8, 8),
    anchorKgOrLb: Double = 135.0,
    failureFlags: List<Boolean> = List(repsList.size) { false },
    warmupFlags: List<Boolean> = List(repsList.size) { false },
    completedFlags: List<Boolean> = List(repsList.size) { true },
  ): DraftAggregate {
    val now = clock.nowUtcMillis()
    val sets = repsList.mapIndexed { idx, reps ->
      DraftSet(
        id = "${draftId}_set_$idx",
        draftExerciseId = "${draftId}_ex_0",
        sequenceIndex = idx,
        exerciseVersionId = exerciseVersionId,
        plannedAnchor = anchorKgOrLb,
        plannedReactive = reps,
        actualAnchor = if (completedFlags[idx]) anchorKgOrLb else null,
        actualReactive = if (completedFlags[idx]) reps else null,
        isCompleted = completedFlags[idx],
        completedAtUtc = if (completedFlags[idx]) now else null,
        stationSnapshot = SyntheticFixtures.stationSnapshot(),
        attributes = SetAttributes(
          warmup = warmupFlags[idx],
          failure = failureFlags[idx],
        ),
      )
    }
    return DraftAggregate(
      draft = Draft(
        id = draftId,
        state = DraftState.ACTIVE,
        originType = originType,
        originLocalDate = originLocalDate,
        workoutTemplateId = workoutTemplateId,
        branchId = branchId,
        effortSlider = 5,
        startedAtUtc = now - 600_000L,
        lastActivityAtUtc = now,
        firstSetTimestampUtc = now - 300_000L,
        elapsedMs = 600_000L,
      ),
      sections = listOf(
        DraftSectionAggregate(
          section = DraftSection(id = "${draftId}_sec_0", draftId = draftId, sortOrder = 0),
          exercises = listOf(
            DraftExerciseAggregate(
              exercise = DraftExercise(
                id = "${draftId}_ex_0",
                sectionId = "${draftId}_sec_0",
                exerciseId = exerciseId,
                exerciseVersionId = exerciseVersionId,
                sortOrder = 0,
                stationSnapshot = SyntheticFixtures.stationSnapshot(),
              ),
              sets = sets,
            ),
          ),
        ),
      ),
    )
  }
}
