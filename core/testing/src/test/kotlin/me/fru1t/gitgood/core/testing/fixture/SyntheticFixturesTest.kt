package me.fru1t.gitgood.core.testing.fixture

import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyntheticFixturesTest {
  @Test
  fun buildersProduceValidDeterministicSyntheticData() {
    val (exercise, version) = SyntheticFixtures.exerciseWithVersion()
    assertEquals(exercise.uuid, version.exerciseId)
    assertTrue(version.majorSubregionRatios.isValid())

    val branch = SyntheticFixtures.branchWithTemplates()
    assertEquals(2, branch.templates.size)

    val cycle = SyntheticFixtures.branchCycle(branchId = branch.branch.id)
    assertEquals(2, cycle.templateStates.size)

    val draft = SyntheticFixtures.draftAggregate(completedSetCount = 1, plannedSetCount = 2)
    assertEquals(3, draft.sections.single().exercises.single().sets.size)

    val commit = SyntheticFixtures.commitAggregate(setCount = 3)
    assertEquals(3, commit.segments.single().sections.single().exercises.single().sets.size)

    val bundle = SyntheticFixtures.fitNotesParsedBundle(FitNotesSourceFormat.FITNOTES_CSV)
    assertEquals(4, bundle.workoutRows.size)
    assertEquals(2, bundle.bodyweightRows.size)
    assertEquals(2, bundle.ignoredNonBodyweightRowCount)
    assertTrue(bundle.workoutRows.all { it.exerciseName.startsWith("Synthetic") })

    val workoutCsv = SyntheticFixtures.syntheticFitNotesWorkoutCsv()
    assertTrue(workoutCsv.contains("Synthetic Barbell Bench Press"))
    val bodyCsv = SyntheticFixtures.syntheticFitNotesBodyTrackerCsv()
    assertTrue(bodyCsv.contains("Bodyweight"))
    assertTrue(bodyCsv.contains("Waist"))
  }
}
