package me.fru1t.gitgood.debug

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.RunLazyCatchUpUseCase
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.debrief.MarkLootboxOpenedUseCase
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.history.DeleteCommitUseCase
import me.fru1t.gitgood.core.contracts.history.ImportFitNotesUseCase
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.ImportDataFileUseCase
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.FinishWorkoutUseCase
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveActiveDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.StartDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.seedloader.CatalogSeedLoader

/** Debug-only Hilt entry point avoiding extra `@Inject` fields on release `MainActivity`. */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface DebugEntryPoint {
  fun dispatchers(): DispatcherProvider
  fun clockProvider(): ClockProvider
  fun database(): GitGoodDatabase
  fun catalogSeedLoader(): CatalogSeedLoader
  fun exerciseStore(): ExerciseStore
  fun draftStore(): DraftStore
  fun commitStore(): CommitStore
  fun manageBranchCycle(): ManageBranchCycleUseCase
  fun startDraft(): StartDraftUseCase
  fun observeActiveDraft(): ObserveActiveDraftUseCase
  fun mutateDraft(): MutateDraftUseCase
  fun completeSet(): CompleteSetUseCase
  fun finishWorkout(): FinishWorkoutUseCase
  fun finalizeSegment(): FinalizeSegmentUseCase
  fun markLootboxOpened(): MarkLootboxOpenedUseCase
  fun runLazyCatchUp(): RunLazyCatchUpUseCase
  fun importDataFile(): ImportDataFileUseCase
  fun importFitNotes(): ImportFitNotesUseCase
  fun deleteCommit(): DeleteCommitUseCase
  fun preferencesStore(): PreferencesStore
  fun timerServiceController(): TimerServiceController
}
