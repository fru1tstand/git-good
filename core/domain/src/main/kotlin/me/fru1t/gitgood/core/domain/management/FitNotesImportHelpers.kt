package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import kotlin.math.roundToLong
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.ExerciseMatchCandidate
import me.fru1t.gitgood.core.contracts.history.FitNotesExerciseMetadata
import me.fru1t.gitgood.core.contracts.history.FitNotesParsedBundle
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutRow
import me.fru1t.gitgood.core.contracts.history.MatchConfidence
import me.fru1t.gitgood.core.contracts.history.WarmupCandidateRow
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.DistanceUnit
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.WeightUnit

internal data class SetFingerprint(
  val localDate: LocalDate,
  val exerciseId: String,
  val weightKgTenths: Long,
  val reps: Int,
  val durationSec: Int,
  val distanceMetersRounded: Long,
)

internal data class IndexedFitNotesRow(
  val index: Int,
  val rowKey: String,
  val row: FitNotesWorkoutRow,
)

internal data class DedupPreviewResult(
  val duplicateSetsCount: Int,
  val duplicateCommitsCount: Int,
)

/** Pure helpers for FitNotes auto-matching, set-bag deduplication, `<65%` warmup inference, and mapping. */
internal object FitNotesImportHelpers {

  private const val WARMUP_TOP_WEIGHT_THRESHOLD = 0.65

  fun rowKey(index: Int, row: FitNotesWorkoutRow): String =
    "${row.localDate}_${row.exerciseName.trim()}_$index"

  fun buildMatchCandidates(
    bundle: FitNotesParsedBundle,
    allExercises: List<ExerciseWithActiveVersion>,
  ): List<ExerciseMatchCandidate> {
    val metaByName = bundle.exerciseMetadata.associateBy { it.name.trim().lowercase() }
    val countsByName = bundle.workoutRows.groupingBy { it.exerciseName.trim() }.eachCount()
    val categoryByName = bundle.workoutRows
      .filter { !it.category.isNullOrBlank() }
      .associate { it.exerciseName.trim() to it.category }

    return countsByName.keys.sorted().map { importedName ->
      val keyLower = importedName.lowercase()
      val exact = allExercises.firstOrNull { it.exercise.canonicalName.trim().lowercase() == keyLower }
      val synonym = if (exact == null) {
        allExercises.firstOrNull { ex ->
          ex.exercise.synonyms.any { it.trim().lowercase() == keyLower }
        }
      } else {
        null
      }
      val matched = exact ?: synonym
      val confidence = when {
        exact != null -> MatchConfidence.EXACT
        synonym != null -> MatchConfidence.SYNONYM
        else -> MatchConfidence.UNMATCHED
      }
      val meta: FitNotesExerciseMetadata? = metaByName[keyLower]
      ExerciseMatchCandidate(
        importedName = importedName,
        importedCategory = meta?.category ?: categoryByName[importedName],
        matchedExerciseId = matched?.exercise?.uuid,
        matchedCanonicalName = matched?.exercise?.canonicalName,
        confidence = confidence,
        consolidationSuggestedName = if (confidence == MatchConfidence.SYNONYM) {
          matched?.exercise?.canonicalName
        } else {
          null
        },
        importedSetupNotes = meta?.notes,
        importedDefaultRestSeconds = meta?.defaultRestSeconds,
        importedWeightIncrement = meta?.weightIncrement,
        occurrenceCount = countsByName[importedName] ?: 0,
      )
    }
  }

  fun buildExistingFingerprintBag(
    commits: List<CommitAggregate>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
  ): MutableMap<SetFingerprint, Int> {
    val bag = LinkedHashMap<SetFingerprint, Int>()
    for (agg in commits) {
      val date = agg.commit.localDate
      for (seg in agg.segments) {
        for (sec in seg.sections) {
          for (ex in sec.exercises) {
            val profile = exercisesById[ex.exercise.exerciseId]?.activeVersion?.measurementProfile
            val unitClass = profile?.anchorUnitClass ?: AnchorUnitClass.MASS_KG
            val reactiveDim = profile?.reactiveDimension ?: ReactiveDimension.REPS
            for (set in ex.sets) {
              val weightKgTenths = if (unitClass == AnchorUnitClass.MASS_KG) {
                (SiConversions.inputToSi(set.rawAnchor, set.stationSnapshot.inputUnit) * 10.0).roundToLong()
              } else {
                0L
              }
              val reps = if (reactiveDim == ReactiveDimension.REPS) set.rawReactive else 0
              val durationSec = if (reactiveDim == ReactiveDimension.DURATION) set.rawReactive else 0
              val distM = if (reactiveDim == ReactiveDimension.DISTANCE) set.rawReactive.toLong() else 0L
              val fp = SetFingerprint(
                localDate = date,
                exerciseId = ex.exercise.exerciseId,
                weightKgTenths = weightKgTenths,
                reps = reps,
                durationSec = durationSec,
                distanceMetersRounded = distM,
              )
              bag[fp] = (bag[fp] ?: 0) + 1
            }
          }
        }
      }
    }
    return bag
  }

  fun fingerprintForRow(
    row: FitNotesWorkoutRow,
    targetExerciseId: String,
  ): SetFingerprint {
    val weightKgTenths = row.rawWeight?.let {
      (SiConversions.weightToKg(it, row.weightUnit ?: WeightUnit.KG) * 10.0).roundToLong()
    } ?: 0L
    val distM = row.distance?.let {
      SiConversions.distanceToMeters(it, row.distanceUnit ?: DistanceUnit.KM).roundToLong()
    } ?: 0L
    return SetFingerprint(
      localDate = row.localDate,
      exerciseId = targetExerciseId,
      weightKgTenths = weightKgTenths,
      reps = row.reps ?: 0,
      durationSec = row.durationSeconds ?: 0,
      distanceMetersRounded = distM,
    )
  }

  fun computeDedupPreview(
    workoutRows: List<FitNotesWorkoutRow>,
    candidatesByName: Map<String, ExerciseMatchCandidate>,
    existingBag: MutableMap<SetFingerprint, Int>,
  ): DedupPreviewResult {
    var dupSets = 0
    val rowsByDate = workoutRows.groupBy { it.localDate }
    var dupCommits = 0

    for ((_, rows) in rowsByDate.toSortedMap()) {
      var dateDupCount = 0
      for (row in rows) {
        val matchedId = candidatesByName[row.exerciseName.trim()]?.matchedExerciseId ?: continue
        val fp = fingerprintForRow(row, matchedId)
        val avail = existingBag[fp] ?: 0
        if (avail > 0) {
          existingBag[fp] = avail - 1
          dupSets += 1
          dateDupCount += 1
        }
      }
      if (rows.isNotEmpty() && dateDupCount == rows.size) {
        dupCommits += 1
      }
    }
    return DedupPreviewResult(duplicateSetsCount = dupSets, duplicateCommitsCount = dupCommits)
  }

  fun inferWarmupCandidates(workoutRows: List<FitNotesWorkoutRow>): List<WarmupCandidateRow> {
    val indexed = workoutRows.mapIndexed { idx, row -> IndexedFitNotesRow(idx, rowKey(idx, row), row) }
    val grouped = indexed.groupBy { it.row.localDate to it.row.exerciseName.trim().lowercase() }
    val result = mutableListOf<WarmupCandidateRow>()

    for ((_, group) in grouped) {
      val ordered = group.sortedBy { it.row.orderInWorkout }
      val topWeightKg = ordered.mapNotNull { item ->
        item.row.rawWeight?.let { SiConversions.weightToKg(it, item.row.weightUnit ?: WeightUnit.KG) }
      }.maxOrNull() ?: 0.0
      if (topWeightKg <= 0.0) continue

      val topRaw = ordered.maxOfOrNull { it.row.rawWeight ?: 0.0 } ?: 0.0
      val thresholdKg = topWeightKg * WARMUP_TOP_WEIGHT_THRESHOLD
      for (item in ordered) {
        val w = item.row.rawWeight ?: break
        val wKg = SiConversions.weightToKg(w, item.row.weightUnit ?: WeightUnit.KG)
        if (wKg < thresholdKg) {
          result += WarmupCandidateRow(
            rowKey = item.rowKey,
            localDate = item.row.localDate,
            importedExerciseName = item.row.exerciseName,
            rawWeight = w,
            weightUnit = item.row.weightUnit ?: WeightUnit.KG,
            reps = item.row.reps ?: 0,
            sessionTopWeight = topRaw,
            inferredWarmup = true,
          )
        } else {
          break
        }
      }
    }
    return result
  }
}
