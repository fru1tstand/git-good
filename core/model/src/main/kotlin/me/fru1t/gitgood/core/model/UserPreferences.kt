package me.fru1t.gitgood.core.model

import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.serialization.Serializable

/** Optional biological sex used strictly for Cold-Start population reference floors. */
@Serializable
enum class BiologicalSex {
  MALE,
  FEMALE,
  UNSPECIFIED,
}

/** Haptic vibration cadence when the rest timer finishes. */
@Serializable
enum class VibratePattern {
  SINGLE,
  DOUBLE,
  TRIPLE,
  PULSE,
}

/** Haptic vibration intensity when the rest timer finishes. */
@Serializable
enum class VibrateIntensity {
  LIGHT,
  MEDIUM,
  STRONG,
}

/** Built-in audio chime selection for rest timer alerts. */
@Serializable
enum class ChimeSound {
  DEFAULT_CHIME,
  BELL,
  BEEP,
  SOFT_TONE,
  NONE,
}

/**
 * Non-secret user preferences stored in Preferences DataStore and included in full-data exports.
 * Gemini API keys live separately in Keystore-backed Tink AEAD storage and never appear here.
 */
@Serializable
data class UserPreferences(
  val unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  @Serializable(with = DayOfWeekAsNameSerializer::class)
  val weekStartDay: DayOfWeek = DayOfWeek.MONDAY,
  val defaultRestSeconds: Int = 120,
  val vibrateEnabled: Boolean = true,
  val vibratePattern: VibratePattern = VibratePattern.DOUBLE,
  val vibrateIntensity: VibrateIntensity = VibrateIntensity.MEDIUM,
  val chimeSound: ChimeSound = ChimeSound.DEFAULT_CHIME,
  val chimeVolume: Float = 0.8f,
  val age: Int? = null,
  val sex: BiologicalSex? = null,
  val stickFigureMode: Boolean = false,
  val activeBranchId: String? = null,
  val nonagonTargetSharesMap: Map<MajorMuscleGroup, Double> =
    MajorMuscleGroup.defaultNonagonTargetShares(),
  val subRegionTargetSharesMap: Map<MuscleSubRegion, Double> =
    MuscleSubRegion.defaultTargetShares(),
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val lastCatchupLocalDate: LocalDate? = null,
  val unviewedRewindSeasonId: SeasonId? = null,
  val pendingInjuryCheckinIds: Set<String> = emptySet(),
  val lastExportAtUtc: Long? = null,
  val effectiveStreakRaw: Double = 0.0,
  val consecutiveMissedDays: Int = 0,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val layoffReentryStartLocalDate: LocalDate? = null,
  val defaultWorkingSets: Int = 3,
)
