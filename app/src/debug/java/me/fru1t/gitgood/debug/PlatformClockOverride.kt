package me.fru1t.gitgood.debug

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.fru1t.gitgood.core.contracts.common.ClockProvider

/**
 * Debug-only holder wrapping the production [ClockProvider] inside `ClockAndDispatchersModule`
 * so Hilt's graph stays identical between debug and release builds.
 */
internal object PlatformClockOverride {
  @Volatile
  var activeClock: DebugClockProvider? = null
    private set

  private val _pinnedDate = MutableStateFlow<LocalDate?>(null)
  val pinnedDate: StateFlow<LocalDate?> = _pinnedDate.asStateFlow()

  fun wrap(delegate: ClockProvider): ClockProvider {
    val wrapped = DebugClockProvider(delegate)
    activeClock = wrapped
    _pinnedDate.value = wrapped.pinnedDate.value
    return wrapped
  }

  fun pinDate(
    date: LocalDate,
    time: LocalTime = DebugClockProvider.DEFAULT_PIN_TIME,
    zoneId: ZoneId? = null,
  ) {
    activeClock?.pinDate(date = date, time = time, zoneId = zoneId)
    _pinnedDate.value = date
  }

  fun clear() {
    activeClock?.clear()
    _pinnedDate.value = null
  }
}
