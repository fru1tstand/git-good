package me.fru1t.gitgood.core.contracts.workout

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.Draft
import me.fru1t.gitgood.core.model.DraftExercise
import me.fru1t.gitgood.core.model.DraftMuscleSlot
import me.fru1t.gitgood.core.model.DraftSection
import me.fru1t.gitgood.core.model.DraftSet

/** Draft exercise bundled with its ordered staged/completed [DraftSet] rows. */
@Serializable
data class DraftExerciseAggregate(
  val exercise: DraftExercise,
  val sets: List<DraftSet>,
)

/** Draft section (standalone exercise or merged superset group) bundled with its exercises. */
@Serializable
data class DraftSectionAggregate(
  val section: DraftSection,
  val exercises: List<DraftExerciseAggregate>,
)

/** Complete active workout draft tree persisted atomically in Room (at most 1 active draft). */
@Serializable
data class DraftAggregate(
  val draft: Draft,
  val sections: List<DraftSectionAggregate>,
  val muscleSlots: List<DraftMuscleSlot> = emptyList(),
)

/** Pure persistence port for the active workout draft tree (zero business math). */
interface DraftStore {
  fun observeActiveDraft(): Flow<DraftAggregate?>
  suspend fun getActiveDraft(): DraftAggregate?
  suspend fun upsertDraft(draft: DraftAggregate)
  suspend fun deleteDraft(draftId: String)
}
