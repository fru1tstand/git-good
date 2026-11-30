package me.fru1t.gitgood.core.testing.common

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton
import me.fru1t.gitgood.core.contracts.common.ClockProvider

/**
 * Deterministic mutable [ClockProvider] for pure-JVM unit tests and the debug walking skeleton.
 */
@Singleton
class FakeClockProvider(
  initialUtcMillis: Long = DEFAULT_INITIAL_UTC_MILLIS,
  initialZoneId: String = "UTC",
  initialElapsedRealtimeMs: Long = 0L,
) : ClockProvider {
  @Inject
  constructor() : this(
    initialUtcMillis = DEFAULT_INITIAL_UTC_MILLIS,
    initialZoneId = "UTC",
    initialElapsedRealtimeMs = 0L,
  )

  var utcMillis: Long = initialUtcMillis
  var zoneId: String = initialZoneId
  var utcOffsetMinutes: Int = computeOffsetMinutes(initialUtcMillis, initialZoneId)
  var localDate: LocalDate = computeLocalDate(initialUtcMillis, initialZoneId)
  var elapsedRealtimeMs: Long = initialElapsedRealtimeMs

  override fun nowUtcMillis(): Long = utcMillis

  override fun currentLocalDate(): LocalDate = localDate

  override fun currentUtcOffsetMinutes(): Int = utcOffsetMinutes

  override fun currentZoneId(): String = zoneId

  override fun elapsedRealtimeMillis(): Long = elapsedRealtimeMs

  /** Advances wall clock and monotonic elapsed clock by [deltaMillis], shifting [localDate] on midnight crossings. */
  fun advanceMillis(deltaMillis: Long) {
    val previousCalendarDate = computeLocalDate(utcMillis, zoneId)
    utcMillis += deltaMillis
    elapsedRealtimeMs += deltaMillis
    val updatedCalendarDate = computeLocalDate(utcMillis, zoneId)
    val dayDelta = ChronoUnit.DAYS.between(previousCalendarDate, updatedCalendarDate)
    if (dayDelta != 0L) {
      localDate = localDate.plusDays(dayDelta)
    }
    utcOffsetMinutes = computeOffsetMinutes(utcMillis, zoneId)
  }

  /** Advances [localDate], wall clock, and elapsed clock by [days] calendar days. */
  fun advanceDays(days: Long) {
    localDate = localDate.plusDays(days)
    utcMillis += days * MILLIS_PER_DAY
    elapsedRealtimeMs += days * MILLIS_PER_DAY
    utcOffsetMinutes = computeOffsetMinutes(utcMillis, zoneId)
  }

  /** Sets the active date, time-of-day, and zone coherently. */
  fun setDateTime(
    date: LocalDate,
    hour: Int = 12,
    minute: Int = 0,
    newZoneId: String = zoneId,
  ) {
    val zone = ZoneId.of(newZoneId)
    val zoned = date.atTime(hour, minute).atZone(zone)
    zoneId = newZoneId
    localDate = date
    utcMillis = zoned.toInstant().toEpochMilli()
    utcOffsetMinutes = zoned.offset.totalSeconds / 60
  }

  /** Changes timezone offset without shifting [localDate] (for testing timezone-travel invariants). */
  fun setTimezone(newZoneId: String, offsetMinutes: Int? = null) {
    zoneId = newZoneId
    utcOffsetMinutes = offsetMinutes ?: computeOffsetMinutes(utcMillis, newZoneId)
  }

  private fun computeLocalDate(epochMillis: Long, zone: String): LocalDate =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.of(zone)).toLocalDate()

  private fun computeOffsetMinutes(epochMillis: Long, zone: String): Int {
    val offset: ZoneOffset = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.of(zone)).offset
    return offset.totalSeconds / 60
  }

  companion object {
    const val MILLIS_PER_DAY: Long = 86_400_000L

    /** 2026-01-15T12:00:00Z — deterministic synthetic baseline timestamp. */
    const val DEFAULT_INITIAL_UTC_MILLIS: Long = 1_768_478_400_000L
  }
}
