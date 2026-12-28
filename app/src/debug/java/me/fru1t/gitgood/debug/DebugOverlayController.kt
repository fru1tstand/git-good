package me.fru1t.gitgood.debug

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.ClockProvider

/** Transient event rendered on the debug overlay and auto-evicted after its TTL expires. */
internal data class DebugOverlayEvent(
  val id: Long,
  val message: String,
  val isWarning: Boolean = false,
  val createdAtElapsedMs: Long,
  val expiresAtElapsedMs: Long,
)

/**
 * In-memory bounded store for transient debug overlay events with deterministic monotonic-clock
 * TTL eviction.
 */
internal class DebugOverlayEventStore(
  private val elapsedMsProvider: () -> Long,
  val ttlMs: Long = DebugOverlayController.DEFAULT_EVENT_TTL_MS,
) {
  private val lock = Any()
  private var nextId: Long = 1L

  private val _events = MutableStateFlow<List<DebugOverlayEvent>>(emptyList())
  val events: StateFlow<List<DebugOverlayEvent>> = _events.asStateFlow()

  fun post(
    message: String,
    isWarning: Boolean = false,
    scope: CoroutineScope? = null,
  ): DebugOverlayEvent {
    val event = synchronized(lock) {
      val now = elapsedMsProvider()
      val id = nextId++
      val created = DebugOverlayEvent(
        id = id,
        message = message,
        isWarning = isWarning,
        createdAtElapsedMs = now,
        expiresAtElapsedMs = now + ttlMs,
      )
      _events.update { existing ->
        (existing.filter { it.expiresAtElapsedMs > now } + created).takeLast(MAX_EVENTS)
      }
      created
    }
    if (scope != null) {
      scope.launch {
        delay(ttlMs)
        evictExpired()
      }
    }
    return event
  }

  fun evictExpired() {
    synchronized(lock) {
      val now = elapsedMsProvider()
      _events.update { existing -> existing.filter { it.expiresAtElapsedMs > now } }
    }
  }

  fun nextEvictionDelayMs(): Long? {
    val now = elapsedMsProvider()
    return _events.value.minOfOrNull { it.expiresAtElapsedMs }?.minus(now)?.coerceAtLeast(0L)
  }

  fun clear() {
    synchronized(lock) {
      _events.value = emptyList()
    }
  }

  private companion object {
    const val MAX_EVENTS = 5
  }
}

/**
 * Process-wide controller for on-device debug overlay visibility (persisted in SharedPreferences)
 * and transient event banners (auto-evicted after 10 seconds).
 */
internal object DebugOverlayController {
  const val PREFS_NAME = "gitgood_debug_time_machine"
  const val KEY_OVERLAY_ENABLED = "debug_overlay_enabled"
  const val DEFAULT_EVENT_TTL_MS = 10_000L

  @Volatile
  private var hydrated: Boolean = false

  @Volatile
  private var clockProvider: ClockProvider? = null

  private val store = DebugOverlayEventStore(
    elapsedMsProvider = { clockProvider?.elapsedRealtimeMillis() ?: SystemClock.elapsedRealtime() },
    ttlMs = DEFAULT_EVENT_TTL_MS,
  )

  private val _enabled = MutableStateFlow(true)
  val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

  val events: StateFlow<List<DebugOverlayEvent>> = store.events

  fun configureClock(clockProvider: ClockProvider) {
    this.clockProvider = clockProvider
  }

  fun hydrateIfNeeded(context: Context) {
    if (hydrated) return
    val saved = context.applicationContext
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_OVERLAY_ENABLED, true)
    hydrated = true
    _enabled.value = saved
  }

  fun setEnabled(enabled: Boolean, context: Context? = null) {
    context?.applicationContext
      ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      ?.edit()
      ?.putBoolean(KEY_OVERLAY_ENABLED, enabled)
      ?.apply()
    hydrated = true
    _enabled.value = enabled
  }

  fun postEvent(
    message: String,
    isWarning: Boolean = false,
    scope: CoroutineScope? = null,
  ): DebugOverlayEvent = store.post(message = message, isWarning = isWarning, scope = scope)

  fun evictExpired() = store.evictExpired()

  fun nextEvictionDelayMs(): Long? = store.nextEvictionDelayMs()

  fun clearEvents() = store.clear()

  internal fun resetForTest() {
    hydrated = false
    clockProvider = null
    _enabled.value = true
    store.clear()
  }
}
