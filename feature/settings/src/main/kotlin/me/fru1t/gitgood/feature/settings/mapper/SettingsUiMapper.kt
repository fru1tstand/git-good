package me.fru1t.gitgood.feature.settings.mapper

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.model.BiologicalSex
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.VibrateIntensity
import me.fru1t.gitgood.core.model.VibratePattern
import me.fru1t.gitgood.feature.settings.contract.NotificationPermissionStatus

/** Pure formatting and error-mapping helpers for View 30 (Settings). */
object SettingsUiMapper {

  private val timestampFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)

  fun formatUtcTimestamp(epochMillis: Long, zoneId: String): String {
    val zone = runCatching { ZoneId.of(zoneId) }.getOrDefault(ZoneId.of("UTC"))
    return Instant.ofEpochMilli(epochMillis).atZone(zone).format(timestampFormatter)
  }

  fun formatLastExportLabel(lastExportAtUtc: Long?, zoneId: String): String =
    if (lastExportAtUtc == null) {
      "Never exported"
    } else {
      "Last exported: ${formatUtcTimestamp(lastExportAtUtc, zoneId)}"
    }

  fun suggestedExportFilename(localDate: LocalDate): String =
    "gitgood-backup-$localDate.json"

  fun unitSystemLabel(unitSystem: UnitSystem): String = when (unitSystem) {
    UnitSystem.IMPERIAL -> "Imperial (lb / mi)"
    UnitSystem.METRIC -> "Metric (kg / km)"
  }

  fun dayOfWeekLabel(day: DayOfWeek): String =
    day.getDisplayName(TextStyle.FULL, Locale.US)

  fun vibratePatternLabel(pattern: VibratePattern): String = when (pattern) {
    VibratePattern.SINGLE -> "Single"
    VibratePattern.DOUBLE -> "Double"
    VibratePattern.TRIPLE -> "Triple"
    VibratePattern.PULSE -> "Pulse"
  }

  fun vibrateIntensityLabel(intensity: VibrateIntensity): String = when (intensity) {
    VibrateIntensity.LIGHT -> "Light"
    VibrateIntensity.MEDIUM -> "Medium"
    VibrateIntensity.STRONG -> "Strong"
  }

  fun chimeSoundLabel(sound: ChimeSound): String = when (sound) {
    ChimeSound.DEFAULT_CHIME -> "Default Chime"
    ChimeSound.BELL -> "Bell"
    ChimeSound.BEEP -> "Beep"
    ChimeSound.SOFT_TONE -> "Soft Tone"
    ChimeSound.NONE -> "None"
  }

  fun biologicalSexLabel(sex: BiologicalSex): String = when (sex) {
    BiologicalSex.MALE -> "Male"
    BiologicalSex.FEMALE -> "Female"
    BiologicalSex.UNSPECIFIED -> "Unspecified"
  }

  fun notificationStatusLabel(status: NotificationPermissionStatus): String = when (status) {
    NotificationPermissionStatus.UNKNOWN -> "Notifications: Checking..."
    NotificationPermissionStatus.NOT_REQUIRED -> "Notifications: Enabled (API < 33)"
    NotificationPermissionStatus.GRANTED -> "Notifications: Allowed"
    NotificationPermissionStatus.DENIED ->
      "Notifications: Denied (timers remain active in-app without system alerts)"
  }

  fun formatAppError(error: AppError): String = when (error) {
    is AppError.ValidationError -> "${error.field}: ${error.reason}"
    is AppError.InvariantBlocked -> error.reason
    is AppError.Conflict -> error.details
    AppError.Offline -> "No network connection. Local Planner remains active."
    AppError.AuthUnconfigured -> "Gemini API key is not configured."
    AppError.AuthInvalid -> "Invalid Gemini API key. Check your key and try again."
    AppError.RateLimited -> "Gemini rate limit reached. Try again in a moment."
    AppError.Timeout20s -> "Gemini request timed out after 20 seconds."
    is AppError.SchemaInvalid -> "Invalid data format: ${error.details}"
    is AppError.StorageCorrupt -> "Backup file is corrupted or unreadable: ${error.details}"
    is AppError.UnsupportedSchemaVersion ->
      "Unsupported backup schema v${error.found} (app supports up to v${error.maxSupported}). Update the app before restoring."
    is AppError.NotFound -> "${error.entity} (${error.id}) not found."
  }
}
