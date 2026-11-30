package me.fru1t.gitgood.core.model

import java.time.LocalDate
import kotlinx.serialization.Serializable

/** Display/entry unit for bodyweight and mass measurements. */
@Serializable
enum class WeightUnit {
  LB,
  KG,
}

/** Display/entry unit for cardio distance measurements. */
@Serializable
enum class DistanceUnit {
  MI,
  KM,
}

/** Global unit preference system. */
@Serializable
enum class UnitSystem {
  IMPERIAL,
  METRIC,
}

/** Timestamped bodyweight entry keyed by immutable [localDate]. */
@Serializable
data class BodyweightRecord(
  val id: String,
  val timestampUtc: Long,
  val createdAtUtc: Long,
  val utcOffsetMinutes: Int,
  val ianaZoneId: String,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val rawValue: Double,
  val unit: WeightUnit,
)

/** User-configured recovery window category. */
@Serializable
enum class RecoveryWindowType {
  DELOAD,
  INJURY,
  VACATION,
}

/**
 * Effective recovery mode resolved with strict precedence:
 * `LAYOFF_REENTRY > VACATION > INJURY > DELOAD > NONE`.
 */
@Serializable
enum class EffectiveRecoveryMode(val precedence: Int) {
  NONE(0),
  DELOAD(1),
  INJURY(2),
  VACATION(3),
  LAYOFF_REENTRY(4);

  companion object {
    fun resolvePrecedence(modes: Iterable<EffectiveRecoveryMode>): EffectiveRecoveryMode =
      modes.maxByOrNull { it.precedence } ?: NONE

    fun fromWindowType(type: RecoveryWindowType): EffectiveRecoveryMode = when (type) {
      RecoveryWindowType.DELOAD -> DELOAD
      RecoveryWindowType.INJURY -> INJURY
      RecoveryWindowType.VACATION -> VACATION
    }
  }
}

/** Dated recovery interval governing baselines, targets, neglect alerts, and streaks. */
@Serializable
data class RecoveryWindow(
  val id: String,
  val type: RecoveryWindowType,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val startLocalDate: LocalDate,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val endLocalDate: LocalDate? = null,
  val targetMuscleIds: Set<MajorMuscleGroup> = emptySet(),
  val targetExerciseIds: Set<String> = emptySet(),
  val checkin14dEnabled: Boolean = true,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val lastCheckinAcknowledgedLocalDate: LocalDate? = null,
  val note: String? = null,
) {
  fun isActiveOn(date: LocalDate): Boolean =
    !date.isBefore(startLocalDate) && (endLocalDate == null || !date.isAfter(endLocalDate))
}
