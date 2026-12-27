package me.fru1t.gitgood.engine.prediction

import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwapAndLocalPlannerTest {
  private val engine = PredictionEngineImpl()

  @Test
  fun smartSwapRanksByReactiveCompatibilityFamilyOverlapAndEnablesTier2() {
    val source = PredictionTestFixtures.catalogEntry(
      id = "ex-bb-incline",
      name = "Barbell Incline Bench",
      familyId = "fam-incline-press",
      majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.TRICEPS to 0.5),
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
      defaultLoadMode = LoadMode.SYMMETRIC_PER_SIDE,
      majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.TRICEPS to 0.5),
      subRegionShares = mapOf(
        MajorMuscleGroup.CHEST to mapOf(
          MuscleSubRegion.UPPER_CHEST to 0.70,
          MuscleSubRegion.MID_CHEST to 0.30,
        ),
      ),
    )
    val dbInclineOneHand = PredictionTestFixtures.catalogEntry(
      id = "ex-db-incline-1h",
      name = "Dumbbell Incline Bench (1-hand)",
      familyId = "fam-incline-press",
      equipment = EquipmentType.DUMBBELL,
      defaultLoadMode = LoadMode.INDEPENDENT_PER_SIDE,
      majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.TRICEPS to 0.5),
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
    val timedHold = PredictionTestFixtures.catalogEntry(
      id = "ex-hold",
      name = "Isometric Chest Squeeze Hold",
      familyId = "fam-hold",
      equipment = EquipmentType.BODYWEIGHT,
      majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0),
      profile = MeasurementProfile.P02,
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

    val families = mapOf(
      "fam-incline-press" to ExerciseFamily("fam-incline-press", "Incline Chest Press", MajorMuscleGroup.CHEST, ReactiveDimension.REPS),
      "fam-fly" to ExerciseFamily("fam-fly", "Chest Fly", MajorMuscleGroup.CHEST, ReactiveDimension.REPS),
      "fam-hold" to ExerciseFamily("fam-hold", "Chest Hold", MajorMuscleGroup.CHEST, ReactiveDimension.DURATION),
    )
    val scales = listOf(
      ExerciseMuscleScale("ex-db-incline-1h", "", MajorMuscleGroup.CHEST, sem = 0.45, updatedAtUtc = 1L),
    )
    val msis = listOf(
      MuscleStrengthIndex(MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG, msi = 100.0, updatedAtUtc = 1L),
    )

    val ranked = engine.scoreSwapCandidates(
      sourceExercise = source.exercise,
      sourceVersion = source.activeVersion,
      candidates = listOf(source, timedHold, flatFly, dbIncline, dbInclineOneHand, injuredShoulderPress, bannedChestDip),
      activeInjuredMuscles = setOf(MajorMuscleGroup.SHOULDERS),
      activeInjuredExercises = setOf("ex-dip"),
      candidateHistories = mapOf(
        "ex-db-incline" to listOf(
          PredictionTestFixtures.commitSet(rawAnchor = 60.0, rawReactive = 10, effectiveLoadSi = 60.0),
        ),
      ),
      muscleScales = scales,
      muscleStrengthIndices = msis,
      familiesById = families,
    )

    assertEquals(
      listOf("ex-db-incline", "ex-db-incline-1h", "ex-flat-fly", "ex-hold"),
      ranked.map { it.exerciseId },
    )
    val top = ranked.first()
    assertEquals(100.0, top.overlapScorePct, 1e-6)
    assertTrue(top.sameFamily)
    assertTrue(top.sameSubRegion)
    assertEquals("fam-incline-press", top.familyId)
    assertEquals("Incline Chest Press", top.familyName)
    assertEquals(LoadMode.SYMMETRIC_PER_SIDE, top.defaultLoadMode)
    assertEquals(ReactiveDimension.REPS, top.reactiveDimension)
    assertEquals(1, top.predictedTarget.predictionTier)

    // Tier 2 activates on sibling variant using passed-through muscleScales
    val oneHand = ranked[1]
    assertEquals(LoadMode.INDEPENDENT_PER_SIDE, oneHand.defaultLoadMode)
    assertEquals(2, oneHand.predictedTarget.predictionTier)
    assertEquals(45.0, oneHand.predictedTarget.estimated1RmSi!!, 1e-6)

    // Incompatible reactiveDimension ranks after compatible variants
    assertEquals(ReactiveDimension.DURATION, ranked.last().reactiveDimension)
  }

  @Test
  fun localPlannerIsDeterministicPreservesLockedExercisesAndResolvesFamilyAndMuscleSlots() {
    val catalog = listOf(
      PredictionTestFixtures.catalogEntry(
        id = "ex-squat",
        name = "Back Squat",
        familyId = "fam-squat",
        verb = MovementVerb.COMPOUND,
        majorWeights = mapOf(MajorMuscleGroup.LEGS to 1.0),
      ),
      PredictionTestFixtures.catalogEntry(
        id = "ex-front-squat",
        name = "Front Squat",
        familyId = "fam-squat",
        verb = MovementVerb.COMPOUND,
        isHidden = true,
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
      injuredMuscles = setOf(MajorMuscleGroup.BACK),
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

    assertEquals(planA, planB)
    assertTrue(planA.isOfflineDeterministic)
    val ids = planA.exercises.map { it.exerciseId }
    assertTrue("ex-bench" in ids)
    assertTrue("ex-squat" in ids)
    assertFalse("ex-row" in ids)
    assertFalse("ex-hidden-curl" in ids)
    assertEquals(LocalWorkoutPlanner.estimateDurationMinutes(planA.exercises), planA.estimatedDurationMinutes)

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

    // Muscle Slot helper
    val resolvedMuscle = LocalWorkoutPlanner.resolveMuscleSlot(
      slotMajorMuscleId = MajorMuscleGroup.LEGS,
      catalog = catalog,
      injuredMuscles = setOf(MajorMuscleGroup.BACK),
    )
    assertNotNull(resolvedMuscle)
    assertEquals("ex-squat", resolvedMuscle!!.exercise.uuid)

    // Family Slot helper skips hidden variants by default
    val resolvedFamily = LocalWorkoutPlanner.resolveFamilySlot(
      slotFamilyId = "fam-squat",
      catalog = catalog,
    )
    assertNotNull(resolvedFamily)
    assertEquals("ex-squat", resolvedFamily!!.exercise.uuid)

    // Family Slot with only hidden variants returns null under ENABLED_ONLY
    assertNull(
      LocalWorkoutPlanner.resolveFamilySlot(
        slotFamilyId = "fam-curl",
        catalog = catalog,
        catalogScope = CatalogScope.ENABLED_ONLY,
      ),
    )
    // And resolves under FULL_CATALOG_AND_WEB
    assertEquals(
      "ex-hidden-curl",
      LocalWorkoutPlanner.resolveFamilySlot(
        slotFamilyId = "fam-curl",
        catalog = catalog,
        catalogScope = CatalogScope.FULL_CATALOG_AND_WEB,
      )?.exercise?.uuid,
    )
  }
}
