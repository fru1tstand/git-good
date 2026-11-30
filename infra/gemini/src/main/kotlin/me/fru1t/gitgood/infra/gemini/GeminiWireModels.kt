package me.fru1t.gitgood.infra.gemini

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** Outbound request envelope for Gemini `v1beta/models/{model}:generateContent`. */
@Serializable
internal data class GeminiGenerateContentRequest(
  val systemInstruction: GeminiContent? = null,
  val contents: List<GeminiContent>,
  val generationConfig: GeminiGenerationConfig,
)

@Serializable
internal data class GeminiContent(
  val role: String? = null,
  val parts: List<GeminiPart>,
)

@Serializable
internal data class GeminiPart(
  val text: String,
)

@Serializable
internal data class GeminiGenerationConfig(
  val responseMimeType: String = "application/json",
  val temperature: Double? = null,
  val maxOutputTokens: Int? = null,
)

/** Inbound response envelope from Gemini `v1beta/models/{model}:generateContent`. */
@Serializable
internal data class GeminiGenerateContentResponse(
  val candidates: List<GeminiCandidate> = emptyList(),
  val promptFeedback: GeminiPromptFeedback? = null,
)

@Serializable
internal data class GeminiCandidate(
  val content: GeminiContent? = null,
  val finishReason: String? = null,
)

@Serializable
internal data class GeminiPromptFeedback(
  val blockReason: String? = null,
)

/** Error envelope returned by Gemini HTTP 4xx/5xx responses. */
@Serializable
internal data class GeminiErrorEnvelope(
  val error: GeminiApiError? = null,
)

@Serializable
internal data class GeminiApiError(
  val code: Int? = null,
  val message: String? = null,
  val status: String? = null,
  val details: List<JsonObject> = emptyList(),
)
