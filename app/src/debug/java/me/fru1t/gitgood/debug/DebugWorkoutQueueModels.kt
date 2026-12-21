package me.fru1t.gitgood.debug

import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.model.SetAttributes

/**
 * Flexible JSON payload matching `day_workout.json` exported by `:tools:sim`.
 * Supports either grouped `exercises[].sets[]` or flat `sets[]` arrays.
 */
@Serializable
internal data class DebugWorkoutQueuePayload(
  val schemaVersion: Int? = null,
  val date: String? = null,
  val sourceFormat: String? = null,
  val workoutName: String? = null,
  val name: String? = null,
  val workoutNote: String? = null,
  val elapsedDurationMs: Long? = null,
  val startedAtUtc: Long? = null,
  val bodyweightKg: Double? = null,
  val exercises: List<DebugQueuedExercisePayload> = emptyList(),
  val sets: List<DebugQueuedSetPayload> = emptyList(),
)

@Serializable
internal data class DebugQueuedExercisePayload(
  val order: Int? = null,
  val exerciseId: String? = null,
  val exerciseName: String? = null,
  val canonicalName: String? = null,
  val supersetGroupId: String? = null,
  val restSeconds: Int? = null,
  val sets: List<DebugQueuedSetPayload> = emptyList(),
)

@Serializable
internal data class DebugQueuedSetPayload(
  val setIndex: Int? = null,
  val exerciseId: String? = null,
  val exerciseName: String? = null,
  val canonicalName: String? = null,
  val exerciseOrder: Int? = null,
  val setInExercise: Int? = null,
  val weightKg: Double? = null,
  val anchor: Double? = null,
  val rawWeight: Double? = null,
  val weightUnit: String? = null,
  val reps: Int? = null,
  val reactive: Int? = null,
  val distanceMeters: Double? = null,
  val durationSeconds: Double? = null,
  val isFailure: Boolean = false,
  val isWarmup: Boolean = false,
  val isDropSet: Boolean = false,
  val isRestPause: Boolean = false,
  val isFinisher: Boolean = false,
  val supersetGroupId: String? = null,
  val note: String? = null,
  val restSeconds: Int? = null,
)

/** Normalized ordered set step consumed by [DebugWorkoutQueuePlayer]. */
internal data class DebugQueuedSet(
  val exerciseId: String?,
  val exerciseName: String?,
  val weightKg: Double?,
  val reps: Int?,
  val attributes: SetAttributes,
  val note: String?,
  val restSeconds: Int?,
) {
  val displayLabel: String
    get() {
      val name = exerciseName ?: exerciseId ?: "Exercise"
      val load = weightKg?.let { "${it.formatCompact()}kg" } ?: "BW"
      val repText = reps?.let { "×$it" } ?: ""
      val suffix = if (attributes.failure) " [F]" else if (attributes.warmup) " [W]" else ""
      return "$name $load$repText$suffix"
    }

  private fun Double.formatCompact(): String =
    if (this % 1.0 == 0.0) toInt().toString() else "%.1f".format(this)
}

/** Normalized workout queue parsed from `day_workout.json`. */
internal data class DebugWorkoutQueue(
  val date: LocalDate?,
  val workoutName: String?,
  val sets: List<DebugQueuedSet>,
)

internal object DebugWorkoutQueueParser {
  private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
  }

  fun parse(rawJson: String): DebugWorkoutQueue {
    val payload = json.decodeFromString(DebugWorkoutQueuePayload.serializer(), rawJson)
    val parsedDate = payload.date?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
      try {
        LocalDate.parse(raw)
      } catch (_: DateTimeParseException) {
        null
      }
    }

    val restByExerciseId = payload.exercises
      .mapNotNull { ex -> ex.exerciseId?.takeIf { it.isNotBlank() }?.let { it to ex.restSeconds } }
      .toMap()
    val restByOrder = payload.exercises
      .mapNotNull { ex -> ex.order?.let { it to ex.restSeconds } }
      .toMap()

    val normalized = mutableListOf<DebugQueuedSet>()
    if (payload.sets.isNotEmpty()) {
      // `tools:sim` emits both ordered `sets` and grouped `exercises` referencing the same rows.
      for (set in payload.sets) {
        val fallbackRest = set.exerciseId?.let { restByExerciseId[it] }
          ?: set.exerciseOrder?.let { restByOrder[it] }
        normalized += set.toQueuedSet(
          fallbackExerciseId = null,
          fallbackExerciseName = null,
          fallbackRestSeconds = fallbackRest,
        )
      }
    } else {
      for (exercise in payload.exercises) {
        val exId = exercise.exerciseId?.takeIf { it.isNotBlank() }
        val exName = (exercise.exerciseName ?: exercise.canonicalName)?.takeIf { it.isNotBlank() }
        for (set in exercise.sets) {
          normalized += set.toQueuedSet(
            fallbackExerciseId = exId,
            fallbackExerciseName = exName,
            fallbackRestSeconds = exercise.restSeconds,
          )
        }
      }
    }

    return DebugWorkoutQueue(
      date = parsedDate,
      workoutName = payload.workoutName ?: payload.name,
      sets = normalized,
    )
  }

  private fun DebugQueuedSetPayload.toQueuedSet(
    fallbackExerciseId: String?,
    fallbackExerciseName: String?,
    fallbackRestSeconds: Int?,
  ): DebugQueuedSet = DebugQueuedSet(
    exerciseId = exerciseId?.takeIf { it.isNotBlank() } ?: fallbackExerciseId,
    exerciseName = (exerciseName ?: canonicalName)?.takeIf { it.isNotBlank() } ?: fallbackExerciseName,
    weightKg = weightKg ?: anchor,
    reps = reps ?: reactive,
    attributes = SetAttributes(
      warmup = isWarmup,
      dropSet = isDropSet,
      failure = isFailure,
      finisher = isFinisher,
      restPause = isRestPause,
    ),
    note = note?.takeIf { it.isNotBlank() },
    restSeconds = restSeconds ?: fallbackRestSeconds,
  )
}
