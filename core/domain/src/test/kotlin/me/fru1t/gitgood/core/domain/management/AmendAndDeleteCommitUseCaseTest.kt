package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.AmendExerciseDraft
import me.fru1t.gitgood.core.contracts.history.AmendPatch
import me.fru1t.gitgood.core.contracts.history.AmendSectionDraft
import me.fru1t.gitgood.core.contracts.history.AmendSegmentPatch
import me.fru1t.gitgood.core.contracts.history.AmendSetDraft
import me.fru1t.gitgood.core.contracts.history.RetroDraft
import me.fru1t.gitgood.core.contracts.history.RetroExerciseDraft
import me.fru1t.gitgood.core.contracts.history.RetroSetDraft
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.TemplateMuscleBaseline
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmendAndDeleteCommitUseCaseTest {

  @Test
  fun amend_rejectsZeroSetsWithValidationError() = runTest {
    val h = ManagementTestHarness()
    h.seedDefaultCatalog()
    val retro = h.logRetroWorkoutUseCase.save(
      RetroDraft(
        localDate = h.clock.currentLocalDate(),
        exercises = listOf(
          RetroExerciseDraft(
            exerciseId = "ex_press_1",
            sets = listOf(RetroSetDraft(rawAnchor = 135.0, rawReactive = 8, stationSnapshot = SyntheticFixtures.stationSnapshot())),
          ),
        ),
      ),
    ) as AppResult.Ok

    val commit = h.commitStore.observeCommitDetail(retro.value.commitId).first()!!
    val segId = commit.segments.first().segment.id

    val zeroAmend = h.amendCommitUseCase.amend(
      commitId = retro.value.commitId,
      patch = AmendPatch(
        commitNote = "Empty",
        segments = listOf(AmendSegmentPatch(segmentId = segId, sections = emptyList())),
      ),
    )
    assertTrue(zeroAmend is AppResult.Err)
    assertTrue((zeroAmend as AppResult.Err).error is AppError.ValidationError)
    assertEquals(1, h.commitStore.observeCommitDetail(retro.value.commitId).first()!!.segments.size)
  }

  @Test
  fun amend_closedSeasonMarksDeltaNonSeasonalAndLeavesArchivedRewindUntouched() = runTest {
    val today = LocalDate.of(2026, 2, 10)
    val h = ManagementTestHarness(initialDate = today)
    h.seedDefaultCatalog()

    val closedDate = LocalDate.of(2025, 11, 15)
    val closedSeason = SeasonId.fromLocalDate(closedDate)
    h.ledgerStore.upsertRewind(
      QuarterlyRewindSnapshot(
        seasonId = closedSeason,
        startLocalDate = closedSeason.startLocalDate,
        endLocalDate = closedSeason.endLocalDate,
        finalSeasonalAthleteLevel = 4,
        totalSeasonalXp = 2500,
        totalCommits = 12,
        totalWorkingSets = 120,
        totalEffectiveTonnageSi = 50_000.0,
        totalCardioDistanceSi = 0.0,
        longestEffectiveStreak = 12.0,
        completedBranchCyclesCount = 2,
        generatedAtUtc = 1000L,
      ),
    )

    val retro = h.logRetroWorkoutUseCase.save(
      RetroDraft(
        localDate = closedDate,
        exercises = listOf(
          RetroExerciseDraft(
            exerciseId = "ex_press_1",
            sets = listOf(RetroSetDraft(rawAnchor = 100.0, rawReactive = 5, stationSnapshot = SyntheticFixtures.stationSnapshot())),
          ),
        ),
      ),
    ) as AppResult.Ok

    val closedTotalsBefore = h.ledgerStore.getTotalsByMuscleAndSeason(closedSeason)
    val activeTotalsBefore = h.ledgerStore.getTotalsByMuscleAndSeason(SeasonId.fromLocalDate(today))
    val commit = h.commitStore.observeCommitDetail(retro.value.commitId).first()!!
    val seg = commit.segments.first()
    val ex = seg.sections.first().exercises.first()

    val amendRes = h.amendCommitUseCase.amend(
      commitId = commit.commit.id,
      patch = AmendPatch(
        commitNote = "Increased weight",
        segments = listOf(
          AmendSegmentPatch(
            segmentId = seg.segment.id,
            sections = listOf(
              AmendSectionDraft(
                existingSectionId = seg.sections.first().section.id,
                exercises = listOf(
                  AmendExerciseDraft(
                    existingCommitExerciseId = ex.exercise.id,
                    exerciseId = ex.exercise.exerciseId,
                    exerciseVersionId = ex.exercise.exerciseVersionId,
                    canonicalNameSnapshot = ex.exercise.canonicalNameSnapshot,
                    sets = listOf(
                      AmendSetDraft(
                        exerciseVersionId = ex.exercise.exerciseVersionId,
                        rawAnchor = 225.0,
                        rawReactive = 10,
                        stationSnapshot = SyntheticFixtures.stationSnapshot(),
                      ),
                      AmendSetDraft(
                        exerciseVersionId = ex.exercise.exerciseVersionId,
                        rawAnchor = 225.0,
                        rawReactive = 10,
                        stationSnapshot = SyntheticFixtures.stationSnapshot(),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    ) as AppResult.Ok

    assertTrue(amendRes.value.isClosedSeason)
    assertNull(amendRes.value.updatedSeasonalAthleteLevel)
    assertTrue(amendRes.value.xpDeltaTotal > 0)

    val amendEntries = h.ledgerStore.getEntriesForCommit(commit.commit.id)
      .filter { it.sourceType == LedgerSourceType.AMEND_DELTA }
    assertTrue(amendEntries.isNotEmpty())
    assertTrue(amendEntries.all { !it.countsTowardSeasonal })

    // Closed-season and active-season seasonal totals untouched; lifetime XP increased.
    val closedTotalsAfter = h.ledgerStore.getTotalsByMuscleAndSeason(closedSeason)
    val activeTotalsAfter = h.ledgerStore.getTotalsByMuscleAndSeason(SeasonId.fromLocalDate(today))
    assertEquals(closedTotalsBefore.athleteSeasonalXp, closedTotalsAfter.athleteSeasonalXp)
    assertEquals(activeTotalsBefore.athleteSeasonalXp, activeTotalsAfter.athleteSeasonalXp)
    assertTrue(closedTotalsAfter.athleteLifetimeXp > closedTotalsBefore.athleteLifetimeXp)

    val rewind = h.ledgerStore.observeRewind(closedSeason).first()!!
    assertEquals(2500, rewind.totalSeasonalXp)
  }

  @Test
  fun amend_updatesActiveCycleWhenOnOrAfterCycleStart() = runTest {
    val today = LocalDate.of(2026, 2, 10)
    val h = ManagementTestHarness(initialDate = today)
    h.seedDefaultCatalog()

    val branchWithTemplates = SyntheticFixtures.branchWithTemplates()
    h.branchTemplateStore.upsertTemplate(branchWithTemplates.templates[0])
    h.branchTemplateStore.upsertTemplate(branchWithTemplates.templates[1])
    h.branchTemplateStore.upsertBranch(
      branchWithTemplates.branch,
      branchWithTemplates.templates.map { it.template.id },
    )
    h.branchTemplateStore.upsertCycle(
      SyntheticFixtures.branchCycle(
        cycleId = "cycle_1",
        branchId = branchWithTemplates.branch.id,
        templateIds = branchWithTemplates.templates.map { it.template.id },
        startedLocalDate = today.minusDays(2),
      ),
    )
    // High expected load baseline so reducing sets flips COMPLETE -> INCOMPLETE.
    h.branchTemplateStore.upsertTemplateMuscleBaselines(
      templateId = "tpl_upper_1",
      baselines = listOf(
        TemplateMuscleBaseline(
          templateId = "tpl_upper_1",
          muscleId = MajorMuscleGroup.CHEST,
          expectedLoad = 2.0,
          qualifyingSessionCount = 3,
          updatedAtUtc = 1000L,
        ),
      ),
    )

    val retro = h.logRetroWorkoutUseCase.save(
      RetroDraft(
        localDate = today,
        workoutTemplateId = "tpl_upper_1",
        branchId = branchWithTemplates.branch.id,
        exercises = listOf(
          RetroExerciseDraft(
            exerciseId = "ex_press_1",
            sets = List(4) {
              RetroSetDraft(rawAnchor = 225.0, rawReactive = 8, stationSnapshot = SyntheticFixtures.stationSnapshot())
            },
          ),
        ),
      ),
    ) as AppResult.Ok

    val cycleAfterRetro = h.branchTemplateStore.getOpenCycle(branchWithTemplates.branch.id)!!
    assertEquals(
      CycleTemplateStatus.COMPLETE,
      cycleAfterRetro.templateStates.first { it.templateId == "tpl_upper_1" }.status,
    )

    // Amend down to a single 0-rep set so template fails threshold -> reverts to PENDING.
    val commit = h.commitStore.observeCommitDetail(retro.value.commitId).first()!!
    val seg = commit.segments.first()
    val ex = seg.sections.first().exercises.first()
    val amendRes = h.amendCommitUseCase.amend(
      commitId = commit.commit.id,
      patch = AmendPatch(
        segments = listOf(
          AmendSegmentPatch(
            segmentId = seg.segment.id,
            sections = listOf(
              AmendSectionDraft(
                existingSectionId = seg.sections.first().section.id,
                exercises = listOf(
                  AmendExerciseDraft(
                    existingCommitExerciseId = ex.exercise.id,
                    exerciseId = ex.exercise.exerciseId,
                    exerciseVersionId = ex.exercise.exerciseVersionId,
                    canonicalNameSnapshot = ex.exercise.canonicalNameSnapshot,
                    sets = listOf(
                      AmendSetDraft(
                        exerciseVersionId = ex.exercise.exerciseVersionId,
                        rawAnchor = 45.0,
                        rawReactive = 0,
                        stationSnapshot = SyntheticFixtures.stationSnapshot(),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    ) as AppResult.Ok

    assertTrue(amendRes.value.cycleStateRecalculated)
    val cycleAfterAmend = h.branchTemplateStore.getOpenCycle(branchWithTemplates.branch.id)!!
    assertEquals(
      CycleTemplateStatus.PENDING,
      cycleAfterAmend.templateStates.first { it.templateId == "tpl_upper_1" }.status,
    )
  }
}
