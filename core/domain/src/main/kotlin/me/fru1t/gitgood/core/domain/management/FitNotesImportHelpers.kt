package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToLong
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.ExerciseMatchCandidate
import me.fru1t.gitgood.core.contracts.history.FitNotesExerciseMetadata
import me.fru1t.gitgood.core.contracts.history.FitNotesParsedBundle
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutRow
import me.fru1t.gitgood.core.contracts.history.ImportDisambiguationKind
import me.fru1t.gitgood.core.contracts.history.ImportExerciseMapping
import me.fru1t.gitgood.core.contracts.history.MatchConfidence
import me.fru1t.gitgood.core.contracts.history.WarmupCandidateRow
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.BodyweightEff
import me.fru1t.gitgood.core.model.BodyweightRecord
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
  private const val FALLBACK_BW_KG_FOR_WARMUP = 80.0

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
    val typeIdByName = bundle.workoutRows
      .filter { it.exerciseTypeId != null }
      .associate { it.exerciseName.trim() to it.exerciseTypeId }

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
      val typeId = meta?.exerciseTypeId ?: typeIdByName[importedName]
      val isAssistedName = keyLower.contains("assisted")
      val disambiguation = when {
        matched != null && matched.exercise.bodyweightFraction > 0.0 && isAssistedName ->
          ImportDisambiguationKind.COUNTERWEIGHT_ASSISTED_BW
        matched != null && matched.activeVersion.measurementProfile.anchorUnitClass == AnchorUnitClass.PRESSURE_PSI ->
          ImportDisambiguationKind.PNEUMATIC_PSI_UNIT
        else -> null
      }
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
        importedExerciseTypeId = typeId,
        disambiguationKind = disambiguation,
        suggestedInvertWeightSign = disambiguation == ImportDisambiguationKind.COUNTERWEIGHT_ASSISTED_BW,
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
    invertWeightSign: Boolean = false,
  ): SetFingerprint {
    val signedWeight = row.rawWeight?.let { if (invertWeightSign) -abs(it) else it }
    val weightKgTenths = signedWeight?.let {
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
        val cand = candidatesByName[row.exerciseName.trim()] ?: continue
        val matchedId = cand.matchedExerciseId ?: continue
        val fp = fingerprintForRow(row, matchedId, invertWeightSign = cand.suggestedInvertWeightSign)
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

  fun inferWarmupCandidates(
    workoutRows: List<FitNotesWorkoutRow>,
    exerciseMappings: Map<String, ImportExerciseMapping> = emptyMap(),
    exercisesById: Map<String, ExerciseWithActiveVersion> = emptyMap(),
    bwRecords: List<BodyweightRecord> = emptyList(),
  ): List<WarmupCandidateRow> {
    val indexed = workoutRows.mapIndexed { idx, row -> IndexedFitNotesRow(idx, rowKey(idx, row), row) }
    val grouped = indexed.groupBy { it.row.localDate to it.row.exerciseName.trim().lowercase() }
    val result = mutableListOf<WarmupCandidateRow>()

    for ((key, group) in grouped) {
      val ordered = group.sortedBy { it.row.orderInWorkout }
      val firstRowName = ordered.first().row.exerciseName
      val invertSign = FitNotesSectionBuilder.resolveInvertWeightSign(firstRowName, exerciseMappings)
      val targetEx = FitNotesSectionBuilder.resolveTargetExerciseId(firstRowName, exerciseMappings)
        ?.let { exercisesById[it] }
      val bwFrac = targetEx?.exercise?.bodyweightFraction ?: if (invertSign) 1.0 else 0.0
      val bwEffKg = if (invertSign && bwFrac > 0.0) {
        (BodyweightEff.compute(key.first, bwRecords)?.bwEffKg ?: FALLBACK_BW_KG_FOR_WARMUP) * bwFrac
      } else {
        0.0
      }

      fun effectiveKg(row: FitNotesWorkoutRow): Double? {
        val rawW = row.rawWeight ?: return null
        val signedW = if (invertSign) -abs(rawW) else rawW
        val extKg = SiConversions.weightToKg(signedW, row.weightUnit ?: WeightUnit.KG)
        return (extKg + bwEffKg).coerceAtLeast(0.0)
      }

      val topWeightKg = ordered.mapNotNull { effectiveKg(it.row) }.maxOrNull() ?: 0.0
      if (topWeightKg <= 0.0) continue

      val topRaw = ordered.maxOfOrNull { item ->
        val w = item.row.rawWeight ?: 0.0
        if (invertSign) -abs(w) else w
      } ?: 0.0
      val thresholdKg = topWeightKg * WARMUP_TOP_WEIGHT_THRESHOLD
      for (item in ordered) {
        val w = item.row.rawWeight ?: break
        val wKg = effectiveKg(item.row) ?: break
        if (wKg < thresholdKg) {
          result += WarmupCandidateRow(
            rowKey = item.rowKey,
            localDate = item.row.localDate,
            importedExerciseName = item.row.exerciseName,
            rawWeight = if (invertSign) -abs(w) else w,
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
