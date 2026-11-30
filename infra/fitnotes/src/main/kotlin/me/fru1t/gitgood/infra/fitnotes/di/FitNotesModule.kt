package me.fru1t.gitgood.infra.fitnotes.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceReader
import me.fru1t.gitgood.infra.fitnotes.FitNotesSourceReaderImpl

/** Hilt DI bindings for the `:infra:fitnotes` dual-format FitNotes reader. */
@Module
@InstallIn(SingletonComponent::class)
abstract class FitNotesModule {

  @Binds
  @Singleton
  abstract fun bindFitNotesSourceReader(
    impl: FitNotesSourceReaderImpl,
  ): FitNotesSourceReader
}
