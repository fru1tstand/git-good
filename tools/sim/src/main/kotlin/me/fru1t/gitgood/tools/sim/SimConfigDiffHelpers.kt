package me.fru1t.gitgood.tools.sim

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitExerciseAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSectionAggregate
import me.fru1t.gitgood.core.contracts.history.FitNotesBodyweightRow
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutRow
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSection
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DistanceUnit
import me.fru1t.gitgood.core.model.EffectiveLoad
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.core.testing.store.FakeLedgerStore

/** Pure section-building, bodyweight recording, and PR helper functions for [SimConfigDiffRunner]. */
internal object SimConfigDiffHelpers {

  suspend fun recordDayBodyweight(
    date: LocalDate,
    dayStartUtc: Long,
    dayBwRows: List<FitNotesBodyweightRow>,
    bwRecords: MutableList<BodyweightRecord>,
    ledgerStore: FakeLedgerStore,
    config: XpEconomyConfig,
  ) {
    if (dayBwRows.isEmpty()) return
    dayBwRows.forEachIndexed { i, bw ->
      bwRecords += BodyweightRecord(
        id = "bw_${date}_$i",
        timestampUtc = bw.timestampUtc ?: dayStartUtc,
        createdAtUtc = bw.timestampUtc ?: dayStartUtc,
        utcOffsetMinutes = 0,
        ianaZoneId = "UTC",
        localDate = date,
        rawValue = bw.rawValue,
        unit = bw.unit,
      )
    }
    ledgerStore.appendEntries(
      listOf(
        LedgerEntry(
          id = "xp_bw_$date",
          localDate = date,
          createdAtUtc = dayStartUtc,
          seasonId = SeasonId.fromLocalDate(date),
          countsTowardSeasonal = true,
          sourceType = LedgerSourceType.BODYWEIGHT_CHECKIN,
          bucket = XpBucket.B,
          xpDelta = config.bodyweightCheckinXp,
          muscleId = null,
          description = "Bodyweight check-in",
        ),
      ),
    )
  }

  fun buildSections(
    indexedRows: List<IndexedValue<FitNotesWorkoutRow>>,
    warmupKeys: Set<String>,
    seedResult: SimCatalogSeedResult,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    bwEffKg: Double?,
    segId: String,
    finishedUtc: Long,
    presetsById: Map<String, StationPreset> = emptyMap(),
  ): List<CommitSectionAggregate> {
    val grouped = LinkedHashMap<String, MutableList<IndexedValue<FitNotesWorkoutRow>>>()
    indexedRows.forEach { grouped.getOrPut(it.value.exerciseName.trim()) { mutableListOf() }.add(it) }
    return grouped.entries.mapIndexedNotNull { secIdx, (name, items) ->
      val exId = seedResult.exerciseIdByFitNotesName[name] ?: return@mapIndexedNotNull null
      val cat = exercisesById[exId] ?: return@mapIndexedNotNull null
      val preset = cat.exercise.defaultStationPresetId?.let { presetsById[it] }
      val preferredUnit = if (preset != null && InputUnit.PSI in preset.stepsByUnit && InputUnit.KG !in preset.stepsByUnit) {
        InputUnit.PSI
      } else {
        InputUnit.KG
      }
      val steps = preset?.stepsFor(preferredUnit)
      val stationSnapshot = StationSnapshot(
        presetId = preset?.id,
        presetName = preset?.name,
        pulleyRatio = preset?.pulleyRatio ?: 1.0,
        implementCount = preset?.implementCount ?: 1,
        loadMode = cat.exercise.defaultLoadMode,
        bodyweightFraction = cat.exercise.bodyweightFraction,
        baseWeightSi = preset?.baseWeightSi ?: 0.0,
        incrementStep = steps?.fine ?: 0.5,
        largeIncrementStep = steps?.large,
        inputUnit = preferredUnit,
      )
      val secId = "${segId}_sec_$secIdx"
      val cExId = "${secId}_ex_0"
      val sets = items.mapIndexed { setIdx, item ->
        val r = item.value
        val weightKg = r.rawWeight?.let { SiConversions.weightToKg(it, r.weightUnit ?: WeightUnit.KG) }
          ?: r.distance?.let { SiConversions.distanceToMeters(it, r.distanceUnit ?: DistanceUnit.KM) } ?: 0.0
        val reps = r.reps ?: r.durationSeconds ?: 0
        val dualLoad = EffectiveLoad.computeDual(
          rawInputSi = weightKg,
          pulleyRatio = stationSnapshot.pulleyRatio,
          implementCount = stationSnapshot.implementCount,
          baseWeightSi = stationSnapshot.baseWeightSi,
          loadMode = stationSnapshot.loadMode,
          bodyweightFraction = stationSnapshot.bodyweightFraction,
          bwEffKg = bwEffKg,
        )
        CommitSet(
          id = "${cExId}_set_$setIdx",
          commitExerciseId = cExId,
          sequenceIndex = setIdx,
          exerciseVersionId = cat.activeVersion.id,
          rawAnchor = weightKg,
          rawReactive = reps,
          stationSnapshot = stationSnapshot,
          effectiveLoadSi = dualLoad.totalEffectiveLoadSi,
          perSideEffectiveLoadSi = dualLoad.perSideEffectiveLoadSi,
          attributes = SetAttributes(warmup = SimReplayRunner.warmupRowKey(item.index, r) in warmupKeys),
          note = r.comment,
          completedAtUtc = finishedUtc + setIdx,
        )
      }
      CommitSectionAggregate(
        section = CommitSection(secId, segId, secIdx),
        exercises = listOf(
          CommitExerciseAggregate(
            exercise = CommitExercise(cExId, secId, exId, cat.activeVersion.id, cat.exercise.canonicalName, sortOrder = 0, restSecondsUsed = 120),
            sets = sets,
          ),
        ),
      )
    }
  }

  fun isSimpleEstimatedMaxPr(
    priorCommits: List<CommitAggregate>,
    exerciseId: String,
    candidate: CommitSet,
    config: XpEconomyConfig,
  ): Boolean {
    if (candidate.effectiveLoadSi <= 0.0 || candidate.rawReactive <= 0) return false
    val candScore = candidate.effectiveLoadSi * (1.0 + candidate.rawReactive / 30.0)
    val bestPrior = priorCommits.asSequence()
      .flatMap { it.segments.asSequence() }
      .flatMap { it.sections.asSequence() }
      .flatMap { it.exercises.asSequence() }
      .filter { it.exercise.exerciseId == exerciseId }
      .flatMap { it.sets.asSequence() }
      .filter { it.attributes.isEligibleForPr && it.effectiveLoadSi > 0.0 && it.rawReactive > 0 }
      .maxOfOrNull { it.effectiveLoadSi * (1.0 + it.rawReactive / 30.0) }
      ?: return true
    return candScore > bestPrior + config.prEpsilonKg
  }
}
