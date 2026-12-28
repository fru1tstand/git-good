package me.fru1t.gitgood.debug

import android.content.Context
import java.io.File
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider

/** JSON status receipt written for external tooling (`fitnotes-service.mjs`) after staging/finishing. */
@Serializable
internal data class DebugActionStatusReceipt(
  val requestId: String? = null,
  val action: String,
  val status: String,
  val message: String,
  val stagedExerciseCount: Int = 0,
  val stagedSetCount: Int = 0,
  val droppedExercises: List<String> = emptyList(),
  val droppedSetCount: Int = 0,
  val route: String? = null,
  val clockDate: String? = null,
  val writtenAtUtcMs: Long,
)

/** Best-effort UTF-8 JSON receipt writer supporting Android FUSE `/sdcard` paths. */
internal object DebugStatusReceiptWriter {
  private val json = Json {
    prettyPrint = false
    encodeDefaults = true
  }

  fun write(path: String, receipt: DebugActionStatusReceipt) {
    runCatching {
      val target = File(path)
      target.parentFile?.mkdirs()
      val payload = json.encodeToString(DebugActionStatusReceipt.serializer(), receipt)
      val temp = File(target.parentFile, ".${target.name}.tmp")
      val moved = runCatching {
        temp.writeText(payload, Charsets.UTF_8)
        temp.renameTo(target)
      }.getOrDefault(false)
      if (!moved) {
        temp.delete()
        target.writeText(payload, Charsets.UTF_8)
      }
    }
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
  val queueRes = player.loadFromPath(context, queuePath)
  val receipt = if (queueRes is AppResult.Err) {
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
  request.statusOutPath?.let { outPath -> DebugStatusReceiptWriter.write(outPath, receipt) }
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
      val msg = formatActionMessage(
        prefix = "Staged ${out.setCount} sets (${out.exerciseCount} exercises) on $today",
        dropped = out.droppedExercises,
      )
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
      val msg = formatActionMessage(
        prefix = "Saved finished workout (${out.setCount} sets, ${out.exerciseCount} exercises) on $today",
        dropped = out.droppedExercises,
      )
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
        route = route,
        clockDate = today.toString(),
        writtenAtUtcMs = nowUtcMs,
      )
    }
    is AppResult.Err -> buildErrorReceipt(action, res.error, player, route, today, requestId, nowUtcMs, "Finish failed", onEvent)
  }
}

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
