package me.fru1t.gitgood.debug

import android.content.Context
import android.util.Log
import java.io.File
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider

/** Structured dropped-exercise breakdown returned in debug FitNotes/queue receipts. */
@Serializable
internal data class DebugDroppedExerciseItem(
  val name: String,
  val category: String? = null,
  val setCount: Int = 0,
  val workoutCount: Int = 0,
  val dates: List<String> = emptyList(),
  val reason: String = "unmatched",
)

/** JSON status receipt written for external tooling (`fitnotes-service.mjs`) after debug actions. */
@Serializable
internal data class DebugActionStatusReceipt(
  val requestId: String? = null,
  val action: String, // "queue" | "stage" | "finish_finalized" | "import_fitnotes" | "wipe_db"
  val status: String, // "running" | "ok" | "error"
  val message: String,
  val stagedExerciseCount: Int = 0,
  val stagedSetCount: Int = 0,
  val importedWorkoutCount: Int = 0,
  val importedSetCount: Int = 0,
  val overwrittenDates: List<String> = emptyList(),
  val windowStartDate: String? = null,
  val windowEndDate: String? = null,
  val droppedExercises: List<String> = emptyList(),
  val droppedSetCount: Int = 0,
  val droppedItems: List<DebugDroppedExerciseItem> = emptyList(),
  val route: String? = null,
  val clockDate: String? = null,
  val writtenAtUtcMs: Long,
)

/** Resolves `/sdcard/Android/data/<pkg>/files/...` paths through `getExternalFilesDir` so Android FUSE dirs initialize cleanly. */
internal fun resolveDebugExternalFile(context: Context?, path: String): File {
  if (context != null) {
    val extDir = context.getExternalFilesDir(null)
    val pkg = context.packageName
    val prefixes = listOf(
      "/sdcard/Android/data/$pkg/files/",
      "/storage/emulated/0/Android/data/$pkg/files/",
    )
    for (prefix in prefixes) {
      if (path.startsWith(prefix) && extDir != null) {
        val rel = path.removePrefix(prefix)
        return if (rel.isEmpty()) extDir else File(extDir, rel)
      }
    }
  }
  return File(path)
}

/** Best-effort UTF-8 JSON receipt writer with logcat fallback for Android FUSE `/sdcard` paths. */
internal object DebugStatusReceiptWriter {
  const val LOG_TAG = "GitGoodDebugReceipt"

  private val json = Json {
    prettyPrint = false
    encodeDefaults = true
  }

  fun write(context: Context?, path: String?, receipt: DebugActionStatusReceipt) {
    val payload = json.encodeToString(DebugActionStatusReceipt.serializer(), receipt)
    runCatching { Log.i(LOG_TAG, "GG_RECEIPT:${receipt.requestId.orEmpty()}:$payload") }
    if (path.isNullOrBlank()) return
    runCatching {
      val target = resolveDebugExternalFile(context, path)
      target.parentFile?.mkdirs()
      val temp = File(target.parentFile, ".${target.name}.tmp")
      val moved = runCatching {
        temp.writeText(payload, Charsets.UTF_8)
        temp.renameTo(target)
      }.getOrDefault(false)
      if (!moved) {
        temp.delete()
        target.writeText(payload, Charsets.UTF_8)
      }
    }.onFailure { err ->
      runCatching { Log.e(LOG_TAG, "Failed writing debug receipt to $path", err) }
    }
  }

  fun writeRunning(
    context: Context,
    request: DebugLaunchRequest,
    action: String,
    message: String,
    nowUtcMs: Long,
    clockDate: LocalDate,
  ) {
    write(
      context = context,
      path = request.statusOutPath,
      receipt = DebugActionStatusReceipt(
        requestId = request.statusRequestId,
        action = action,
        status = "running",
        message = message,
        route = request.rawRoute,
        clockDate = clockDate.toString(),
        writtenAtUtcMs = nowUtcMs,
      ),
    )
  }
}

/** Loads a queue file, executes the requested [DebugWorkoutAction], and writes any status receipt. */
internal suspend fun handleDebugQueueLaunch(
  context: Context,
  request: DebugLaunchRequest,
  player: DebugWorkoutQueuePlayer,
  clock: ClockProvider,
  onEvent: (message: String, isWarning: Boolean) -> Unit,
) {
  val queuePath = request.workoutQueuePath ?: return
  val receipt = try {
    val queueRes = player.loadFromPath(context, queuePath)
    if (queueRes is AppResult.Err) {
      val reason = formatDebugAppError(queueRes.error)
      onEvent("Queue failed: $reason", true)
      DebugActionStatusReceipt(
        requestId = request.statusRequestId,
        action = request.workoutAction.key,
        status = "error",
        message = "Queue failed: $reason",
        route = request.rawRoute,
        clockDate = clock.currentLocalDate().toString(),
        writtenAtUtcMs = clock.nowUtcMillis(),
      )
    } else {
      executeDebugWorkoutAction(
        action = request.workoutAction,
        player = player,
        today = clock.currentLocalDate(),
        route = request.rawRoute,
        requestId = request.statusRequestId,
        nowUtcMs = clock.nowUtcMillis(),
        onEvent = onEvent,
      )
    }
  } catch (t: Throwable) {
    val msg = "${t::class.simpleName}: ${t.message ?: "Unexpected failure"}"
    onEvent("Queue failed: $msg", true)
    DebugActionStatusReceipt(
      requestId = request.statusRequestId,
      action = request.workoutAction.key,
      status = "error",
      message = msg,
      route = request.rawRoute,
      clockDate = clock.currentLocalDate().toString(),
      writtenAtUtcMs = clock.nowUtcMillis(),
    )
  }
  if (request.statusOutPath != null || request.statusRequestId != null) {
    DebugStatusReceiptWriter.write(context, request.statusOutPath, receipt)
  }
}

/** Dispatches a `DebugWorkoutAction`, emits an overlay event, and builds a status receipt. */
internal suspend fun executeDebugWorkoutAction(
  action: DebugWorkoutAction,
  player: DebugWorkoutQueuePlayer,
  today: LocalDate,
  route: String?,
  requestId: String?,
  nowUtcMs: Long,
  onEvent: (message: String, isWarning: Boolean) -> Unit,
): DebugActionStatusReceipt = when (action) {
  DebugWorkoutAction.QUEUE -> DebugActionStatusReceipt(
    requestId = requestId,
    action = action.key,
    status = "ok",
    message = "Queued ${player.state.value.totalCount} sets on $today.",
    route = route,
    clockDate = today.toString(),
    writtenAtUtcMs = nowUtcMs,
  )
  DebugWorkoutAction.STAGE -> when (val res = player.stageAll()) {
    is AppResult.Ok -> {
      val out = res.value
      val msg = formatActionMessage("Staged ${out.setCount} sets (${out.exerciseCount} exercises) on $today", out.droppedExercises)
      onEvent(msg, out.droppedExercises.isNotEmpty())
      DebugActionStatusReceipt(
        requestId = requestId,
        action = action.key,
        status = "ok",
        message = msg,
        stagedExerciseCount = out.exerciseCount,
        stagedSetCount = out.setCount,
        droppedExercises = out.droppedExercises,
        droppedSetCount = out.droppedSetCount,
        droppedItems = withFallbackDropDate(out.droppedItems, player.state.value.date ?: today),
        route = route,
        clockDate = today.toString(),
        writtenAtUtcMs = nowUtcMs,
      )
    }
    is AppResult.Err -> buildErrorReceipt(action, res.error, player, route, today, requestId, nowUtcMs, "Stage failed", onEvent)
  }
  DebugWorkoutAction.FINISH_FINALIZED -> when (val res = player.finishAll(finalize = true)) {
    is AppResult.Ok -> {
      val out = res.value
      val msg = formatActionMessage("Saved finished workout (${out.setCount} sets, ${out.exerciseCount} exercises) on $today", out.droppedExercises)
      onEvent(msg, out.droppedExercises.isNotEmpty())
      DebugActionStatusReceipt(
        requestId = requestId,
        action = action.key,
        status = "ok",
        message = msg,
        stagedExerciseCount = out.exerciseCount,
        stagedSetCount = out.setCount,
        droppedExercises = out.droppedExercises,
        droppedSetCount = out.droppedSetCount,
        droppedItems = withFallbackDropDate(out.droppedItems, player.state.value.date ?: today),
        route = route,
        clockDate = today.toString(),
        writtenAtUtcMs = nowUtcMs,
      )
    }
    is AppResult.Err -> buildErrorReceipt(action, res.error, player, route, today, requestId, nowUtcMs, "Finish failed", onEvent)
  }
}

private fun withFallbackDropDate(
  items: List<DebugDroppedExerciseItem>,
  date: LocalDate,
): List<DebugDroppedExerciseItem> =
  items.map { if (it.dates.isEmpty()) it.copy(dates = listOf(date.toString())) else it }

private fun buildErrorReceipt(
  action: DebugWorkoutAction,
  error: AppError,
  player: DebugWorkoutQueuePlayer,
  route: String?,
  today: LocalDate,
  requestId: String?,
  nowUtcMs: Long,
  prefix: String,
  onEvent: (message: String, isWarning: Boolean) -> Unit,
): DebugActionStatusReceipt {
  val reason = formatDebugAppError(error)
  val msg = "$prefix: $reason"
  onEvent(msg, true)
  val drops = player.lastDropReport
  return DebugActionStatusReceipt(
    requestId = requestId,
    action = action.key,
    status = "error",
    message = reason,
    droppedExercises = drops.exercises,
    droppedSetCount = drops.setCount,
    droppedItems = withFallbackDropDate(drops.items, player.state.value.date ?: today),
    route = route,
    clockDate = today.toString(),
    writtenAtUtcMs = nowUtcMs,
  )
}

private fun formatActionMessage(prefix: String, dropped: List<String>): String =
  if (dropped.isEmpty()) {
    prefix
  } else {
    "$prefix. Dropped ${dropped.size} unmatched: ${dropped.joinToString(", ")}"
  }

internal fun formatDebugAppError(error: AppError): String = when (error) {
  is AppError.ValidationError -> error.reason
  is AppError.InvariantBlocked -> error.reason
  is AppError.Conflict -> error.details
  is AppError.SchemaInvalid -> error.details
  is AppError.StorageCorrupt -> error.details
  is AppError.NotFound -> "${error.entity} '${error.id}' not found."
  is AppError.UnsupportedSchemaVersion ->
    "Unsupported schema v${error.found} (max v${error.maxSupported})."
  AppError.Offline -> "Offline"
  AppError.AuthUnconfigured -> "Auth unconfigured"
  AppError.AuthInvalid -> "Auth invalid"
  AppError.RateLimited -> "Rate limited"
  AppError.Timeout20s -> "Timed out"
}
