package me.fru1t.gitgood.infra.gemini.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.branches.GeminiGateway
import me.fru1t.gitgood.infra.gemini.GeminiClientConfig
import me.fru1t.gitgood.infra.gemini.GeminiGatewayImpl
import me.fru1t.gitgood.infra.gemini.GeminiJson
import me.fru1t.gitgood.infra.gemini.GeminiOkHttpClient
import okhttp3.OkHttpClient

/** Hilt DI bindings and OkHttp/JSON providers for the `:infra:gemini` unary client. */
@Module
@InstallIn(SingletonComponent::class)
abstract class GeminiModule {

  @Binds
  @Singleton
  abstract fun bindGeminiGateway(impl: GeminiGatewayImpl): GeminiGateway

  companion object {

    @Provides
    @Singleton
    fun provideGeminiClientConfig(): GeminiClientConfig = GeminiClientConfig()

    @Provides
    @Singleton
    @GeminiOkHttpClient
    fun provideGeminiOkHttpClient(config: GeminiClientConfig): OkHttpClient =
      OkHttpClient.Builder()
        .connectTimeout(config.callTimeoutMillis, TimeUnit.MILLISECONDS)
        .readTimeout(config.callTimeoutMillis, TimeUnit.MILLISECONDS)
        .writeTimeout(config.callTimeoutMillis, TimeUnit.MILLISECONDS)
        .callTimeout(config.callTimeoutMillis, TimeUnit.MILLISECONDS)
        .build()

    @Provides
    @Singleton
    @GeminiJson
    fun provideGeminiJson(): Json = Json {
      ignoreUnknownKeys = true
    }
  }
}
