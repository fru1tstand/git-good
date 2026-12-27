package me.fru1t.gitgood.debug

import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.ReactiveDimension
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
  val category: String? = null,
  val isCardio: Boolean = false,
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
  val category: String? = null,
  val isCardio: Boolean = false,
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
  val distanceMeters: Double? = null,
  val durationSeconds: Int? = null,
  val category: String? = null,
  val isCardio: Boolean = false,
  val supersetGroupId: String? = null,
  val attributes: SetAttributes,
  val note: String?,
  val restSeconds: Int?,
) {
  val displayLabel: String
    get() {
      val name = exerciseName ?: exerciseId ?: "Exercise"
      val suffix = if (attributes.failure) " [F]" else if (attributes.warmup) " [W]" else ""
      if (distanceMeters != null || durationSeconds != null) {
        val distText = distanceMeters?.let { "${(it / 1000.0).formatCompact()}km" }
        val durText = durationSeconds?.let { "${it}s" }
        val metric = listOfNotNull(distText, durText).joinToString(" · ")
        return "$name $metric$suffix".trim()
      }
      val load = weightKg?.let { "${it.formatCompact()}kg" } ?: "BW"
      val repText = reps?.let { "×$it" } ?: ""
      return "$name $load$repText$suffix"
    }

  private fun Double.formatCompact(): String =
    if (this % 1.0 == 0.0) toInt().toString() else "%.1f".format(this)
}

/** Normalized workout queue parsed from `day_workout.json`. */
internal data class DebugWorkoutQueue(
  val date: LocalDate?,
  val workoutName: String?,
  val workoutNote: String? = null,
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
          fallbackCategory = null,
          fallbackIsCardio = false,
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
            fallbackCategory = exercise.category,
            fallbackIsCardio = exercise.isCardio,
          )
        }
      }
    }

    return DebugWorkoutQueue(
      date = parsedDate,
      workoutName = payload.workoutName ?: payload.name,
      workoutNote = payload.workoutNote?.takeIf { it.isNotBlank() },
      sets = normalized,
    )
  }

  private fun DebugQueuedSetPayload.toQueuedSet(
    fallbackExerciseId: String?,
    fallbackExerciseName: String?,
    fallbackRestSeconds: Int?,
    fallbackCategory: String?,
    fallbackIsCardio: Boolean,
  ): DebugQueuedSet = DebugQueuedSet(
    exerciseId = exerciseId?.takeIf { it.isNotBlank() } ?: fallbackExerciseId,
    exerciseName = (exerciseName ?: canonicalName)?.takeIf { it.isNotBlank() } ?: fallbackExerciseName,
    weightKg = weightKg ?: anchor,
    reps = reps ?: reactive,
    distanceMeters = distanceMeters,
    durationSeconds = durationSeconds?.roundToInt(),
    category = category?.takeIf { it.isNotBlank() } ?: fallbackCategory,
    isCardio = isCardio || fallbackIsCardio || distanceMeters != null || durationSeconds != null,
    supersetGroupId = supersetGroupId?.takeIf { it.isNotBlank() },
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

/** Normalized target/actual metric pair + pinned dimensions resolved for a queued set. */
internal data class DebugResolvedMetrics(
  val anchor: Double?,
  val reactive: Int?,
  val pinnedValues: Map<MetricDimension, Double> = emptyMap(),
)

internal fun DebugQueuedSet.resolveMetrics(profile: MeasurementProfile?): DebugResolvedMetrics {
  if (profile == null) return DebugResolvedMetrics(anchor = weightKg, reactive = reps)
  val dist = distanceMeters
  val dur = durationSeconds
  return when (profile.anchorDimension) {
    AnchorDimension.WEIGHT -> {
      val pinned = buildMap {
        if (dist != null && MetricDimension.DISTANCE in profile.pinnedTrackedDimensions) {
          put(MetricDimension.DISTANCE, dist)
        }
        if (dur != null && MetricDimension.DURATION in profile.pinnedTrackedDimensions) {
          put(MetricDimension.DURATION, dur.toDouble())
        }
      }
      DebugResolvedMetrics(
        anchor = weightKg,
        reactive = when (profile.reactiveDimension) {
          ReactiveDimension.DURATION -> dur ?: reps
          ReactiveDimension.DISTANCE -> dist?.roundToInt() ?: reps
          else -> reps
        },
        pinnedValues = pinned,
      )
    }
    AnchorDimension.DISTANCE -> DebugResolvedMetrics(
      anchor = dist ?: weightKg,
      reactive = if (profile.reactiveDimension == ReactiveDimension.DURATION) dur ?: reps else reps ?: dur,
    )
    AnchorDimension.SPEED -> if (profile.reactiveDimension == ReactiveDimension.DISTANCE) {
      val speedAnchor = if (dist != null && dur != null && dur > 0) dist / dur.toDouble() else weightKg
      DebugResolvedMetrics(
        anchor = speedAnchor,
        reactive = dist?.roundToInt() ?: reps,
        pinnedValues = if (dur != null) mapOf(MetricDimension.DURATION to dur.toDouble()) else emptyMap(),
      )
    } else if (dist != null && dur != null && dur > 0) {
      DebugResolvedMetrics(
        anchor = dist / dur.toDouble(),
        reactive = dur,
        pinnedValues = mapOf(MetricDimension.DISTANCE to dist),
      )
    } else {
      DebugResolvedMetrics(
        anchor = weightKg ?: dist,
        reactive = dur ?: reps,
        pinnedValues = if (dist != null) mapOf(MetricDimension.DISTANCE to dist) else emptyMap(),
      )
    }
    AnchorDimension.DURATION -> DebugResolvedMetrics(
      anchor = dur?.toDouble() ?: weightKg,
      reactive = if (profile.reactiveDimension == ReactiveDimension.DISTANCE) dist?.roundToInt() ?: reps else reps,
      pinnedValues = if (dist != null && profile.reactiveDimension != ReactiveDimension.DISTANCE) {
        mapOf(MetricDimension.DISTANCE to dist)
      } else {
        emptyMap()
      },
    )
    else -> DebugResolvedMetrics(
      anchor = weightKg,
      reactive = when (profile.reactiveDimension) {
        ReactiveDimension.DURATION -> dur ?: reps
        ReactiveDimension.DISTANCE -> dist?.roundToInt() ?: reps
        else -> reps
      },
      pinnedValues = if (dist != null) mapOf(MetricDimension.DISTANCE to dist) else emptyMap(),
    )
  }
}
