package me.fru1t.gitgood.engine.prediction

import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwapAndLocalPlannerTest {
  private val engine = PredictionEngineImpl()

  @Test
  fun smartSwapRanksByOverlapFlagsFamilySubRegionAndExcludesInjuredExercises() {
    val source = PredictionTestFixtures.catalogEntry(
      id = "ex-bb-incline",
      name = "Barbell Incline Bench",
      familyId = "fam-incline-press",
      majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.TRICEPS to 0.25),
      subRegionShares = mapOf(
        MajorMuscleGroup.CHEST to mapOf(
          MuscleSubRegion.UPPER_CHEST to 0.70,
          MuscleSubRegion.MID_CHEST to 0.30,
        ),
      ),
    )

    val dbIncline = PredictionTestFixtures.catalogEntry(
      id = "ex-db-incline",
      name = "Dumbbell Incline Bench",
      familyId = "fam-incline-press",
      equipment = EquipmentType.DUMBBELL,
      majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.TRICEPS to 0.25),
      subRegionShares = mapOf(
        MajorMuscleGroup.CHEST to mapOf(
          MuscleSubRegion.UPPER_CHEST to 0.70,
          MuscleSubRegion.MID_CHEST to 0.30,
        ),
      ),
    )
    val flatFly = PredictionTestFixtures.catalogEntry(
      id = "ex-flat-fly",
      name = "Cable Flat Fly",
      familyId = "fam-fly",
      equipment = EquipmentType.CABLE,
      majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0),
      subRegionShares = mapOf(
        MajorMuscleGroup.CHEST to mapOf(
          MuscleSubRegion.MID_CHEST to 0.80,
          MuscleSubRegion.UPPER_CHEST to 0.20,
        ),
      ),
    )
    val injuredShoulderPress = PredictionTestFixtures.catalogEntry(
      id = "ex-ohp",
      name = "Overhead Press",
      familyId = "fam-ohp",
      majorWeights = mapOf(MajorMuscleGroup.SHOULDERS to 1.0),
    )
    val bannedChestDip = PredictionTestFixtures.catalogEntry(
      id = "ex-dip",
      name = "Chest Dip",
      familyId = "fam-dip",
      majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0),
    )

    val ranked = engine.scoreSwapCandidates(
      sourceExercise = source.exercise,
      sourceVersion = source.activeVersion,
      candidates = listOf(source, flatFly, dbIncline, injuredShoulderPress, bannedChestDip),
      activeInjuredMuscles = setOf(MajorMuscleGroup.SHOULDERS),
      activeInjuredExercises = setOf("ex-dip"),
      candidateHistories = mapOf(
        "ex-db-incline" to listOf(
          PredictionTestFixtures.commitSet(rawAnchor = 60.0, rawReactive = 10, effectiveLoadSi = 60.0),
        ),
      ),
    )

    assertEquals(listOf("ex-db-incline", "ex-flat-fly"), ranked.map { it.exerciseId })
    val top = ranked.first()
    assertEquals(100.0, top.overlapScorePct, 1e-6)
    assertTrue(top.sameFamily)
    assertTrue(top.sameSubRegion)
    assertEquals(1, top.predictedTarget.predictionTier)

    val second = ranked[1]
    assertFalse(second.sameFamily)
    assertFalse(second.sameSubRegion)
    assertTrue(second.overlapScorePct in 1.0..99.9)
  }

  @Test
  fun localPlannerIsDeterministicPreservesLockedExercisesRespectsScopeInjuriesAndDeload() {
    val catalog = listOf(
      PredictionTestFixtures.catalogEntry(
        id = "ex-squat",
        name = "Back Squat",
        familyId = "fam-squat",
        verb = MovementVerb.COMPOUND,
        majorWeights = mapOf(MajorMuscleGroup.LEGS to 1.0),
      ),
      PredictionTestFixtures.catalogEntry(
        id = "ex-row",
        name = "Barbell Row",
        familyId = "fam-row",
        verb = MovementVerb.ROW,
        majorWeights = mapOf(MajorMuscleGroup.BACK to 1.0),
      ),
      PredictionTestFixtures.catalogEntry(
        id = "ex-hidden-curl",
        name = "Secret Curl",
        familyId = "fam-curl",
        verb = MovementVerb.CURL,
        isHidden = true,
        majorWeights = mapOf(MajorMuscleGroup.BICEPS to 1.0),
      ),
      PredictionTestFixtures.catalogEntry(
        id = "ex-bench",
        name = "Bench Press",
        familyId = "fam-bench",
        verb = MovementVerb.PRESS,
        majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0),
      ),
    )

    val constraints = PlannerConstraints(
      targetDurationMinutes = 35,
      catalogScope = CatalogScope.ENABLED_ONLY,
      lockedExerciseIds = setOf("ex-bench"),
    )
    val freshness = mapOf(
      MajorMuscleGroup.LEGS to 3.0,
      MajorMuscleGroup.BACK to 2.0,
      MajorMuscleGroup.CHEST to 0.0,
    )
    val neglect = mapOf(
      MajorMuscleGroup.LEGS to 0.20,
      MajorMuscleGroup.BACK to 0.40,
      MajorMuscleGroup.CHEST to 0.90,
    )

    val planA = engine.generateLocalWorkoutPlan(
      constraints = constraints,
      catalog = catalog,
      muscleFreshness = freshness,
      muscleNeglectRatios = neglect,
      injuredMuscles = setOf(MajorMuscleGroup.BACK), // excludes ex-row
      injuredExercises = emptySet(),
      deloadActive = false,
    )
    val planB = engine.generateLocalWorkoutPlan(
      constraints = constraints,
      catalog = catalog,
      muscleFreshness = freshness,
      muscleNeglectRatios = neglect,
      injuredMuscles = setOf(MajorMuscleGroup.BACK),
      injuredExercises = emptySet(),
      deloadActive = false,
    )

    assertEquals(planA, planB) // 100% deterministic
    assertTrue(planA.isOfflineDeterministic)
    val ids = planA.exercises.map { it.exerciseId }
    assertTrue("ex-bench" in ids) // locked preserved
    assertTrue("ex-squat" in ids) // highest neglect/freshness non-injured
    assertFalse("ex-row" in ids) // injured muscle excluded
    assertFalse("ex-hidden-curl" in ids) // hidden excluded under ENABLED_ONLY
    assertEquals(LocalWorkoutPlanner.estimateDurationMinutes(planA.exercises), planA.estimatedDurationMinutes)

    // FULL_CATALOG_AND_WEB surfaces hidden exercises & Deload scales sets by -40% (3 -> 2) and anchor -10%
    val deloadFullPlan = engine.generateLocalWorkoutPlan(
      constraints = constraints.copy(catalogScope = CatalogScope.FULL_CATALOG_AND_WEB),
      catalog = catalog,
      muscleFreshness = freshness,
      muscleNeglectRatios = neglect,
      injuredMuscles = setOf(MajorMuscleGroup.BACK),
      injuredExercises = emptySet(),
      deloadActive = true,
      historiesByExercise = mapOf(
        "ex-bench" to listOf(
          PredictionTestFixtures.commitSet(rawAnchor = 100.0, rawReactive = 10, effectiveLoadSi = 100.0),
        ),
      ),
    )
    assertTrue("ex-hidden-curl" in deloadFullPlan.exercises.map { it.exerciseId })
    assertTrue(deloadFullPlan.exercises.all { it.targetSetCount == 2 })

    // Muscle Slot auto-fill helper matches sub-region and excludes injured exercises
    val resolved = LocalWorkoutPlanner.resolveMuscleSlot(
      slotMajorMuscleId = MajorMuscleGroup.LEGS,
      catalog = catalog,
      injuredMuscles = setOf(MajorMuscleGroup.BACK),
    )
    assertNotNull(resolved)
    assertEquals("ex-squat", resolved!!.exercise.uuid)
  }
}
