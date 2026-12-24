package me.fru1t.gitgood.core.ui.components

import me.fru1t.gitgood.core.model.MajorMuscleGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MajorLiftingMuscleTest {

  @Test
  fun majorLiftingMuscles_exposeSixGroupsWithArmsRollup() {
    assertEquals(
      listOf(
        MajorLiftingMuscle.CHEST,
        MajorLiftingMuscle.BACK,
        MajorLiftingMuscle.LEGS,
        MajorLiftingMuscle.SHOULDERS,
        MajorLiftingMuscle.ARMS,
        MajorLiftingMuscle.CORE,
      ),
      MajorLiftingMuscle.entries,
    )
    assertEquals("Arms", MajorLiftingMuscle.ARMS.displayName)
    assertEquals(MajorMuscleGroup.BICEPS, MajorLiftingMuscle.ARMS.iconMuscle)
    assertEquals(
      listOf(MajorMuscleGroup.BICEPS, MajorMuscleGroup.TRICEPS, MajorMuscleGroup.FOREARMS),
      MajorLiftingMuscle.ARMS.memberMuscles,
    )
    assertEquals(
      listOf(MajorMuscleGroup.BICEPS, MajorMuscleGroup.TRICEPS),
      MajorLiftingMuscle.ARMS.stageSlots,
    )
    MajorLiftingMuscle.entries.forEach { entry ->
      assertTrue(entry.displayName.isNotBlank())
      assertTrue(entry.memberMuscles.isNotEmpty())
      assertTrue(entry.memberMuscles.containsAll(entry.stageSlots))
    }
  }

  @Test
  fun workoutFilterMuscles_coverAllNineCanonicalMusclesWithoutOverlap() {
    assertEquals(
      listOf(
        WorkoutFilterMuscle.CHEST,
        WorkoutFilterMuscle.BACK,
        WorkoutFilterMuscle.LEGS,
        WorkoutFilterMuscle.SHOULDERS,
        WorkoutFilterMuscle.ARMS,
        WorkoutFilterMuscle.CORE,
        WorkoutFilterMuscle.CARDIO,
      ),
      WorkoutFilterMuscle.entries,
    )
    assertEquals(
      setOf(MajorMuscleGroup.BICEPS, MajorMuscleGroup.TRICEPS, MajorMuscleGroup.FOREARMS),
      WorkoutFilterMuscle.ARMS.matchingMuscles,
    )
    val covered = WorkoutFilterMuscle.entries.flatMap { it.matchingMuscles }
    assertEquals(MajorMuscleGroup.entries.size, covered.size)
    assertEquals(MajorMuscleGroup.entries.toSet(), covered.toSet())
  }
}
