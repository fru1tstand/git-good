package me.fru1t.gitgood.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import me.fru1t.gitgood.core.contracts.history.AmendCommitUseCase
import me.fru1t.gitgood.core.contracts.history.DeleteCommitUseCase
import me.fru1t.gitgood.core.contracts.history.ImportFitNotesUseCase
import me.fru1t.gitgood.core.contracts.history.LogRetroWorkoutUseCase
import me.fru1t.gitgood.core.contracts.library.ManageExerciseUseCase
import me.fru1t.gitgood.core.contracts.library.ManageStationPresetUseCase
import me.fru1t.gitgood.core.contracts.settings.ExportDataFileUseCase
import me.fru1t.gitgood.core.contracts.settings.ImportDataFileUseCase
import me.fru1t.gitgood.core.contracts.workout.LogBodyweightUseCase
import me.fru1t.gitgood.core.domain.management.AmendCommitUseCaseImpl
import me.fru1t.gitgood.core.domain.management.DeleteCommitUseCaseImpl
import me.fru1t.gitgood.core.domain.management.ExportDataFileUseCaseImpl
import me.fru1t.gitgood.core.domain.management.ImportDataFileUseCaseImpl
import me.fru1t.gitgood.core.domain.management.ImportFitNotesUseCaseImpl
import me.fru1t.gitgood.core.domain.management.LogBodyweightUseCaseImpl
import me.fru1t.gitgood.core.domain.management.LogRetroWorkoutUseCaseImpl
import me.fru1t.gitgood.core.domain.management.ManageExerciseUseCaseImpl
import me.fru1t.gitgood.core.domain.management.ManageStationPresetUseCaseImpl

/**
 * Production Hilt bindings for Wave 2 management, history mutation, exercise catalog, FitNotes
 * import, and unified SAF portability UseCases (`P2-T1d` / `P5-T1a`).
 *
 * (External gateways `GeminiGateway`, `DataFilePortabilityGateway`, and `FitNotesSourceReader`
 * are bound by `GeminiModule`, `PortabilityModule`, and `FitNotesModule` respectively.)
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ManagementBindingsModule {

  @Binds abstract fun bindLogBodyweight(impl: LogBodyweightUseCaseImpl): LogBodyweightUseCase
  @Binds abstract fun bindAmendCommit(impl: AmendCommitUseCaseImpl): AmendCommitUseCase
  @Binds abstract fun bindDeleteCommit(impl: DeleteCommitUseCaseImpl): DeleteCommitUseCase
  @Binds abstract fun bindLogRetroWorkout(impl: LogRetroWorkoutUseCaseImpl): LogRetroWorkoutUseCase
  @Binds abstract fun bindImportFitNotes(impl: ImportFitNotesUseCaseImpl): ImportFitNotesUseCase
  @Binds abstract fun bindManageExercise(impl: ManageExerciseUseCaseImpl): ManageExerciseUseCase
  @Binds abstract fun bindManageStationPreset(impl: ManageStationPresetUseCaseImpl): ManageStationPresetUseCase
  @Binds abstract fun bindExportDataFile(impl: ExportDataFileUseCaseImpl): ExportDataFileUseCase
  @Binds abstract fun bindImportDataFile(impl: ImportDataFileUseCaseImpl): ImportDataFileUseCase
}
