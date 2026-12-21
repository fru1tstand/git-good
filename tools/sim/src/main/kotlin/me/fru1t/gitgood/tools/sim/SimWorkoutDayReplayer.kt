package me.fru1t.gitgood.tools.sim

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.debrief.DebriefInputPatch
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutRow
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.model.DistanceUnit
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.model.XpBucket

/** Executes a single workout day through real `:core:domain` workout/finalization UseCases. */
internal object SimWorkoutDayReplayer {

  suspend fun replayWorkoutDay(
    harness: SimHarness,
    date: LocalDate,
    indexedRows: List<IndexedValue<FitNotesWorkoutRow>>,
    warmupRowKeys: Set<String>,
    exerciseIdMap: Map<String, String>,
    workoutNote: String?,
    dayBwKg: Double?,
    bodyweightLogged: Boolean,
    perSetMs: Long,
    targetElapsedMs: Long,
    captureTrace: Boolean,
  ): Pair<DailyReplayTelemetry, DayTraceReport?> {
    harness.startDraftUseCase.start(LaunchSource.BlankSlate, effortSlider = 5).requireOk("StartDraft($date)")

    val groupedByEx = LinkedHashMap<String, MutableList<IndexedValue<FitNotesWorkoutRow>>>()
    for (item in indexedRows) {
      groupedByEx.getOrPut(item.value.exerciseName.trim()) { mutableListOf() }.add(item)
    }

    val sectionIdByGroup = mutableMapOf<String, String>()
    val traceEntries = mutableListOf<SetTraceEntry>()
    val completedAtByTraceIdx = mutableListOf<Long>()
    var globalOrder = 0
    var warmupCount = 0
    var workingCount = 0
    var autoFailCount = 0
    var prCount = 0

    for ((exName, rows) in groupedByEx) {
      val exerciseId = exerciseIdMap[exName] ?: continue
      val sectionId = harness.mutateDraftUseCase.addExerciseSection(exerciseId)
        .requireOk("addExerciseSection($date, $exName)")
      val groupId = rows.firstNotNullOfOrNull { it.value.workoutGroupId }
      val mergedTarget = groupId?.let { sectionIdByGroup[it] }
      val activeAfterAdd = harness.draftStore.getActiveDraft()!!
      val exAgg = activeAfterAdd.sections.first { it.section.id == sectionId }.exercises.single()

      val kgStation = StationSnapshot(
        presetId = exAgg.exercise.stationSnapshot.presetId,
        presetName = exAgg.exercise.stationSnapshot.presetName,
        pulleyRatio = 1.0,
        loadMode = LoadMode.TOTAL,
        baseWeightSi = 0.0,
        incrementStep = 0.5,
        inputUnit = InputUnit.KG,
      )
      harness.mutateDraftUseCase.applyStationToDraft(exAgg.exercise.id, kgStation)
        .requireOk("applyStationToDraft($exName)")

      val draftAfterStation = harness.draftStore.getActiveDraft()!!
      val stagedEx = draftAfterStation.sections.first { it.section.id == sectionId }.exercises.single()
      val seededWorkingIds = stagedEx.sets.filter { it.attributes.isWorkingSet }.map { it.id }.toMutableList()
      var workingIdx = 0

      for (item in rows) {
        val row = item.value
        val isWarmup = SimReplayRunner.warmupRowKey(item.index, row) in warmupRowKeys
        val actualWeightKg = row.rawWeight?.let {
          SiConversions.weightToKg(it, row.weightUnit ?: WeightUnit.KG)
        } ?: row.distance?.let {
          SiConversions.distanceToMeters(it, row.distanceUnit ?: DistanceUnit.KM)
        } ?: 0.0
        val actualReactive = row.reps ?: row.durationSeconds ?: 0

        val setId = if (isWarmup) {
          harness.mutateDraftUseCase.addPlannedSets(
            stagedEx.exercise.id,
            AddSetsRequest.Manual(actualWeightKg, actualReactive, 1, attributes = SetAttributes(warmup = true)),
          ).requireOk("addWarmup($exName)").single()
        } else if (workingIdx < seededWorkingIds.size) {
          seededWorkingIds[workingIdx++]
        } else {
          harness.mutateDraftUseCase.addPlannedSets(
            stagedEx.exercise.id,
            AddSetsRequest.Manual(actualWeightKg, actualReactive, 1, attributes = SetAttributes(warmup = false)),
          ).requireOk("addWorking($exName)").single()
        }

        val currentDraft = harness.draftStore.getActiveDraft()!!
        val preSet = currentDraft.sections.flatMap { it.exercises }.flatMap { it.sets }.first { it.id == setId }
        val chip = harness.liveAdjustmentCache.chipsFlow.value[setId]
        if (!row.comment.isNullOrBlank()) {
          harness.mutateDraftUseCase.setSetNote(setId, row.comment).requireOk("setSetNote($exName)")
        }

        val receipt = harness.completeSetUseCase.completeWithCustom(
          setId = setId,
          actualAnchor = actualWeightKg,
          actualReactive = actualReactive,
        ).requireOk("completeSet($date, $exName)")

        harness.timerController.simulateTick(perSetMs)
        harness.clock.advanceMillis(perSetMs.coerceAtMost(60_000L))

        if (isWarmup) warmupCount++ else workingCount++
        if (receipt.triggeredAutoFailure) autoFailCount++
        if (receipt.triggeredPrTypes.isNotEmpty()) prCount++

        if (captureTrace) {
          val doneSet = harness.draftStore.getActiveDraft()!!
            .sections.flatMap { it.exercises }.flatMap { it.sets }.first { it.id == setId }
          completedAtByTraceIdx += (doneSet.completedAtUtc ?: -1L)
          traceEntries += SetTraceEntry(
            order = globalOrder,
            exerciseId = exerciseId,
            exerciseName = exName,
            isWarmup = isWarmup,
            predictionTier = preSet.predictionTier,
            predictedWeightKg = preSet.plannedAnchor?.takeIf { !isWarmup && it > 0.0 },
            predictedReps = preSet.plannedReactive?.takeIf { !isWarmup && it > 0 },
            actualWeightKg = actualWeightKg,
            actualReps = actualReactive,
            liveAdjustmentChip = chip?.let { "${fmt(it.suggestedAnchor)} kg x ${it.suggestedReactive} (${it.reason})" },
            prFlags = receipt.triggeredPrTypes.map { it.name }.sorted(),
            autoFailureTriggered = receipt.triggeredAutoFailure,
            stimulus = 0.0,
            supersetGroupId = row.workoutGroupId,
            note = row.comment,
          )
        }
        globalOrder++
      }

      for (unusedIdx in workingIdx until seededWorkingIds.size) {
        harness.mutateDraftUseCase.deleteSetWithUndo(seededWorkingIds[unusedIdx])
      }
      if (groupId != null) {
        if (mergedTarget == null) {
          sectionIdByGroup[groupId] = sectionId
        } else if (mergedTarget != sectionId) {
          harness.mutateDraftUseCase.mergeSuperset(sectionId, mergedTarget)
        }
      }
    }

    val pendingRef = harness.finishWorkoutUseCase.finish().requireOk("FinishWorkout($date)")
    if (workoutNote != null) {
      harness.commitStore.updateSegmentDebriefInput(
        pendingRef.segmentId,
        DebriefInputPatch(debriefNote = workoutNote, updateDebriefNote = true),
      )
    }
    val finalized = harness.finalizeSegmentUseCase.finalize(pendingRef.segmentId).requireOk("FinalizeSegment($date)")
    harness.commitStore.markLootboxOpened(pendingRef.segmentId)

    val dayLedger = SimMetricsCollector.loadAllLedgerEntries(harness.ledgerStore).filter { it.localDate == date }
    val dayBucketA = dayLedger.filter { it.bucket == XpBucket.A }.sumOf { it.xpDelta }
    val dayBucketB = dayLedger.filter { it.bucket == XpBucket.B }.sumOf { it.xpDelta }

    val trace = if (captureTrace) {
      buildTraceReport(
        harness, pendingRef.commitId, pendingRef.segmentId, date, workoutNote,
        targetElapsedMs, dayBwKg, traceEntries, completedAtByTraceIdx, finalized, dayBucketA, dayBucketB,
      )
    } else {
      null
    }
    val telemetry = DailyReplayTelemetry(
      date = date.toString(),
      setsLogged = warmupCount + workingCount,
      workingSets = workingCount,
      warmupSets = warmupCount,
      prCount = prCount,
      autoFailureCount = autoFailCount,
      totalXpDelta = dayBucketA + dayBucketB,
      bucketAXp = dayBucketA,
      bucketBXp = dayBucketB,
      elapsedMs = targetElapsedMs,
      bodyweightLogged = bodyweightLogged,
      capacityHighMuscles = finalized.capacityHighMuscles.map { it.name },
    )
    return telemetry to trace
  }

  private suspend fun buildTraceReport(
    harness: SimHarness,
    commitId: String,
    segmentId: String,
    date: LocalDate,
    workoutNote: String?,
    elapsedMs: Long,
    bwKg: Double?,
    entries: List<SetTraceEntry>,
    completedAtByIdx: List<Long>,
    finalized: me.fru1t.gitgood.core.contracts.debrief.FinalizedReceipt,
    bucketAXp: Int,
    bucketBXp: Int,
  ): DayTraceReport {
    val debrief = harness.observeDebriefUseCase.observe(commitId, segmentId).first()
    val segAgg = harness.commitStore.observeCommitDetail(commitId).first()
      ?.segments?.firstOrNull { it.segment.id == segmentId }
    val stimByTs = segAgg?.sections?.flatMap { it.exercises }?.flatMap { it.sets }
      ?.associate { it.completedAtUtc to it.setStimulus }.orEmpty()
    val enriched = entries.mapIndexed { idx, e ->
      e.copy(stimulus = completedAtByIdx.getOrNull(idx)?.let { stimByTs[it] } ?: 0.0)
    }
    return DayTraceReport(
      date = date.toString(),
      workoutNote = workoutNote,
      elapsedDurationMs = elapsedMs,
      bodyweightKg = bwKg,
      sets = enriched,
      xpDeltaTotal = finalized.xpDeltaTotal,
      bucketAXp = bucketAXp,
      bucketBXp = bucketBXp,
      prCount = finalized.prCount,
      capacityHighMuscles = finalized.capacityHighMuscles.map { it.name },
      levelUps = finalized.levelUps.map {
        "${it.track.name}${it.muscleId?.let { m -> "($m)" } ?: ""}: ${it.previousLevel} -> ${it.newLevel}"
      },
      calibrationDiffEntries = debrief?.calibrationDiff?.exerciseDeltas.orEmpty().map { d ->
        "${d.exerciseId}: ke ${d.previousKe?.let(::fmt) ?: "init"} -> ${fmt(d.newKe)}"
      },
      lootChestLineItems = debrief?.lootChestItems?.let { loot ->
        loot.bucketA.map { "[A] ${it.label}: +${it.xpAmount}" } +
          loot.bucketB.map { "[B] ${it.label}: +${it.xpAmount}" }
      }.orEmpty(),
    )
  }

  private fun fmt(v: Double): String = String.format("%.2f", v)
}

internal fun <T> AppResult<T>.requireOk(label: String): T = when (this) {
  is AppResult.Ok -> value
  is AppResult.Err -> error("$label failed: $error")
}
