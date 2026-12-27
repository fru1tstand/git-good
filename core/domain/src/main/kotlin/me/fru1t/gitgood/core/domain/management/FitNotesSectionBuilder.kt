package me.fru1t.gitgood.core.domain.management

import kotlin.math.abs
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.history.CommitExerciseAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSectionAggregate
import me.fru1t.gitgood.core.contracts.history.FitNotesBodyweightRow
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutRow
import me.fru1t.gitgood.core.contracts.history.ImportExerciseMapping
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.domain.workout.WorkoutAnalyticsHelpers
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSection
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DistanceUnit
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.PinnedTupleKey
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.WeightUnit

/** Profile-aware section/set/bodyweight builders for FitNotes import replay. */
internal object FitNotesSectionBuilder {

  fun toBodyweightRecord(
    row: FitNotesBodyweightRow,
    index: Int,
    offsetMin: Int,
    zoneId: String,
    nowUtc: Long,
  ): BodyweightRecord {
    val ts = row.timestampUtc ?: nowUtc
    return BodyweightRecord(
      id = "bw_fn_${row.localDate}_${ts}_$index",
      timestampUtc = ts,
      createdAtUtc = ts,
      utcOffsetMinutes = offsetMin,
      ianaZoneId = zoneId,
      localDate = row.localDate,
      rawValue = row.rawValue,
      unit = row.unit,
    )
  }

  fun buildSectionsForDay(
    dayRows: List<Pair<IndexedFitNotesRow, String>>,
    segmentId: String,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    supersetGroups: List<Set<String>>,
    warmupRowKeys: Set<String>,
    bwEffKg: Double?,
    defaultRestSeconds: Int,
    completedAtUtc: Long,
    presetsById: Map<String, StationPreset> = emptyMap(),
    exerciseMappings: Map<String, ImportExerciseMapping> = emptyMap(),
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  ): List<CommitSectionAggregate> {
    val sorted = dayRows.sortedBy { it.first.row.orderInWorkout }
    val exerciseBuckets = LinkedHashMap<String, MutableList<Pair<IndexedFitNotesRow, String>>>()
    for (pair in sorted) {
      exerciseBuckets.getOrPut(pair.second) { mutableListOf() }.add(pair)
    }

    val sections = mutableListOf<CommitSectionAggregate>()
    val consumedExIds = HashSet<String>()
    var secIdx = 0

    for ((exId, rows) in exerciseBuckets) {
      if (exId in consumedExIds) continue
      val groupNames = supersetGroups.firstOrNull { grp ->
        rows.any { it.first.row.exerciseName.trim().lowercase() in grp }
      }
      val groupedExEntries = if (groupNames != null) {
        exerciseBuckets.entries.filter { (otherId, otherRows) ->
          otherId !in consumedExIds &&
            otherRows.any { it.first.row.exerciseName.trim().lowercase() in groupNames }
        }
      } else {
        listOf(exerciseBuckets.entries.first { it.key == exId })
      }

      val sectionId = "${segmentId}_sec_$secIdx"
      val commitExercises = groupedExEntries.mapIndexed { exOrder, (curExId, curRows) ->
        consumedExIds += curExId
        val catalog = exercisesById.getValue(curExId)
        val commitExId = "${sectionId}_ex_$exOrder"
        val baseStation = WorkoutAnalyticsHelpers.resolveStationSnapshot(
          exercise = catalog.exercise,
          activeVersion = catalog.activeVersion,
          presetsById = presetsById,
          unitSystem = unitSystem,
        )
        val preset = catalog.exercise.defaultStationPresetId?.let { presetsById[it] }
        val profile = catalog.activeVersion.measurementProfile
        val sets = curRows.mapIndexed { setIdx, (indexed, _) ->
          val r = indexed.row
          val station = resolveImportedStation(baseStation, preset, profile, r)
          val invertSign = resolveInvertWeightSign(r.exerciseName, exerciseMappings)
          val (rawAnchor, rawReactive, pinnedValues) = mapRowMetrics(r, profile, invertSign)
          val dualLoad = HistoryMutationHelpers.computeDualEffectiveLoadSi(
            rawAnchor = rawAnchor,
            stationSnapshot = station,
            version = catalog.activeVersion,
            bodyweightFraction = catalog.exercise.bodyweightFraction,
            bwEffKg = bwEffKg,
          )
          CommitSet(
            id = "${commitExId}_set_$setIdx",
            commitExerciseId = commitExId,
            sequenceIndex = setIdx,
            exerciseVersionId = catalog.activeVersion.id,
            pinnedTupleKey = PinnedTupleKey.format(pinnedValues),
            pinnedValues = pinnedValues,
            rawAnchor = rawAnchor,
            rawReactive = rawReactive,
            stationSnapshot = station,
            effectiveLoadSi = dualLoad.totalEffectiveLoadSi,
            perSideEffectiveLoadSi = dualLoad.perSideEffectiveLoadSi,
            attributes = SetAttributes(warmup = indexed.rowKey in warmupRowKeys),
            note = r.comment,
            completedAtUtc = completedAtUtc + setIdx,
            setStimulus = 0.0,
            prFlags = PrFlags(),
          )
        }
        CommitExerciseAggregate(
          exercise = CommitExercise(
            id = commitExId,
            sectionId = sectionId,
            exerciseId = curExId,
            exerciseVersionId = catalog.activeVersion.id,
            canonicalNameSnapshot = catalog.exercise.canonicalName,
            sortOrder = exOrder,
            restSecondsUsed = catalog.exercise.defaultRestSeconds ?: defaultRestSeconds,
          ),
          sets = sets,
        )
      }
      sections += CommitSectionAggregate(
        section = CommitSection(
          id = sectionId,
          segmentId = segmentId,
          sortOrder = secIdx,
          isSupersetGroup = commitExercises.size > 1,
        ),
        exercises = commitExercises,
      )
      secIdx += 1
    }
    return sections
  }

  private fun resolveImportedStation(
    baseStation: StationSnapshot,
    preset: StationPreset?,
    profile: MeasurementProfile,
    row: FitNotesWorkoutRow,
  ): StationSnapshot {
    if (profile.anchorUnitClass != AnchorUnitClass.MASS_KG) return baseStation
    val rowUnit = when (row.weightUnit) {
      WeightUnit.LB -> InputUnit.LB
      WeightUnit.KG -> InputUnit.KG
      null -> baseStation.inputUnit
    }
    if (rowUnit == baseStation.inputUnit) return baseStation
    val steps = preset?.stepsFor(rowUnit)
    return baseStation.copy(
      inputUnit = rowUnit,
      incrementStep = steps?.fine ?: if (rowUnit == InputUnit.KG) 2.5 else 5.0,
      largeIncrementStep = steps?.large,
    )
  }

  private fun mapRowMetrics(
    row: FitNotesWorkoutRow,
    profile: MeasurementProfile,
    invertSign: Boolean,
  ): Triple<Double, Int, Map<MetricDimension, Double>> {
    val signedWeight = row.rawWeight?.let { if (invertSign) -abs(it) else it }
    val distMeters = row.distance?.let {
      SiConversions.distanceToMeters(it, row.distanceUnit ?: DistanceUnit.KM)
    }
    val durSec = row.durationSeconds
    val speedMps = if (distMeters != null && distMeters > 0.0 && durSec != null && durSec > 0) {
      distMeters / durSec.toDouble()
    } else {
      0.0
    }
    return when (profile.id) {
      "P02" -> Triple(signedWeight ?: 0.0, durSec ?: 0, emptyMap())
      "P03" -> {
        val pinned = durSec?.takeIf { it > 0 }?.let { mapOf(MetricDimension.DURATION to it.toDouble()) }.orEmpty()
        Triple(signedWeight ?: 0.0, distMeters?.roundToInt() ?: 0, pinned)
      }
      "P05" -> Triple(durSec?.toDouble() ?: 0.0, row.reps ?: 1, emptyMap())
      "P06", "P09" -> Triple(speedMps, durSec ?: 0, emptyMap())
      "P07" -> Triple(signedWeight?.takeIf { it > 0.0 } ?: 1.0, durSec ?: 0, emptyMap())
      "P08" -> Triple(speedMps, distMeters?.roundToInt() ?: 0, emptyMap())
      "P10" -> Triple(distMeters ?: 0.0, durSec ?: 0, emptyMap())
      "P11" -> {
        val pinned = distMeters?.takeIf { it > 0.0 }?.let { mapOf(MetricDimension.DISTANCE to it) }.orEmpty()
        Triple(signedWeight ?: 0.0, row.reps ?: 0, pinned)
      }
      "P12" -> {
        val pinned = durSec?.takeIf { it > 0 }?.let { mapOf(MetricDimension.DURATION to it.toDouble()) }.orEmpty()
        Triple(signedWeight ?: 0.0, row.reps ?: 0, pinned)
      }
      else -> when {
        profile.anchorUnitClass == AnchorUnitClass.SPEED_MPS && profile.reactiveDimension == ReactiveDimension.DURATION ->
          Triple(speedMps, durSec ?: 0, emptyMap())
        profile.anchorUnitClass == AnchorUnitClass.SPEED_MPS && profile.reactiveDimension == ReactiveDimension.DISTANCE ->
          Triple(speedMps, distMeters?.roundToInt() ?: 0, emptyMap())
        profile.anchorUnitClass == AnchorUnitClass.DISTANCE_M && profile.reactiveDimension == ReactiveDimension.DURATION ->
          Triple(distMeters ?: 0.0, durSec ?: 0, emptyMap())
        profile.reactiveDimension == ReactiveDimension.DURATION ->
          Triple(signedWeight ?: 0.0, durSec ?: 0, emptyMap())
        profile.reactiveDimension == ReactiveDimension.DISTANCE ->
          Triple(signedWeight ?: 0.0, distMeters?.roundToInt() ?: 0, emptyMap())
        else ->
          Triple(signedWeight ?: 0.0, row.reps ?: 0, emptyMap())
      }
    }
  }

  fun resolveTargetExerciseId(
    exerciseName: String,
    mappings: Map<String, ImportExerciseMapping>,
  ): String? = when (val m = mappings[exerciseName.trim()] ?: mappings[exerciseName]) {
    is ImportExerciseMapping.MapToExisting -> m.targetExerciseId
    ImportExerciseMapping.Skip, null -> null
  }

  fun resolveInvertWeightSign(
    exerciseName: String,
    mappings: Map<String, ImportExerciseMapping>,
  ): Boolean = when (val m = mappings[exerciseName.trim()] ?: mappings[exerciseName]) {
    is ImportExerciseMapping.MapToExisting -> m.invertWeightSign
    ImportExerciseMapping.Skip, null -> false
  }
}
