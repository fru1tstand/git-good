package me.fru1t.gitgood.core.contracts.workout

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot

/** Point on the `A(R) = A_{1,e} * R^{-k_e}` projection curve (`R in 1..30`). */
@Serializable
data class ScrimProjectionPoint(
  val reactive: Int,
  val projectedAnchor: Double,
)

/** Historical set displayed in the Exercise Bottom Scrim's tap-to-copy Multi-Day History list. */
@Serializable
data class ScrimHistorySetItem(
  val rawAnchor: Double,
  val rawReactive: Int,
  val effectiveLoadSi: Double,
  val attributes: SetAttributes,
  val stationSnapshot: StationSnapshot,
  val prFlags: PrFlags = PrFlags(),
)

/** Single historical commit day containing sets for this exercise. */
@Serializable
data class ScrimHistoryDay(
  val commitId: String,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val sets: List<ScrimHistorySetItem>,
)

/** Rep-Max PR table entry scoped to `(exercise, selectedPinnedTupleKey)`. */
@Serializable
data class RepMaxPrEntry(
  val reactiveCount: Int,
  val bestAnchor: Double,
  val effectiveLoadSi: Double,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val achievedLocalDate: LocalDate,
  val commitId: String,
)

/** Date-indexed scalar point for Est. 1RM and Volume trend mini-charts. */
@Serializable
data class TrendPoint(
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val value: Double,
)

/** Calibration status card displayed inside the Exercise Bottom Scrim (`View 8`). */
@Serializable
data class ScrimCalibrationCard(
  val primaryScaleSem: Double? = null,
  val muscleScales: Map<MajorMuscleGroup, Double> = emptyMap(),
  val decaySlopeKe: Double? = null,
  val msiByMuscle: Map<MajorMuscleGroup, Double> = emptyMap(),
  val predictionTier: Int = 0,
  val sessionCount: Int = 0,
  val clampPct: Double = 0.15,
)

/** Read-only metadata entry for the Exercise Version History sidebar. */
@Serializable
data class ScrimVersionSummary(
  val versionId: String,
  val versionNum: Int,
  val systemicCostFactor: Double,
  val majorSubregionRatios: MajorSubregionRatios,
  val measurementProfile: MeasurementProfile,
  val createdAtUtc: Long,
)

/** Complete context payload driving the Unified Exercise Bottom Scrim (`View 8`). */
@Serializable
data class ExerciseScrimContext(
  val draftExerciseId: String,
  val exerciseId: String,
  val canonicalName: String,
  val customSectionTitle: String? = null,
  val setupNotes: String? = null,
  val draftRestSeconds: Int,
  val activeVersion: ExerciseVersion,
  val stationSnapshot: StationSnapshot,
  val defaultLoadMode: LoadMode = stationSnapshot.loadMode,
  val bodyweightFraction: Double = stationSnapshot.bodyweightFraction,
  val targetZone: CardioZone? = null,
  val bwEffKg: Double? = null,
  val isCutShort: Boolean = false,
  val todaySets: List<ActiveDraftSetItem>,
  val quickAddPills: List<QuickAddPill>,
  val availablePinnedTuples: List<String>,
  val selectedPinnedTupleKey: String,
  val intraSessionFatigue: Double = 1.0,
  val projectionCurvePoints: List<ScrimProjectionPoint>,
  val multiDayHistory: List<ScrimHistoryDay>,
  val prTable: List<RepMaxPrEntry>,
  val est1RmTrend: List<TrendPoint>,
  val volumeTrend: List<TrendPoint>,
  val calibrationCard: ScrimCalibrationCard,
  val versionHistory: List<ScrimVersionSummary>,
  val hasSetupNotesOverride: Boolean = false,
  val effortSlider: Int = EffortLevelSpec.DEFAULT,
  val isEffortLocked: Boolean = false,
  val preferredSpeedUnit: SpeedDisplayUnit? = null,
) {
  val isBodyweightRelative: Boolean get() = bodyweightFraction > 0.0
}

/** Observes View 8 scrim context and computes debounced ghost overload previews. */
interface ObserveExerciseScrimUseCase {
  fun observe(
    draftExerciseId: String,
    pinnedTupleKey: String? = null,
  ): Flow<ExerciseScrimContext?>

  suspend fun computeGhostPreview(
    draftExerciseId: String,
    input: GhostOverloadInput,
  ): GhostOverloadPreview
}

/** Ranks Smart Swap replacements and commits `THIS_SET_ONLY` / `REMAINING_SETS` swaps (`View 11`). */
interface ApplySwapUseCase {
  suspend fun getRankedCandidates(
    draftSetId: String,
    filters: SwapFilters,
  ): AppResult<List<SwapCandidate>>

  suspend fun applySwap(
    draftSetId: String,
    replacementExerciseId: String,
    scope: SwapScope,
  ): AppResult<Unit>
}
