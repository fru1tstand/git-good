package me.fru1t.gitgood.tools.sim

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Result of parsing a partial or full JSON override into an [XpEconomyConfig]. */
internal data class LoadedConfigOverride(
  val config: XpEconomyConfig,
  val overriddenKeys: List<String>,
)

/**
 * Type-safe, reflection-free parser for partial or full `XpEconomyConfig` JSON files.
 * Unknown keys fail fast with an explicit error so typos never silently run baseline values.
 */
internal object XpEconomyConfigJsonLoader {
  private val json = Json { ignoreUnknownKeys = false }

  fun loadOverride(file: File, base: XpEconomyConfig = XpEconomyConfig.Default): LoadedConfigOverride {
    require(file.isFile) { "Config override file not found: ${file.path}" }
    val root = json.parseToJsonElement(file.readText(Charsets.UTF_8)) as? JsonObject
      ?: error("Config override JSON root must be an object: ${file.path}")
    return applyOverrides(root, base)
  }

  fun applyOverrides(
    root: JsonObject,
    base: XpEconomyConfig = XpEconomyConfig.Default,
  ): LoadedConfigOverride {
    var cfg = base
    val applied = mutableListOf<String>()

    for ((key, element) in root) {
      val prim = element as? JsonPrimitive
        ?: error("Override '$key' must be a JSON number primitive.")
      if (prim.isString) {
        error("Override '$key' must be a JSON number, got string '${prim.content}'.")
      }
      cfg = applyKey(cfg, key, prim)
      applied += key
    }
    return LoadedConfigOverride(config = cfg, overriddenKeys = applied.sorted())
  }

  private fun applyKey(cfg: XpEconomyConfig, key: String, v: JsonPrimitive): XpEconomyConfig = when (key) {
    // §1 Capacity & EWMA
    "capacityTauDays" -> cfg.copy(capacityTauDays = v.double)
    "acuteTauDays" -> cfg.copy(acuteTauDays = v.double)
    "minBaselineCredit" -> cfg.copy(minBaselineCredit = v.double)
    "neglectWarningRatio" -> cfg.copy(neglectWarningRatio = v.double)
    "neglectNeglectedRatio" -> cfg.copy(neglectNeglectedRatio = v.double)
    "activeMuscleCapacityThreshold" -> cfg.copy(activeMuscleCapacityThreshold = v.double)
    "templateCompletionThresholdNormal" -> cfg.copy(templateCompletionThresholdNormal = v.double)
    "templateCompletionThresholdDeload" -> cfg.copy(templateCompletionThresholdDeload = v.double)
    "capacityHighLookbackDays" -> cfg.copy(capacityHighLookbackDays = v.int)
    "capacityHighMinMargin" -> cfg.copy(capacityHighMinMargin = v.double)
    "coldStartSessionThreshold" -> cfg.copy(coldStartSessionThreshold = v.int)
    "layoffThresholdDays" -> cfg.copy(layoffThresholdDays = v.int)
    "layoffRampDays" -> cfg.copy(layoffRampDays = v.int)
    "layoffAnchorStartScale" -> cfg.copy(layoffAnchorStartScale = v.double)

    // Set Stimulus
    "maxEffectiveReps" -> cfg.copy(maxEffectiveReps = v.int)
    "stimulusRepSaturationCoeff" -> cfg.copy(stimulusRepSaturationCoeff = v.double)
    "stimulusIntensityBase" -> cfg.copy(stimulusIntensityBase = v.double)
    "stimulusIntensityWeight" -> cfg.copy(stimulusIntensityWeight = v.double)
    "stimulusIntensityExponent" -> cfg.copy(stimulusIntensityExponent = v.double)
    "stimulusRirCoeff" -> cfg.copy(stimulusRirCoeff = v.double)
    "stimulusReferenceValue" -> cfg.copy(stimulusReferenceValue = v.double)
    "dropSetFatigueMultiplier" -> cfg.copy(dropSetFatigueMultiplier = v.double)

    // M_cap(r)
    "mCapLowRatio" -> cfg.copy(mCapLowRatio = v.double)
    "mCapLowFloor" -> cfg.copy(mCapLowFloor = v.double)
    "mCapFullMinRatio" -> cfg.copy(mCapFullMinRatio = v.double)
    "mCapFullMaxRatio" -> cfg.copy(mCapFullMaxRatio = v.double)
    "mCapOvertrainingTaperBase" -> cfg.copy(mCapOvertrainingTaperBase = v.double)
    "mCapOvertrainingDecayRate" -> cfg.copy(mCapOvertrainingDecayRate = v.double)
    "mCapOvertrainingFloor" -> cfg.copy(mCapOvertrainingFloor = v.double)

    // §2 Prediction, Calibration & Sentiment
    "fallbackRir" -> cfg.copy(fallbackRir = v.double)
    "calibrationAlpha" -> cfg.copy(calibrationAlpha = v.double)
    "calibrationInitialClamp" -> cfg.copy(calibrationInitialClamp = v.double)
    "calibrationInitialClampSessionCount" -> cfg.copy(calibrationInitialClampSessionCount = v.int)
    "calibrationSteadyClamp" -> cfg.copy(calibrationSteadyClamp = v.double)
    "referenceRollingWindowDays" -> cfg.copy(referenceRollingWindowDays = v.int)
    "referenceHysteresisMargin" -> cfg.copy(referenceHysteresisMargin = v.int)
    "prEpsilonKg" -> cfg.copy(prEpsilonKg = v.double)
    "effortSliderLowOverload" -> cfg.copy(effortSliderLowOverload = v.double)
    "effortSliderLowRir" -> cfg.copy(effortSliderLowRir = v.double)
    "effortSliderMidOverload" -> cfg.copy(effortSliderMidOverload = v.double)
    "effortSliderMidRir" -> cfg.copy(effortSliderMidRir = v.double)
    "effortSliderHighOverload" -> cfg.copy(effortSliderHighOverload = v.double)
    "effortSliderHighRir" -> cfg.copy(effortSliderHighRir = v.double)
    "deloadSetReductionFraction" -> cfg.copy(deloadSetReductionFraction = v.double)
    "deloadAnchorReductionFraction" -> cfg.copy(deloadAnchorReductionFraction = v.double)
    "deloadDefaultDurationDays" -> cfg.copy(deloadDefaultDurationDays = v.int)
    "sentimentCalibrationWeight" -> cfg.copy(sentimentCalibrationWeight = v.double)

    // §3 Level Curves
    "seasonalMuscleLevelBase" -> cfg.copy(seasonalMuscleLevelBase = v.double)
    "seasonalMuscleLevelExp" -> cfg.copy(seasonalMuscleLevelExp = v.double)
    "lifetimeMuscleLevelBase" -> cfg.copy(lifetimeMuscleLevelBase = v.double)
    "lifetimeMuscleLevelExp" -> cfg.copy(lifetimeMuscleLevelExp = v.double)
    "lifetimeAthleteLevelBase" -> cfg.copy(lifetimeAthleteLevelBase = v.double)
    "lifetimeAthleteLevelExp" -> cfg.copy(lifetimeAthleteLevelExp = v.double)
    "seasonalAthleteLevelBase" -> cfg.copy(seasonalAthleteLevelBase = v.double)
    "seasonalAthleteLevelExp" -> cfg.copy(seasonalAthleteLevelExp = v.double)

    // §4 Bucket A
    "baseStimulusXpPerUnit" -> cfg.copy(baseStimulusXpPerUnit = v.double)
    "exerciseOutcomeStimulusDivisor" -> cfg.copy(exerciseOutcomeStimulusDivisor = v.double)
    "exerciseOutcomeStimulusCap" -> cfg.copy(exerciseOutcomeStimulusCap = v.double)
    "exerciseSuccessBonusXp" -> cfg.copy(exerciseSuccessBonusXp = v.double)
    "exerciseFailureFirstBonusXp" -> cfg.copy(exerciseFailureFirstBonusXp = v.double)
    "exerciseFailureSubsequentBonusXp" -> cfg.copy(exerciseFailureSubsequentBonusXp = v.double)
    "prCritXp" -> cfg.copy(prCritXp = v.int)
    "maxPrCritsPerExercisePerDay" -> cfg.copy(maxPrCritsPerExercisePerDay = v.int)
    "capacityHighCritXp" -> cfg.copy(capacityHighCritXp = v.int)
    "maxCapacityHighCritsPerMusclePerDay" -> cfg.copy(maxCapacityHighCritsPerMusclePerDay = v.int)

    // §4 Bucket B
    "streakBaseXp" -> cfg.copy(streakBaseXp = v.double)
    "streakPerEffectiveDayXp" -> cfg.copy(streakPerEffectiveDayXp = v.double)
    "streakMaxXp" -> cfg.copy(streakMaxXp = v.int)
    "freeRestMinDays" -> cfg.copy(freeRestMinDays = v.int)
    "freeRestMaxDays" -> cfg.copy(freeRestMaxDays = v.int)
    "streakMissedDayDecayFactor" -> cfg.copy(streakMissedDayDecayFactor = v.double)
    "streakHardResetMissedDays" -> cfg.copy(streakHardResetMissedDays = v.int)
    "feedbackMaxXp" -> cfg.copy(feedbackMaxXp = v.double)
    "feedbackExercisePoolMaxXp" -> cfg.copy(feedbackExercisePoolMaxXp = v.double)
    "feedbackSentimentXp" -> cfg.copy(feedbackSentimentXp = v.double)
    "feedbackAllCompletedXp" -> cfg.copy(feedbackAllCompletedXp = v.double)
    "multiMuscleSecondGroupXp" -> cfg.copy(multiMuscleSecondGroupXp = v.int)
    "multiMuscleThirdGroupXp" -> cfg.copy(multiMuscleThirdGroupXp = v.int)
    "multiMuscleMinExpectedFraction" -> cfg.copy(multiMuscleMinExpectedFraction = v.double)
    "multiMuscleMaxGroups" -> cfg.copy(multiMuscleMaxGroups = v.int)
    "sequentialTemplateBonusXp" -> cfg.copy(sequentialTemplateBonusXp = v.int)
    "branchCompletionBaseXp" -> cfg.copy(branchCompletionBaseXp = v.int)
    "branchCompletionBalanceBonusMaxXp" -> cfg.copy(branchCompletionBalanceBonusMaxXp = v.int)
    "sequentialBranchBonusXp" -> cfg.copy(sequentialBranchBonusXp = v.int)
    "nonZeroAllMusclesWeeklyXp" -> cfg.copy(nonZeroAllMusclesWeeklyXp = v.int)
    "subRegionBalanceXp" -> cfg.copy(subRegionBalanceXp = v.int)
    "subRegionBalanceCooldownDays" -> cfg.copy(subRegionBalanceCooldownDays = v.int)
    "shakeOffRustXp" -> cfg.copy(shakeOffRustXp = v.int)
    "shakeOffRustMinExpectedFraction" -> cfg.copy(shakeOffRustMinExpectedFraction = v.double)
    "shakeOffRustCooldownDays" -> cfg.copy(shakeOffRustCooldownDays = v.int)
    "highDensitySupersetXp" -> cfg.copy(highDensitySupersetXp = v.int)
    "highDensityMinLiftFraction" -> cfg.copy(highDensityMinLiftFraction = v.double)
    "smartImproviserXp" -> cfg.copy(smartImproviserXp = v.int)
    "smartImproviserMinTargetFraction" -> cfg.copy(smartImproviserMinTargetFraction = v.double)
    "firstCommitOfWeekXp" -> cfg.copy(firstCommitOfWeekXp = v.int)
    "bodyweightCheckinXp" -> cfg.copy(bodyweightCheckinXp = v.int)
    "achievementRewardXp" -> cfg.copy(achievementRewardXp = v.int)

    // §5 Multipliers
    "wellRoundedMinMultiplier" -> cfg.copy(wellRoundedMinMultiplier = v.double)
    "wellRoundedMaxMultiplier" -> cfg.copy(wellRoundedMaxMultiplier = v.double)
    "wellRoundedMinRatioThreshold" -> cfg.copy(wellRoundedMinRatioThreshold = v.double)
    "wellRoundedMaxRatioThreshold" -> cfg.copy(wellRoundedMaxRatioThreshold = v.double)
    "overloadMomentumBonus" -> cfg.copy(overloadMomentumBonus = v.double)
    "overloadMomentumConsecutiveCommits" -> cfg.copy(overloadMomentumConsecutiveCommits = v.int)
    "maxCombinedMultiplier" -> cfg.copy(maxCombinedMultiplier = v.double)

    // §7 Addendum
    "intraSessionFatigueStep" -> cfg.copy(intraSessionFatigueStep = v.double)
    "intraSessionFatigueFloor" -> cfg.copy(intraSessionFatigueFloor = v.double)
    "tier0RhoFallback" -> cfg.copy(tier0RhoFallback = v.double)
    "rirBackInferenceStep" -> cfg.copy(rirBackInferenceStep = v.double)
    "rirBackInferenceCap" -> cfg.copy(rirBackInferenceCap = v.double)
    "populationFloorLargeWeekly" -> cfg.copy(populationFloorLargeWeekly = v.double)
    "populationFloorSmallWeekly" -> cfg.copy(populationFloorSmallWeekly = v.double)
    "populationAgeReferenceStart" -> cfg.copy(populationAgeReferenceStart = v.int)
    "populationAgeReferenceEnd" -> cfg.copy(populationAgeReferenceEnd = v.int)
    "populationAgeSlopePerYear" -> cfg.copy(populationAgeSlopePerYear = v.double)
    "populationAgeFloorFactor" -> cfg.copy(populationAgeFloorFactor = v.double)
    "populationSexFemaleFactor" -> cfg.copy(populationSexFemaleFactor = v.double)
    "warmupQuickAddPercent" -> cfg.copy(warmupQuickAddPercent = v.double)
    "warmupQuickAddReps" -> cfg.copy(warmupQuickAddReps = v.int)
    "warmupRampLightThresholdKg" -> cfg.copy(warmupRampLightThresholdKg = v.double)
    "strengthQuickAddReps" -> cfg.copy(strengthQuickAddReps = v.int)
    "enduranceQuickAddReps" -> cfg.copy(enduranceQuickAddReps = v.int)
    "subRegionL1ImprovementMinDelta" -> cfg.copy(subRegionL1ImprovementMinDelta = v.double)
    "subRegionWatermarkResetDays" -> cfg.copy(subRegionWatermarkResetDays = v.int)
    "subRegionWatermarkUpwardDriftThreshold" -> cfg.copy(subRegionWatermarkUpwardDriftThreshold = v.double)

    // §3.1 Cardio Aerobic Stimulus & Cost Bounds
    "cardioZone2MinutesPerSetEq" -> cfg.copy(cardioZone2MinutesPerSetEq = v.double)
    "cardioZone34MinutesPerSetEq" -> cfg.copy(cardioZone34MinutesPerSetEq = v.double)
    "cardioZone5MinutesPerSetEq" -> cfg.copy(cardioZone5MinutesPerSetEq = v.double)
    "cardioSoftCapStartMinutes" -> cfg.copy(cardioSoftCapStartMinutes = v.double)
    "cardioSoftCapLogScaleMinutes" -> cfg.copy(cardioSoftCapLogScaleMinutes = v.double)
    "minSystemicCostFactor" -> cfg.copy(minSystemicCostFactor = v.double)
    "maxSystemicCostFactor" -> cfg.copy(maxSystemicCostFactor = v.double)

    else -> error("Unknown XpEconomyConfig key: '$key'")
  }
}
