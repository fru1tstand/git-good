package me.fru1t.gitgood.debug

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.fru1t.gitgood.core.contracts.common.ClockProvider

/**
 * Debug-only [ClockProvider] wrapper supporting Time-Machine date/instant pinning.
 * Delegates straight to [systemDelegate] whenever unpinned.
 */
internal class DebugClockProvider(
  private val systemDelegate: ClockProvider,
) : ClockProvider {

  private data class PinState(
    val baseInstantUtcMs: Long,
    val baseElapsedRealtimeMs: Long,
    val pinnedLocalDate: LocalDate,
    val zoneId: ZoneId,
    val utcOffsetMinutes: Int,
  )

  @Volatile
  private var pinState: PinState? = null

  private val _pinnedDate = MutableStateFlow<LocalDate?>(null)
  val pinnedDate: StateFlow<LocalDate?> = _pinnedDate.asStateFlow()

  fun pinDate(
    date: LocalDate,
    time: LocalTime = DEFAULT_PIN_TIME,
    zoneId: ZoneId? = null,
  ) {
    val resolvedZone = zoneId ?: runCatching { ZoneId.of(systemDelegate.currentZoneId()) }
      .getOrDefault(ZoneId.systemDefault())
    val zoned = ZonedDateTime.of(date, time, resolvedZone)
    pinState = PinState(
      baseInstantUtcMs = zoned.toInstant().toEpochMilli(),
      baseElapsedRealtimeMs = systemDelegate.elapsedRealtimeMillis(),
      pinnedLocalDate = date,
      zoneId = resolvedZone,
      utcOffsetMinutes = zoned.offset.totalSeconds / 60,
    )
    _pinnedDate.value = date
  }

  fun pinInstant(
    instant: Instant,
    zoneId: ZoneId,
  ) {
    val zoned = ZonedDateTime.ofInstant(instant, zoneId)
    pinState = PinState(
      baseInstantUtcMs = instant.toEpochMilli(),
      baseElapsedRealtimeMs = systemDelegate.elapsedRealtimeMillis(),
      pinnedLocalDate = zoned.toLocalDate(),
      zoneId = zoneId,
      utcOffsetMinutes = zoned.offset.totalSeconds / 60,
    )
    _pinnedDate.value = zoned.toLocalDate()
  }

  fun clear() {
    pinState = null
    _pinnedDate.value = null
  }

  override fun nowUtcMillis(): Long {
    val pin = pinState ?: return systemDelegate.nowUtcMillis()
    val elapsedDelta = (systemDelegate.elapsedRealtimeMillis() - pin.baseElapsedRealtimeMs).coerceAtLeast(0L)
    return pin.baseInstantUtcMs + elapsedDelta
  }

  override fun currentLocalDate(): LocalDate =
    pinState?.pinnedLocalDate ?: systemDelegate.currentLocalDate()

  override fun currentUtcOffsetMinutes(): Int =
    pinState?.utcOffsetMinutes ?: systemDelegate.currentUtcOffsetMinutes()

  override fun currentZoneId(): String =
    pinState?.zoneId?.id ?: systemDelegate.currentZoneId()

  override fun elapsedRealtimeMillis(): Long = systemDelegate.elapsedRealtimeMillis()

  companion object {
    val DEFAULT_PIN_TIME: LocalTime = LocalTime.of(9, 0)
  }
}
