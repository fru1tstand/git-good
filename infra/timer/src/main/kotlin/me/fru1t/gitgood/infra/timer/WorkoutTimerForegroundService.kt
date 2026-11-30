package me.fru1t.gitgood.infra.timer

import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot

/**
 * Android Foreground Service (`specialUse`) keeping the active workout elapsed timer, rest
 * countdown, and stopwatch alive across screen lock and app backgrounding.
 */
class WorkoutTimerForegroundService : LifecycleService() {
  private var observerJob: Job? = null
  private var lastRenderedKey: String? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    super.onStartCommand(intent, flags, startId)
    if (intent?.action == ACTION_STOP) {
      stopSelfCleanly()
      return START_NOT_STICKY
    }

    val controller = TimerEntryPointResolver.resolve(this)
    val snapshot = controller?.timerState?.value ?: TimerSnapshot()
    val notification = TimerNotificationFactory.buildNotification(this, snapshot)

    val startedForeground = runCatching {
      val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
      } else {
        0
      }
      ServiceCompat.startForeground(
        this,
        TimerNotificationFactory.NOTIFICATION_ID,
        notification,
        fgType,
      )
      true
    }.getOrDefault(false)

    if (!startedForeground) {
      stopSelf()
      return START_NOT_STICKY
    }

    if (controller == null) {
      stopSelfCleanly()
      return START_NOT_STICKY
    }

    lastRenderedKey = renderKey(snapshot)
    startObserving(controller)
    return START_STICKY
  }

  private fun startObserving(controller: me.fru1t.gitgood.core.contracts.workout.TimerServiceController) {
    if (observerJob != null) return
    observerJob = lifecycleScope.launch {
      controller.timerState.collect { snapshot ->
        val impl = controller as? TimerServiceControllerImpl
        if (impl != null && !impl.hasActiveSession()) {
          stopSelfCleanly()
          return@collect
        }
        val key = renderKey(snapshot)
        if (key != lastRenderedKey) {
          lastRenderedKey = key
          updateNotification(snapshot)
        }
      }
    }
  }

  private fun updateNotification(snapshot: TimerSnapshot) {
    runCatching {
      val manager = getSystemService(NotificationManager::class.java) ?: return
      val notification = TimerNotificationFactory.buildNotification(this, snapshot)
      manager.notify(TimerNotificationFactory.NOTIFICATION_ID, notification)
    }
  }

  private fun stopSelfCleanly() {
    observerJob?.cancel()
    observerJob = null
    runCatching {
      ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }
    stopSelf()
  }

  override fun onDestroy() {
    observerJob?.cancel()
    observerJob = null
    super.onDestroy()
  }

  private fun renderKey(snapshot: TimerSnapshot): String {
    val elapsedSec = snapshot.elapsedWorkoutMs / 1_000L
    val restSec = snapshot.restRemainingMs?.let { (it + 999L) / 1_000L }
    val stopwatchSec = snapshot.stopwatchMs / 1_000L
    return "$elapsedSec|${snapshot.timerMode}|$restSec|$stopwatchSec|${snapshot.isPaused}|${snapshot.pendingPauseOnRestZero}"
  }

  companion object {
    const val ACTION_STOP = "me.fru1t.gitgood.infra.timer.ACTION_STOP"
  }
}
