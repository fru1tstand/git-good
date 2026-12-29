package me.fru1t.gitgood.core.contracts.nav

import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion

/**
 * `SavedStateHandle` result keys used for cross-feature modal return values.
 */
object NavResultKeys {
  const val RESULT_SELECTED_EXERCISE_ID = "result_selected_exercise_id"
  const val RESULT_SELECTED_MUSCLE_SLOT = "result_selected_muscle_slot"
  const val RESULT_SELECTED_FAMILY_SLOT = "selected_family_slot"
  const val RESULT_CREATED_EXERCISE_ID = "result_created_exercise_id"
  const val RESULT_SELECTED_STATION_SNAPSHOT = "result_selected_station_snapshot"
  const val RESULT_PICKED_COMMIT_ID = "result_picked_commit_id"
  const val RESULT_BODYWEIGHT_SAVED = "result_bodyweight_saved"
  const val RESULT_BODYWEIGHT_CHECKIN_XP = "result_bodyweight_checkin_xp"
  const val RESULT_SAVED_TEMPLATE_ID = "result_saved_template_id"
}

/**
 * Serialized muscle-slot selection returned via [NavResultKeys.RESULT_SELECTED_MUSCLE_SLOT]
 * when inserting an auto-filling slot from the Exercise Selector inside Template Builder.
 */
@Serializable
data class SelectedMuscleSlotResult(
  val majorMuscle: MajorMuscleGroup,
  val subRegion: MuscleSubRegion? = null,
  val movementVerb: MovementVerb? = null,
)
