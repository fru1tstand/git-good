package me.fru1t.gitgood.debug

import me.fru1t.gitgood.core.contracts.common.ClockProvider

/** Release no-op counterpart of the debug Time-Machine clock wrapper. */
internal object PlatformClockOverride {
  fun wrap(delegate: ClockProvider): ClockProvider = delegate
}
