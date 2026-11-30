package me.fru1t.gitgood.core.domain.management

import me.fru1t.gitgood.core.contracts.history.CommitExerciseAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSectionAggregate
import me.fru1t.gitgood.core.contracts.history.FitNotesBodyweightRow
import me.fru1t.gitgood.core.contracts.history.ImportExerciseMapping
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSection
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DistanceUnit
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.WeightUnit

/** Section/set/bodyweight builders for FitNotes import replay. */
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
        val sets = curRows.mapIndexed { setIdx, (indexed, _) ->
          val r = indexed.row
          val inputUnit = when (r.weightUnit) {
            WeightUnit.LB -> InputUnit.LB
            WeightUnit.KG, null -> InputUnit.KG
          }
          val station = StationSnapshot(
            loadMode = LoadMode.TOTAL,
            inputUnit = inputUnit,
          )
          val rawAnchor = r.rawWeight
            ?: r.distance?.let { SiConversions.distanceToMeters(it, r.distanceUnit ?: DistanceUnit.KM) }
            ?: 0.0
          val rawReactive = r.reps ?: r.durationSeconds ?: 0
          val effLoad = HistoryMutationHelpers.computeEffectiveLoadSi(
            rawAnchor = rawAnchor,
            stationSnapshot = station,
            version = catalog.activeVersion,
            isBodyweightRelative = catalog.exercise.isBodyweightRelative,
            bwEffKg = bwEffKg,
          )
          CommitSet(
            id = "${commitExId}_set_$setIdx",
            commitExerciseId = commitExId,
            sequenceIndex = setIdx,
            exerciseVersionId = catalog.activeVersion.id,
            rawAnchor = rawAnchor,
            rawReactive = rawReactive,
            stationSnapshot = station,
            effectiveLoadSi = effLoad,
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

  fun resolveTargetExerciseId(
    exerciseName: String,
    mappings: Map<String, ImportExerciseMapping>,
  ): String? = when (val m = mappings[exerciseName.trim()] ?: mappings[exerciseName]) {
    is ImportExerciseMapping.MapToExisting -> m.targetExerciseId
    ImportExerciseMapping.Skip, null -> null
  }
}
