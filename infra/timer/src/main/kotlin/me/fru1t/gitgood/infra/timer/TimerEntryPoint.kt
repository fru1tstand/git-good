package me.fru1t.gitgood.infra.timer

import android.content.Context
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dagger.hilt.internal.GeneratedComponentManager
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController

/** Hilt entry point allowing Android framework components to resolve [TimerServiceController]. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface TimerServiceEntryPoint {
  fun timerServiceController(): TimerServiceController
}

/**
 * Resolves the active [TimerServiceController] from Hilt's [SingletonComponent] in production,
 * or falls back to the active [TimerServiceControllerImpl] instance in non-Hilt Robolectric tests.
 */
internal object TimerEntryPointResolver {
  @Volatile
  var fallbackController: TimerServiceController? = null

  fun resolve(context: Context): TimerServiceController? {
    val appContext = context.applicationContext
    if (appContext is GeneratedComponentManager<*>) {
      return runCatching {
        EntryPointAccessors.fromApplication(appContext, TimerServiceEntryPoint::class.java)
          .timerServiceController()
      }.getOrNull() ?: fallbackController
    }
    return fallbackController
  }
}
