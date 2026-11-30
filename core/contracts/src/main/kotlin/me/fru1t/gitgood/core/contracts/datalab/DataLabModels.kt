package me.fru1t.gitgood.core.contracts.datalab

import java.time.LocalDate
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.workout.ContributionDaySummary
import me.fru1t.gitgood.core.contracts.workout.PinnedChartData
import me.fru1t.gitgood.core.contracts.workout.RepMaxPrEntry
import me.fru1t.gitgood.core.contracts.workout.ScrimHistoryDay
import me.fru1t.gitgood.core.contracts.workout.ScrimProjectionPoint
import me.fru1t.gitgood.core.contracts.workout.ScrimVersionSummary
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CachedInsight
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.SubRegionWindow

/** Single vertex on the 9-muscle Nonagon Skill Graph (`View 18`). */
@Serializable
data class NonagonVertex(
  val muscleId: MajorMuscleGroup,
  val capacity42d: Double,
  val actualCapacityShare: Double,
  val targetCapacityShare: Double,
  val nonagonNormalizedScore: Double,
  val populationFloorRatio: Double? = null,
  val activeThresholdMet: Boolean,
)

/** Per-muscle state displayed on the Data Lab Dual-Layer Body Heatmap (`View 18`). */
@Serializable
data class HeatmapMuscleItem(
  val muscleId: MajorMuscleGroup,
  val capacity42d: Double,
  val acute7d: Double,
  val freshness: Double,
  val neglectRatio: Double,
  val neglectState: NeglectState,
  val isColdStart: Boolean,
  val isInjuryFlagged: Boolean,
)

/** Whole-body analytics overview state powering `View 18`. */
@Serializable
data class DataLabOverview(
  val nonagonVertices: List<NonagonVertex>,
  val pushPullRatio: Double? = null,
  val posteriorQuadsRatio: Double? = null,
  val heatmapMuscles: List<HeatmapMuscleItem>,
  val stickFigureMode: Boolean,
  val contributionDays: List<ContributionDaySummary> = emptyList(),
  val archivedRewindsCount: Int = 0,
  val pinnedCharts: List<PinnedChartData> = emptyList(),
  val savedCharts: List<CustomChartConfig> = emptyList(),
  val insights: List<CachedInsight> = emptyList(),
  val totalCommitsCount: Int = 0,
)

/** Date-indexed point used across Data Lab and Custom Chart series. */
@Serializable
data class ChartDataPoint(
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val value: Double,
  val label: String = "",
)

/** Computed series payload for Custom Chart preview (`View 20`). */
@Serializable
data class ChartSeriesData(
  val config: CustomChartConfig,
  val primaryPoints: List<ChartDataPoint> = emptyList(),
  val secondaryPoints: List<ChartDataPoint> = emptyList(),
)

/** Multi-metric Hero Combination Chart series for Muscle Deep-Dive (`View 19`). */
@Serializable
data class HeroChartSeries(
  val timeframe: ChartTimeframe,
  val isNormalized: Boolean,
  val msi: List<ChartDataPoint> = emptyList(),
  val capacity: List<ChartDataPoint> = emptyList(),
  val volume: List<ChartDataPoint> = emptyList(),
  val effort: List<ChartDataPoint> = emptyList(),
  val bodyweightOverlay: List<ChartDataPoint> = emptyList(),
)

/** Logged set scatter point plotted alongside the `A(R)` decay curve. */
@Serializable
data class DecayScatterPoint(
  val reactive: Int,
  val anchorSi: Double,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val excludedFromCurveFit: Boolean = false,
)

/** Strength-Endurance decay curve (`R in 1..30`) + scatter points (`View 19`). */
@Serializable
data class DecayCurveData(
  val referenceExerciseId: String? = null,
  val referenceExerciseName: String? = null,
  val a1e: Double? = null,
  val ke: Double? = null,
  val curvePoints: List<ScrimProjectionPoint> = emptyList(),
  val scatterPoints: List<DecayScatterPoint> = emptyList(),
)

/** Single sub-region row comparing target vs. actual share (`View 19` & `Overlay`). */
@Serializable
data class SubRegionRow(
  val subRegion: MuscleSubRegion,
  val targetShare: Double,
  val actualShare: Double,
  val deltaShare: Double,
)

/** Sub-Region target-vs-actual breakdown over `7d` / `42d` / `Season`. */
@Serializable
data class SubRegionBalanceView(
  val muscleId: MajorMuscleGroup,
  val window: SubRegionWindow,
  val rows: List<SubRegionRow>,
  val l1Error: Double,
  val recentBalanceBonusEarned: Boolean = false,
)

/** Exercise share of stimulus for a muscle over the selected window (`View 19`). */
@Serializable
data class ExerciseRotationSlice(
  val exerciseId: String,
  val canonicalName: String,
  val stimulusShare: Double,
  val totalStimulus: Double,
)

/** Aggregate left-vs-right reactive delta across unilateral split sets (`View 19`). */
@Serializable
data class LrAsymmetrySummary(
  val totalSplitSets: Int,
  val totalLeftReactive: Int,
  val totalRightReactive: Int,
  val meanDeltaPct: Double,
)

/** Top exercise summary row in Muscle Deep-Dive (`View 19`). */
@Serializable
data class MuscleExerciseSummary(
  val exerciseId: String,
  val canonicalName: String,
  val isPrimary: Boolean,
  val sessionCount: Int,
  val latestA1e: Double? = null,
)

/** Per-exercise calibration row surfaced in the Calibration Inspector drawer (`View 19`). */
@Serializable
data class ExerciseCalibrationInspectorRow(
  val exerciseId: String,
  val canonicalName: String,
  val pinnedTupleKey: String,
  val sem: Double?,
  val ke: Double?,
  val sessionCount: Int,
  val activeClampPct: Double,
)

/** Calibration Inspector state for one `(muscleId, anchorUnitClass)` (`View 19`). */
@Serializable
data class CalibrationInspectorState(
  val muscleId: MajorMuscleGroup,
  val anchorUnitClass: AnchorUnitClass,
  val msi: Double? = null,
  val currentReferenceExerciseId: String? = null,
  val currentReferenceExerciseName: String? = null,
  val isManualOverride: Boolean = false,
  val exerciseParams: List<ExerciseCalibrationInspectorRow> = emptyList(),
)

/** Complete Muscle Group Deep-Dive state powering `View 19`. */
@Serializable
data class MuscleDeepDiveState(
  val muscleId: MajorMuscleGroup,
  val capacity42d: Double,
  val acute7d: Double,
  val freshness: Double,
  val neglectRatio: Double,
  val neglectState: NeglectState,
  val coldStartSessionsCount: Int,
  val isColdStart: Boolean,
  val populationFloorRatio: Double? = null,
  val activeInjuryWindow: RecoveryWindow? = null,
  val heroSeries: HeroChartSeries,
  val decayCurve: DecayCurveData,
  val subRegionBalance: SubRegionBalanceView,
  val top3ReferenceContenders: List<ReferenceContender> = emptyList(),
  val rotationMix: List<ExerciseRotationSlice> = emptyList(),
  val lrAsymmetry: LrAsymmetrySummary? = null,
  val densityTrend: List<ChartDataPoint> = emptyList(),
  val topExercises: List<MuscleExerciseSummary> = emptyList(),
  val calibrationInspector: CalibrationInspectorState,
  val hasBodyweightRecords: Boolean = false,
)

/** Per-exercise deep analytics sub-tab state (`View 19`). */
@Serializable
data class PerExerciseAnalytics(
  val exercise: Exercise,
  val activeVersion: ExerciseVersion,
  val availablePinnedTuples: List<String> = emptyList(),
  val selectedPinnedTupleKey: String = "",
  val prTable: List<RepMaxPrEntry> = emptyList(),
  val est1RmTrend: List<ChartDataPoint> = emptyList(),
  val volumeTrend: List<ChartDataPoint> = emptyList(),
  val commitHistory: List<ScrimHistoryDay> = emptyList(),
  val versionHistory: List<ScrimVersionSummary> = emptyList(),
  val latestA1e: Double? = null,
)
