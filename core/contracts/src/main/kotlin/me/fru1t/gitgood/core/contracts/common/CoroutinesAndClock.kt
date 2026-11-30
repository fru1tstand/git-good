package me.fru1t.gitgood.core.contracts.common

import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher

/**
 * Pure-JVM transaction boundary implemented by `:core:database` (Room `withTransaction`).
 */
interface TransactionRunner {
  suspend fun <T> inTransaction(block: suspend () -> T): T
}

/**
 * Injectable coroutine dispatchers for deterministic testing and background execution.
 */
interface DispatcherProvider {
  val main: CoroutineDispatcher
  val io: CoroutineDispatcher
  val default: CoroutineDispatcher
}

/**
 * Injectable wall-clock, timezone, and monotonic clock source (`java.time` + elapsed realtime).
 */
interface ClockProvider {
  fun nowUtcMillis(): Long
  fun currentLocalDate(): LocalDate
  fun currentUtcOffsetMinutes(): Int
  fun currentZoneId(): String
  fun elapsedRealtimeMillis(): Long
}

/**
 * Time-bounded token allowing a recently deleted `DraftSet` to be restored within the undo window.
 */
data class UndoToken(
  val id: String,
  val draftSetId: String,
  val expiresAtUtcMillis: Long,
)
