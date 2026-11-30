package me.fru1t.gitgood.infra.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Handles persistent notification `+30s` and `Skip` actions by dispatching directly to the
 * singleton [me.fru1t.gitgood.core.contracts.workout.TimerServiceController].
 */
class TimerNotificationActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    val controller = TimerEntryPointResolver.resolve(context) ?: return
    when (action) {
      TimerNotificationFactory.ACTION_ADD_30S -> controller.adjustRest(ADD_SECONDS)
      TimerNotificationFactory.ACTION_SKIP_REST -> controller.skipRest()
    }
  }

  private companion object {
    const val ADD_SECONDS = 30
  }
}
