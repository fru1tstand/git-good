package me.fru1t.gitgood.infra.gemini

import javax.inject.Qualifier

/** Qualifier for the [okhttp3.OkHttpClient] configured for Gemini unary API requests. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class GeminiOkHttpClient

/** Qualifier for the [kotlinx.serialization.json.Json] instance used by `:infra:gemini`. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class GeminiJson

/**
 * Configuration for [GeminiGatewayImpl] endpoint, model, and strict 20-second timeout budget.
 */
data class GeminiClientConfig(
  val baseUrl: String = DEFAULT_BASE_URL,
  val model: String = DEFAULT_MODEL,
  val callTimeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
) {
  init {
    require(baseUrl.isNotBlank()) { "Gemini baseUrl must not be blank." }
    require(model.isNotBlank()) { "Gemini model must not be blank." }
    require(callTimeoutMillis > 0L) { "Gemini callTimeoutMillis must be positive." }
  }

  /** Builds the unary `generateContent` endpoint URL without embedding credentials in query params. */
  fun generateContentUrl(): String =
    "${baseUrl.trimEnd('/')}/v1beta/models/${model.trim()}:generateContent"

  companion object {
    const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com"
    const val DEFAULT_MODEL = "gemini-2.5-flash"
    const val DEFAULT_TIMEOUT_MILLIS = 20_000L
    const val API_KEY_HEADER = "x-goog-api-key"
  }
}
