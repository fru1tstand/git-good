package me.fru1t.gitgood.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import me.fru1t.gitgood.core.contracts.branches.GeminiGateway
import me.fru1t.gitgood.core.contracts.history.AmendCommitUseCase
import me.fru1t.gitgood.core.contracts.history.DeleteCommitUseCase
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceReader
import me.fru1t.gitgood.core.contracts.history.ImportFitNotesUseCase
import me.fru1t.gitgood.core.contracts.history.LogRetroWorkoutUseCase
import me.fru1t.gitgood.core.contracts.library.ManageExerciseUseCase
import me.fru1t.gitgood.core.contracts.settings.DataFilePortabilityGateway
import me.fru1t.gitgood.core.contracts.settings.ExportDataFileUseCase
import me.fru1t.gitgood.core.contracts.settings.ImportDataFileUseCase
import me.fru1t.gitgood.core.contracts.workout.LogBodyweightUseCase
import me.fru1t.gitgood.core.testing.gateway.FakeDataFilePortabilityGateway
import me.fru1t.gitgood.core.testing.gateway.FakeFitNotesSourceReader
import me.fru1t.gitgood.core.testing.gateway.FakeGeminiGateway
import me.fru1t.gitgood.core.testing.usecase.FakeAmendCommitUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeDeleteCommitUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeExportDataFileUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeImportDataFileUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeImportFitNotesUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeLogBodyweightUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeLogRetroWorkoutUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeManageExerciseUseCase

/**
 * Remaining temporary `:core:testing` bindings for Wave 2 / `P2-T1d` UseCases and unattached
 * `:infra:{gemini,portability,fitnotes}` gateways while Core Loop runs on real bindings (`P3-M1`).
 * Removed completely in `P5-T1a`.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class FakeBindingsModule {

  // Remaining External Gateways (swapped in P5-T1a)
  @Binds abstract fun bindGeminiGateway(impl: FakeGeminiGateway): GeminiGateway
  @Binds abstract fun bindPortabilityGateway(impl: FakeDataFilePortabilityGateway): DataFilePortabilityGateway
  @Binds abstract fun bindFitNotesReader(impl: FakeFitNotesSourceReader): FitNotesSourceReader

  // Remaining Management UseCases from P2-T1d (swapped in P5-T1a)
  @Binds abstract fun bindLogBodyweight(impl: FakeLogBodyweightUseCase): LogBodyweightUseCase
  @Binds abstract fun bindAmendCommit(impl: FakeAmendCommitUseCase): AmendCommitUseCase
  @Binds abstract fun bindDeleteCommit(impl: FakeDeleteCommitUseCase): DeleteCommitUseCase
  @Binds abstract fun bindLogRetroWorkout(impl: FakeLogRetroWorkoutUseCase): LogRetroWorkoutUseCase
  @Binds abstract fun bindImportFitNotes(impl: FakeImportFitNotesUseCase): ImportFitNotesUseCase
  @Binds abstract fun bindManageExercise(impl: FakeManageExerciseUseCase): ManageExerciseUseCase
  @Binds abstract fun bindExportDataFile(impl: FakeExportDataFileUseCase): ExportDataFileUseCase
  @Binds abstract fun bindImportDataFile(impl: FakeImportDataFileUseCase): ImportDataFileUseCase
}
