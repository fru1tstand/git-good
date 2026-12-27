package me.fru1t.gitgood.core.domain.analytics

import java.time.LocalDate
import kotlin.math.pow
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.ChartDataPoint
import me.fru1t.gitgood.core.contracts.datalab.ChartSeriesData
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.model.ChartSeriesSpec
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.engine.prediction.PredictionMath

/** Computes time-series points for [CustomChartConfig] and Hero Combination charts. */
internal object CustomChartSeriesCalculator {

  private const val MILLIS_PER_MINUTE: Double = 60_000.0
  private const val DENSITY_OFFSET_MIN: Double = 0.75

  fun computeChartSeries(
    config: CustomChartConfig,
    today: LocalDate,
    snapshots: List<DerivedDailySnapshot>,
    commits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    calib: CalibrationSnapshot,
    bwRecords: List<BodyweightRecord>,
    ledgerEntries: List<LedgerEntry>,
  ): ChartSeriesData {
    val startDate = CustomChartValidator.timeframeStart(config.timeframe, today)
    val primary = computeSeriesPoints(
      config.primarySeries, startDate, today, config.useViewTimeNormalized,
      snapshots, commits, versionsById, exercisesById, calib, bwRecords, ledgerEntries,
    )
    val secondary = config.secondarySeries?.let { spec ->
      computeSeriesPoints(
        spec, startDate, today, config.useViewTimeNormalized,
        snapshots, commits, versionsById, exercisesById, calib, bwRecords, ledgerEntries,
      )
    }.orEmpty()
    return ChartSeriesData(config = config, primaryPoints = primary, secondaryPoints = secondary)
  }

  fun computeSeriesPoints(
    spec: ChartSeriesSpec,
    startDate: LocalDate,
    today: LocalDate,
    normalized: Boolean,
    snapshots: List<DerivedDailySnapshot>,
    commits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    calib: CalibrationSnapshot,
    bwRecords: List<BodyweightRecord>,
    ledgerEntries: List<LedgerEntry>,
  ): List<ChartDataPoint> {
    val muscle = if (spec.scopeType == ChartScopeType.MUSCLE) {
      spec.scopeId?.let { runCatching { MajorMuscleGroup.valueOf(it) }.getOrNull() }
    } else {
      null
    }
    val exerciseId = if (spec.scopeType == ChartScopeType.EXERCISE) spec.scopeId else null
    val tupleFilter = spec.pinnedTupleKey

    return when (spec.metric) {
      ChartMetric.CAPACITY -> computeCapacitySeries(muscle, startDate, today, snapshots)
      ChartMetric.MSI -> computeMsiSeries(muscle!!, startDate, today, normalized, commits, versionsById, exercisesById, calib)
      ChartMetric.EST_1RM -> computeEst1RmSeries(exerciseId!!, tupleFilter, startDate, today, commits, calib)
      ChartMetric.RAW_WEIGHT_REPS -> computeRawWeightRepsSeries(exerciseId!!, tupleFilter, startDate, today, commits)
      ChartMetric.VOLUME -> computeVolumeSeries(spec.scopeType, muscle, exerciseId, tupleFilter, startDate, today, commits, versionsById, exercisesById)
      ChartMetric.BODYWEIGHT -> computeBodyweightSeries(startDate, today, bwRecords)
      ChartMetric.SENTIMENT -> computeSentimentSeries(startDate, today, commits)
      ChartMetric.DENSITY -> computeDensitySeries(muscle, startDate, today, commits, versionsById, exercisesById)
      ChartMetric.XP -> computeXpSeries(muscle, startDate, today, ledgerEntries)
    }
  }

  private fun computeCapacitySeries(
    muscle: MajorMuscleGroup?,
    startDate: LocalDate,
    today: LocalDate,
    snapshots: List<DerivedDailySnapshot>,
  ): List<ChartDataPoint> = snapshots
    .filter { !it.localDate.isBefore(startDate) && !it.localDate.isAfter(today) }
    .filter { muscle == null || it.muscleId == muscle }
    .groupBy { it.localDate }
    .toSortedMap()
    .map { (date, daySnaps) ->
      ChartDataPoint(date, if (muscle != null) daySnaps.first().capacity42d else daySnaps.sumOf { it.capacity42d })
    }

  private fun inWindowCommits(
    commits: List<CommitAggregate>,
    startDate: LocalDate,
    today: LocalDate,
  ): List<CommitAggregate> = commits
    .filter { !it.commit.localDate.isBefore(startDate) && !it.commit.localDate.isAfter(today) }
    .sortedBy { it.commit.localDate }

  private fun computeMsiSeries(
    muscle: MajorMuscleGroup,
    startDate: LocalDate,
    today: LocalDate,
    normalized: Boolean,
    commits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    calib: CalibrationSnapshot,
  ): List<ChartDataPoint> = inWindowCommits(commits, startDate, today).mapNotNull { agg ->
    val bestMsi = agg.segments
      .filter { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
      .flatMap { it.sections }.flatMap { it.exercises }
      .mapNotNull { exAgg ->
        val v = versionsById[exAgg.exercise.exerciseVersionId]
          ?: exercisesById[exAgg.exercise.exerciseId]?.activeVersion ?: return@mapNotNull null
        if ((v.majorSubregionRatios.majorWeights[muscle] ?: 0.0) <= 0.0) return@mapNotNull null
        exAgg.sets.filter {
          it.attributes.isWorkingSet && it.rawReactive in 1..PredictionMath.MAX_REACTIVE && it.perSideEffectiveLoadSi > 0.0
        }.maxOfOrNull { set ->
          val ke = calib.exerciseCalibrations
            .firstOrNull { it.exerciseId == exAgg.exercise.exerciseId && it.pinnedTupleKey == set.pinnedTupleKey }
            ?.ke ?: PredictionMath.DEFAULT_DECAY_KE
          val sem = if (normalized) {
            calib.muscleScales.firstOrNull {
              it.exerciseId == exAgg.exercise.exerciseId && it.pinnedTupleKey == set.pinnedTupleKey && it.muscleId == muscle
            }?.sem ?: 1.0
          } else {
            1.0
          }
          val a1 = set.perSideEffectiveLoadSi * set.rawReactive.toDouble().pow(PredictionMath.safeDecayExponent(ke))
          if (sem > 0.0) a1 / sem else a1
        }
      }.maxOrNull() ?: return@mapNotNull null
    ChartDataPoint(agg.commit.localDate, bestMsi)
  }

  private fun computeEst1RmSeries(
    exerciseId: String,
    tupleFilter: String?,
    startDate: LocalDate,
    today: LocalDate,
    commits: List<CommitAggregate>,
    calib: CalibrationSnapshot,
  ): List<ChartDataPoint> = inWindowCommits(commits, startDate, today).mapNotNull { agg ->
    val best = agg.segments
      .filter { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
      .flatMap { it.sections }.flatMap { it.exercises }
      .filter { it.exercise.exerciseId == exerciseId }
      .flatMap { it.sets }
      .filter {
        it.attributes.isWorkingSet &&
          (tupleFilter == null || it.pinnedTupleKey == tupleFilter) &&
          it.rawReactive in 1..PredictionMath.MAX_REACTIVE &&
          it.perSideEffectiveLoadSi > 0.0
      }
      .maxOfOrNull { set ->
        val ke = calib.exerciseCalibrations
          .firstOrNull { it.exerciseId == exerciseId && it.pinnedTupleKey == set.pinnedTupleKey }
          ?.ke ?: PredictionMath.DEFAULT_DECAY_KE
        set.perSideEffectiveLoadSi * set.rawReactive.toDouble().pow(PredictionMath.safeDecayExponent(ke))
      } ?: return@mapNotNull null
    ChartDataPoint(agg.commit.localDate, best)
  }

  private fun computeRawWeightRepsSeries(
    exerciseId: String,
    tupleFilter: String?,
    startDate: LocalDate,
    today: LocalDate,
    commits: List<CommitAggregate>,
  ): List<ChartDataPoint> = inWindowCommits(commits, startDate, today).mapNotNull { agg ->
    val bestSet = agg.segments
      .filter { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
      .flatMap { it.sections }.flatMap { it.exercises }
      .filter { it.exercise.exerciseId == exerciseId }
      .flatMap { it.sets }
      .filter { it.attributes.isWorkingSet && (tupleFilter == null || it.pinnedTupleKey == tupleFilter) }
      .maxByOrNull { it.effectiveLoadSi } ?: return@mapNotNull null
    ChartDataPoint(agg.commit.localDate, bestSet.effectiveLoadSi, "${bestSet.rawReactive} reps")
  }

  private fun computeVolumeSeries(
    scopeType: ChartScopeType,
    muscle: MajorMuscleGroup?,
    exerciseId: String?,
    tupleFilter: String?,
    startDate: LocalDate,
    today: LocalDate,
    commits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
  ): List<ChartDataPoint> = inWindowCommits(commits, startDate, today).mapNotNull { agg ->
    var total = 0.0
    var matched = false
    for (seg in agg.segments) {
      if (seg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
      for (sec in seg.sections) {
        for (ex in sec.exercises) {
          if (scopeType == ChartScopeType.EXERCISE && ex.exercise.exerciseId != exerciseId) continue
          val v = versionsById[ex.exercise.exerciseVersionId] ?: exercisesById[ex.exercise.exerciseId]?.activeVersion
          val weight = if (scopeType == ChartScopeType.MUSCLE && muscle != null) {
            v?.majorSubregionRatios?.majorWeights?.get(muscle) ?: 0.0
          } else {
            1.0
          }
          if (weight <= 0.0) continue
          for (s in ex.sets) {
            if (!s.attributes.isWorkingSet || s.rawReactive <= 0) continue
            if (tupleFilter != null && s.pinnedTupleKey != tupleFilter) continue
            matched = true
            total += (if (s.effectiveLoadSi > 0.0) s.effectiveLoadSi else 1.0) * s.rawReactive * weight
          }
        }
      }
    }
    if (matched) ChartDataPoint(agg.commit.localDate, total) else null
  }

  private fun computeBodyweightSeries(
    startDate: LocalDate,
    today: LocalDate,
    bwRecords: List<BodyweightRecord>,
  ): List<ChartDataPoint> = bwRecords
    .filter { !it.localDate.isBefore(startDate) && !it.localDate.isAfter(today) }
    .sortedBy { it.localDate }
    .map { ChartDataPoint(it.localDate, SiConversions.weightToKg(it.rawValue, it.unit)) }

  private fun computeSentimentSeries(
    startDate: LocalDate,
    today: LocalDate,
    commits: List<CommitAggregate>,
  ): List<ChartDataPoint> = inWindowCommits(commits, startDate, today).mapNotNull { agg ->
    val ratings = agg.segments
      .filter { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
      .mapNotNull { it.segment.overallSentiment?.tier?.toDouble() }
    if (ratings.isEmpty()) null else ChartDataPoint(agg.commit.localDate, ratings.average())
  }

  private fun computeDensitySeries(
    muscle: MajorMuscleGroup?,
    startDate: LocalDate,
    today: LocalDate,
    commits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
  ): List<ChartDataPoint> = inWindowCommits(commits, startDate, today).mapNotNull { agg ->
    var tonnage = 0.0
    var elapsedMs = 0L
    var matched = false
    for (seg in agg.segments) {
      if (seg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
      var segMatches = muscle == null
      var segTonnage = 0.0
      for (sec in seg.sections) {
        for (ex in sec.exercises) {
          val v = versionsById[ex.exercise.exerciseVersionId] ?: exercisesById[ex.exercise.exerciseId]?.activeVersion
          if (muscle != null && (v?.majorSubregionRatios?.majorWeights?.get(muscle) ?: 0.0) > 0.0) segMatches = true
          for (s in ex.sets) {
            if (s.attributes.isWorkingSet && s.rawReactive > 0 && s.effectiveLoadSi > 0.0) {
              segTonnage += s.effectiveLoadSi * s.rawReactive
            }
          }
        }
      }
      if (segMatches && segTonnage > 0.0) {
        matched = true
        tonnage += segTonnage
        elapsedMs += seg.segment.elapsedDurationMs.coerceAtLeast(0L)
      }
    }
    if (!matched) null
    else ChartDataPoint(agg.commit.localDate, tonnage / (elapsedMs / MILLIS_PER_MINUTE + DENSITY_OFFSET_MIN))
  }

  private fun computeXpSeries(
    muscle: MajorMuscleGroup?,
    startDate: LocalDate,
    today: LocalDate,
    ledgerEntries: List<LedgerEntry>,
  ): List<ChartDataPoint> = ledgerEntries
    .filter { !it.localDate.isBefore(startDate) && !it.localDate.isAfter(today) }
    .filter { muscle == null || (it.bucket == XpBucket.A && it.muscleId == muscle) }
    .groupBy { it.localDate }
    .toSortedMap()
    .map { (date, entries) -> ChartDataPoint(date, entries.sumOf { it.xpDelta }.toDouble()) }
}
