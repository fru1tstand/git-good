package me.fru1t.gitgood.debug

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DebugClockProviderTest {

  @Test
  fun unpinned_delegatesDirectlyToSystemClock() {
    val system = FakeClockProvider()
    system.setDateTime(LocalDate.of(2026, 4, 10), hour = 14, minute = 30, newZoneId = "UTC")
    val debugClock = DebugClockProvider(system)

    assertNull(debugClock.pinnedDate.value)
    assertEquals(system.nowUtcMillis(), debugClock.nowUtcMillis())
    assertEquals(system.currentLocalDate(), debugClock.currentLocalDate())
    assertEquals(system.currentUtcOffsetMinutes(), debugClock.currentUtcOffsetMinutes())
    assertEquals(system.currentZoneId(), debugClock.currentZoneId())
    assertEquals(system.elapsedRealtimeMillis(), debugClock.elapsedRealtimeMillis())
  }

  @Test
  fun pinDate_overridesDateZoneAndAdvancesMonotonicallyWithElapsedRealtime() {
    val system = FakeClockProvider()
    system.setDateTime(LocalDate.of(2026, 4, 10), hour = 14, minute = 30, newZoneId = "UTC")
    val debugClock = DebugClockProvider(system)

    val targetDate = LocalDate.of(2025, 11, 15)
    val zone = ZoneId.of("America/Los_Angeles")
    debugClock.pinDate(date = targetDate, time = LocalTime.of(8, 15), zoneId = zone)

    val initialPinnedUtc = debugClock.nowUtcMillis()
    assertEquals(targetDate, debugClock.pinnedDate.value)
    assertEquals(targetDate, debugClock.currentLocalDate())
    assertEquals("America/Los_Angeles", debugClock.currentZoneId())
    assertEquals(-480, debugClock.currentUtcOffsetMinutes())

    system.advanceMillis(90_000L)
    assertEquals(initialPinnedUtc + 90_000L, debugClock.nowUtcMillis())
    assertEquals(targetDate, debugClock.currentLocalDate())
  }

  @Test
  fun pinInstantAndClear_switchesAndRestoresSystemDelegation() {
    val system = FakeClockProvider()
    system.setDateTime(LocalDate.of(2026, 5, 1), hour = 12, minute = 0, newZoneId = "UTC")
    val debugClock = DebugClockProvider(system)

    val pinnedInstant = Instant.parse("2025-07-04T16:00:00Z")
    debugClock.pinInstant(pinnedInstant, ZoneId.of("America/New_York"))
    assertEquals(pinnedInstant.toEpochMilli(), debugClock.nowUtcMillis())
    assertEquals(LocalDate.of(2025, 7, 4), debugClock.currentLocalDate())
    assertEquals(-240, debugClock.currentUtcOffsetMinutes())

    debugClock.clear()
    assertNull(debugClock.pinnedDate.value)
    assertEquals(system.currentLocalDate(), debugClock.currentLocalDate())
    assertEquals(system.nowUtcMillis(), debugClock.nowUtcMillis())
    assertEquals("UTC", debugClock.currentZoneId())
  }
}
