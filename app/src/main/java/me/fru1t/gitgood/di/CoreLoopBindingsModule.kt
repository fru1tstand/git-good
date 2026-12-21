package me.fru1t.gitgood.di

import android.os.SystemClock
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.branches.ObserveBranchesHubUseCase
import me.fru1t.gitgood.core.contracts.branches.PlanWorkoutUseCase
import me.fru1t.gitgood.core.contracts.character.ObserveCharacterUseCase
import me.fru1t.gitgood.core.contracts.character.XpLedgerEngine
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.CalibrationEngine
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.ManageRecoveryUseCase
import me.fru1t.gitgood.core.contracts.datalab.ObserveDataLabUseCase
import me.fru1t.gitgood.core.contracts.datalab.RecomputeDerivedCacheUseCase
import me.fru1t.gitgood.core.contracts.datalab.RunLazyCatchUpUseCase
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.debrief.MarkLootboxOpenedUseCase
import me.fru1t.gitgood.core.contracts.debrief.ObserveDebriefUseCase
import me.fru1t.gitgood.core.contracts.debrief.SaveDebriefInputUseCase
import me.fru1t.gitgood.core.contracts.history.CopyCommitToDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.ApplySwapUseCase
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.FinishWorkoutUseCase
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveActiveDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveExerciseScrimUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveTemplatePickerUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveTodayHubUseCase
import me.fru1t.gitgood.core.contracts.workout.PredictionEngine
import me.fru1t.gitgood.core.contracts.workout.ResolveStaleDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.StartDraftUseCase
import me.fru1t.gitgood.debug.PlatformClockOverride
import me.fru1t.gitgood.core.domain.analytics.ManageRecoveryUseCaseImpl
import me.fru1t.gitgood.core.domain.analytics.ObserveCharacterUseCaseImpl
import me.fru1t.gitgood.core.domain.analytics.ObserveDataLabUseCaseImpl
import me.fru1t.gitgood.core.domain.analytics.ObserveTodayHubUseCaseImpl
import me.fru1t.gitgood.core.domain.analytics.RecomputeDerivedCacheUseCaseImpl
import me.fru1t.gitgood.core.domain.analytics.RunLazyCatchUpUseCaseImpl
import me.fru1t.gitgood.core.domain.finalization.FinalizeSegmentUseCaseImpl
import me.fru1t.gitgood.core.domain.finalization.FinishWorkoutUseCaseImpl
import me.fru1t.gitgood.core.domain.finalization.ManageBranchCycleUseCaseImpl
import me.fru1t.gitgood.core.domain.finalization.MarkLootboxOpenedUseCaseImpl
import me.fru1t.gitgood.core.domain.finalization.ObserveBranchesHubUseCaseImpl
import me.fru1t.gitgood.core.domain.finalization.ObserveDebriefUseCaseImpl
import me.fru1t.gitgood.core.domain.finalization.ObserveTemplatePickerUseCaseImpl
import me.fru1t.gitgood.core.domain.finalization.PlanWorkoutUseCaseImpl
import me.fru1t.gitgood.core.domain.finalization.SaveDebriefInputUseCaseImpl
import me.fru1t.gitgood.core.domain.workout.ApplySwapUseCaseImpl
import me.fru1t.gitgood.core.domain.workout.CompleteSetUseCaseImpl
import me.fru1t.gitgood.core.domain.workout.CopyCommitToDraftUseCaseImpl
import me.fru1t.gitgood.core.domain.workout.MutateDraftUseCaseImpl
import me.fru1t.gitgood.core.domain.workout.ObserveActiveDraftUseCaseImpl
import me.fru1t.gitgood.core.domain.workout.ObserveExerciseScrimUseCaseImpl
import me.fru1t.gitgood.core.domain.workout.ResolveStaleDraftUseCaseImpl
import me.fru1t.gitgood.core.domain.workout.StartDraftUseCaseImpl
import me.fru1t.gitgood.engine.calibration.CalibrationEngineImpl
import me.fru1t.gitgood.engine.capacity.CapacityEngineImpl
import me.fru1t.gitgood.engine.prediction.PredictionEngineImpl
import me.fru1t.gitgood.engine.xp.ledger.XpLedgerEngineImpl

/**
 * Production Hilt bindings for the Core Loop (`P3-M1`): Today Hub, Active Workout, Debrief,
 * Branches/Planners, Data Lab/Character analytics, and all 4 pure math engines (`:engine:*`).
 *
 * (Room Stores, Preferences/Tink Stores, and `TimerServiceController` are bound by
 * `DatabaseModule`, `PrefsModule`, and `TimerModule` respectively.)
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class CoreLoopBindingsModule {

  // Pure Math Engines (:engine:*)
  @Binds @Singleton abstract fun bindCapacityEngine(impl: CapacityEngineImpl): CapacityEngine
  @Binds @Singleton abstract fun bindCalibrationEngine(impl: CalibrationEngineImpl): CalibrationEngine
  @Binds @Singleton abstract fun bindPredictionEngine(impl: PredictionEngineImpl): PredictionEngine
  @Binds @Singleton abstract fun bindXpLedgerEngine(impl: XpLedgerEngineImpl): XpLedgerEngine

  // Active Workout Domain UseCases (P2-T1a)
  @Binds abstract fun bindStartDraft(impl: StartDraftUseCaseImpl): StartDraftUseCase
  @Binds abstract fun bindObserveActiveDraft(impl: ObserveActiveDraftUseCaseImpl): ObserveActiveDraftUseCase
  @Binds abstract fun bindCompleteSet(impl: CompleteSetUseCaseImpl): CompleteSetUseCase
  @Binds abstract fun bindMutateDraft(impl: MutateDraftUseCaseImpl): MutateDraftUseCase
  @Binds abstract fun bindObserveExerciseScrim(impl: ObserveExerciseScrimUseCaseImpl): ObserveExerciseScrimUseCase
  @Binds abstract fun bindApplySwap(impl: ApplySwapUseCaseImpl): ApplySwapUseCase
  @Binds abstract fun bindResolveStaleDraft(impl: ResolveStaleDraftUseCaseImpl): ResolveStaleDraftUseCase
  @Binds abstract fun bindCopyCommitToDraft(impl: CopyCommitToDraftUseCaseImpl): CopyCommitToDraftUseCase

  // Finalization, Debrief & Cycle Domain UseCases (P2-T1b)
  @Binds abstract fun bindFinishWorkout(impl: FinishWorkoutUseCaseImpl): FinishWorkoutUseCase
  @Binds abstract fun bindObserveDebrief(impl: ObserveDebriefUseCaseImpl): ObserveDebriefUseCase
  @Binds abstract fun bindSaveDebriefInput(impl: SaveDebriefInputUseCaseImpl): SaveDebriefInputUseCase
  @Binds abstract fun bindMarkLootboxOpened(impl: MarkLootboxOpenedUseCaseImpl): MarkLootboxOpenedUseCase
  @Binds abstract fun bindFinalizeSegment(impl: FinalizeSegmentUseCaseImpl): FinalizeSegmentUseCase
  @Binds abstract fun bindManageBranchCycle(impl: ManageBranchCycleUseCaseImpl): ManageBranchCycleUseCase
  @Binds abstract fun bindObserveBranchesHub(impl: ObserveBranchesHubUseCaseImpl): ObserveBranchesHubUseCase
  @Binds abstract fun bindObserveTemplatePicker(impl: ObserveTemplatePickerUseCaseImpl): ObserveTemplatePickerUseCase
  @Binds abstract fun bindPlanWorkout(impl: PlanWorkoutUseCaseImpl): PlanWorkoutUseCase

  // Lazy Catch-Up, Derived Cache & Analytics Domain UseCases (P2-T1c)
  @Binds @Singleton abstract fun bindRunLazyCatchUp(impl: RunLazyCatchUpUseCaseImpl): RunLazyCatchUpUseCase
  @Binds abstract fun bindRecomputeDerivedCache(impl: RecomputeDerivedCacheUseCaseImpl): RecomputeDerivedCacheUseCase
  @Binds abstract fun bindObserveTodayHub(impl: ObserveTodayHubUseCaseImpl): ObserveTodayHubUseCase
  @Binds abstract fun bindObserveDataLab(impl: ObserveDataLabUseCaseImpl): ObserveDataLabUseCase
  @Binds abstract fun bindObserveCharacter(impl: ObserveCharacterUseCaseImpl): ObserveCharacterUseCase
  @Binds abstract fun bindManageRecovery(impl: ManageRecoveryUseCaseImpl): ManageRecoveryUseCase
}

/** Platform clock & coroutine dispatchers (replaceable in `@HiltAndroidTest` via `@UninstallModules`). */
@Module
@InstallIn(SingletonComponent::class)
object ClockAndDispatchersModule {

  @Provides
  @Singleton
  fun provideClockProvider(): ClockProvider = PlatformClockOverride.wrap(
    object : ClockProvider {
      override fun nowUtcMillis(): Long = Instant.now().toEpochMilli()
      override fun currentLocalDate(): LocalDate = LocalDate.now()
      override fun currentUtcOffsetMinutes(): Int = ZonedDateTime.now().offset.totalSeconds / 60
      override fun currentZoneId(): String = ZoneId.systemDefault().id
      override fun elapsedRealtimeMillis(): Long = SystemClock.elapsedRealtime()
    },
  )

  @Provides
  @Singleton
  fun provideDispatcherProvider(): DispatcherProvider = object : DispatcherProvider {
    override val main: CoroutineDispatcher = Dispatchers.Main
    override val io: CoroutineDispatcher = Dispatchers.IO
    override val default: CoroutineDispatcher = Dispatchers.Default
  }
}
