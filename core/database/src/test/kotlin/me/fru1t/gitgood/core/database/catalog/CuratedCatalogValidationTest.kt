package me.fru1t.gitgood.core.database.catalog

import java.io.File
import kotlin.math.abs
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.BODYWEIGHT_FRACTION_TIERS
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.DefaultCatalogParser
import me.fru1t.gitgood.core.model.DefaultCatalogPayload
import me.fru1t.gitgood.core.model.DefaultStarterPlansPayload
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleCreditTier
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM schema and domain-invariant validator for `default_catalog.json` & `default_starter_plans.json`. */
class CuratedCatalogValidationTest {

  @Test
  fun defaultCatalogSatisfiesSchemaAndDomainInvariants() {
    val catalog = loadCatalog()
    assertEquals(3, catalog.schemaVersion)
    assertEquals(12, catalog.stationPresets.size)
    assertEquals(12, catalog.measurementProfiles.size)
    assertEquals(58, catalog.exerciseFamilies.size)
    assertEquals(260, catalog.exercises.size)
    assertEquals(111, catalog.exercises.count { it.enabledByDefault })
    assertEquals(149, catalog.exercises.count { !it.enabledByDefault })

    val cableChestPress = catalog.exercises.firstOrNull { it.id == "ex_cable_chest_press" }
    assertNotNull("Expected ex_cable_chest_press in default_catalog.json", cableChestPress)
    assertEquals("Cable Chest Press", cableChestPress!!.canonicalName)
    assertEquals("fam_horizontal_chest_press", cableChestPress.familyId)
    assertEquals(EquipmentType.CABLE, cableChestPress.equipmentType)
    assertEquals("preset_cable_2to1", cableChestPress.defaultStationPresetId)
    assertEquals(2, cableChestPress.defaultImplementCount)
    assertEquals(LoadMode.SYMMETRIC_PER_SIDE, cableChestPress.defaultLoadMode)
    assertFalse(cableChestPress.enabledByDefault)

    val presetsById = catalog.stationPresets.associateBy { it.id }
    assertEquals("Station preset IDs must be unique", catalog.stationPresets.size, presetsById.size)
    catalog.stationPresets.forEach { preset ->
      assertTrue("Preset ${preset.id} pulleyRatio > 0", preset.pulleyRatio > 0.0)
      assertTrue("Preset ${preset.id} supportedEquipmentTypes non-empty", preset.supportedEquipmentTypes.isNotEmpty())
      assertTrue("Preset ${preset.id} stepsByUnit non-empty", preset.stepsByUnit.isNotEmpty())
      preset.stepsByUnit.forEach { (unit, steps) ->
        assertTrue("Preset ${preset.id} $unit fine > 0", steps.fine > 0.0)
        steps.large?.let { assertTrue("Preset ${preset.id} $unit large > 0", it > 0.0) }
      }
    }

    val profilesById = catalog.measurementProfiles.associateBy { it.id }
    assertEquals("Profile IDs must be unique", 12, profilesById.size)
    MeasurementProfile.STANDARD_PROFILES.forEach { assertNotNull("Missing profile ${it.id}", profilesById[it.id]) }

    val familiesById = catalog.exerciseFamilies.associate { it.id to it.toDomain() }
    assertEquals("Family IDs must be unique", 58, familiesById.size)
    familiesById.values.forEach { fam ->
      val shares = fam.defaultSubRegionShares
      assertTrue("Family ${fam.id} defaultSubRegionShares empty", shares.isNotEmpty())
      assertTrue("Family ${fam.id} shares belong to ${fam.primaryMuscle}", shares.keys.all { it.parentGroup == fam.primaryMuscle })
      assertTrue("Family ${fam.id} shares non-negative", shares.values.all { it >= 0.0 })
      assertEquals("Family ${fam.id} shares sum to 1.0", 1.0, shares.values.sum(), 1e-6)
    }

    validateExercises(catalog, familiesById, profilesById, presetsById.mapValues { it.value.toDomain() })
    validateCoverageAndDefaults(catalog, familiesById, profilesById)
  }

  @Test
  fun defaultStarterPlansSatisfySchemaAndCatalogReferences() {
    val catalog = loadCatalog()
    val plans = loadStarterPlans()

    assertEquals(1, plans.schemaVersion)
    assertEquals(8, plans.workouts.size)
    assertEquals(2, plans.rotations.size)
    assertTrue(plans.rotations.all { it.enabledByDefault })
    assertEquals(
      "Starter plans must contain 0 supersetGroupIds",
      0,
      plans.workouts.sumOf { w -> w.items.count { it.supersetGroupId != null } },
    )

    val exercisesBySlug = catalog.exercises.associateBy { it.id }
    val profilesById = catalog.measurementProfiles.associateBy { it.id }
    val workoutsById = plans.workouts.associateBy { it.id }
    assertEquals("Workout IDs must be unique", plans.workouts.size, workoutsById.size)

    plans.rotations.forEach { rotation ->
      assertTrue("Rotation ${rotation.id} must have workouts", rotation.workoutIds.isNotEmpty())
      rotation.workoutIds.forEach { workoutId ->
        assertTrue("Rotation ${rotation.id} references unknown workout '$workoutId'", workoutId in workoutsById)
      }
    }

    plans.workouts.forEach { workout ->
      assertTrue("Workout ${workout.id} must have items", workout.items.isNotEmpty())
      val supersets = HashMap<String, MutableList<Pair<Int, Int>>>()
      workout.items.forEach { item ->
        assertEquals(TemplateItemType.EXACT_EXERCISE, item.itemType)
        val slug = item.exerciseSlug ?: error("Missing exerciseSlug in ${workout.id}")
        val exercise = exercisesBySlug[slug]
        assertNotNull("Unknown exerciseSlug '$slug' in ${workout.id}", exercise)
        assertTrue("Starter workout ${workout.id} references disabled exercise '$slug'", exercise!!.enabledByDefault)
        assertTrue("targetSetCount > 0 in ${workout.id}/$slug", item.targetSetCount > 0)
        assertTrue("reactiveGoalMin > 0 in ${workout.id}/$slug", item.reactiveGoalMin > 0)
        assertTrue("reactiveGoalMax >= reactiveGoalMin in ${workout.id}/$slug", item.reactiveGoalMax >= item.reactiveGoalMin)
        assertTrue("warmupSetCount >= 0 in ${workout.id}/$slug", item.warmupSetCount >= 0)

        item.targetZone?.let { zone ->
          assertTrue("Invalid targetZone $zone on ${workout.id}/$slug", zone in CardioZone.entries)
          val profile = profilesById.getValue(exercise.measurementProfileId)
          assertTrue("targetZone set on non-cardio exercise $slug (${profile.id})", profile.isSteadyStateCardio || profile.isCycleConditioning)
        }

        item.supersetGroupId?.let { ssId ->
          supersets.getOrPut(ssId) { mutableListOf() }.add(item.targetSetCount to item.warmupSetCount)
        }
      }

      supersets.forEach { (ssId, setCounts) ->
        assertTrue("Superset $ssId in ${workout.id} has < 2 items", setCounts.size >= 2)
        val distinctWorking = setCounts.map { it.first }.distinct()
        assertEquals("Superset $ssId in ${workout.id} has mismatched targetSetCount: $distinctWorking", 1, distinctWorking.size)
      }
    }
  }

  private fun validateExercises(
    catalog: DefaultCatalogPayload,
    familiesById: Map<String, ExerciseFamily>,
    profilesById: Map<String, MeasurementProfile>,
    presetsById: Map<String, me.fru1t.gitgood.core.model.StationPreset>,
  ) {
    val slugs = HashSet<String>(catalog.exercises.size)
    val uuids = HashSet<String>(catalog.exercises.size)
    val names = HashSet<String>(catalog.exercises.size)

    catalog.exercises.forEach { ex ->
      assertTrue("Blank exercise slug", ex.id.isNotBlank())
      assertTrue("Duplicate exercise slug: ${ex.id}", slugs.add(ex.id))
      assertTrue("Blank uuid on ${ex.id}", ex.uuid.isNotBlank())
      assertTrue("Duplicate uuid: ${ex.uuid}", uuids.add(ex.uuid))

      val normalizedName = ex.canonicalName.trim().lowercase()
      assertTrue("Blank canonicalName for ${ex.id}", normalizedName.isNotEmpty())
      assertTrue("Duplicate canonicalName: ${ex.canonicalName}", names.add(normalizedName))

      assertNoForbiddenTokens(ex.canonicalName, "canonicalName on ${ex.id}")
      ex.aliases.forEach { alias -> assertNoForbiddenTokens(alias, "alias on ${ex.id}") }
      ex.setupNotes?.let { notes -> assertNoForbiddenTokens(notes, "setupNotes on ${ex.id}") }

      val family = familiesById[ex.familyId]
      assertNotNull("Unknown familyId ${ex.familyId} on ${ex.id}", family)
      val profile = profilesById[ex.measurementProfileId]
      assertNotNull("Unknown profile ${ex.measurementProfileId} on ${ex.id}", profile)
      assertEquals(
        "ReactiveDimension mismatch on ${ex.id}",
        family!!.reactiveDimension,
        profile!!.reactiveDimension,
      )

      assertTrue("defaultImplementCount in 1..2 on ${ex.id}", ex.defaultImplementCount in 1..2)
      ex.defaultStationPresetId?.let { presetId ->
        val preset = presetsById[presetId]
        assertNotNull("Unknown presetId $presetId on ${ex.id}", preset)
        assertTrue(
          "Preset $presetId must support ${ex.equipmentType} on ${ex.id}",
          preset!!.supportsEquipment(ex.equipmentType),
        )
      }
      assertTrue(
        "Invalid bodyweightFraction ${ex.bodyweightFraction} on ${ex.id}",
        BODYWEIGHT_FRACTION_TIERS.any { abs(it - ex.bodyweightFraction) <= 1e-6 },
      )
      assertTrue(
        "systemicCostFactor out of 0.5..2.0 on ${ex.id}: ${ex.systemicCostFactor}",
        ex.systemicCostFactor in 0.5..2.0,
      )

      assertEquals(
        "Expected strictly 1 primary muscle (1.0) on ${ex.id}",
        1,
        ex.muscleCredits.values.count { abs(it - 1.0) <= 1e-6 },
      )
      assertTrue(
        "Every credit on ${ex.id} must be in {1.0, 0.5, 0.25}",
        ex.muscleCredits.values.all { MuscleCreditTier.fromWeight(it) != null },
      )
      val primaryMuscle = ex.muscleCredits.entries.single { abs(it.value - 1.0) <= 1e-6 }.key
      assertEquals(
        "Primary muscle on ${ex.id} must match family.primaryMuscle",
        family.primaryMuscle,
        primaryMuscle,
      )

      ex.subRegionOverrides?.let { overrides ->
        assertTrue("Empty subRegionOverrides on ${ex.id}", overrides.isNotEmpty())
        assertTrue(
          "subRegionOverrides on ${ex.id} must belong to ${family.primaryMuscle}",
          overrides.keys.all { it.parentGroup == family.primaryMuscle },
        )
        assertEquals("subRegionOverrides sum on ${ex.id}", 1.0, overrides.values.sum(), 1e-6)
      }

      val (_, version) = ex.toExerciseAndVersion(family, profile)
      assertTrue("Invalid MajorSubregionRatios on ${ex.id}", version.majorSubregionRatios.isValid())
    }
  }

  private fun validateCoverageAndDefaults(
    catalog: DefaultCatalogPayload,
    familiesById: Map<String, ExerciseFamily>,
    profilesById: Map<String, MeasurementProfile>,
  ) {
    val coveredPrimaryMuscles = mutableSetOf<MajorMuscleGroup>()
    val coveredSubRegions = mutableSetOf<MuscleSubRegion>()
    val coveredVerbs = mutableSetOf<MovementVerb>()
    val coveredEquipment = mutableSetOf<EquipmentType>()
    val coveredReactive = mutableSetOf<ReactiveDimension>()
    val enabledPrimaryCounts = MajorMuscleGroup.entries.associateWith { 0 }.toMutableMap()

    catalog.exercises.forEach { ex ->
      val family = familiesById.getValue(ex.familyId)
      val profile = profilesById.getValue(ex.measurementProfileId)
      coveredVerbs += ex.movementVerb
      coveredEquipment += ex.equipmentType
      coveredReactive += profile.reactiveDimension

      coveredPrimaryMuscles += family.primaryMuscle
      if (ex.enabledByDefault) {
        enabledPrimaryCounts[family.primaryMuscle] =
          enabledPrimaryCounts.getValue(family.primaryMuscle) + 1
      }
      val shares = ex.subRegionOverrides ?: family.defaultSubRegionShares
      shares.forEach { (subRegion, share) ->
        if (share > 0.0) coveredSubRegions += subRegion
      }
    }

    assertEquals("All 9 MajorMuscleGroups must have primary exercises", MajorMuscleGroup.entries.toSet(), coveredPrimaryMuscles)
    val requiredSubRegions = MuscleSubRegion.entries.filter { it.defaultShare > 0.0 }.toSet()
    val missingSubRegions = requiredSubRegions - coveredSubRegions
    assertTrue("Missing required sub-regions: $missingSubRegions", missingSubRegions.isEmpty())
    assertEquals("All MovementVerbs must be covered", MovementVerb.entries.toSet(), coveredVerbs)
    assertEquals("All 24 EquipmentTypes must be covered", EquipmentType.entries.toSet(), coveredEquipment)
    assertEquals("All 4 ReactiveDimensions must be covered", ReactiveDimension.entries.toSet(), coveredReactive)

    assertTrue("Expected bodyweight-relative exercises", catalog.exercises.any { it.bodyweightFraction > 0.0 })
    assertTrue(
      "Expected pneumatic PSI exercises",
      catalog.exercises.any { profilesById.getValue(it.measurementProfileId).anchorUnitClass == AnchorUnitClass.PRESSURE_PSI },
    )
    assertTrue(
      "Expected pinned-tuple exercises",
      catalog.exercises.any { profilesById.getValue(it.measurementProfileId).pinnedTrackedDimensions.isNotEmpty() },
    )

    assertEquals(
      "Expected 42 dual-implement exercises in default_catalog.json",
      42,
      catalog.exercises.count { it.defaultImplementCount == 2 },
    )
    val bulgarianSplitSquat = catalog.exercises.firstOrNull { it.id == "ex_dumbbell_bulgarian_split_squat" }
    assertNotNull("Expected ex_dumbbell_bulgarian_split_squat", bulgarianSplitSquat)
    assertEquals(2, bulgarianSplitSquat!!.defaultImplementCount)

    MajorMuscleGroup.entries.forEach { muscle ->
      val enabledCount = enabledPrimaryCounts.getValue(muscle)
      assertTrue(
        "Enabled primary count for $muscle must be >= 5, was $enabledCount",
        enabledCount >= 5,
      )
    }

    val allSearchTerms = catalog.exercises.flatMap { listOf(it.canonicalName) + it.aliases }.toSet()
    listOf(
      "Squat",
      "Barbell Bench Press",
      "Lat Pulldown",
      "Pull-Up",
      "Chin-Up",
      "Overhead Press",
      "Barbell Row",
      "Romanian Deadlift",
      "Running (Outdoor)",
    ).forEach { expectedTerm ->
      assertTrue("Missing FitNotes-friendly term: $expectedTerm", expectedTerm in allSearchTerms)
    }
  }

  private fun assertNoForbiddenTokens(text: String, context: String) {
    assertFalse("Markdown `[NEW]` leaked in $context: $text", text.contains("[NEW]"))
    assertFalse("Markdown bold `**` leaked in $context: $text", text.contains("**"))
    assertFalse("Markdown heading `##` leaked in $context: $text", text.contains("##"))
  }

  private fun loadCatalog(): DefaultCatalogPayload =
    DefaultCatalogParser.parseCatalog(resolveAssetFile("default_catalog.json").readText(Charsets.UTF_8))

  private fun loadStarterPlans(): DefaultStarterPlansPayload =
    DefaultCatalogParser.parseStarterPlans(resolveAssetFile("default_starter_plans.json").readText(Charsets.UTF_8))

  private fun resolveAssetFile(filename: String): File {
    val candidates = listOf(
      File("src/main/assets/catalog/$filename"),
      File("core/database/src/main/assets/catalog/$filename"),
    )
    return candidates.firstOrNull { it.exists() }
      ?: error("Could not find $filename in ${candidates.map { it.absolutePath }}")
  }
}
