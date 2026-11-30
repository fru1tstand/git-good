package me.fru1t.gitgood.core.domain.analytics

import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.datalab.LayoffReentryStatus
import me.fru1t.gitgood.core.contracts.datalab.ManageRecoveryUseCase
import me.fru1t.gitgood.core.contracts.datalab.RecomputeDerivedCacheUseCase
import me.fru1t.gitgood.core.contracts.datalab.RecoveryManagerState
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.datalab.RecoveryWindowDraft
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Manages Deload, Injury/Tweak, and Vacation [RecoveryWindow] lifecycles and triggers forward
 * derived cache recomputation (`View 25`).
 */
class ManageRecoveryUseCaseImpl @Inject constructor(
  private val recoveryStore: RecoveryStore,
  private val preferencesStore: PreferencesStore,
  private val recomputeDerivedCacheUseCase: RecomputeDerivedCacheUseCase,
  private val clockProvider: ClockProvider,
) : ManageRecoveryUseCase {

  private val config: XpEconomyConfig = XpEconomyConfig.Default

  override fun observeState(): Flow<RecoveryManagerState> {
    val today = clockProvider.currentLocalDate()
    return combine(
      recoveryStore.observeAllWindows(),
      preferencesStore.observePreferences(),
    ) { allWindows, prefs ->
      val active = mutableListOf<RecoveryWindow>()
      val past = mutableListOf<RecoveryWindow>()
      for (w in allWindows) {
        if (w.endLocalDate != null && w.endLocalDate!!.isBefore(today)) {
          past += w
        } else {
          active += w
        }
      }

      val layoffStart = prefs.layoffReentryStartLocalDate
      val layoffStatus = if (layoffStart != null) {
        val elapsed = ChronoUnit.DAYS.between(layoffStart, today).toInt()
        if (elapsed in 0 until config.layoffRampDays) {
          LayoffReentryStatus(
            isActive = true,
            qualifyingIdleDays = prefs.consecutiveMissedDays.coerceAtLeast(config.layoffThresholdDays),
            reentryRampDaysRemaining = config.layoffRampDays - elapsed,
            reentryStartLocalDate = layoffStart,
          )
        } else {
          LayoffReentryStatus()
        }
      } else if (prefs.consecutiveMissedDays >= config.layoffThresholdDays) {
        LayoffReentryStatus(
          isActive = true,
          qualifyingIdleDays = prefs.consecutiveMissedDays,
          reentryRampDaysRemaining = config.layoffRampDays,
          reentryStartLocalDate = null,
        )
      } else {
        LayoffReentryStatus()
      }

      RecoveryManagerState(
        activeWindows = active,
        pastWindows = past,
        layoffReentry = layoffStatus,
        pendingCheckinWindowIds = prefs.pendingInjuryCheckinIds,
      )
    }
  }

  override suspend fun saveWindow(draft: RecoveryWindowDraft): AppResult<Unit> {
    val today = clockProvider.currentLocalDate()

    if (draft.endLocalDate != null && draft.endLocalDate!!.isBefore(draft.startLocalDate)) {
      return AppResult.Err(
        AppError.ValidationError("endLocalDate", "End date must not be before start date."),
      )
    }

    when (draft.type) {
      RecoveryWindowType.VACATION -> {
        val minStart = today.minusDays(MAX_RETROACTIVE_VACATION_DAYS)
        if (draft.startLocalDate.isBefore(minStart)) {
          return AppResult.Err(
            AppError.ValidationError(
              "startLocalDate",
              "Vacation start date cannot be more than $MAX_RETROACTIVE_VACATION_DAYS days prior to today.",
            ),
          )
        }
        if (draft.endLocalDate == null) {
          return AppResult.Err(
            AppError.ValidationError("endLocalDate", "Vacation window requires an explicit end date."),
          )
        }
      }
      RecoveryWindowType.INJURY -> {
        if (draft.targetMuscleIds.isEmpty() && draft.targetExerciseIds.isEmpty()) {
          return AppResult.Err(
            AppError.ValidationError(
              "targets",
              "Injury window must target at least one muscle group or exercise.",
            ),
          )
        }
      }
      RecoveryWindowType.DELOAD -> Unit
    }

    val existing = if (draft.id != null) {
      recoveryStore.observeAllWindows().first().firstOrNull { it.id == draft.id }
    } else {
      null
    }

    val resolvedEndDate = if (draft.type == RecoveryWindowType.DELOAD && draft.endLocalDate == null) {
      draft.startLocalDate.plusDays((config.deloadDefaultDurationDays - 1).toLong())
    } else {
      draft.endLocalDate
    }
    val windowId = draft.id ?: "rec_${draft.type.name.lowercase()}_${clockProvider.nowUtcMillis()}"
    val window = RecoveryWindow(
      id = windowId,
      type = draft.type,
      startLocalDate = draft.startLocalDate,
      endLocalDate = resolvedEndDate,
      targetMuscleIds = draft.targetMuscleIds,
      targetExerciseIds = draft.targetExerciseIds,
      checkin14dEnabled = draft.checkin14dEnabled,
      lastCheckinAcknowledgedLocalDate = existing?.lastCheckinAcknowledgedLocalDate,
      note = draft.note,
    )

    recoveryStore.upsertWindow(window)
    val recomputeFrom = if (existing != null && existing.startLocalDate.isBefore(window.startLocalDate)) {
      existing.startLocalDate
    } else {
      window.startLocalDate
    }
    recomputeDerivedCacheUseCase.recomputeFrom(recomputeFrom)
    return AppResult.Ok(Unit)
  }

  override suspend fun endWindowNow(windowId: String): AppResult<Unit> {
    val existing = recoveryStore.observeAllWindows().first().firstOrNull { it.id == windowId }
      ?: return AppResult.Err(AppError.NotFound("RecoveryWindow", windowId))

    val today = clockProvider.currentLocalDate()
    val endedDate = today.minusDays(1)
    recoveryStore.upsertWindow(existing.copy(endLocalDate = endedDate))
    preferencesStore.updatePreferences { prefs ->
      if (windowId in prefs.pendingInjuryCheckinIds) {
        prefs.copy(pendingInjuryCheckinIds = prefs.pendingInjuryCheckinIds - windowId)
      } else {
        prefs
      }
    }
    recomputeDerivedCacheUseCase.recomputeFrom(existing.startLocalDate)
    return AppResult.Ok(Unit)
  }

  override suspend fun deleteWindow(windowId: String): AppResult<Unit> {
    val existing = recoveryStore.observeAllWindows().first().firstOrNull { it.id == windowId }
      ?: return AppResult.Err(AppError.NotFound("RecoveryWindow", windowId))

    recoveryStore.deleteWindow(windowId)
    preferencesStore.updatePreferences { prefs ->
      if (windowId in prefs.pendingInjuryCheckinIds) {
        prefs.copy(pendingInjuryCheckinIds = prefs.pendingInjuryCheckinIds - windowId)
      } else {
        prefs
      }
    }
    recomputeDerivedCacheUseCase.recomputeFrom(existing.startLocalDate)
    return AppResult.Ok(Unit)
  }

  override suspend fun acknowledgeInjuryCheckin(windowId: String): AppResult<Unit> {
    recoveryStore.observeAllWindows().first().firstOrNull { it.id == windowId }
      ?: return AppResult.Err(AppError.NotFound("RecoveryWindow", windowId))

    val today = clockProvider.currentLocalDate()
    recoveryStore.acknowledgeInjuryCheckin(windowId, today)
    preferencesStore.updatePreferences { prefs ->
      prefs.copy(pendingInjuryCheckinIds = prefs.pendingInjuryCheckinIds - windowId)
    }
    return AppResult.Ok(Unit)
  }

  private companion object {
    const val MAX_RETROACTIVE_VACATION_DAYS = 7L
  }
}
