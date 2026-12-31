package me.fru1t.gitgood.core.contracts.history

import java.time.LocalDate
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.debrief.FinalizedReceipt
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.WorkoutSentiment

/** Single staged set inside a retroactive past-workout draft (`View 23`). */
@Serializable
data class RetroSetDraft(
  val pinnedTupleKey: String = "",
  val pinnedValues: Map<MetricDimension, Double> = emptyMap(),
  val rawAnchor: Double,
  val rawReactive: Int,
  val isUnilateralSplit: Boolean = false,
  val actualReactiveLeft: Int? = null,
  val actualReactiveRight: Int? = null,
  val stationSnapshot: StationSnapshot,
  val attributes: SetAttributes = SetAttributes(),
)

/** Staged exercise entry inside a [RetroDraft]. */
@Serializable
data class RetroExerciseDraft(
  val exerciseId: String,
  val customSectionTitle: String? = null,
  val restSecondsUsed: Int = 120,
  val rirFeedback: RirFeedback? = null,
  val supersetGroupIndex: Int? = null,
  val sets: List<RetroSetDraft>,
)

/** Complete retroactive workout submission (`View 23`) committed and finalized immediately. */
@Serializable
data class RetroDraft(
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val startTimeMinutesOfDay: Int? = null,
  val elapsedDurationMinutes: Int? = null,
  val workoutTemplateId: String? = null,
  val branchId: String? = null,
  val effortSlider: Int = EffortLevelSpec.DEFAULT,
  val overallSentiment: WorkoutSentiment? = null,
  val note: String? = null,
  val exercises: List<RetroExerciseDraft>,
)

/**
 * Validates, commits, and immediately finalizes a retroactive workout (`originType = RETRO`),
 * enforcing closed-season Lifetime-only rules, prior-cycle protection, and forward cache rebuild.
 */
interface LogRetroWorkoutUseCase {
  suspend fun save(draft: RetroDraft): AppResult<FinalizedReceipt>
}

/**
 * Clones a finalized commit's ordered sections/exercises/sets into a new standalone active Draft
 * (`originType = COPY`, `workoutTemplateId = null`). Returns `CONFLICT` if a draft is active and
 * [discardExistingDraft] is false.
 */
interface CopyCommitToDraftUseCase {
  suspend fun copy(
    commitId: String,
    discardExistingDraft: Boolean = false,
  ): AppResult<String>
}
