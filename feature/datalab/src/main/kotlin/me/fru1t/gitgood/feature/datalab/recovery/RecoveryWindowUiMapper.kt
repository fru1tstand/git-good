package me.fru1t.gitgood.feature.datalab.recovery

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import me.fru1t.gitgood.core.contracts.datalab.LayoffReentryStatus
import me.fru1t.gitgood.core.contracts.datalab.RecoveryManagerState
import me.fru1t.gitgood.core.contracts.datalab.RecoveryWindowDraft
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Pure state mapper and form validator for View 25 (Recovery Window Manager). */
internal object RecoveryWindowUiMapper {

  const val MAX_RETROACTIVE_VACATION_DAYS = 7L

  fun map(
    state: RecoveryManagerState,
    today: LocalDate,
    focusCheckinWindowId: String?,
    editorForm: RecoveryWindowFormUi?,
    exercises: List<RecoveryExerciseOptionUi>,
  ): RecoveryManagerContentUi {
    val exerciseNamesById = exercises.associate { it.exerciseId to it.name }
    val activeItems = state.activeWindows.map { w ->
      mapItem(
        window = w,
        isActive = true,
        hasPendingCheckin = w.id in state.pendingCheckinWindowIds,
        isFocusedCheckin = focusCheckinWindowId != null && w.id == focusCheckinWindowId,
        exerciseNamesById = exerciseNamesById,
      )
    }
    val pastItems = state.pastWindows.map { w ->
      mapItem(
        window = w,
        isActive = false,
        hasPendingCheckin = false,
        isFocusedCheckin = false,
        exerciseNamesById = exerciseNamesById,
      )
    }
    val pendingCheckins = activeItems.filter { it.hasPendingCheckin }
    val focusedCheckin = focusCheckinWindowId?.let { id ->
      activeItems.firstOrNull { it.id == id }
    }

    return RecoveryManagerContentUi(
      layoffReentry = mapLayoff(state.layoffReentry),
      focusedCheckinWindow = focusedCheckin,
      pendingCheckinWindows = pendingCheckins,
      activeWindows = activeItems,
      pastWindows = pastItems,
      editorForm = editorForm?.let { validateForm(it, today) },
      availableExercises = exercises,
      minVacationStartDate = today.minusDays(MAX_RETROACTIVE_VACATION_DAYS),
    )
  }

  fun newFormForType(
    type: RecoveryWindowType,
    today: LocalDate,
  ): RecoveryWindowFormUi {
    val config = XpEconomyConfig.Default
    val defaultEnd = when (type) {
      RecoveryWindowType.DELOAD -> today.plusDays((config.deloadDefaultDurationDays - 1).toLong()).toString()
      RecoveryWindowType.INJURY -> ""
      RecoveryWindowType.VACATION -> today.plusDays(6).toString()
    }
    val base = RecoveryWindowFormUi(
      editingId = null,
      type = type,
      startDateText = today.toString(),
      endDateText = defaultEnd,
      checkin14dEnabled = type == RecoveryWindowType.INJURY,
    )
    return validateForm(base, today)
  }

  fun formFromExisting(
    window: RecoveryWindow,
    today: LocalDate,
  ): RecoveryWindowFormUi {
    val base = RecoveryWindowFormUi(
      editingId = window.id,
      type = window.type,
      startDateText = window.startLocalDate.toString(),
      endDateText = window.endLocalDate?.toString().orEmpty(),
      selectedMuscleIds = window.targetMuscleIds,
      selectedExerciseIds = window.targetExerciseIds,
      checkin14dEnabled = window.checkin14dEnabled,
      note = window.note.orEmpty(),
    )
    return validateForm(base, today)
  }

  fun validateForm(
    form: RecoveryWindowFormUi,
    today: LocalDate,
  ): RecoveryWindowFormUi {
    val parsedStart = parseIsoDate(form.startDateText)
    val parsedEnd = if (form.endDateText.isBlank()) null else parseIsoDate(form.endDateText)
    val minVacationStart = today.minusDays(MAX_RETROACTIVE_VACATION_DAYS)

    var startError: String? = if (parsedStart == null) {
      "Enter a valid start date (YYYY-MM-DD)."
    } else {
      null
    }
    var endError: String? = if (form.endDateText.isNotBlank() && parsedEnd == null) {
      "Enter a valid end date (YYYY-MM-DD)."
    } else {
      null
    }
    var clampedToMin: LocalDate? = null

    if (parsedStart != null && form.type == RecoveryWindowType.VACATION && parsedStart.isBefore(minVacationStart)) {
      startError = "Vacation start cannot be older than 7 days ago (min $minVacationStart)."
      clampedToMin = minVacationStart
    }

    if (form.type == RecoveryWindowType.VACATION && form.endDateText.isBlank()) {
      endError = "Vacation requires an explicit end date."
    } else if (parsedStart != null && parsedEnd != null && parsedEnd.isBefore(parsedStart)) {
      endError = "End date cannot be before start date."
    }

    val targetError = if (
      form.type == RecoveryWindowType.INJURY &&
      form.selectedMuscleIds.isEmpty() &&
      form.selectedExerciseIds.isEmpty()
    ) {
      "Select at least one affected muscle group or exercise."
    } else {
      null
    }

    val layoffWarningDays = if (
      form.type == RecoveryWindowType.VACATION &&
      parsedStart != null &&
      parsedEnd != null &&
      !parsedEnd.isBefore(parsedStart)
    ) {
      val durationDays = ChronoUnit.DAYS.between(parsedStart, parsedEnd).toInt() + 1
      if (durationDays >= XpEconomyConfig.Default.layoffThresholdDays) durationDays else null
    } else {
      null
    }

    val canSave = startError == null && endError == null && targetError == null
    return form.copy(
      startDateError = startError,
      endDateError = endError,
      targetError = targetError,
      vacationClampedToMinDate = clampedToMin,
      layoffWarningDays = layoffWarningDays,
      canSave = canSave,
    )
  }

  fun toDraft(form: RecoveryWindowFormUi): RecoveryWindowDraft? {
    val start = parseIsoDate(form.startDateText) ?: return null
    val end = if (form.endDateText.isBlank()) null else parseIsoDate(form.endDateText) ?: return null
    return RecoveryWindowDraft(
      id = form.editingId,
      type = form.type,
      startLocalDate = start,
      endLocalDate = end,
      targetMuscleIds = form.selectedMuscleIds,
      targetExerciseIds = form.selectedExerciseIds,
      checkin14dEnabled = form.checkin14dEnabled,
      note = form.note.trim().ifBlank { null },
    )
  }

  fun parseIsoDate(raw: String): LocalDate? =
    runCatching { LocalDate.parse(raw.trim()) }.getOrNull()

  private fun mapLayoff(status: LayoffReentryStatus): LayoffReentryCardUi {
    val summary = if (status.isActive) {
      "Automatic 14d re-entry ramp active (${status.reentryRampDaysRemaining}d remaining, " +
        "${status.qualifyingIdleDays}d qualifying absence). Read-only system window."
    } else {
      "Inactive — activates automatically after >= 42 idle days or >= 42d Vacation. Read-only."
    }
    return LayoffReentryCardUi(
      isActive = status.isActive,
      qualifyingIdleDays = status.qualifyingIdleDays,
      reentryRampDaysRemaining = status.reentryRampDaysRemaining,
      startDateLabel = status.reentryStartLocalDate?.toString(),
      summary = summary,
    )
  }

  private fun mapItem(
    window: RecoveryWindow,
    isActive: Boolean,
    hasPendingCheckin: Boolean,
    isFocusedCheckin: Boolean,
    exerciseNamesById: Map<String, String>,
  ): RecoveryWindowItemUi {
    val endLabel = window.endLocalDate?.toString() ?: "Open-ended"
    val scope = when (window.type) {
      RecoveryWindowType.DELOAD, RecoveryWindowType.VACATION -> "Whole Body"
      RecoveryWindowType.INJURY -> {
        val parts = buildList {
          if (window.targetMuscleIds.isNotEmpty()) {
            add(window.targetMuscleIds.joinToString(", ") { it.name })
          }
          if (window.targetExerciseIds.isNotEmpty()) {
            add(window.targetExerciseIds.joinToString(", ") { exerciseNamesById[it] ?: it })
          }
        }
        parts.joinToString(" · ").ifBlank { "Targeted" }
      }
    }
    val ruleSummary = when (window.type) {
      RecoveryWindowType.DELOAD ->
        "Holds baselines flat · -40% sets / -10% load · 50% completion · preserves streak"
      RecoveryWindowType.INJURY ->
        "Excludes flagged targets from baselines, overload & neglect · enables swap hints"
      RecoveryWindowType.VACATION ->
        "Freezes C_m/A_m decay & streak decay · >=42d triggers Layoff Re-Entry"
    }
    return RecoveryWindowItemUi(
      id = window.id,
      type = window.type,
      typeLabel = when (window.type) {
        RecoveryWindowType.DELOAD -> "Deload"
        RecoveryWindowType.INJURY -> "Injury / Tweak"
        RecoveryWindowType.VACATION -> "Vacation"
      },
      dateRangeLabel = "${window.startLocalDate} to $endLabel",
      scopeSummary = scope,
      ruleSummary = ruleSummary,
      note = window.note,
      isActive = isActive,
      hasPendingCheckin = hasPendingCheckin,
      isFocusedCheckin = isFocusedCheckin,
    )
  }
}
