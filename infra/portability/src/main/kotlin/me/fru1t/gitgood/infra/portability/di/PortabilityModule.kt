package me.fru1t.gitgood.infra.portability.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import me.fru1t.gitgood.core.contracts.settings.DataFilePortabilityGateway
import me.fru1t.gitgood.infra.portability.DataFilePortabilityGatewayImpl

/** Hilt DI bindings for the `:infra:portability` SAF JSON export/import module. */
@Module
@InstallIn(SingletonComponent::class)
abstract class PortabilityModule {

  @Binds
  @Singleton
  abstract fun bindDataFilePortabilityGateway(
    impl: DataFilePortabilityGatewayImpl,
  ): DataFilePortabilityGateway
}
