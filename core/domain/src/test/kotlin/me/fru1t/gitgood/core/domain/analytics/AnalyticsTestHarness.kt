package me.fru1t.gitgood.core.domain.analytics

import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitExerciseAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSectionAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.domain.finalization.FinalizeSegmentUseCaseImpl
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSection
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.common.FakeTransactionRunner
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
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
import me.fru1t.gitgood.engine.xp.ledger.XpLedgerEngineImpl

@OptIn(ExperimentalCoroutinesApi::class)
internal class AnalyticsTestHarness(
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
  val analyticsChartStore = FakeAnalyticsChartStore()
  val preferencesStore = FakePreferencesStore()

  val transactionRunner = FakeTransactionRunner(
    listOf(
      draftStore, commitStore, exerciseStore, branchTemplateStore, calibrationStore,
      ledgerStore, bodyweightStore, recoveryStore, derivedCacheStore, analyticsChartStore,
      preferencesStore,
    ),
  )

  val capacityEngine = CapacityEngineImpl()
  val calibrationEngine = CalibrationEngineImpl()
  val xpLedgerEngine = XpLedgerEngineImpl()

  val recomputeUseCase = RecomputeDerivedCacheUseCaseImpl(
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
    recomputeDerivedCacheUseCase = recomputeUseCase,
    transactionRunner = transactionRunner,
    clockProvider = clock,
  )

  val catchUpUseCase = RunLazyCatchUpUseCaseImpl(
    commitStore = commitStore,
    exerciseStore = exerciseStore,
    branchTemplateStore = branchTemplateStore,
    calibrationStore = calibrationStore,
    ledgerStore = ledgerStore,
    recoveryStore = recoveryStore,
    derivedCacheStore = derivedCacheStore,
    preferencesStore = preferencesStore,
    finalizeSegmentUseCase = finalizeSegmentUseCase,
    recomputeDerivedCacheUseCase = recomputeUseCase,
    capacityEngine = capacityEngine,
    xpLedgerEngine = xpLedgerEngine,
    clockProvider = clock,
  )

  val observeTodayHubUseCase = ObserveTodayHubUseCaseImpl(
    draftStore = draftStore,
    commitStore = commitStore,
    branchTemplateStore = branchTemplateStore,
    recoveryStore = recoveryStore,
    derivedCacheStore = derivedCacheStore,
    analyticsChartStore = analyticsChartStore,
    bodyweightStore = bodyweightStore,
    ledgerStore = ledgerStore,
    calibrationStore = calibrationStore,
    exerciseStore = exerciseStore,
    preferencesStore = preferencesStore,
    capacityEngine = capacityEngine,
    xpLedgerEngine = xpLedgerEngine,
    clockProvider = clock,
    dispatchers = dispatchers,
  )

  val observeDataLabUseCase = ObserveDataLabUseCaseImpl(
    commitStore = commitStore,
    exerciseStore = exerciseStore,
    recoveryStore = recoveryStore,
    calibrationStore = calibrationStore,
    derivedCacheStore = derivedCacheStore,
    analyticsChartStore = analyticsChartStore,
    bodyweightStore = bodyweightStore,
    ledgerStore = ledgerStore,
    preferencesStore = preferencesStore,
    capacityEngine = capacityEngine,
    calibrationEngine = calibrationEngine,
    recomputeDerivedCacheUseCase = recomputeUseCase,
    clockProvider = clock,
    dispatchers = dispatchers,
  )

  val observeCharacterUseCase = ObserveCharacterUseCaseImpl(
    commitStore = commitStore,
    exerciseStore = exerciseStore,
    ledgerStore = ledgerStore,
    bodyweightStore = bodyweightStore,
    recoveryStore = recoveryStore,
    calibrationStore = calibrationStore,
    derivedCacheStore = derivedCacheStore,
    preferencesStore = preferencesStore,
    capacityEngine = capacityEngine,
    xpLedgerEngine = xpLedgerEngine,
    clockProvider = clock,
    dispatchers = dispatchers,
  )

  val manageRecoveryUseCase = ManageRecoveryUseCaseImpl(
    recoveryStore = recoveryStore,
    preferencesStore = preferencesStore,
    recomputeDerivedCacheUseCase = recomputeUseCase,
    clockProvider = clock,
  )

  suspend fun seedCatalog() {
    val chestFam = exerciseStore.createFamily("Synthetic Press", MajorMuscleGroup.CHEST, ReactiveDimension.REPS)
    val legFam = exerciseStore.createFamily("Synthetic Squat", MajorMuscleGroup.LEGS, ReactiveDimension.REPS)

    val (bench, benchVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_press_1",
      canonicalName = "Synthetic Barbell Bench",
      familyId = chestFam.id,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.TRICEPS to 0.5)),
    )
    val (incline, inclineVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_incline_1",
      canonicalName = "Synthetic Incline Press",
      familyId = chestFam.id,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.SHOULDERS to 0.5)),
    )
    val (squat, squatVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_squat_1",
      canonicalName = "Synthetic Barbell Squat",
      movementVerb = MovementVerb.COMPOUND,
      equipmentType = EquipmentType.BARBELL,
      familyId = legFam.id,
      ratios = MajorSubregionRatios(mapOf(MajorMuscleGroup.LEGS to 1.0, MajorMuscleGroup.CORE to 0.25)),
    )
    exerciseStore.upsertExerciseAndVersion(bench, benchVer)
    exerciseStore.upsertExerciseAndVersion(incline, inclineVer)
    exerciseStore.upsertExerciseAndVersion(squat, squatVer)
  }

  fun buildCommit(
    id: String,
    localDate: LocalDate,
    finalizationStatus: FinalizationStatus = FinalizationStatus.FINALIZED,
    lootboxOpened: Boolean = true,
    exerciseId: String = "ex_press_1",
    exerciseVersionId: String = "${exerciseId}_v1",
    reps: Int = 8,
    loadKg: Double = 80.0,
    effortSlider: Int = 5,
    sentiment: WorkoutSentiment? = WorkoutSentiment.GOOD,
    isSuperset: Boolean = false,
    prFlags: PrFlags = PrFlags(),
    stimulus: Double = 1.2,
    elapsedMs: Long = 1_800_000L,
  ): CommitAggregate {
    val utc = localDate.atStartOfDay().toEpochSecond(java.time.ZoneOffset.UTC) * 1000L
    val segId = "${id}_seg_0"
    val secId = "${segId}_sec_0"
    val exRowId = "${secId}_ex_0"
    val set = CommitSet(
      id = "${exRowId}_set_0",
      commitExerciseId = exRowId,
      sequenceIndex = 0,
      exerciseVersionId = exerciseVersionId,
      rawAnchor = loadKg,
      rawReactive = reps,
      stationSnapshot = SyntheticFixtures.stationSnapshot(),
      effectiveLoadSi = loadKg,
      attributes = SetAttributes(),
      completedAtUtc = utc,
      setStimulus = stimulus,
      prFlags = prFlags,
    )
    val ex2 = if (isSuperset) {
      val exRow2Id = "${secId}_ex_1"
      listOf(
        CommitExerciseAggregate(
          CommitExercise(exRow2Id, secId, "ex_squat_1", "ex_squat_1_v1", "Synthetic Barbell Squat", sortOrder = 1, restSecondsUsed = 60),
          listOf(set.copy(id = "${exRow2Id}_set_0", commitExerciseId = exRow2Id, exerciseVersionId = "ex_squat_1_v1")),
        ),
      )
    } else {
      emptyList()
    }
    return CommitAggregate(
      Commit(id, localDate, utc, utc, 0, "UTC", SeasonId.fromLocalDate(localDate)),
      listOf(
        CommitSegmentAggregate(
          CommitSegment(
            segId, id, 0, OriginType.BLANK, effortSlider = effortSlider, overallSentiment = sentiment,
            startedAtUtc = utc - elapsedMs, finishedAtUtc = utc, elapsedDurationMs = elapsedMs,
            templateCompletionStatus = TemplateCompletionStatus.NOT_APPLICABLE,
            finalizationStatus = finalizationStatus, lootboxOpened = lootboxOpened,
          ),
          listOf(
            CommitSectionAggregate(
              CommitSection(secId, segId, sortOrder = 0, isSupersetGroup = isSuperset),
              listOf(
                CommitExerciseAggregate(
                  CommitExercise(exRowId, secId, exerciseId, exerciseVersionId, "Synthetic Exercise", sortOrder = 0, restSecondsUsed = 90),
                  listOf(set),
                ),
              ) + ex2,
            ),
          ),
        ),
      ),
    )
  }
}
