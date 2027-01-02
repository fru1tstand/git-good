package me.fru1t.gitgood.core.ui.components

import me.fru1t.gitgood.core.model.MajorMuscleGroup
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutSummaryModelsTest {

  private val pushCard = WorkoutSummaryCardData(
    templateId = "tpl_push",
    name = "Push Day",
    targetedMuscles = listOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.SHOULDERS, MajorMuscleGroup.TRICEPS),
    muscleSetCounts = listOf(
      MuscleSetCount(MajorMuscleGroup.CHEST, 8),
      MuscleSetCount(MajorMuscleGroup.SHOULDERS, 4),
      MuscleSetCount(MajorMuscleGroup.TRICEPS, 4),
    ),
    totalWorkingSets = 16,
    exerciseCount = 5,
    hasMuscleSlots = false,
    estimatedDurationMinutes = 55,
    branchId = "br_ppl",
    branchName = "PPL Rotation",
  )

  private val pullCard = WorkoutSummaryCardData(
    templateId = "tpl_pull",
    name = "Pull Power",
    targetedMuscles = listOf(MajorMuscleGroup.BACK, MajorMuscleGroup.BICEPS),
    muscleSetCounts = listOf(
      MuscleSetCount(MajorMuscleGroup.BACK, 12),
      MuscleSetCount(MajorMuscleGroup.BICEPS, 8),
    ),
    totalWorkingSets = 20,
    exerciseCount = 6,
    hasMuscleSlots = true,
    estimatedDurationMinutes = 65,
    branchId = "br_ppl",
    branchName = "PPL Rotation",
  )

  private val expressCore = WorkoutSummaryCardData(
    templateId = "tpl_core",
    name = "Alpha Express Core",
    targetedMuscles = listOf(MajorMuscleGroup.CORE),
    muscleSetCounts = listOf(MuscleSetCount(MajorMuscleGroup.CORE, 9)),
    totalWorkingSets = 9,
    exerciseCount = 3,
    hasMuscleSlots = false,
    estimatedDurationMinutes = 25,
    branchId = null,
    branchName = null,
  )

  @Test
  fun workoutSortBy_defaultDirectionsMatchContract() {
    assertEquals(WorkoutSortDirection.ASC, WorkoutSortBy.NAME_AZ.defaultDirection())
    assertEquals(WorkoutSortDirection.DESC, WorkoutSortBy.SETS_DESC.defaultDirection())
    assertEquals(WorkoutSortDirection.ASC, WorkoutSortBy.DURATION_ASC.defaultDirection())
  }

  @Test
  fun buildAndAggregateMuscleSetCounts_sortsDescendingAndFallsBackWhenEmpty() {
    val explicit = buildWorkoutMuscleSetCounts(
      muscleSetCounts = mapOf(
        MajorMuscleGroup.TRICEPS to 3,
        MajorMuscleGroup.CHEST to 9,
        MajorMuscleGroup.CARDIO to 0,
      ),
      targetedMuscleIds = listOf(MajorMuscleGroup.CHEST),
      exerciseCount = 4,
    )
    assertEquals(
      listOf(
        MuscleSetCount(MajorMuscleGroup.CHEST, 9),
        MuscleSetCount(MajorMuscleGroup.TRICEPS, 3),
      ),
      explicit,
    )

    val fallback = buildWorkoutMuscleSetCounts(
      muscleSetCounts = emptyMap(),
      targetedMuscleIds = listOf(MajorMuscleGroup.BACK, MajorMuscleGroup.BACK, MajorMuscleGroup.BICEPS),
      exerciseCount = 4,
    )
    assertEquals(
      listOf(
        MuscleSetCount(MajorMuscleGroup.BACK, 4),
        MuscleSetCount(MajorMuscleGroup.BICEPS, 4),
      ),
      fallback,
    )

    val aggregated = aggregateMuscleSetCounts(listOf(pushCard, pullCard))
    assertEquals(
      listOf(
        MuscleSetCount(MajorMuscleGroup.BACK, 12),
        MuscleSetCount(MajorMuscleGroup.CHEST, 8),
        MuscleSetCount(MajorMuscleGroup.BICEPS, 8),
        MuscleSetCount(MajorMuscleGroup.SHOULDERS, 4),
        MuscleSetCount(MajorMuscleGroup.TRICEPS, 4),
      ),
      aggregated,
    )
  }

  @Test
  fun filterAndSortWorkouts_filtersByQueryMultiMuscleAndSetRanges() {
    val all = listOf(pushCard, pullCard, expressCore)

    val byBranchQuery = filterAndSortWorkouts(
      items = all,
      searchQuery = "  ppl  ",
      selectedFilterMuscles = emptySet(),
      setRangeFilter = WorkoutSetRange.ANY,
      sortBy = WorkoutSortBy.NAME_AZ,
      sortDirection = WorkoutSortDirection.ASC,
    )
    assertEquals(listOf("tpl_pull", "tpl_push"), byBranchQuery.map { it.templateId })

    val byArmsAndChest = filterAndSortWorkouts(
      items = all,
      searchQuery = "",
      selectedFilterMuscles = setOf(WorkoutFilterMuscle.CHEST, WorkoutFilterMuscle.ARMS),
      setRangeFilter = WorkoutSetRange.ANY,
      sortBy = WorkoutSortBy.NAME_AZ,
      sortDirection = WorkoutSortDirection.ASC,
    )
    assertEquals(listOf("tpl_push"), byArmsAndChest.map { it.templateId })

    assertEquals(
      listOf("tpl_core"),
      filterAndSortWorkouts(
        all, "", emptySet(), WorkoutSetRange.QUICK_LE_12, WorkoutSortBy.NAME_AZ, WorkoutSortDirection.ASC,
      ).map { it.templateId },
    )
    assertEquals(
      listOf("tpl_push"),
      filterAndSortWorkouts(
        all, "", emptySet(), WorkoutSetRange.STANDARD_13_18, WorkoutSortBy.NAME_AZ, WorkoutSortDirection.ASC,
      ).map { it.templateId },
    )
    assertEquals(
      listOf("tpl_pull"),
      filterAndSortWorkouts(
        all, "", emptySet(), WorkoutSetRange.HEAVY_19_PLUS, WorkoutSortBy.NAME_AZ, WorkoutSortDirection.ASC,
      ).map { it.templateId },
    )
  }

  @Test
  fun filterAndSortWorkouts_sortsByNameSetsAndDurationInBothDirections() {
    val all = listOf(pushCard, pullCard, expressCore)

    assertEquals(
      listOf("tpl_push", "tpl_pull", "tpl_core"),
      filterAndSortWorkouts(
        all, "", emptySet(), WorkoutSetRange.ANY, WorkoutSortBy.NAME_AZ, WorkoutSortDirection.DESC,
      ).map { it.templateId },
    )
    assertEquals(
      listOf("tpl_pull", "tpl_push", "tpl_core"),
      filterAndSortWorkouts(
        all, "", emptySet(), WorkoutSetRange.ANY, WorkoutSortBy.SETS_DESC, WorkoutSortDirection.DESC,
      ).map { it.templateId },
    )
    assertEquals(
      listOf("tpl_core", "tpl_push", "tpl_pull"),
      filterAndSortWorkouts(
        all, "", emptySet(), WorkoutSetRange.ANY, WorkoutSortBy.SETS_DESC, WorkoutSortDirection.ASC,
      ).map { it.templateId },
    )
    assertEquals(
      listOf("tpl_core", "tpl_push", "tpl_pull"),
      filterAndSortWorkouts(
        all, "", emptySet(), WorkoutSetRange.ANY, WorkoutSortBy.DURATION_ASC, WorkoutSortDirection.ASC,
      ).map { it.templateId },
    )
    assertEquals(
      listOf("tpl_pull", "tpl_push", "tpl_core"),
      filterAndSortWorkouts(
        all, "", emptySet(), WorkoutSetRange.ANY, WorkoutSortBy.DURATION_ASC, WorkoutSortDirection.DESC,
      ).map { it.templateId },
    )
  }
}
