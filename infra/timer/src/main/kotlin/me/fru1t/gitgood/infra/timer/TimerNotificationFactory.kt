package me.fru1t.gitgood.infra.timer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import java.util.Locale
import me.fru1t.gitgood.core.contracts.workout.TimerMode
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot

/**
 * Builds and updates the persistent Foreground Service notification with `+30s` and `Skip`
 * action intents wired to [TimerNotificationActionReceiver].
 */
object TimerNotificationFactory {
  const val CHANNEL_ID = "gitgood_workout_timer"
  const val CHANNEL_NAME = "Workout Timer"
  const val NOTIFICATION_ID = 4101
  const val ACTION_ADD_30S = "me.fru1t.gitgood.infra.timer.ACTION_ADD_30S"
  const val ACTION_SKIP_REST = "me.fru1t.gitgood.infra.timer.ACTION_SKIP_REST"

  private const val REQUEST_LAUNCH_APP = 4100
  private const val REQUEST_ADD_30S = 4102
  private const val REQUEST_SKIP_REST = 4103

  fun ensureChannel(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    if (manager.getNotificationChannel(CHANNEL_ID) == null) {
      val channel = NotificationChannel(
        CHANNEL_ID,
        CHANNEL_NAME,
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = "Ongoing workout elapsed timer and rest countdown"
        setShowBadge(false)
      }
      manager.createNotificationChannel(channel)
    }
  }

  fun buildNotification(context: Context, snapshot: TimerSnapshot): Notification {
    ensureChannel(context)
    val title = if (snapshot.isPaused) "Workout Paused" else "Workout Active"
    val body = formatContentText(snapshot)

    val builder = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
      .setContentTitle(title)
      .setContentText(body)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setSilent(true)
      .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

    createLaunchPendingIntent(context)?.let { builder.setContentIntent(it) }

    if (snapshot.restRemainingMs != null) {
      builder.addAction(
        0,
        "+30s",
        createActionPendingIntent(context, ACTION_ADD_30S, REQUEST_ADD_30S),
      )
      builder.addAction(
        0,
        "Skip",
        createActionPendingIntent(context, ACTION_SKIP_REST, REQUEST_SKIP_REST),
      )
    }

    return builder.build()
  }

  internal fun formatContentText(snapshot: TimerSnapshot): String {
    val elapsedFormatted = formatDuration(snapshot.elapsedWorkoutMs, roundUp = false)
    val parts = mutableListOf("Elapsed $elapsedFormatted")
    val restMs = snapshot.restRemainingMs
    if (restMs != null) {
      val restFormatted = formatDuration(restMs, roundUp = true)
      parts.add("Rest $restFormatted")
      if (snapshot.pendingPauseOnRestZero) {
        parts.add("Pausing at 0:00")
      }
    } else if (snapshot.timerMode == TimerMode.STOPWATCH && (snapshot.stopwatchMs > 0L || snapshot.stopwatchRunning)) {
      parts.add("Stopwatch ${formatDuration(snapshot.stopwatchMs, roundUp = false)}")
    }
    return parts.joinToString(" • ")
  }

  internal fun formatDuration(durationMs: Long, roundUp: Boolean): String {
    val clamped = durationMs.coerceAtLeast(0L)
    val totalSeconds = if (roundUp) (clamped + 999L) / 1_000L else clamped / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
      String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
      String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
  }

  private fun createLaunchPendingIntent(context: Context): PendingIntent? {
    val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
      ?: return null
    return PendingIntent.getActivity(
      context,
      REQUEST_LAUNCH_APP,
      launchIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun createActionPendingIntent(
    context: Context,
    action: String,
    requestCode: Int,
  ): PendingIntent {
    val intent = Intent(context, TimerNotificationActionReceiver::class.java).apply {
      this.action = action
    }
    return PendingIntent.getBroadcast(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }
}
