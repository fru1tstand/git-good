package me.fru1t.gitgood.debug

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DebugOverlayControllerTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences(DebugOverlayController.PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .clear()
      .commit()
    DebugOverlayController.resetForTest()
    PlatformClockOverride.clear(context = context)
    PlatformClockOverride.resetForTest()
  }

  @After
  fun tearDown() {
    DebugOverlayController.resetForTest()
    PlatformClockOverride.clear(context = context)
    PlatformClockOverride.resetForTest()
  }

  @Test
  fun setEnabled_defaultsTrueAndPersistsAcrossResetAndHydrate() {
    DebugOverlayController.hydrateIfNeeded(context)
    assertTrue(DebugOverlayController.enabled.value)

    DebugOverlayController.setEnabled(false, context = context)
    assertFalse(DebugOverlayController.enabled.value)

    DebugOverlayController.resetForTest()
    assertTrue(DebugOverlayController.enabled.value)

    DebugOverlayController.hydrateIfNeeded(context)
    assertFalse(DebugOverlayController.enabled.value)

    DebugOverlayController.setEnabled(true, context = context)
    DebugOverlayController.resetForTest()
    DebugOverlayController.hydrateIfNeeded(context)
    assertTrue(DebugOverlayController.enabled.value)
  }

  @Test
  fun eventStore_autoEvictsAfterTenSecondsWithoutClearingPinnedClock() {
    val clock = FakeClockProvider(initialElapsedRealtimeMs = 1_000L)
    val pinned = LocalDate.of(2026, 10, 14)
    PlatformClockOverride.wrap(clock)
    PlatformClockOverride.pinDate(pinned, context = context)

    val store = DebugOverlayEventStore(
      elapsedMsProvider = { clock.elapsedRealtimeMillis() },
      ttlMs = DebugOverlayController.DEFAULT_EVENT_TTL_MS,
    )
    store.post("Staged 12 sets", isWarning = false)
    assertEquals(1, store.events.value.size)

    clock.advanceMillis(9_999L)
    store.evictExpired()
    assertEquals(1, store.events.value.size)
    assertEquals(1L, store.nextEvictionDelayMs())

    clock.advanceMillis(1L)
    store.evictExpired()
    assertTrue(store.events.value.isEmpty())
    assertEquals(pinned, PlatformClockOverride.pinnedDate.value)
  }
}
