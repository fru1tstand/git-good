package me.fru1t.gitgood.core.contracts.branches

import java.time.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.Branch
import me.fru1t.gitgood.core.model.BranchCycle
import me.fru1t.gitgood.core.model.CycleStatus
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.WorkoutTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BranchesContractsSerializationTest {

  private val json = Json

  @Test
  fun branchHubAndTemplateDraftRoundTrip() {
    val branch = Branch(
      id = "br-1",
      name = "Upper / Lower Synthetic",
      perMuscleFocusOverrides = mapOf(MajorMuscleGroup.BICEPS to FocusPriority.FOCUS),
      createdAtUtc = 1_795_000_000_000L,
      updatedAtUtc = 1_795_000_000_000L,
    )
    val template = WorkoutTemplate(
      id = "tpl-1",
      name = "Upper A",
      createdAtUtc = 1_795_000_000_000L,
      updatedAtUtc = 1_795_000_000_000L,
    )
    val withItems = WorkoutTemplateWithItems(
      template = template,
      items = listOf(
        TemplateItem(
          id = "ti-1",
          templateId = "tpl-1",
          sortOrder = 0,
          itemType = TemplateItemType.MUSCLE_SLOT,
          slotMajorMuscleId = MajorMuscleGroup.CHEST,
          slotSubRegionId = MuscleSubRegion.UPPER_CHEST,
          slotMovementVerb = MovementVerb.PRESS,
          customSectionTitle = "Incline Press Slot",
          targetSetCount = 3,
          reactiveGoalMin = 8,
          reactiveGoalMax = 12,
        ),
      ),
    )
    assertEquals(
      withItems,
      json.decodeFromString<WorkoutTemplateWithItems>(json.encodeToString(withItems)),
    )

    val inactiveWorkout = LibraryWorkoutSummary(
      templateId = "tpl-2",
      name = "Lower A",
      targetedMuscleIds = listOf(MajorMuscleGroup.LEGS),
      exerciseCount = 4,
      estimatedDurationMinutes = 45,
      hasMuscleSlots = false,
      muscleSetCounts = mapOf(MajorMuscleGroup.LEGS to 12),
      branchId = "br-2",
      branchName = "PPL Synthetic",
      isActiveBranch = false,
    )
    val activeWorkout = LibraryWorkoutSummary(
      templateId = "tpl-1",
      name = "Upper A",
      targetedMuscleIds = listOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.BACK),
      exerciseCount = 5,
      estimatedDurationMinutes = 50,
      hasMuscleSlots = true,
      muscleSetCounts = mapOf(MajorMuscleGroup.CHEST to 6, MajorMuscleGroup.BACK to 6),
      branchId = "br-1",
      branchName = branch.name,
      isActiveBranch = true,
    )
    val hubState = BranchesHubState(
      activeBranch = ActiveBranchHubDetail(
        branch = branch,
        openCycle = BranchCycle(
          id = "cyc-1",
          branchId = "br-1",
          status = CycleStatus.OPEN,
          startedLocalDate = LocalDate.of(2026, 11, 25),
          sequenceIntact = true,
        ),
        templatesWithStatus = listOf(
          TemplateWithCycleStatus(
            templateId = "tpl-1",
            name = "Upper A",
            status = CycleTemplateStatus.PENDING,
            targetedMuscleIds = listOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.BACK),
            exerciseCount = 5,
            estimatedDurationMinutes = 50,
            hasMuscleSlots = true,
            muscleSetCounts = mapOf(MajorMuscleGroup.CHEST to 6, MajorMuscleGroup.BACK to 6),
          ),
        ),
        nextExpectedTemplateId = "tpl-1",
      ),
      inactiveBranches = listOf(
        InactiveBranchSummary(
          branch = branch.copy(id = "br-2", name = "PPL Synthetic"),
          templateCount = 4,
          completedCyclesCount = 2,
          templateNames = listOf("Lower A"),
          templates = listOf(inactiveWorkout),
        ),
      ),
      allWorkouts = listOf(activeWorkout, inactiveWorkout),
      hasActiveDraft = true,
    )
    assertEquals(hubState, json.decodeFromString<BranchesHubState>(json.encodeToString(hubState)))
  }

  @Test
  fun geminiContractsAndBranchPromptInvariants() {
    val prompt = BranchPrompt(
      outputMode = BranchOutputMode.COMPLETE_BRANCH,
      templateCount = 4,
      catalogScope = CatalogScope.FULL_CATALOG_AND_WEB,
      goalPrompt = "4-day upper/lower hypertrophy split",
      focusOverrides = mapOf(MajorMuscleGroup.SHOULDERS to FocusPriority.FOCUS),
    )
    assertEquals(prompt, json.decodeFromString<BranchPrompt>(json.encodeToString(prompt)))

    assertThrows(IllegalArgumentException::class.java) {
      BranchPrompt(
        outputMode = BranchOutputMode.BRANCH_SKELETON,
        templateCount = 1,
        goalPrompt = "Too few days",
      )
    }
    assertThrows(IllegalArgumentException::class.java) {
      BranchPrompt(
        outputMode = BranchOutputMode.BRANCH_SKELETON,
        templateCount = 8,
        goalPrompt = "Too many days",
      )
    }

    val assist = ExerciseAssistDto(
      canonicalName = "Synthetic Cable Lateral Raise",
      movementVerb = MovementVerb.RAISE,
      equipmentType = EquipmentType.CABLE,
      majorSubregionRatios = MajorSubregionRatios(
        majorWeights = mapOf(MajorMuscleGroup.SHOULDERS to 1.0),
        subRegionShares = mapOf(
          MajorMuscleGroup.SHOULDERS to mapOf(MuscleSubRegion.SIDE_DELT to 1.0),
        ),
      ),
      measurementProfile = MeasurementProfile(
        anchorDimension = AnchorDimension.WEIGHT,
        anchorUnitClass = AnchorUnitClass.MASS_KG,
        reactiveDimension = ReactiveDimension.REPS,
      ),
      systemicCostFactor = 0.65,
      defaultRestSeconds = 90,
    )
    assertEquals(assist, json.decodeFromString<ExerciseAssistDto>(json.encodeToString(assist)))

    val state = AnonymizedTrainingState(
      muscleFreshness = mapOf(MajorMuscleGroup.CHEST to 1.1),
      muscleNeglectRatios = mapOf(MajorMuscleGroup.BACK to 0.72),
      injuredMuscles = setOf(MajorMuscleGroup.LEGS),
      deloadActive = false,
      catalogExercises = listOf(
        AnonymizedCatalogExercise(
          exerciseId = "ex-1",
          canonicalName = "Synthetic Row",
          movementVerb = MovementVerb.ROW,
          equipmentType = EquipmentType.CABLE,
          primaryMuscles = setOf(MajorMuscleGroup.BACK),
          reactiveDimension = ReactiveDimension.REPS,
        ),
      ),
    )
    assertEquals(
      state,
      json.decodeFromString<AnonymizedTrainingState>(json.encodeToString(state)),
    )

    val proposal = BranchProposal(
      branchName = "4-Day Upper/Lower",
      outputMode = BranchOutputMode.COMPLETE_BRANCH,
      templates = listOf(
        TemplateDraft(
          name = "Upper 1",
          items = listOf(
            TemplateItemDraft(
              itemType = TemplateItemType.EXACT_EXERCISE,
              exerciseId = "ex-1",
              targetSetCount = 3,
              reactiveGoalMin = 8,
              reactiveGoalMax = 12,
            ),
            TemplateItemDraft(
              itemType = TemplateItemType.FAMILY_SLOT,
              slotFamilyId = "fam_horizontal_chest_press",
              targetSetCount = 3,
              reactiveGoalMin = 8,
              reactiveGoalMax = 12,
            ),
          ),
        ),
      ),
      balancePreview = BalancePreview(
        nonagonProjectedScores = mapOf(MajorMuscleGroup.BACK to 1.15),
        projectedMuscleShares = mapOf(MajorMuscleGroup.BACK to 0.18),
        targetMuscleShares = MajorMuscleGroup.defaultNonagonTargetShares(),
        suggestions = listOf(
          BalanceSuggestion(
            code = "LOW_LEGS",
            muscleId = MajorMuscleGroup.LEGS,
            message = "Legs share is below target.",
            severity = BalanceSuggestionSeverity.WARNING,
          ),
        ),
      ),
      rationale = "Balanced 4-day split.",
    )
    assertEquals(proposal, json.decodeFromString<BranchProposal>(json.encodeToString(proposal)))
  }
}
