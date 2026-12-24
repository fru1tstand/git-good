package me.fru1t.gitgood.core.ui.components

import me.fru1t.gitgood.core.model.MajorMuscleGroup

/**
 * Six UI-level major lifting muscle groups shown on TodayHub flanking badges and the
 * Vibes `Pick Muscles` grid.
 *
 * Preserves all 9 canonical [MajorMuscleGroup]s in `:core:model`/engines/DB while rolling
 * `BICEPS`, `TRICEPS`, and `FOREARMS` under `ARMS` for high-level picking and HUD rollups.
 */
enum class MajorLiftingMuscle(
  val displayName: String,
  val iconMuscle: MajorMuscleGroup,
  val memberMuscles: List<MajorMuscleGroup>,
  val stageSlots: List<MajorMuscleGroup>,
) {
  CHEST(
    displayName = "Chest",
    iconMuscle = MajorMuscleGroup.CHEST,
    memberMuscles = listOf(MajorMuscleGroup.CHEST),
    stageSlots = listOf(MajorMuscleGroup.CHEST),
  ),
  BACK(
    displayName = "Back",
    iconMuscle = MajorMuscleGroup.BACK,
    memberMuscles = listOf(MajorMuscleGroup.BACK),
    stageSlots = listOf(MajorMuscleGroup.BACK),
  ),
  LEGS(
    displayName = "Legs",
    iconMuscle = MajorMuscleGroup.LEGS,
    memberMuscles = listOf(MajorMuscleGroup.LEGS),
    stageSlots = listOf(MajorMuscleGroup.LEGS),
  ),
  SHOULDERS(
    displayName = "Shoulders",
    iconMuscle = MajorMuscleGroup.SHOULDERS,
    memberMuscles = listOf(MajorMuscleGroup.SHOULDERS),
    stageSlots = listOf(MajorMuscleGroup.SHOULDERS),
  ),
  ARMS(
    displayName = "Arms",
    iconMuscle = MajorMuscleGroup.BICEPS,
    memberMuscles = listOf(
      MajorMuscleGroup.BICEPS,
      MajorMuscleGroup.TRICEPS,
      MajorMuscleGroup.FOREARMS,
    ),
    stageSlots = listOf(MajorMuscleGroup.BICEPS, MajorMuscleGroup.TRICEPS),
  ),
  CORE(
    displayName = "Core",
    iconMuscle = MajorMuscleGroup.CORE,
    memberMuscles = listOf(MajorMuscleGroup.CORE),
    stageSlots = listOf(MajorMuscleGroup.CORE),
  ),
}

/**
 * UI-level muscle filter pills for the Workouts tab (`All` + 7 categories), aligning `Arms`
 * with [MajorLiftingMuscle.ARMS] while retaining `Cardio` filtering.
 */
enum class WorkoutFilterMuscle(
  val displayName: String,
  val matchingMuscles: Set<MajorMuscleGroup>,
) {
  CHEST("Chest", setOf(MajorMuscleGroup.CHEST)),
  BACK("Back", setOf(MajorMuscleGroup.BACK)),
  LEGS("Legs", setOf(MajorMuscleGroup.LEGS)),
  SHOULDERS("Shoulders", setOf(MajorMuscleGroup.SHOULDERS)),
  ARMS("Arms", setOf(MajorMuscleGroup.BICEPS, MajorMuscleGroup.TRICEPS, MajorMuscleGroup.FOREARMS)),
  CORE("Core", setOf(MajorMuscleGroup.CORE)),
  CARDIO("Cardio", setOf(MajorMuscleGroup.CARDIO)),
}
