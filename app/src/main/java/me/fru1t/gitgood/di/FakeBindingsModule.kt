package me.fru1t.gitgood.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.GeminiGateway
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.branches.ObserveBranchesHubUseCase
import me.fru1t.gitgood.core.contracts.branches.PlanWorkoutUseCase
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.ObserveCharacterUseCase
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.datalab.AnalyticsChartStore
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.ManageRecoveryUseCase
import me.fru1t.gitgood.core.contracts.datalab.ObserveDataLabUseCase
import me.fru1t.gitgood.core.contracts.datalab.RecomputeDerivedCacheUseCase
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.datalab.RunLazyCatchUpUseCase
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.debrief.MarkLootboxOpenedUseCase
import me.fru1t.gitgood.core.contracts.debrief.ObserveDebriefUseCase
import me.fru1t.gitgood.core.contracts.debrief.SaveDebriefInputUseCase
import me.fru1t.gitgood.core.contracts.history.AmendCommitUseCase
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.history.CopyCommitToDraftUseCase
import me.fru1t.gitgood.core.contracts.history.DeleteCommitUseCase
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceReader
import me.fru1t.gitgood.core.contracts.history.ImportFitNotesUseCase
import me.fru1t.gitgood.core.contracts.history.LogRetroWorkoutUseCase
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ManageExerciseUseCase
import me.fru1t.gitgood.core.contracts.settings.CredentialStore
import me.fru1t.gitgood.core.contracts.settings.DataFilePortabilityGateway
import me.fru1t.gitgood.core.contracts.settings.ExportDataFileUseCase
import me.fru1t.gitgood.core.contracts.settings.ImportDataFileUseCase
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.ApplySwapUseCase
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.FinishWorkoutUseCase
import me.fru1t.gitgood.core.contracts.workout.LogBodyweightUseCase
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveActiveDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveExerciseScrimUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveTemplatePickerUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveTodayHubUseCase
import me.fru1t.gitgood.core.contracts.workout.ResolveStaleDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.StartDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeTransactionRunner
import me.fru1t.gitgood.core.testing.gateway.FakeDataFilePortabilityGateway
import me.fru1t.gitgood.core.testing.gateway.FakeFitNotesSourceReader
import me.fru1t.gitgood.core.testing.gateway.FakeGeminiGateway
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.store.FakeAnalyticsChartStore
import me.fru1t.gitgood.core.testing.store.FakeBodyweightStore
import me.fru1t.gitgood.core.testing.store.FakeBranchTemplateStore
import me.fru1t.gitgood.core.testing.store.FakeCalibrationStore
import me.fru1t.gitgood.core.testing.store.FakeCommitStore
import me.fru1t.gitgood.core.testing.store.FakeCredentialStore
import me.fru1t.gitgood.core.testing.store.FakeDerivedCacheStore
import me.fru1t.gitgood.core.testing.store.FakeDraftStore
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakeLedgerStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.store.FakeRecoveryStore
import me.fru1t.gitgood.core.testing.usecase.FakeAmendCommitUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeApplySwapUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeCompleteSetUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeCopyCommitToDraftUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeDeleteCommitUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeExportDataFileUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeFinalizeSegmentUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeFinishWorkoutUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeImportDataFileUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeImportFitNotesUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeLogBodyweightUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeLogRetroWorkoutUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeManageBranchCycleUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeManageExerciseUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeManageRecoveryUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeMarkLootboxOpenedUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeMutateDraftUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveActiveDraftUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveBranchesHubUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveCharacterUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveDataLabUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveDebriefUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveExerciseScrimUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveTemplatePickerUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveTodayHubUseCase
import me.fru1t.gitgood.core.testing.usecase.FakePlanWorkoutUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeRecomputeDerivedCacheUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeResolveStaleDraftUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeRunLazyCatchUpUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeSaveDebriefInputUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeStartDraftUseCase

/**
 * Walking Skeleton DI module (`P0-T6`): binds all `:core:contracts` ports and UseCases to
 * `:core:testing` in-memory fakes. Progressively replaced by real bindings in `P3-M1` and `P5-T1a`.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class FakeBindingsModule {

  @Binds abstract fun bindTransactionRunner(impl: FakeTransactionRunner): TransactionRunner
  @Binds abstract fun bindClockProvider(impl: FakeClockProvider): ClockProvider

  // Stores
  @Binds abstract fun bindDraftStore(impl: FakeDraftStore): DraftStore
  @Binds abstract fun bindCommitStore(impl: FakeCommitStore): CommitStore
  @Binds abstract fun bindExerciseStore(impl: FakeExerciseStore): ExerciseStore
  @Binds abstract fun bindBranchTemplateStore(impl: FakeBranchTemplateStore): BranchTemplateStore
  @Binds abstract fun bindLedgerStore(impl: FakeLedgerStore): LedgerStore
  @Binds abstract fun bindBodyweightStore(impl: FakeBodyweightStore): BodyweightStore
  @Binds abstract fun bindRecoveryStore(impl: FakeRecoveryStore): RecoveryStore
  @Binds abstract fun bindCalibrationStore(impl: FakeCalibrationStore): CalibrationStore
  @Binds abstract fun bindDerivedCacheStore(impl: FakeDerivedCacheStore): DerivedCacheStore
  @Binds abstract fun bindAnalyticsChartStore(impl: FakeAnalyticsChartStore): AnalyticsChartStore
  @Binds abstract fun bindPreferencesStore(impl: FakePreferencesStore): PreferencesStore
  @Binds abstract fun bindCredentialStore(impl: FakeCredentialStore): CredentialStore

  // Gateways & Services
  @Binds abstract fun bindTimerController(impl: FakeTimerServiceController): TimerServiceController
  @Binds abstract fun bindGeminiGateway(impl: FakeGeminiGateway): GeminiGateway
  @Binds abstract fun bindPortabilityGateway(impl: FakeDataFilePortabilityGateway): DataFilePortabilityGateway
  @Binds abstract fun bindFitNotesReader(impl: FakeFitNotesSourceReader): FitNotesSourceReader

  // Today & Workout UseCases
  @Binds abstract fun bindRunLazyCatchUp(impl: FakeRunLazyCatchUpUseCase): RunLazyCatchUpUseCase
  @Binds abstract fun bindObserveTodayHub(impl: FakeObserveTodayHubUseCase): ObserveTodayHubUseCase
  @Binds abstract fun bindResolveStaleDraft(impl: FakeResolveStaleDraftUseCase): ResolveStaleDraftUseCase
  @Binds abstract fun bindObserveTemplatePicker(impl: FakeObserveTemplatePickerUseCase): ObserveTemplatePickerUseCase
  @Binds abstract fun bindLogBodyweight(impl: FakeLogBodyweightUseCase): LogBodyweightUseCase
  @Binds abstract fun bindStartDraft(impl: FakeStartDraftUseCase): StartDraftUseCase
  @Binds abstract fun bindObserveActiveDraft(impl: FakeObserveActiveDraftUseCase): ObserveActiveDraftUseCase
  @Binds abstract fun bindCompleteSet(impl: FakeCompleteSetUseCase): CompleteSetUseCase
  @Binds abstract fun bindMutateDraft(impl: FakeMutateDraftUseCase): MutateDraftUseCase
  @Binds abstract fun bindObserveExerciseScrim(impl: FakeObserveExerciseScrimUseCase): ObserveExerciseScrimUseCase
  @Binds abstract fun bindApplySwap(impl: FakeApplySwapUseCase): ApplySwapUseCase
  @Binds abstract fun bindFinishWorkout(impl: FakeFinishWorkoutUseCase): FinishWorkoutUseCase

  // Debrief, Branches, DataLab, History, Character, Library, Settings UseCases
  @Binds abstract fun bindObserveDebrief(impl: FakeObserveDebriefUseCase): ObserveDebriefUseCase
  @Binds abstract fun bindSaveDebriefInput(impl: FakeSaveDebriefInputUseCase): SaveDebriefInputUseCase
  @Binds abstract fun bindFinalizeSegment(impl: FakeFinalizeSegmentUseCase): FinalizeSegmentUseCase
  @Binds abstract fun bindMarkLootboxOpened(impl: FakeMarkLootboxOpenedUseCase): MarkLootboxOpenedUseCase
  @Binds abstract fun bindObserveBranchesHub(impl: FakeObserveBranchesHubUseCase): ObserveBranchesHubUseCase
  @Binds abstract fun bindManageBranchCycle(impl: FakeManageBranchCycleUseCase): ManageBranchCycleUseCase
  @Binds abstract fun bindPlanWorkout(impl: FakePlanWorkoutUseCase): PlanWorkoutUseCase
  @Binds abstract fun bindRecomputeDerivedCache(impl: FakeRecomputeDerivedCacheUseCase): RecomputeDerivedCacheUseCase
  @Binds abstract fun bindObserveDataLab(impl: FakeObserveDataLabUseCase): ObserveDataLabUseCase
  @Binds abstract fun bindManageRecovery(impl: FakeManageRecoveryUseCase): ManageRecoveryUseCase
  @Binds abstract fun bindAmendCommit(impl: FakeAmendCommitUseCase): AmendCommitUseCase
  @Binds abstract fun bindDeleteCommit(impl: FakeDeleteCommitUseCase): DeleteCommitUseCase
  @Binds abstract fun bindLogRetroWorkout(impl: FakeLogRetroWorkoutUseCase): LogRetroWorkoutUseCase
  @Binds abstract fun bindCopyCommitToDraft(impl: FakeCopyCommitToDraftUseCase): CopyCommitToDraftUseCase
  @Binds abstract fun bindImportFitNotes(impl: FakeImportFitNotesUseCase): ImportFitNotesUseCase
  @Binds abstract fun bindObserveCharacter(impl: FakeObserveCharacterUseCase): ObserveCharacterUseCase
  @Binds abstract fun bindManageExercise(impl: FakeManageExerciseUseCase): ManageExerciseUseCase
  @Binds abstract fun bindExportDataFile(impl: FakeExportDataFileUseCase): ExportDataFileUseCase
  @Binds abstract fun bindImportDataFile(impl: FakeImportDataFileUseCase): ImportDataFileUseCase

  companion object {
    @Provides
    @Singleton
    fun provideDispatcherProvider(): DispatcherProvider = object : DispatcherProvider {
      override val main: CoroutineDispatcher = Dispatchers.Main
      override val io: CoroutineDispatcher = Dispatchers.IO
      override val default: CoroutineDispatcher = Dispatchers.Default
    }
  }
}
