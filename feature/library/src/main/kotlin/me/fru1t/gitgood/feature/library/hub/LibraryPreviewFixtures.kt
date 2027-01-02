package me.fru1t.gitgood.feature.library.hub

import me.fru1t.gitgood.core.contracts.nav.LibraryTab
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.MuscleSetCount
import me.fru1t.gitgood.core.ui.components.WorkoutSummaryCardData
import me.fru1t.gitgood.feature.library.list.ExerciseLibraryFamilyGroupUi
import me.fru1t.gitgood.feature.library.list.ExerciseLibraryMuscleGroupUi
import me.fru1t.gitgood.feature.library.list.ExerciseLibraryRowUi
import me.fru1t.gitgood.feature.library.list.ExerciseLibraryUiState

internal fun previewPushWorkout(
  id: String = "tpl_push",
  name: String = "Push Strength",
  branchId: String? = "branch_ppl",
  branchName: String? = "Push / Pull / Legs",
  isActiveBranch: Boolean = true,
  cycleStatus: CycleTemplateStatus? = CycleTemplateStatus.PENDING,
  isTodayExpected: Boolean = true,
): WorkoutSummaryCardData = WorkoutSummaryCardData(
  templateId = id,
  name = name,
  targetedMuscles = listOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.SHOULDERS, MajorMuscleGroup.TRICEPS),
  muscleSetCounts = listOf(
    MuscleSetCount(MajorMuscleGroup.CHEST, 8),
    MuscleSetCount(MajorMuscleGroup.SHOULDERS, 4),
    MuscleSetCount(MajorMuscleGroup.TRICEPS, 4),
  ),
  totalWorkingSets = 16,
  exerciseCount = 5,
  hasMuscleSlots = false,
  estimatedDurationMinutes = 50,
  cycleStatus = cycleStatus,
  branchId = branchId,
  branchName = branchName,
  isActiveBranch = isActiveBranch,
  isTodayExpected = isTodayExpected,
)

internal fun previewPullWorkout(
  id: String = "tpl_pull",
  name: String = "Pull & Rear Delt",
  branchId: String? = "branch_ppl",
  branchName: String? = "Push / Pull / Legs",
  isActiveBranch: Boolean = true,
  cycleStatus: CycleTemplateStatus? = CycleTemplateStatus.COMPLETE,
): WorkoutSummaryCardData = WorkoutSummaryCardData(
  templateId = id,
  name = name,
  targetedMuscles = listOf(MajorMuscleGroup.BACK, MajorMuscleGroup.BICEPS),
  muscleSetCounts = listOf(
    MuscleSetCount(MajorMuscleGroup.BACK, 9),
    MuscleSetCount(MajorMuscleGroup.BICEPS, 5),
  ),
  totalWorkingSets = 14,
  exerciseCount = 4,
  hasMuscleSlots = true,
  estimatedDurationMinutes = 45,
  cycleStatus = cycleStatus,
  branchId = branchId,
  branchName = branchName,
  isActiveBranch = isActiveBranch,
)

internal fun previewSoloWorkout(): WorkoutSummaryCardData = WorkoutSummaryCardData(
  templateId = "tpl_solo_conditioning",
  name = "Zone 2 Flush & Core",
  targetedMuscles = listOf(MajorMuscleGroup.CARDIO, MajorMuscleGroup.CORE),
  muscleSetCounts = listOf(
    MuscleSetCount(MajorMuscleGroup.CARDIO, 4),
    MuscleSetCount(MajorMuscleGroup.CORE, 4),
  ),
  totalWorkingSets = 8,
  exerciseCount = 3,
  hasMuscleSlots = false,
  estimatedDurationMinutes = 30,
)

internal fun previewHubState(
  selectedTab: LibraryTab = LibraryTab.ROTATIONS,
  empty: Boolean = false,
): LibraryHubUiState {
  if (empty) {
    return LibraryHubUiState(
      selectedTab = selectedTab,
      loadState = UiLoadState.Success(LibraryHubContent()),
    )
  }
  val push = previewPushWorkout()
  val pull = previewPullWorkout()
  val upper = previewPushWorkout(
    id = "tpl_upper",
    name = "Upper Compound",
    branchId = "branch_ul",
    branchName = "Upper / Lower",
    isActiveBranch = false,
    cycleStatus = null,
    isTodayExpected = false,
  )
  val solo = previewSoloWorkout()
  return LibraryHubUiState(
    selectedTab = selectedTab,
    loadState = UiLoadState.Success(
      LibraryHubContent(
        activeRotation = ActiveRotationUi(
          branchId = "branch_ppl",
          branchName = "Push / Pull / Legs",
          cycleId = "cycle_1",
          cycleStartedLabel = "Started 2026-04-01",
          sequenceIntact = true,
          sequenceStatusLabel = "Sequence Intact",
          completedCount = 1,
          completedOrSkippedCount = 1,
          totalTemplatesCount = 2,
          nextExpectedTemplateId = "tpl_push",
          aggregatedMuscleCounts = listOf(
            MuscleSetCount(MajorMuscleGroup.BACK, 9),
            MuscleSetCount(MajorMuscleGroup.CHEST, 8),
            MuscleSetCount(MajorMuscleGroup.BICEPS, 5),
          ),
          workouts = listOf(pull, push),
        ),
        inactiveRotations = listOf(
          InactiveRotationUi(
            branchId = "branch_ul",
            branchName = "Upper / Lower",
            completedCyclesCount = 3,
            aggregatedMuscleCounts = upper.muscleSetCounts,
            workouts = listOf(upper),
          ),
        ),
        filteredWorkouts = listOf(push, pull, upper, solo),
        totalWorkoutsCount = 4,
        rotationsCount = 2,
      ),
    ),
  )
}

internal fun previewExercisesState(
  isProfilesSheetOpen: Boolean = false,
): ExerciseLibraryUiState {
  val benchBarbell = ExerciseLibraryRowUi(
    id = "ex_bb_bench",
    canonicalName = "Barbell Bench Press",
    variantChipLabel = "Barbell",
    familyId = "fam_bench",
    familyName = "Bench Press",
    primaryMuscle = MajorMuscleGroup.CHEST,
    movementVerb = MovementVerb.PRESS,
    equipmentType = EquipmentType.BARBELL,
    equipmentLabel = "Barbell",
    loadMode = LoadMode.COMBINED_BILATERAL,
    loadModeLabel = "Combined Bilateral",
    bodyweightFraction = 0.0,
    primaryMusclesLabel = "Chest",
    isHidden = false,
    activeVersionNum = 1,
    totalCommitsCount = 14,
    referencedByTemplateIds = listOf("tpl_push"),
  )
  val benchDumbbell = benchBarbell.copy(
    id = "ex_db_bench",
    canonicalName = "Dumbbell Bench Press",
    variantChipLabel = "Dumbbell",
    equipmentType = EquipmentType.DUMBBELL,
    equipmentLabel = "Dumbbell",
    loadMode = LoadMode.SYMMETRIC_PER_SIDE,
    loadModeLabel = "Symmetric (Per Side)",
    totalCommitsCount = 6,
  )
  val rowCable = benchBarbell.copy(
    id = "ex_cable_row",
    canonicalName = "Seated Cable Row",
    variantChipLabel = "Seated Cable",
    familyId = "fam_row",
    familyName = "Horizontal Row",
    primaryMuscle = MajorMuscleGroup.BACK,
    movementVerb = MovementVerb.ROW,
    equipmentType = EquipmentType.CABLE,
    equipmentLabel = "Cable",
    primaryMusclesLabel = "Back",
    totalCommitsCount = 9,
  )
  return ExerciseLibraryUiState(
    totalVisibleCount = 111,
    stationPresetsCount = 12,
    isProfilesSheetOpen = isProfilesSheetOpen,
    expandedFamilyIds = setOf("fam_bench"),
    muscleGroups = listOf(
      ExerciseLibraryMuscleGroupUi(
        muscle = MajorMuscleGroup.CHEST,
        visibleVariantCount = 2,
        hiddenVariantCount = 1,
        families = listOf(
          ExerciseLibraryFamilyGroupUi(
            familyId = "fam_bench",
            familyName = "Bench Press",
            primaryMuscle = MajorMuscleGroup.CHEST,
            reactiveDimension = ReactiveDimension.REPS,
            variants = listOf(benchBarbell, benchDumbbell),
            hiddenVariantCount = 1,
          ),
        ),
      ),
      ExerciseLibraryMuscleGroupUi(
        muscle = MajorMuscleGroup.BACK,
        visibleVariantCount = 1,
        families = listOf(
          ExerciseLibraryFamilyGroupUi(
            familyId = "fam_row",
            familyName = "Horizontal Row",
            primaryMuscle = MajorMuscleGroup.BACK,
            reactiveDimension = ReactiveDimension.REPS,
            variants = listOf(rowCable),
          ),
        ),
      ),
    ),
    loadState = UiLoadState.Success(listOf(benchBarbell, benchDumbbell, rowCable)),
  )
}
