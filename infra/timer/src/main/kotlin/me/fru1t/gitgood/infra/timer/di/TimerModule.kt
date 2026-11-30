package me.fru1t.gitgood.infra.timer.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.infra.timer.AndroidBootCountProvider
import me.fru1t.gitgood.infra.timer.AndroidTimerAlertPlayer
import me.fru1t.gitgood.infra.timer.BootCountProvider
import me.fru1t.gitgood.infra.timer.SharedPreferencesTimerCheckpointStore
import me.fru1t.gitgood.infra.timer.TimerAlertPlayer
import me.fru1t.gitgood.infra.timer.TimerCheckpointStore
import me.fru1t.gitgood.infra.timer.TimerServiceControllerImpl

/** Hilt DI bindings for the `:infra:timer` Foreground Timer Service module. */
@Module
@InstallIn(SingletonComponent::class)
abstract class TimerModule {

  @Binds
  @Singleton
  abstract fun bindTimerServiceController(
    impl: TimerServiceControllerImpl,
  ): TimerServiceController

  @Binds
  @Singleton
  abstract fun bindTimerCheckpointStore(
    impl: SharedPreferencesTimerCheckpointStore,
  ): TimerCheckpointStore

  @Binds
  @Singleton
  abstract fun bindTimerAlertPlayer(
    impl: AndroidTimerAlertPlayer,
  ): TimerAlertPlayer

  @Binds
  @Singleton
  abstract fun bindBootCountProvider(
    impl: AndroidBootCountProvider,
  ): BootCountProvider
}
