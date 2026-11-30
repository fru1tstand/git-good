package me.fru1t.gitgood.core.contracts.common

/**
 * Typed domain/application error taxonomy shared across all use cases, gateways, and view models.
 */
sealed interface AppError {
  /** Domain or input validation failure (e.g., invalid branch size, negative reps, future date). */
  data class ValidationError(
    val field: String,
    val reason: String,
  ) : AppError

  /** Hard domain guardrail preventing an unsafe mutation (e.g., deleting a used exercise). */
  data class InvariantBlocked(
    val code: String,
    val reason: String,
  ) : AppError

  /** Conflicting active state (e.g., active draft already exists when copying a commit). */
  data class Conflict(
    val code: String,
    val details: String,
  ) : AppError

  /** Device has no network connectivity for an optional online operation. */
  data object Offline : AppError

  /** Optional Gemini API key is not configured. */
  data object AuthUnconfigured : AppError

  /** Configured Gemini API key was rejected by the remote service. */
  data object AuthInvalid : AppError

  /** Remote service rejected the request due to rate limiting. */
  data object RateLimited : AppError

  /** Unary network call exceeded the 20-second timeout budget. */
  data object Timeout20s : AppError

  /** Remote or imported payload failed strict structural/schema validation. */
  data class SchemaInvalid(
    val details: String,
  ) : AppError

  /** Imported backup or `.fitnotes` file is corrupted or unreadable. */
  data class StorageCorrupt(
    val details: String,
  ) : AppError

  /** Backup file targets a newer schema version than this app build supports. */
  data class UnsupportedSchemaVersion(
    val found: Int,
    val maxSupported: Int,
  ) : AppError

  /** Requested domain entity was not found in persistence. */
  data class NotFound(
    val entity: String,
    val id: String,
  ) : AppError
}

/**
 * Functional result envelope eliminating unchecked exceptions across use case and gateway boundaries.
 */
sealed interface AppResult<out T> {
  data class Ok<T>(val value: T) : AppResult<T>
  data class Err(val error: AppError) : AppResult<Nothing>

  val isOk: Boolean get() = this is Ok
  val isErr: Boolean get() = this is Err

  fun getOrNull(): T? = when (this) {
    is Ok -> value
    is Err -> null
  }

  fun errorOrNull(): AppError? = when (this) {
    is Ok -> null
    is Err -> error
  }
}

inline fun <T, R> AppResult<T>.map(transform: (T) -> R): AppResult<R> = when (this) {
  is AppResult.Ok -> AppResult.Ok(transform(value))
  is AppResult.Err -> this
}

inline fun <T, R> AppResult<T>.fold(
  onOk: (T) -> R,
  onErr: (AppError) -> R,
): R = when (this) {
  is AppResult.Ok -> onOk(value)
  is AppResult.Err -> onErr(error)
}
