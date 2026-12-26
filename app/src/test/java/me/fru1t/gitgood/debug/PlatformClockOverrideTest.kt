package me.fru1t.gitgood.debug

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlatformClockOverrideTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    PlatformClockOverride.clear(context = context)
    PlatformClockOverride.resetForTest()
  }

  @After
  fun tearDown() {
    PlatformClockOverride.clear(context = context)
    PlatformClockOverride.resetForTest()
  }

  @Test
  fun pinDate_persistsAcrossResetAndHydrateIfNeeded() {
    val system = FakeClockProvider().apply {
      setDateTime(LocalDate.of(2026, 4, 10), hour = 10, minute = 0, newZoneId = "UTC")
    }
    val wrapped = PlatformClockOverride.wrap(system)
    val pinned = LocalDate.of(2026, 1, 15)

    PlatformClockOverride.pinDate(pinned, context = context)
    assertEquals(pinned, wrapped.currentLocalDate())

    // Simulate process restart by resetting in-memory override state and re-wrapping.
    PlatformClockOverride.resetForTest()
    val rewrapped = PlatformClockOverride.wrap(system)
    assertEquals(LocalDate.of(2026, 4, 10), rewrapped.currentLocalDate())

    PlatformClockOverride.hydrateIfNeeded(context)
    assertEquals(pinned, PlatformClockOverride.pinnedDate.value)
    assertEquals(pinned, rewrapped.currentLocalDate())

    PlatformClockOverride.clear(context = context)
    assertNull(PlatformClockOverride.pinnedDate.value)
    assertEquals(LocalDate.of(2026, 4, 10), rewrapped.currentLocalDate())
  }
}
