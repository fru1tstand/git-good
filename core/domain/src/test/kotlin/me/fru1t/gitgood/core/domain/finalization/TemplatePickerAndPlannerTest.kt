package me.fru1t.gitgood.core.domain.finalization

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.branches.BranchDraft
import me.fru1t.gitgood.core.contracts.branches.BranchOutputMode
import me.fru1t.gitgood.core.contracts.branches.BranchPrompt
import me.fru1t.gitgood.core.contracts.branches.BranchProposalDto
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateDto
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateItemDto
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplatePickerAndPlannerTest {

  @Test
  fun templatePickerReturnsNextExpectedAndBestFitRespectingInjuryExclusions() = runTest {
    val h = FinalizationTestHarness(testScheduler)
    h.seedDefaultCatalog()
    val today = h.clock.currentLocalDate()

    val tplChest = (
      h.manageBranchUseCase.saveTemplate(
        TemplateDraft(
          name = "Chest Day",
          items = listOf(
            TemplateItemDraft(
              itemType = TemplateItemType.EXACT_EXERCISE,
              exerciseId = "ex_press_1",
              targetSetCount = 3,
              reactiveGoalMin = 8,
              reactiveGoalMax = 12,
            ),
          ),
        ),
      ) as AppResult.Ok
      ).value
    val tplLegs = (
      h.manageBranchUseCase.saveTemplate(
        TemplateDraft(
          name = "Leg Day",
          items = listOf(
            TemplateItemDraft(
              itemType = TemplateItemType.EXACT_EXERCISE,
              exerciseId = "ex_squat_1",
              targetSetCount = 3,
              reactiveGoalMin = 5,
              reactiveGoalMax = 8,
            ),
          ),
        ),
      ) as AppResult.Ok
      ).value
    val tplBack = (
      h.manageBranchUseCase.saveTemplate(
        TemplateDraft(
          name = "Standalone Back",
          items = listOf(
            TemplateItemDraft(
              itemType = TemplateItemType.EXACT_EXERCISE,
              exerciseId = "ex_row_1",
              targetSetCount = 3,
              reactiveGoalMin = 8,
              reactiveGoalMax = 12,
            ),
          ),
        ),
      ) as AppResult.Ok
      ).value

    h.manageBranchUseCase.saveBranch(
      BranchDraft(name = "Split", orderedTemplateIds = listOf(tplChest, tplLegs)),
      setActive = true,
    )

    // Chest is injured; Back is most neglected/fresh -> Best Fit must pick Standalone Back, Next Expected is Chest Day
    h.recoveryStore.upsertWindow(
      SyntheticFixtures.recoveryWindow(
        id = "inj_chest",
        type = RecoveryWindowType.INJURY,
        startLocalDate = today.minusDays(1),
        endLocalDate = today.plusDays(7),
        targetMuscleIds = setOf(MajorMuscleGroup.CHEST),
      ),
    )
    h.derivedCacheStore.replaceSnapshotsFrom(
      today,
      listOf(
        DerivedDailySnapshot(today, MajorMuscleGroup.BACK, capacity42d = 10.0, acute7d = 1.0, freshness = 9.0, neglectRatio = 0.1),
        DerivedDailySnapshot(today, MajorMuscleGroup.LEGS, capacity42d = 10.0, acute7d = 8.0, freshness = 2.0, neglectRatio = 0.8),
        DerivedDailySnapshot(today, MajorMuscleGroup.CHEST, capacity42d = 10.0, acute7d = 0.0, freshness = 10.0, neglectRatio = 0.0),
      ),
    )

    val state = h.observeTemplatePickerUseCase.observe().first()
    assertEquals(tplChest, state.nextExpectedTemplate?.templateId)
    assertEquals(tplBack, state.bestFitTemplate?.templateId)
    assertTrue(MajorMuscleGroup.CHEST in state.injuredMuscleIds)
    assertEquals("Split", state.activeBranchName)
    assertEquals(mapOf(MajorMuscleGroup.CHEST to 3), state.nextExpectedTemplate?.muscleSetCounts)
    assertEquals(mapOf(MajorMuscleGroup.BACK to 3), state.bestFitTemplate?.muscleSetCounts)

    // Add a second inactive branch (2+ templates required) and verify it appears in inactiveBranches with muscleSetCounts.
    val inactiveBranchId = (
      h.manageBranchUseCase.saveBranch(
        BranchDraft(name = "Backup Pull", orderedTemplateIds = listOf(tplBack, tplLegs)),
        setActive = false,
      ) as AppResult.Ok
      ).value
    val stateWithInactive = h.observeTemplatePickerUseCase.observe().first()
    assertEquals(1, stateWithInactive.inactiveBranches.size)
    assertEquals(inactiveBranchId, stateWithInactive.inactiveBranches.single().branchId)
    assertEquals("Backup Pull", stateWithInactive.inactiveBranches.single().branchName)
    assertEquals(2, stateWithInactive.inactiveBranches.single().templates.size)
    assertEquals(
      mapOf(MajorMuscleGroup.BACK to 3),
      stateWithInactive.inactiveBranches.single().templates.first().muscleSetCounts,
    )
  }

  @Test
  fun planWorkoutGeneratesLocalAndGeminiProposalsAndValidatesBranch2To7() = runTest {
    val h = FinalizationTestHarness()
    h.seedDefaultCatalog()

    // Local deterministic plan works offline
    val localPlan = h.planWorkoutUseCase.generateLocal(
      PlannerConstraints(targetDurationMinutes = 30),
    )
    assertTrue(localPlan.isOfflineDeterministic)
    assertTrue(localPlan.exercises.isNotEmpty())

    // Gemini single workout plan sends anonymized state & maps proposal
    val geminiRes = h.planWorkoutUseCase.generateGemini(
      PlannerConstraints(targetDurationMinutes = 40),
      refinement = "Prefer dumbbell variations",
    )
    assertTrue(geminiRes is AppResult.Ok)
    val geminiPlan = (geminiRes as AppResult.Ok).value
    assertFalse(geminiPlan.isOfflineDeterministic)
    assertEquals(1, h.geminiGateway.recordedWorkoutPlanCalls.size)
    assertTrue(geminiPlan.exercises.all { !it.isSupersetPartner && it.supersetGroupIndex == null })

    // Gemini branch proposal rejects < 2 templates
    h.geminiGateway.branchProposalResponse = AppResult.Ok(
      BranchProposalDto(
        branchName = "Too Small",
        outputMode = BranchOutputMode.BRANCH_SKELETON,
        templates = listOf(
          BranchTemplateDto(
            name = "Only One",
            estimatedDurationMinutes = 45,
            targetedMuscles = setOf(MajorMuscleGroup.CHEST),
            items = listOf(
              BranchTemplateItemDto(
                itemType = TemplateItemType.MUSCLE_SLOT,
                slotMajorMuscleId = MajorMuscleGroup.CHEST,
                targetSetCount = 3,
                reactiveGoalMin = 8,
                reactiveGoalMax = 12,
              ),
            ),
          ),
        ),
        rationale = "Invalid single template",
      ),
    )
    val invalidBranch = h.planWorkoutUseCase.generateBranchGemini(
      BranchPrompt(outputMode = BranchOutputMode.BRANCH_SKELETON, templateCount = 2, goalPrompt = "Upper/Lower"),
    )
    assertTrue((invalidBranch as AppResult.Err).error is AppError.SchemaInvalid)

    // Valid 2-template branch proposal -> atomic save creates branch, templates, and open cycle
    h.geminiGateway.branchProposalResponse = AppResult.Ok(
      me.fru1t.gitgood.core.testing.gateway.FakeGeminiGateway.defaultBranchProposalDto(),
    )
    val validBranchRes = h.planWorkoutUseCase.generateBranchGemini(
      BranchPrompt(outputMode = BranchOutputMode.BRANCH_SKELETON, templateCount = 2, goalPrompt = "Upper/Lower"),
    )
    assertTrue(validBranchRes is AppResult.Ok)
    val proposal = (validBranchRes as AppResult.Ok).value
    assertEquals(2, proposal.templates.size)
    assertTrue(proposal.templates.flatMap { it.items }.all { it.supersetGroupId == null })

    val savedBranchId = (h.manageBranchUseCase.saveBranchProposalAtomic(proposal, setActive = true) as AppResult.Ok).value
    assertEquals(savedBranchId, h.preferencesStore.getPreferences().activeBranchId)
    assertNotNull(h.branchTemplateStore.getOpenCycle(savedBranchId))
  }

  @Test
  fun templatePickerPopulatesMuscleSummariesAndPlayerVisualMode() = runTest {
    val h = FinalizationTestHarness(testScheduler)
    h.seedDefaultCatalog()
    val today = h.clock.currentLocalDate()
    val seasonId = SeasonId.fromLocalDate(today)

    h.preferencesStore.updatePreferences { it.copy(playerVisualMode = PlayerVisualMode.STICK) }
    h.ledgerStore.appendEntries(
      listOf(
        LedgerEntry(
          id = "xp_chest_1",
          localDate = today,
          createdAtUtc = h.clock.nowUtcMillis(),
          seasonId = seasonId,
          countsTowardSeasonal = true,
          sourceType = LedgerSourceType.COMMIT,
          bucket = XpBucket.A,
          xpDelta = 300,
          muscleId = MajorMuscleGroup.CHEST,
          description = "Synthetic chest XP",
        ),
      ),
    )
    h.derivedCacheStore.replaceSnapshotsFrom(
      today,
      listOf(
        DerivedDailySnapshot(today, MajorMuscleGroup.CHEST, capacity42d = 10.0, acute7d = 0.0, freshness = 10.0, neglectRatio = 0.0),
        DerivedDailySnapshot(today, MajorMuscleGroup.BACK, capacity42d = 10.0, acute7d = 5.0, freshness = 5.0, neglectRatio = 0.5),
      ),
    )

    val state = h.observeTemplatePickerUseCase.observe().first()
    assertEquals(PlayerVisualMode.STICK, state.playerVisualMode)
    assertEquals(MajorMuscleGroup.entries.size, state.muscleSummaries.size)
    val chest = state.muscleSummaries.first { it.muscleId == MajorMuscleGroup.CHEST }
    val back = state.muscleSummaries.first { it.muscleId == MajorMuscleGroup.BACK }
    assertTrue(chest.seasonalLevel > 1)
    assertTrue(chest.lifetimeLevel > 1)
    assertEquals(100f, chest.readinessPct)
    assertEquals(NeglectState.NEGLECTED, chest.neglectState)
    assertTrue((back.readinessPct ?: 100f) < 100f)
    assertEquals(100, state.muscleReadinessPct[MajorMuscleGroup.CHEST])
  }
}
