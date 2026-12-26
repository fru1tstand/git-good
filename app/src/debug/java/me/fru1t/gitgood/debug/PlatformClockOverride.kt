package me.fru1t.gitgood.debug

import android.content.Context
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.fru1t.gitgood.core.contracts.common.ClockProvider

/**
 * Debug-only holder wrapping the production [ClockProvider] inside `CoreLoopBindingsModule`
 * so Hilt's graph stays identical between debug and release builds.
 * Persists the pinned Time-Machine date in debug `SharedPreferences` across process restarts.
 */
internal object PlatformClockOverride {
  private const val PREFS_NAME = "gitgood_debug_time_machine"
  private const val KEY_PINNED_CLOCK_DATE = "pinned_clock_date"

  @Volatile
  var activeClock: DebugClockProvider? = null
    private set

  @Volatile
  private var hydrated: Boolean = false

  private val _pinnedDate = MutableStateFlow<LocalDate?>(null)
  val pinnedDate: StateFlow<LocalDate?> = _pinnedDate.asStateFlow()

  fun wrap(delegate: ClockProvider): ClockProvider {
    val wrapped = DebugClockProvider(delegate)
    activeClock = wrapped
    _pinnedDate.value?.let { wrapped.pinDate(it) }
    return wrapped
  }

  /**
   * Restores any persisted mock date from debug `SharedPreferences` once per process.
   * Must be invoked unconditionally at the top of `DebugLaunchHook.handleIntent` before
   * early-returning on empty launch extras.
   */
  fun hydrateIfNeeded(context: Context) {
    if (hydrated) return
    val raw = context.applicationContext
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_PINNED_CLOCK_DATE, null)
      ?.trim()
      ?.takeIf { it.isNotEmpty() }
    hydrated = true
    if (raw != null) {
      runCatching { LocalDate.parse(raw) }.getOrNull()?.let { savedDate ->
        activeClock?.pinDate(date = savedDate)
        _pinnedDate.value = savedDate
      }
    }
  }

  fun pinDate(
    date: LocalDate,
    time: LocalTime = DebugClockProvider.DEFAULT_PIN_TIME,
    zoneId: ZoneId? = null,
    context: Context? = null,
  ) {
    context?.applicationContext
      ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      ?.edit()
      ?.putString(KEY_PINNED_CLOCK_DATE, date.toString())
      ?.apply()
    hydrated = true
    activeClock?.pinDate(date = date, time = time, zoneId = zoneId)
    _pinnedDate.value = date
  }

  fun clear(context: Context? = null) {
    context?.applicationContext
      ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      ?.edit()
      ?.remove(KEY_PINNED_CLOCK_DATE)
      ?.apply()
    hydrated = true
    activeClock?.clear()
    _pinnedDate.value = null
  }

  internal fun resetForTest() {
    hydrated = false
    activeClock?.clear()
    _pinnedDate.value = null
  }
}
