package me.fru1t.gitgood.core.contracts.history

import java.time.LocalDate
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.debrief.LevelUpEvent
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.WorkoutSentiment

/** Amended or newly added set payload submitted during `git commit --amend` (`View 22`). */
@Serializable
data class AmendSetDraft(
  val existingSetId: String? = null,
  val exerciseVersionId: String,
  val pinnedTupleKey: String = "",
  val pinnedValues: Map<MetricDimension, Double> = emptyMap(),
  val rawAnchor: Double,
  val rawReactive: Int,
  val isUnilateralSplit: Boolean = false,
  val actualReactiveLeft: Int? = null,
  val actualReactiveRight: Int? = null,
  val stationSnapshot: StationSnapshot,
  val attributes: SetAttributes = SetAttributes(),
  val note: String? = null,
  val completedAtUtc: Long? = null,
)

/** Amended or newly added exercise payload submitted during `git commit --amend`. */
@Serializable
data class AmendExerciseDraft(
  val existingCommitExerciseId: String? = null,
  val exerciseId: String,
  val exerciseVersionId: String,
  val canonicalNameSnapshot: String,
  val customSectionTitle: String? = null,
  val restSecondsUsed: Int = 120,
  val rirFeedback: RirFeedback? = null,
  val isCutShort: Boolean = false,
  val wasSwapped: Boolean = false,
  val sets: List<AmendSetDraft>,
)

/** Amended section payload (standalone exercise or superset) inside an [AmendSegmentPatch]. */
@Serializable
data class AmendSectionDraft(
  val existingSectionId: String? = null,
  val isSupersetGroup: Boolean = false,
  val exercises: List<AmendExerciseDraft>,
)

/** Segment-level patch submitted inside an [AmendPatch]. */
@Serializable
data class AmendSegmentPatch(
  val segmentId: String,
  val overallSentiment: WorkoutSentiment? = null,
  val debriefNote: String? = null,
  val sections: List<AmendSectionDraft>,
)

/** Complete replacement patch for `git commit --amend` (`View 22`). */
@Serializable
data class AmendPatch(
  val commitNote: String? = null,
  val segments: List<AmendSegmentPatch>,
)

/** Atomic receipt returned after amending a finalized [Commit]. */
@Serializable
data class AmendReceipt(
  val commitId: String,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val seasonId: SeasonId,
  val isClosedSeason: Boolean,
  val xpDeltaTotal: Int,
  val cycleStateRecalculated: Boolean = false,
  val levelUps: List<LevelUpEvent> = emptyList(),
  val updatedLifetimeAthleteLevel: Int = 1,
  val updatedSeasonalAthleteLevel: Int? = null,
)

/**
 * Rewrites a finalized commit's sets/notes/attributes (`git commit --amend`), appends delta
 * ledger entries (honoring closed-season Lifetime-only rules), updates cycle state if eligible,
 * and triggers deterministic forward cache recomputation.
 */
interface AmendCommitUseCase {
  suspend fun amend(
    commitId: String,
    patch: AmendPatch,
  ): AppResult<AmendReceipt>
}

/** Atomic receipt returned after hard-deleting a [Commit]. */
@Serializable
data class DeleteReceipt(
  val commitId: String,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val seasonId: SeasonId,
  val isClosedSeason: Boolean,
  val xpDeltaTotal: Int,
  val cycleStateRecalculated: Boolean = false,
  val updatedLifetimeAthleteLevel: Int = 1,
  val updatedSeasonalAthleteLevel: Int? = null,
)

/**
 * Hard-deletes a commit and its child hierarchy while appending reversing ledger deltas
 * (preserving ledger audit refs and `PredictionTelemetry`) and recomputing derived caches forward.
 */
interface DeleteCommitUseCase {
  suspend fun deleteHard(commitId: String): AppResult<DeleteReceipt>
}
