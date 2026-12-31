package me.fru1t.gitgood.core.contracts.workout

import java.time.LocalDate
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer
import me.fru1t.gitgood.core.model.MuscleId
import me.fru1t.gitgood.core.model.OriginType

/** Origin payload describing how a new active workout [Draft] is instantiated. */
@Serializable
sealed interface LaunchSource {
  @Serializable
  data class FromTemplate(
    val templateId: String,
    val branchId: String? = null,
  ) : LaunchSource

  @Serializable
  data object BlankSlate : LaunchSource

  @Serializable
  data class FromPlan(
    val planProposal: WorkoutPlanProposal,
    val originType: OriginType,
  ) : LaunchSource

  @Serializable
  data class FromCopyCommit(
    val commitId: String,
  ) : LaunchSource

  @Serializable
  data class FromMuscles(
    val muscleIds: List<MuscleId>,
    val targetWorkingSetsPerSlot: Int = 3,
  ) : LaunchSource
}

/**
 * Instantiates a new active workout draft, auto-finalizing any lingering `PENDING_DEBRIEF` segment
 * first to preserve chronological calibration and XP integrity.
 */
interface StartDraftUseCase {
  suspend fun start(
    source: LaunchSource,
    effortSlider: Int = EffortLevelSpec.DEFAULT,
  ): AppResult<String>
}

/** Reference to a newly persisted `PENDING_DEBRIEF` commit segment awaiting debrief completion. */
@Serializable
data class PendingDebriefRef(
  val commitId: String,
  val segmentId: String,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val originType: OriginType,
)

/**
 * Persists the active draft as a raw `PENDING_DEBRIEF` commit segment (`0 XP` written yet),
 * stops the foreground timer service, and returns [PendingDebriefRef] for View 12.
 */
interface FinishWorkoutUseCase {
  suspend fun finish(): AppResult<PendingDebriefRef>
}

/** User action selected on View 2 (Stale Draft Resolution Modal) when inactivity exceeds 18h. */
@Serializable
enum class StaleAction {
  COMMIT_LOGGED_AND_COPY_REMAINING,
  COMMIT_LOGGED_ONLY,
  CARRY_FORWARD_PLAN,
  DISCARD,
}

/** Result of resolving a stale workout draft. */
@Serializable
sealed interface StaleResolution {
  @Serializable
  data class CommittedWithDebrief(
    val pendingDebrief: PendingDebriefRef,
    val copiedDraftId: String? = null,
  ) : StaleResolution

  @Serializable
  data class CarriedForward(
    val draftId: String,
  ) : StaleResolution

  @Serializable
  data object Discarded : StaleResolution
}

/** Resolves a stale draft (`> 18h` inactive) atomically per View 2 rules. */
interface ResolveStaleDraftUseCase {
  suspend fun resolve(
    draftId: String,
    action: StaleAction,
  ): AppResult<StaleResolution>
}
