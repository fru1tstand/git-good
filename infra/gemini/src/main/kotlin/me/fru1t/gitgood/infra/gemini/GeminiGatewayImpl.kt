package me.fru1t.gitgood.infra.gemini

import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import me.fru1t.gitgood.core.contracts.branches.AnonymizedTrainingState
import me.fru1t.gitgood.core.contracts.branches.BranchPrompt
import me.fru1t.gitgood.core.contracts.branches.BranchProposalDto
import me.fru1t.gitgood.core.contracts.branches.CatalogBenchmarkRef
import me.fru1t.gitgood.core.contracts.branches.ExerciseAssistDto
import me.fru1t.gitgood.core.contracts.branches.ExerciseSeedFields
import me.fru1t.gitgood.core.contracts.branches.GeminiGateway
import me.fru1t.gitgood.core.contracts.branches.WorkoutPlanDto
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.settings.CredentialStore
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/**
 * API-key-only unary structured JSON [GeminiGateway] backed by OkHttp + `kotlinx.serialization`.
 * Enforces a 20s timeout budget, coroutine cancellation, and strict outbound anonymization.
 */
@Singleton
class GeminiGatewayImpl @Inject constructor(
  private val credentialStore: CredentialStore,
  private val dispatcherProvider: DispatcherProvider,
  @param:GeminiOkHttpClient private val okHttpClient: OkHttpClient,
  @param:GeminiJson private val json: Json,
  private val config: GeminiClientConfig = GeminiClientConfig(),
) : GeminiGateway {

  private val validator = GeminiResponseValidator(json)

  override suspend fun assistExerciseCreation(
    seedFields: ExerciseSeedFields,
    freeformDescription: String,
    benchmarks: List<CatalogBenchmarkRef>,
  ): AppResult<ExerciseAssistDto> = executeUnary { apiKey ->
    val payload = GeminiPayloadAnonymizer.buildExerciseAssistPayload(
      seedFields = seedFields,
      freeformDescription = freeformDescription,
      benchmarks = benchmarks,
      redactSecret = apiKey,
    )
    val request = GeminiPromptBuilder.buildExerciseAssistRequest(payload, json, redactSecret = apiKey)
    postAndValidate(apiKey, request, validator::parseAndValidateExerciseAssist)
  }

  override suspend fun generateSingleWorkoutPlan(
    constraints: PlannerConstraints,
    anonymizedState: AnonymizedTrainingState,
    scope: CatalogScope,
    refinement: String?,
  ): AppResult<WorkoutPlanDto> = executeUnary { apiKey ->
    val payload = GeminiPayloadAnonymizer.buildWorkoutPlanPayload(
      constraints = constraints,
      anonymizedState = anonymizedState,
      scope = scope,
      refinement = refinement,
      redactSecret = apiKey,
    )
    val request = GeminiPromptBuilder.buildWorkoutPlanRequest(payload, json, redactSecret = apiKey)
    postAndValidate(apiKey, request, validator::parseAndValidateWorkoutPlan)
  }

  override suspend fun generateBranchProposal(
    prompt: BranchPrompt,
    anonymizedState: AnonymizedTrainingState,
    refinement: String?,
  ): AppResult<BranchProposalDto> = executeUnary { apiKey ->
    val payload = GeminiPayloadAnonymizer.buildBranchProposalPayload(
      prompt = prompt,
      anonymizedState = anonymizedState,
      refinement = refinement,
      redactSecret = apiKey,
    )
    val request = GeminiPromptBuilder.buildBranchProposalRequest(payload, json, redactSecret = apiKey)
    postAndValidate(apiKey, request, validator::parseAndValidateBranchProposal)
  }

  override suspend fun testConnection(): AppResult<Unit> = executeUnary { apiKey ->
    val request = GeminiPromptBuilder.buildTestConnectionRequest()
    postAndValidate(apiKey, request, validator::parseAndValidateConnectionProbe)
  }

  private suspend fun <T> executeUnary(
    block: suspend (apiKey: String) -> AppResult<T>,
  ): AppResult<T> {
    val apiKey = credentialStore.getGeminiApiKey()?.trim()
    if (apiKey.isNullOrEmpty()) {
      return AppResult.Err(AppError.AuthUnconfigured)
    }
    return withContext(dispatcherProvider.io) {
      block(apiKey)
    }
  }

  private suspend fun <T> postAndValidate(
    apiKey: String,
    requestEnvelope: GeminiGenerateContentRequest,
    validate: (String) -> AppResult<T>,
  ): AppResult<T> {
    val requestJson = json.encodeToString(requestEnvelope)
    val httpRequest = Request.Builder()
      .url(config.generateContentUrl())
      .header(GeminiClientConfig.API_KEY_HEADER, apiKey)
      .post(requestJson.toRequestBody(JSON_MEDIA_TYPE))
      .build()

    val response = try {
      awaitCall(okHttpClient.newCall(httpRequest))
    } catch (e: CancellationException) {
      throw e
    } catch (_: SocketTimeoutException) {
      return AppResult.Err(AppError.Timeout20s)
    } catch (_: InterruptedIOException) {
      return AppResult.Err(AppError.Timeout20s)
    } catch (_: IOException) {
      return AppResult.Err(AppError.Offline)
    }

    return response.use { resp ->
      val bodyText = try {
        resp.body?.string().orEmpty()
      } catch (e: CancellationException) {
        throw e
      } catch (_: SocketTimeoutException) {
        return@use AppResult.Err(AppError.Timeout20s)
      } catch (_: InterruptedIOException) {
        return@use AppResult.Err(AppError.Timeout20s)
      } catch (_: IOException) {
        return@use AppResult.Err(AppError.Offline)
      }

      if (!resp.isSuccessful) {
        AppResult.Err(mapHttpError(resp.code, bodyText))
      } else {
        validate(bodyText)
      }
    }
  }

  private suspend fun awaitCall(call: Call): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation {
      call.cancel()
    }
    call.enqueue(object : Callback {
      override fun onFailure(call: Call, e: IOException) {
        if (continuation.isCancelled) return
        continuation.resumeWithException(e)
      }

      override fun onResponse(call: Call, response: Response) {
        if (continuation.isCancelled) {
          response.close()
          return
        }
        continuation.resume(response)
      }
    })
  }

  private fun mapHttpError(statusCode: Int, bodyText: String): AppError = when (statusCode) {
    401, 403 -> AppError.AuthInvalid
    400 -> if (isInvalidApiKeyError(bodyText)) {
      AppError.AuthInvalid
    } else {
      AppError.SchemaInvalid("Gemini rejected request with HTTP 400.")
    }
    408, 504 -> AppError.Timeout20s
    429 -> AppError.RateLimited
    in 500..599 -> AppError.Offline
    else -> AppError.SchemaInvalid("Unexpected Gemini HTTP status $statusCode.")
  }

  private fun isInvalidApiKeyError(bodyText: String): Boolean {
    if (bodyText.isBlank()) return false
    val parsed = try {
      json.decodeFromString<GeminiErrorEnvelope>(bodyText)
    } catch (_: SerializationException) {
      return false
    } catch (_: IllegalArgumentException) {
      return false
    }
    val err = parsed.error ?: return false
    if (err.status.equals("PERMISSION_DENIED", ignoreCase = true)) return true
    if (err.message?.contains("API key", ignoreCase = true) == true) return true
    return err.details.any { detail ->
      (detail["reason"] as? JsonPrimitive)?.contentOrNull.equals("API_KEY_INVALID", ignoreCase = true)
    }
  }

  private companion object {
    val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
  }
}
