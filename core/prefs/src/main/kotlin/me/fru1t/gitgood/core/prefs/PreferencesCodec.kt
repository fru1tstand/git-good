package me.fru1t.gitgood.core.prefs

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.VibrateIntensity
import me.fru1t.gitgood.core.model.VibratePattern

/** Validates structural invariants on [UserPreferences] prior to persistence. */
internal object PreferencesValidator {
  const val SHARE_SUM_EPSILON = 1e-4

  fun validate(preferences: UserPreferences) {
    validateNonagonShares(preferences.nonagonTargetSharesMap)
    validateSubRegionShares(preferences.subRegionTargetSharesMap)
  }

  private fun validateNonagonShares(shares: Map<MajorMuscleGroup, Double>) {
    require(shares.keys.containsAll(MajorMuscleGroup.entries)) {
      val missing = MajorMuscleGroup.entries.filterNot { it in shares }
      "nonagonTargetSharesMap must contain all 9 MajorMuscleGroup entries; missing: $missing"
    }
    shares.forEach { (group, value) ->
      require(value.isFinite() && value >= 0.0) {
        "Nonagon target share for $group must be finite and non-negative, was $value"
      }
    }
    val sum = shares.values.sum()
    require(abs(sum - 1.0) <= SHARE_SUM_EPSILON) {
      "Nonagon target shares must sum to 1.0 (±$SHARE_SUM_EPSILON), was $sum"
    }
  }

  private fun validateSubRegionShares(shares: Map<MuscleSubRegion, Double>) {
    shares.forEach { (subRegion, value) ->
      require(value.isFinite() && value >= 0.0) {
        "Sub-region target share for $subRegion must be finite and non-negative, was $value"
      }
    }
    MajorMuscleGroup.entries.forEach { group ->
      val groupSum = MuscleSubRegion.forGroup(group).sumOf { region -> shares[region] ?: 0.0 }
      require(abs(groupSum - 1.0) <= SHARE_SUM_EPSILON) {
        "Sub-region target shares for $group must sum to 1.0 (±$SHARE_SUM_EPSILON), was $groupSum"
      }
    }
  }
}

/** Maps between AndroidX Preferences DataStore keys and [UserPreferences]. */
internal object PreferencesCodec {
  private val json = Json { ignoreUnknownKeys = true }
  private val defaults = UserPreferences()

  private val KEY_UNIT_SYSTEM = stringPreferencesKey("unit_system")
  private val KEY_WEEK_START_DAY = stringPreferencesKey("week_start_day")
  private val KEY_VIBRATE_PATTERN = stringPreferencesKey("vibrate_pattern")
  private val KEY_VIBRATE_INTENSITY = stringPreferencesKey("vibrate_intensity")
  private val KEY_CHIME_SOUND = stringPreferencesKey("chime_sound")
  private val KEY_CHIME_VOLUME = floatPreferencesKey("chime_volume")
  private val KEY_PLAYER_VISUAL_MODE = stringPreferencesKey("player_visual_mode")
  // Legacy keys retained strictly for one-way decode fallback and cleanup on next encode.
  private val KEY_DEFAULT_REST_SECONDS = intPreferencesKey("default_rest_seconds")
  private val KEY_VIBRATE_ENABLED = booleanPreferencesKey("vibrate_enabled")
  private val KEY_AGE = intPreferencesKey("age")
  private val KEY_SEX = stringPreferencesKey("sex")
  private val KEY_STICK_FIGURE_MODE = booleanPreferencesKey("stick_figure_mode")
  private val KEY_ACTIVE_BRANCH_ID = stringPreferencesKey("active_branch_id")
  private val KEY_NONAGON_TARGET_SHARES = stringPreferencesKey("nonagon_target_shares_json")
  private val KEY_SUB_REGION_TARGET_SHARES = stringPreferencesKey("sub_region_target_shares_json")
  private val KEY_LAST_CATCHUP_LOCAL_DATE = stringPreferencesKey("last_catchup_local_date")
  private val KEY_UNVIEWED_REWIND_SEASON_ID = stringPreferencesKey("unviewed_rewind_season_id")
  private val KEY_PENDING_INJURY_CHECKIN_IDS = stringSetPreferencesKey("pending_injury_checkin_ids")
  private val KEY_LAST_EXPORT_AT_UTC = longPreferencesKey("last_export_at_utc")
  private val KEY_EFFECTIVE_STREAK_RAW = doublePreferencesKey("effective_streak_raw")
  private val KEY_CONSECUTIVE_MISSED_DAYS = intPreferencesKey("consecutive_missed_days")
  private val KEY_LAYOFF_REENTRY_START_DATE = stringPreferencesKey("layoff_reentry_start_local_date")

  fun decode(prefs: Preferences): UserPreferences {
    val rawVibratePattern = prefs.getEnumOrDefault(KEY_VIBRATE_PATTERN, defaults.vibratePattern)
    val vibratePattern =
      if (prefs[KEY_VIBRATE_ENABLED] == false && rawVibratePattern != VibratePattern.NONE) {
        VibratePattern.NONE
      } else {
        rawVibratePattern
      }
    val playerVisualMode =
      prefs.getEnumOrNull<PlayerVisualMode>(KEY_PLAYER_VISUAL_MODE)
        ?: if (prefs[KEY_STICK_FIGURE_MODE] == true) {
          PlayerVisualMode.STICK
        } else {
          defaults.playerVisualMode
        }
    return UserPreferences(
      unitSystem = prefs.getEnumOrDefault(KEY_UNIT_SYSTEM, defaults.unitSystem),
      weekStartDay = prefs.getEnumOrDefault(KEY_WEEK_START_DAY, defaults.weekStartDay),
      vibratePattern = vibratePattern,
      vibrateIntensity = prefs.getEnumOrDefault(KEY_VIBRATE_INTENSITY, defaults.vibrateIntensity),
      chimeSound = prefs.getEnumOrDefault(KEY_CHIME_SOUND, defaults.chimeSound),
      chimeVolume = prefs[KEY_CHIME_VOLUME] ?: defaults.chimeVolume,
      playerVisualMode = playerVisualMode,
      activeBranchId = prefs[KEY_ACTIVE_BRANCH_ID],
      nonagonTargetSharesMap = prefs.decodeJsonOrDefault(
        key = KEY_NONAGON_TARGET_SHARES,
        default = defaults.nonagonTargetSharesMap,
      ),
      subRegionTargetSharesMap = prefs.decodeJsonOrDefault(
        key = KEY_SUB_REGION_TARGET_SHARES,
        default = defaults.subRegionTargetSharesMap,
      ),
      lastCatchupLocalDate = prefs.getLocalDateOrNull(KEY_LAST_CATCHUP_LOCAL_DATE),
      unviewedRewindSeasonId = prefs.getSeasonIdOrNull(KEY_UNVIEWED_REWIND_SEASON_ID),
      pendingInjuryCheckinIds = prefs[KEY_PENDING_INJURY_CHECKIN_IDS] ?: defaults.pendingInjuryCheckinIds,
      lastExportAtUtc = prefs[KEY_LAST_EXPORT_AT_UTC],
      effectiveStreakRaw = prefs[KEY_EFFECTIVE_STREAK_RAW] ?: defaults.effectiveStreakRaw,
      consecutiveMissedDays = prefs[KEY_CONSECUTIVE_MISSED_DAYS] ?: defaults.consecutiveMissedDays,
      layoffReentryStartLocalDate = prefs.getLocalDateOrNull(KEY_LAYOFF_REENTRY_START_DATE),
    )
  }

  fun encode(value: UserPreferences, out: MutablePreferences) {
    out[KEY_UNIT_SYSTEM] = value.unitSystem.name
    out[KEY_WEEK_START_DAY] = value.weekStartDay.name
    out[KEY_VIBRATE_PATTERN] = value.vibratePattern.name
    out[KEY_VIBRATE_INTENSITY] = value.vibrateIntensity.name
    out[KEY_CHIME_SOUND] = value.chimeSound.name
    out[KEY_CHIME_VOLUME] = value.chimeVolume
    out[KEY_PLAYER_VISUAL_MODE] = value.playerVisualMode.name
    out.remove(KEY_DEFAULT_REST_SECONDS)
    out.remove(KEY_VIBRATE_ENABLED)
    out.remove(KEY_AGE)
    out.remove(KEY_SEX)
    out.remove(KEY_STICK_FIGURE_MODE)
    out.setOrRemove(KEY_ACTIVE_BRANCH_ID, value.activeBranchId)
    out[KEY_NONAGON_TARGET_SHARES] = json.encodeToString(value.nonagonTargetSharesMap)
    out[KEY_SUB_REGION_TARGET_SHARES] = json.encodeToString(value.subRegionTargetSharesMap)
    out.setOrRemove(KEY_LAST_CATCHUP_LOCAL_DATE, value.lastCatchupLocalDate?.toString())
    out.setOrRemove(KEY_UNVIEWED_REWIND_SEASON_ID, value.unviewedRewindSeasonId?.value)
    out[KEY_PENDING_INJURY_CHECKIN_IDS] = value.pendingInjuryCheckinIds
    out.setOrRemove(KEY_LAST_EXPORT_AT_UTC, value.lastExportAtUtc)
    out[KEY_EFFECTIVE_STREAK_RAW] = value.effectiveStreakRaw
    out[KEY_CONSECUTIVE_MISSED_DAYS] = value.consecutiveMissedDays
    out.setOrRemove(KEY_LAYOFF_REENTRY_START_DATE, value.layoffReentryStartLocalDate?.toString())
  }

  private fun <T> MutablePreferences.setOrRemove(key: Preferences.Key<T>, value: T?) {
    if (value == null) remove(key) else this[key] = value
  }

  private inline fun <reified T : Enum<T>> Preferences.getEnumOrDefault(
    key: Preferences.Key<String>,
    default: T,
  ): T = getEnumOrNull<T>(key) ?: default

  private inline fun <reified T : Enum<T>> Preferences.getEnumOrNull(
    key: Preferences.Key<String>,
  ): T? {
    val raw = this[key] ?: return null
    return enumValues<T>().firstOrNull { it.name == raw }
  }

  private fun Preferences.getLocalDateOrNull(key: Preferences.Key<String>): LocalDate? =
    this[key]?.let { raw -> runCatching { LocalDate.parse(raw) }.getOrNull() }

  private fun Preferences.getSeasonIdOrNull(key: Preferences.Key<String>): SeasonId? =
    this[key]?.let { raw -> runCatching { SeasonId.parse(raw) }.getOrNull() }

  private inline fun <reified T> Preferences.decodeJsonOrDefault(
    key: Preferences.Key<String>,
    default: T,
  ): T {
    val raw = this[key] ?: return default
    return runCatching { json.decodeFromString<T>(raw) }.getOrDefault(default)
  }
}
