package me.fru1t.gitgood.infra.portability

import java.time.DayOfWeek
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.settings.DataFilePortabilityGateway
import me.fru1t.gitgood.core.contracts.settings.FullDataSnapshot
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.AchievementProgress
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.BiologicalSex
import me.fru1t.gitgood.core.model.BranchTemplateLink
import me.fru1t.gitgood.core.model.CachedInsight
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.ChartAxisMode
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.model.ChartSeriesSpec
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.CycleStatus
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.FixtureTag
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.PredictionTelemetry
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.RewindHighlights
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SoftConsolidationDismissal
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.TemplateMuscleBaseline
import me.fru1t.gitgood.core.model.UnitIncrementSteps
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.VibrateIntensity
import me.fru1t.gitgood.core.model.VibratePattern
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures

internal object PortabilityTestFixtures {
  val BASE_DATE: LocalDate = SyntheticFixtures.DEFAULT_DATE
  const val BASE_UTC: Long = SyntheticFixtures.DEFAULT_UTC_MILLIS

  fun richSnapshot(): FullDataSnapshot {
    val family = SyntheticFixtures.exerciseFamily()
    val cardioFamily = SyntheticFixtures.exerciseFamily(
      id = "fam_cardio_1",
      name = "Synthetic Steady Cardio",
      primaryMuscle = MajorMuscleGroup.CARDIO,
      reactiveDimension = ReactiveDimension.DURATION,
    )
    val preset = SyntheticFixtures.stationPreset()
    val (exerciseRaw, version) = SyntheticFixtures.exerciseWithVersion()
    val exercise = exerciseRaw.copy(
      defaultStationPresetId = preset.id,
      fixtures = listOf(FixtureTag.FLAT_BENCH),
    )
    val (cardioEx, cardioVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_cardio_1",
      canonicalName = "Synthetic Treadmill Run",
      movementVerb = MovementVerb.CONDITIONING,
      equipmentType = EquipmentType.TREADMILL,
      defaultLoadMode = LoadMode.WHOLE_BODY,
      familyId = cardioFamily.id,
      profile = MeasurementProfile.P06,
      ratios = MajorSubregionRatios(majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0)),
    )
    val tplUpper = SyntheticFixtures.workoutTemplate(
      id = "tpl_upper_1",
      name = "Synthetic Upper A",
      items = SyntheticFixtures.workoutTemplate(id = "tpl_upper_1").items + TemplateItem(
        id = "tpl_upper_1_item_cardio",
        templateId = "tpl_upper_1",
        sortOrder = 1,
        itemType = TemplateItemType.FAMILY_SLOT,
        slotFamilyId = cardioFamily.id,
        targetSetCount = 1,
        reactiveGoalMin = 900,
        reactiveGoalMax = 900,
        targetZone = CardioZone.ZONE_2,
      ),
    )
    val tplLower = SyntheticFixtures.workoutTemplate(
      id = "tpl_lower_1",
      name = "Synthetic Lower A",
      items = emptyList(),
    )
    val branchWithTemplates = SyntheticFixtures.branchWithTemplates(
      templates = listOf(tplUpper, tplLower),
    )
    val cycleWithStates = SyntheticFixtures.branchCycle(status = CycleStatus.OPEN)
    val draftAgg = SyntheticFixtures.draftAggregate()
    val commitAgg = SyntheticFixtures.commitAggregate()
    val firstSegment = commitAgg.segments.single()
    val firstSection = firstSegment.sections.single()
    val firstCommitExercise = firstSection.exercises.single()
    val firstCommitSet = firstCommitExercise.sets.first()

    return FullDataSnapshot(
      schemaVersion = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
      exportedAtUtc = BASE_UTC,
      appVersion = "1.0.0-test",
      exerciseFamilies = listOf(family, cardioFamily),
      exercises = listOf(exercise, cardioEx),
      exerciseVersions = listOf(version, cardioVer),
      softConsolidationDismissals = listOf(
        SoftConsolidationDismissal(
          id = "dismiss_1",
          exerciseId = exercise.uuid,
          suggestedCanonicalName = "Synthetic Flat Barbell Press",
          dismissedAtUtc = BASE_UTC,
        ),
      ),
      stationPresets = listOf(
        preset.copy(stepsByUnit = preset.stepsByUnit + (InputUnit.INTENSITY to UnitIncrementSteps(1.0))),
      ),
      branches = listOf(branchWithTemplates.branch),
      workoutTemplates = listOf(tplUpper.template, tplLower.template),
      branchTemplateLinks = listOf(
        BranchTemplateLink(branchId = branchWithTemplates.branch.id, templateId = tplUpper.template.id, sortOrder = 0),
        BranchTemplateLink(branchId = branchWithTemplates.branch.id, templateId = tplLower.template.id, sortOrder = 1),
      ),
      templateItems = tplUpper.items,
      branchCycles = listOf(cycleWithStates.cycle),
      cycleTemplateStates = cycleWithStates.templateStates,
      drafts = listOf(draftAgg.draft),
      draftSections = draftAgg.sections.map { it.section },
      draftExercises = draftAgg.sections.flatMap { s -> s.exercises.map { it.exercise.copy(targetZone = CardioZone.ZONE_2) } },
      draftSets = draftAgg.sections.flatMap { s -> s.exercises.flatMap { ex -> ex.sets.map { it.copy(targetZone = CardioZone.ZONE_2) } } },
      commits = listOf(commitAgg.commit),
      commitSegments = listOf(firstSegment.segment),
      commitSections = listOf(firstSection.section),
      commitExercises = listOf(firstCommitExercise.exercise),
      commitSets = firstCommitExercise.sets.map { it.copy(targetZone = CardioZone.ZONE_3_4) },
      predictionTelemetry = listOf(
        PredictionTelemetry(
          id = "tele_1",
          commitSetId = firstCommitSet.id,
          exerciseId = exercise.uuid,
          exerciseVersionId = version.id,
          pinnedTupleKey = "",
          predictedAnchor = 60.0,
          predictedReactive = 10,
          predictionTier = 1,
          actualAnchor = firstCommitSet.rawAnchor,
          actualReactive = firstCommitSet.rawReactive,
          effortSlider = 5,
          intraSessionFatigue = 0.0,
          rirFeedback = RirFeedback.MODERATE,
          recordedAtUtc = BASE_UTC,
        ),
      ),
      ledgerEntries = listOf(SyntheticFixtures.ledgerEntry()),
      achievementProgress = listOf(
        AchievementProgress(
          achievementId = AchievementId.FIRST_COMMIT,
          completionCount = 1,
          currentSiProgress = 1.0,
          nextSiTarget = 1.0,
          lastUnlockedAtUtc = BASE_UTC,
        ),
      ),
      quarterlyRewindSnapshots = listOf(
        QuarterlyRewindSnapshot(
          seasonId = SeasonId.of(2025, 4),
          startLocalDate = LocalDate.of(2025, 10, 1),
          endLocalDate = LocalDate.of(2025, 12, 31),
          viewed = true,
          finalSeasonalAthleteLevel = 4,
          totalSeasonalXp = 620,
          muscleFinalLevels = mapOf(MajorMuscleGroup.CHEST to 3),
          totalCommits = 12,
          totalWorkingSets = 96,
          totalEffectiveTonnageSi = 18_500.0,
          totalCardioDistanceSi = 5_000.0,
          longestEffectiveStreak = 14.0,
          completedBranchCyclesCount = 2,
          highlights = RewindHighlights(
            topPrs = listOf("Synthetic Barbell Bench Press: 80kg x 5"),
            capacityHighMuscles = listOf(MajorMuscleGroup.CHEST),
            unlockedAchievements = listOf(AchievementId.FIRST_COMMIT),
          ),
          generatedAtUtc = BASE_UTC - 86_400_000L,
        ),
      ),
      bodyweightRecords = listOf(SyntheticFixtures.bodyweightRecord()),
      recoveryWindows = listOf(SyntheticFixtures.recoveryWindow()),
      exerciseCalibrations = listOf(
        ExerciseCalibration(
          exerciseId = exercise.uuid,
          pinnedTupleKey = "",
          ke = 0.032,
          sessionCount = 4,
          updatedAtUtc = BASE_UTC,
        ),
      ),
      exerciseMuscleScales = listOf(
        ExerciseMuscleScale(
          exerciseId = exercise.uuid,
          pinnedTupleKey = "",
          muscleId = MajorMuscleGroup.CHEST,
          sem = 1.05,
          updatedAtUtc = BASE_UTC,
        ),
      ),
      muscleStrengthIndices = listOf(
        MuscleStrengthIndex(
          muscleId = MajorMuscleGroup.CHEST,
          anchorUnitClass = AnchorUnitClass.MASS_KG,
          referenceExerciseId = exercise.uuid,
          msi = 100.0,
          isManualOverride = false,
          updatedAtUtc = BASE_UTC,
        ),
      ),
      templateMuscleBaselines = listOf(
        TemplateMuscleBaseline(
          templateId = tplUpper.template.id,
          muscleId = MajorMuscleGroup.CHEST,
          expectedLoad = 120.0,
          qualifyingSessionCount = 3,
          updatedAtUtc = BASE_UTC,
        ),
      ),
      derivedDailySnapshots = listOf(
        DerivedDailySnapshot(
          localDate = BASE_DATE,
          muscleId = MajorMuscleGroup.CHEST,
          dailyLoad = 115.0,
          capacity42d = 85.0,
          acute7d = 95.0,
          freshness = 0.88,
          neglectRatio = 1.11,
          dailySystemicLoad = 140.0,
          dailyXp = 45,
          commitCount = 1,
        ),
      ),
      customChartConfigs = listOf(
        CustomChartConfig(
          id = "chart_1",
          title = "Synthetic Chest MSI",
          axisMode = ChartAxisMode.SINGLE,
          primarySeries = ChartSeriesSpec(
            metric = ChartMetric.MSI,
            scopeType = ChartScopeType.MUSCLE,
            scopeId = MajorMuscleGroup.CHEST.name,
          ),
          timeframe = ChartTimeframe.DAYS_90,
          pinnedToToday = true,
          pinOrder = 0,
        ),
      ),
      cachedInsights = listOf(
        CachedInsight(
          id = "insight_1",
          ruleId = "synthetic_rest_corr",
          title = "Synthetic Rest Correlation",
          summary = "Synthetic observation summary.",
          bucketAN = 12,
          bucketBN = 14,
          metricDelta = 0.12,
          dismissed = false,
          computedAtUtc = BASE_UTC,
        ),
      ),
      userPreferences = UserPreferences(
        unitSystem = UnitSystem.METRIC,
        weekStartDay = DayOfWeek.SUNDAY,
        defaultRestSeconds = 90,
        vibrateEnabled = false,
        vibratePattern = VibratePattern.TRIPLE,
        vibrateIntensity = VibrateIntensity.STRONG,
        chimeSound = ChimeSound.BELL,
        chimeVolume = 0.5f,
        age = 29,
        sex = BiologicalSex.MALE,
        stickFigureMode = true,
        activeBranchId = branchWithTemplates.branch.id,
        lastCatchupLocalDate = BASE_DATE,
        effectiveStreakRaw = 7.5,
      ),
    )
  }
}
