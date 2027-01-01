package me.fru1t.gitgood.debug

import android.content.Context

/** Resets Room + workout timers + streak/branch state while preserving user settings, API key, and mock clock. */
internal object DebugDbWiper {

  suspend fun wipe(
    context: Context,
    entryPoint: DebugEntryPoint,
    requestId: String?,
    route: String?,
  ): DebugActionStatusReceipt {
    entryPoint.timerServiceController().stopAll()
    DebugScenarioCatalogHelper(
      context = context,
      database = entryPoint.database(),
      catalogSeedLoader = entryPoint.catalogSeedLoader(),
      exerciseStore = entryPoint.exerciseStore(),
      clockProvider = entryPoint.clockProvider(),
    ).resetDatabaseWithCatalog(seedStarterPlans = true)

    entryPoint.preferencesStore().updatePreferences { prefs ->
      prefs.copy(
        activeBranchId = null,
        effectiveStreakRaw = 0.0,
        consecutiveMissedDays = 0,
        lastCatchupLocalDate = null,
        unviewedRewindSeasonId = null,
        pendingInjuryCheckinIds = emptySet(),
        layoffReentryStartLocalDate = null,
      )
    }

    val clock = entryPoint.clockProvider()
    return DebugActionStatusReceipt(
      requestId = requestId,
      action = "wipe_db",
      status = "ok",
      message = "Wiped Git Good DB and reseeded catalog + starter plans.",
      route = route,
      clockDate = clock.currentLocalDate().toString(),
      writtenAtUtcMs = clock.nowUtcMillis(),
    )
  }
}
