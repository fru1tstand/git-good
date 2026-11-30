package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import java.time.ZoneOffset
import me.fru1t.gitgood.core.domain.analytics.RecomputeDerivedCacheUseCaseImpl
import me.fru1t.gitgood.core.domain.finalization.FinalizeSegmentUseCaseImpl
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.common.FakeTransactionRunner
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.gateway.FakeDataFilePortabilityGateway
import me.fru1t.gitgood.core.testing.gateway.FakeFitNotesSourceReader
import me.fru1t.gitgood.core.testing.gateway.FakeGeminiGateway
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
import me.fru1t.gitgood.core.testing.store.FakeCredentialStore
import me.fru1t.gitgood.engine.calibration.CalibrationEngineImpl
import me.fru1t.gitgood.engine.capacity.CapacityEngineImpl
import me.fru1t.gitgood.engine.xp.ledger.XpLedgerEngineImpl

internal class ManagementTestHarness(
  initialDate: LocalDate = LocalDate.of(2026, 2, 10),
) {
  val clock = FakeClockProvider(
    initialUtcMillis = initialDate.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
    initialZoneId = "UTC",
  )
  val dispatchers = FakeDispatcherProvider()

  val draftStore = FakeDraftStore()
  val commitStore = FakeCommitStore()
  val exerciseStore = FakeExerciseStore(clock = clock)
  val branchTemplateStore = FakeBranchTemplateStore()
  val calibrationStore = FakeCalibrationStore()
  val ledgerStore = FakeLedgerStore()
  val bodyweightStore = FakeBodyweightStore(ledgerStore = ledgerStore)
  val recoveryStore = FakeRecoveryStore()
  val derivedCacheStore = FakeDerivedCacheStore()
  val analyticsChartStore = FakeAnalyticsChartStore()
  val preferencesStore = FakePreferencesStore()
  val credentialStore = FakeCredentialStore(initialApiKey = "secret-test-key-never-export")

  val timerController = FakeTimerServiceController()
  val geminiGateway = FakeGeminiGateway()
  val fitNotesReader = FakeFitNotesSourceReader()
  val portabilityGateway = FakeDataFilePortabilityGateway(clock = clock)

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
      analyticsChartStore,
      preferencesStore,
    ),
  )

  val capacityEngine = CapacityEngineImpl()
  val calibrationEngine = CalibrationEngineImpl()
  val xpLedgerEngine = XpLedgerEngineImpl()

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

  val amendCommitUseCase = AmendCommitUseCaseImpl(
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

  val deleteCommitUseCase = DeleteCommitUseCaseImpl(
    commitStore = commitStore,
    exerciseStore = exerciseStore,
    branchTemplateStore = branchTemplateStore,
    calibrationStore = calibrationStore,
    ledgerStore = ledgerStore,
    recoveryStore = recoveryStore,
    derivedCacheStore = derivedCacheStore,
    preferencesStore = preferencesStore,
    calibrationEngine = calibrationEngine,
    xpLedgerEngine = xpLedgerEngine,
    recomputeDerivedCacheUseCase = recomputeDerivedCacheUseCase,
    transactionRunner = transactionRunner,
    clockProvider = clock,
  )

  val logRetroWorkoutUseCase = LogRetroWorkoutUseCaseImpl(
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

  val logBodyweightUseCase = LogBodyweightUseCaseImpl(
    bodyweightStore = bodyweightStore,
    ledgerStore = ledgerStore,
    preferencesStore = preferencesStore,
    transactionRunner = transactionRunner,
    clockProvider = clock,
  )

  val manageExerciseUseCase = ManageExerciseUseCaseImpl(
    exerciseStore = exerciseStore,
    commitStore = commitStore,
    draftStore = draftStore,
    branchTemplateStore = branchTemplateStore,
    calibrationStore = calibrationStore,
    geminiGateway = geminiGateway,
    recomputeDerivedCacheUseCase = recomputeDerivedCacheUseCase,
    transactionRunner = transactionRunner,
    clockProvider = clock,
  )

  val importFitNotesUseCase = ImportFitNotesUseCaseImpl(
    fitNotesSourceReader = fitNotesReader,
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

  val exportDataFileUseCase = ExportDataFileUseCaseImpl(
    dataFilePortabilityGateway = portabilityGateway,
    exerciseStore = exerciseStore,
    branchTemplateStore = branchTemplateStore,
    draftStore = draftStore,
    commitStore = commitStore,
    ledgerStore = ledgerStore,
    bodyweightStore = bodyweightStore,
    recoveryStore = recoveryStore,
    calibrationStore = calibrationStore,
    derivedCacheStore = derivedCacheStore,
    analyticsChartStore = analyticsChartStore,
    preferencesStore = preferencesStore,
    clockProvider = clock,
  )

  val importDataFileUseCase = ImportDataFileUseCaseImpl(
    dataFilePortabilityGateway = portabilityGateway,
    exerciseStore = exerciseStore,
    branchTemplateStore = branchTemplateStore,
    draftStore = draftStore,
    commitStore = commitStore,
    ledgerStore = ledgerStore,
    bodyweightStore = bodyweightStore,
    recoveryStore = recoveryStore,
    calibrationStore = calibrationStore,
    derivedCacheStore = derivedCacheStore,
    analyticsChartStore = analyticsChartStore,
    preferencesStore = preferencesStore,
    timerServiceController = timerController,
    recomputeDerivedCacheUseCase = recomputeDerivedCacheUseCase,
    transactionRunner = transactionRunner,
    clockProvider = clock,
  )

  suspend fun seedDefaultCatalog() {
    val famPress = exerciseStore.createFamily("Synthetic Press Family", ReactiveDimension.REPS)
    val famSquat = exerciseStore.createFamily("Synthetic Squat Family", ReactiveDimension.REPS)
    val famHold = exerciseStore.createFamily("Synthetic Plank Family", ReactiveDimension.DURATION)

    val (bench, benchV1) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_press_1",
      canonicalName = "Synthetic Barbell Bench Press",
      synonyms = listOf("Bench Press", "Flat Barbell Press"),
      familyId = famPress.id,
      movementVerb = MovementVerb.PRESS,
      equipmentType = EquipmentType.BARBELL,
    )
    val (squat, squatV1) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_squat_1",
      canonicalName = "Synthetic Barbell Squat",
      synonyms = listOf("Back Squat"),
      familyId = famSquat.id,
      movementVerb = MovementVerb.COMPOUND,
      equipmentType = EquipmentType.BARBELL,
      ratios = MajorSubregionRatios(majorWeights = mapOf(MajorMuscleGroup.LEGS to 1.0)),
    )
    val (plank, plankV1) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_plank_1",
      canonicalName = "Synthetic Forearm Plank",
      familyId = famHold.id,
      movementVerb = MovementVerb.CONDITIONING,
      equipmentType = EquipmentType.BODYWEIGHT,
      ratios = MajorSubregionRatios(majorWeights = mapOf(MajorMuscleGroup.CORE to 1.0)),
      profile = MeasurementProfile(
        anchorDimension = AnchorDimension.DURATION,
        anchorUnitClass = AnchorUnitClass.DURATION_S,
        reactiveDimension = ReactiveDimension.DURATION,
      ),
    )
    exerciseStore.upsertExerciseAndVersion(bench, benchV1)
    exerciseStore.upsertExerciseAndVersion(squat, squatV1)
    exerciseStore.upsertExerciseAndVersion(plank, plankV1)
  }
}
