package me.fru1t.gitgood.core.model

import kotlin.math.exp
import kotlin.math.pow

/** Power-law level curve parameters: `XP_to_next(L) = round(base * L^exp)`. */
data class LevelCurveParams(
  val base: Double,
  val exponent: Double,
)

/**
 * Centralized immutable configuration mirroring every tunable constant in `docs/v1 XP_ECONOMY.md` §§1–7
 * and `docs/v1 PRD.md` §2.
 */
data class XpEconomyConfig(
  // §1 Capacity & EWMA Constants
  val capacityTauDays: Double = 42.0,
  val acuteTauDays: Double = 7.0,
  val minBaselineCredit: Double = 0.5,
  val neglectWarningRatio: Double = 0.50,
  val neglectNeglectedRatio: Double = 0.25,
  val activeMuscleCapacityThreshold: Double = 0.15,
  val templateCompletionThresholdNormal: Double = 0.80,
  val templateCompletionThresholdDeload: Double = 0.50,
  val capacityHighLookbackDays: Int = 90,
  val capacityHighMinMargin: Double = 0.05,
  val coldStartSessionThreshold: Int = 6,
  val layoffThresholdDays: Int = 42,
  val layoffRampDays: Int = 14,
  val layoffAnchorStartScale: Double = 0.85,

  // Set Stimulus Formula (v1 PRD §2.1 #1 & XP_ECONOMY §4)
  val maxEffectiveReps: Int = 30,
  val stimulusRepSaturationCoeff: Double = 0.15,
  val stimulusIntensityBase: Double = 0.35,
  val stimulusIntensityWeight: Double = 0.65,
  val stimulusIntensityExponent: Double = 1.5,
  val stimulusRirCoeff: Double = 0.25,
  val stimulusReferenceValue: Double = DEFAULT_STIMULUS_REFERENCE,
  val dropSetFatigueMultiplier: Double = 0.75,

  // Single-Pass M_cap(r) Curve (§1)
  val mCapLowRatio: Double = 0.50,
  val mCapLowFloor: Double = 0.75,
  val mCapFullMinRatio: Double = 0.80,
  val mCapFullMaxRatio: Double = 1.50,
  val mCapOvertrainingTaperBase: Double = 0.50,
  val mCapOvertrainingDecayRate: Double = 1.0,
  val mCapOvertrainingFloor: Double = 0.25,

  // §2 Prediction, Calibration & Sentiment Constants
  val fallbackRir: Double = 2.0,
  val calibrationAlpha: Double = 0.20,
  val calibrationInitialClamp: Double = 0.15,
  val calibrationInitialClampSessionCount: Int = 5,
  val calibrationSteadyClamp: Double = 0.05,
  val referenceRollingWindowDays: Int = 91,
  val referenceHysteresisMargin: Int = 2,
  val prEpsilonKg: Double = 0.25,
  val effortSliderLowOverload: Double = -0.10,
  val effortSliderLowRir: Double = 5.0,
  val effortSliderMidOverload: Double = 0.015,
  val effortSliderMidRir: Double = 2.0,
  val effortSliderHighOverload: Double = 0.065,
  val effortSliderHighRir: Double = 0.0,
  val deloadSetReductionFraction: Double = 0.40,
  val deloadAnchorReductionFraction: Double = 0.10,
  val deloadDefaultDurationDays: Int = 7,
  val sentimentCalibrationWeight: Double = 0.25,

  // §3 Level Curves
  val seasonalMuscleLevelBase: Double = 120.0,
  val seasonalMuscleLevelExp: Double = 1.20,
  val lifetimeMuscleLevelBase: Double = 150.0,
  val lifetimeMuscleLevelExp: Double = 1.38,
  val lifetimeAthleteLevelBase: Double = 1200.0,
  val lifetimeAthleteLevelExp: Double = 1.35,
  val seasonalAthleteLevelBase: Double = 900.0,
  val seasonalAthleteLevelExp: Double = 1.22,

  // §4 Bucket A — Workout Effort XP
  val baseStimulusXpPerUnit: Double = 18.0,
  val exerciseOutcomeStimulusDivisor: Double = 3.0,
  val exerciseOutcomeStimulusCap: Double = 1.5,
  val exerciseSuccessBonusXp: Double = 20.0,
  val exerciseFailureFirstBonusXp: Double = 15.0,
  val exerciseFailureSubsequentBonusXp: Double = 10.0,
  val prCritXp: Int = 45,
  val maxPrCritsPerExercisePerDay: Int = 1,
  val capacityHighCritXp: Int = 45,
  val maxCapacityHighCritsPerMusclePerDay: Int = 1,

  // §4 Bucket B — Nominal, Consistency & Balance XP
  val streakBaseXp: Double = 20.0,
  val streakPerEffectiveDayXp: Double = 5.0,
  val streakMaxXp: Int = 70,
  val freeRestMinDays: Int = 1,
  val freeRestMaxDays: Int = 3,
  val streakMissedDayDecayFactor: Double = 0.65,
  val streakHardResetMissedDays: Int = 8,
  val feedbackMaxXp: Double = 32.0,
  val feedbackExercisePoolMaxXp: Double = 24.0,
  val feedbackSentimentXp: Double = 4.0,
  val feedbackAllCompletedXp: Double = 4.0,
  val multiMuscleSecondGroupXp: Int = 20,
  val multiMuscleThirdGroupXp: Int = 40,
  val multiMuscleMinExpectedFraction: Double = 0.25,
  val multiMuscleMaxGroups: Int = 3,
  val sequentialTemplateBonusXp: Int = 20,
  val branchCompletionBaseXp: Int = 40,
  val branchCompletionBalanceBonusMaxXp: Int = 110,
  val sequentialBranchBonusXp: Int = 50,
  val nonZeroAllMusclesWeeklyXp: Int = 35,
  val subRegionBalanceXp: Int = 30,
  val subRegionBalanceCooldownDays: Int = 7,
  val shakeOffRustXp: Int = 35,
  val shakeOffRustMinExpectedFraction: Double = 0.50,
  val shakeOffRustCooldownDays: Int = 14,
  val highDensitySupersetXp: Int = 25,
  val highDensityMinLiftFraction: Double = 0.10,
  val smartImproviserXp: Int = 15,
  val smartImproviserMinTargetFraction: Double = 0.80,
  val firstCommitOfWeekXp: Int = 40,
  val bodyweightCheckinXp: Int = 20,
  val achievementRewardXp: Int = 25,

  // §5 Multiplier Stacking
  val wellRoundedMinMultiplier: Double = 1.05,
  val wellRoundedMaxMultiplier: Double = 1.15,
  val wellRoundedMinRatioThreshold: Double = 0.40,
  val wellRoundedMaxRatioThreshold: Double = 0.75,
  val overloadMomentumBonus: Double = 0.05,
  val overloadMomentumConsecutiveCommits: Int = 2,
  val maxCombinedMultiplier: Double = 1.20,

  // §7 Addendum Parameters (#1, #3, #4, #5, #9, #11)
  val intraSessionFatigueStep: Double = 0.025,
  val intraSessionFatigueFloor: Double = 0.75,
  val tier0RhoFallback: Double = 0.80,
  val rirBackInferenceStep: Double = 0.5,
  val rirBackInferenceCap: Double = 5.0,
  val populationFloorLargeWeekly: Double = 3.0,
  val populationFloorSmallWeekly: Double = 1.5,
  val populationAgeReferenceStart: Int = 35,
  val populationAgeReferenceEnd: Int = 75,
  val populationAgeSlopePerYear: Double = 0.008,
  val populationAgeFloorFactor: Double = 0.68,
  val populationSexFemaleFactor: Double = 0.85,
  val warmupQuickAddPercent: Double = 0.50,
  val warmupQuickAddReps: Int = 8,
  val warmupRampLightThresholdKg: Double = 40.0,
  val strengthQuickAddReps: Int = 5,
  val enduranceQuickAddReps: Int = 15,
  val subRegionL1ImprovementMinDelta: Double = 0.02,
  val subRegionWatermarkResetDays: Int = 7,
  val subRegionWatermarkUpwardDriftThreshold: Double = 0.05,

  // §3.1 Cardio Aerobic Stimulus & Cost Bounds
  val cardioZone2MinutesPerSetEq: Double = 3.0,
  val cardioZone34MinutesPerSetEq: Double = 2.4,
  val cardioZone5MinutesPerSetEq: Double = 2.0,
  val cardioSoftCapStartMinutes: Double = 60.0,
  val cardioSoftCapLogScaleMinutes: Double = 20.0,
  val minSystemicCostFactor: Double = 0.5,
  val maxSystemicCostFactor: Double = 2.0,
) {
  /** Exact continuous-decay daily EWMA alpha: `1 - exp(-1 / tauDays)`. */
  fun ewmaAlpha(tauDays: Double): Double = 1.0 - exp(-1.0 / tauDays)

  /** Power-law level curve parameters for the given [track]. */
  fun levelCurveParams(track: LevelTrack): LevelCurveParams = when (track) {
    LevelTrack.SEASONAL_MUSCLE -> LevelCurveParams(seasonalMuscleLevelBase, seasonalMuscleLevelExp)
    LevelTrack.LIFETIME_MUSCLE -> LevelCurveParams(lifetimeMuscleLevelBase, lifetimeMuscleLevelExp)
    LevelTrack.LIFETIME_ATHLETE -> LevelCurveParams(lifetimeAthleteLevelBase, lifetimeAthleteLevelExp)
    LevelTrack.SEASONAL_ATHLETE -> LevelCurveParams(seasonalAthleteLevelBase, seasonalAthleteLevelExp)
  }

  companion object {
    /** Exact raw stimulus at standard reference set `(R = 8, rho = 0.80, RIR = 2.0)` (~1.9760). */
    val DEFAULT_STIMULUS_REFERENCE: Double =
      (8.0 / (1.0 + 0.15 * 8.0)) *
        (0.35 + 0.65 * 0.80.pow(1.5)) *
        (1.0 / (1.0 + 0.25 * 2.0))

    val Default: XpEconomyConfig = XpEconomyConfig()
  }
}
