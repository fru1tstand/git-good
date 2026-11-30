package me.fru1t.gitgood.core.contracts.datalab

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType

/** Read-only status of automatic Layoff Re-Entry (`>= 42d` idle or `>= 42d` Vacation). */
@Serializable
data class LayoffReentryStatus(
  val isActive: Boolean = false,
  val qualifyingIdleDays: Int = 0,
  val reentryRampDaysRemaining: Int = 0,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val reentryStartLocalDate: LocalDate? = null,
)

/** Complete state driving the Recovery Window Manager (`View 25`). */
@Serializable
data class RecoveryManagerState(
  val activeWindows: List<RecoveryWindow> = emptyList(),
  val pastWindows: List<RecoveryWindow> = emptyList(),
  val layoffReentry: LayoffReentryStatus = LayoffReentryStatus(),
  val pendingCheckinWindowIds: Set<String> = emptySet(),
)

/** Draft payload for creating or editing a Deload, Injury, or Vacation [RecoveryWindow]. */
@Serializable
data class RecoveryWindowDraft(
  val id: String? = null,
  val type: RecoveryWindowType,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val startLocalDate: LocalDate,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val endLocalDate: LocalDate? = null,
  val targetMuscleIds: Set<MajorMuscleGroup> = emptySet(),
  val targetExerciseIds: Set<String> = emptySet(),
  val checkin14dEnabled: Boolean = true,
  val note: String? = null,
)

/** Manages Deload, Injury/Tweak, and Vacation windows and triggers forward derived cache recomputation (`View 25`). */
interface ManageRecoveryUseCase {
  fun observeState(): Flow<RecoveryManagerState>

  suspend fun saveWindow(draft: RecoveryWindowDraft): AppResult<Unit>

  suspend fun endWindowNow(windowId: String): AppResult<Unit>

  suspend fun deleteWindow(windowId: String): AppResult<Unit>

  suspend fun acknowledgeInjuryCheckin(windowId: String): AppResult<Unit>
}
