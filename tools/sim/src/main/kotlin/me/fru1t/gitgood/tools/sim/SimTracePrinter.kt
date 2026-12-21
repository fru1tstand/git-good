package me.fru1t.gitgood.tools.sim

/** Formatted stdout printers for `replay`, `trace`, `diff`, and `export-snapshot`. */
internal object SimTracePrinter {

  fun formatSummary(summary: SimReplaySummary): String = buildString {
    appendLine("=== Git Good FitNotes Simulation Summary ===")
    appendLine("Source: ${summary.sourceFormat} | Range: ${summary.dateRangeStart ?: "n/a"} .. ${summary.dateRangeEnd ?: "n/a"}")
    appendLine(
      "Days: ${summary.totalWorkoutDays} workout | Bodyweight entries: ${summary.totalBodyweightEntries} " +
        "(ignored tape: ${summary.ignoredNonBodyweightRows})",
    )
    appendLine(
      "Sets: ${summary.totalSetsLogged} total (${summary.totalWorkingSets} working, ${summary.totalWarmupSets} warmup) | " +
        "PRs: ${summary.totalPrSets} | Auto-[F]: ${summary.totalAutoFailureSets}",
    )
    appendLine(
      "Catalog mapping: ${summary.catalogMatchedExact} exact, ${summary.catalogMatchedSynonym} synonym, " +
        "${summary.catalogCreatedCustom} custom",
    )
    appendLine()
    appendLine("XP Economy:")
    appendLine(
      "  Total XP: ${summary.totalXp} | Bucket A (Effort): ${summary.bucketAXp} (${fmt(summary.effortXpSharePct)}%) | " +
        "Bucket B (Nominal): ${summary.bucketBXp} (${fmt(summary.nominalXpSharePct)}%)",
    )
    appendLine(
      "  Final Levels: Lifetime Lv.${summary.finalLifetimeAthleteLevel} | " +
        "${summary.currentSeasonId} Seasonal Lv.${summary.finalCurrentSeasonAthleteLevel}",
    )
    appendLine()
    appendLine("Prediction Accuracy (canonical kg):")
    appendLine(
      "  Overall: anchor MAE=${fmtOpt(summary.overallAnchorMaeKg)} kg (bias=${fmtOpt(summary.overallAnchorBiasKg)}), " +
        "rep MAE=${fmtOpt(summary.overallReactiveMae)}",
    )
    for (b in summary.predictionByTier) {
      appendLine(
        "  ${b.label}: n=${b.count}, anchor MAE=${fmtOpt(b.anchorMaeKg)} kg, bias=${fmtOpt(b.anchorBiasKg)}, " +
          "rep MAE=${fmtOpt(b.reactiveMae)}",
      )
    }
    for (b in summary.predictionByRepRange) {
      appendLine(
        "  Reps ${b.label}: n=${b.count}, anchor MAE=${fmtOpt(b.anchorMaeKg)} kg, rep MAE=${fmtOpt(b.reactiveMae)}",
      )
    }
    appendLine()
    appendLine(
      "Readiness & Calibration: Cold-Start exited=${summary.coldStartExitedCount}/9 | " +
        "Warning=${summary.warningMuscleCount} | Neglected=${summary.neglectedMuscleCount} | " +
        "Calibrated tuples=${summary.calibrationDrift.size}",
    )
    val topDrift = summary.calibrationDrift.take(5)
    for (d in topDrift) {
      appendLine(
        "  ${d.canonicalName}: sessions=${d.sessionCount}, ke=${fmt(d.ke)} (d=${fmtSigned(d.deltaKeFromDefault)}), " +
          "mean s_em=${fmt(d.meanSem)}",
      )
    }
  }

  fun formatTrace(trace: DayTraceReport): String = buildString {
    appendLine("=== Workout Trace: ${trace.date} ===")
    trace.bodyweightKg?.let { appendLine("Bodyweight: ${fmt(it)} kg") }
    appendLine("Duration: ${trace.elapsedDurationMs / 60_000L}m ${(trace.elapsedDurationMs / 1000L) % 60L}s")
    trace.workoutNote?.let { appendLine("Note: $it") }
    appendLine()
    appendLine("Sets:")
    for (s in trace.sets) {
      val tag = if (s.isWarmup) "[W]" else "[T${s.predictionTier}]"
      val pred = if (s.predictedWeightKg != null && s.predictedReps != null) {
        "pred ${fmt(s.predictedWeightKg)} kg x ${s.predictedReps}"
      } else {
        "pred n/a"
      }
      val flags = buildList {
        addAll(s.prFlags.map { "PR:$it" })
        if (s.autoFailureTriggered) add("AUTO-[F]")
        s.supersetGroupId?.let { add("SS:$it") }
      }.joinToString(" ").ifEmpty { "-" }
      appendLine(
        "  #${s.order + 1} $tag ${s.exerciseName}: $pred -> actual ${fmt(s.actualWeightKg)} kg x ${s.actualReps} | " +
          "stim=${fmt(s.stimulus)} | $flags",
      )
      s.liveAdjustmentChip?.let { appendLine("       Live Adjust: $it") }
      s.note?.let { appendLine("       Note: $it") }
    }
    appendLine()
    appendLine(
      "Debrief Receipt: +${trace.xpDeltaTotal} XP (A=${trace.bucketAXp}, B=${trace.bucketBXp}) | " +
        "PRs=${trace.prCount} | Capacity Highs=${trace.capacityHighMuscles.ifEmpty { listOf("none") }.joinToString()}",
    )
    if (trace.levelUps.isNotEmpty()) {
      appendLine("Level-Ups: ${trace.levelUps.joinToString("; ")}")
    }
    if (trace.lootChestLineItems.isNotEmpty()) {
      appendLine("Loot Chest:")
      trace.lootChestLineItems.forEach { appendLine("  - $it") }
    }
    if (trace.calibrationDiffEntries.isNotEmpty()) {
      appendLine("Calibration Diff:")
      trace.calibrationDiffEntries.forEach { appendLine("  - $it") }
    }
  }

  fun formatDiff(diff: SimDiffReport): String = buildString {
    appendLine("=== XpEconomyConfig A/B Diff ===")
    appendLine("Override file: ${diff.configOverridePath}")
    appendLine("Overridden keys: ${diff.overriddenKeys.joinToString(", ").ifEmpty { "(none)" }}")
    appendLine("Total XP: ${diff.baseline.totalXp} -> ${diff.modified.totalXp} (${fmtSignedInt(diff.deltaTotalXp)})")
    appendLine("Bucket A (Effort): ${diff.baseline.bucketAXp} -> ${diff.modified.bucketAXp} (${fmtSignedInt(diff.deltaBucketAXp)})")
    appendLine("Bucket B (Nominal): ${diff.baseline.bucketBXp} -> ${diff.modified.bucketBXp} (${fmtSignedInt(diff.deltaBucketBXp)})")
    appendLine(
      "Effort Share: ${fmt(diff.baseline.effortXpSharePct)}% -> ${fmt(diff.modified.effortXpSharePct)}% " +
        "(${fmtSigned(diff.deltaEffortSharePct)} pp)",
    )
    appendLine(
      "Lifetime Athlete Level: Lv.${diff.baseline.finalLifetimeAthleteLevel} -> " +
        "Lv.${diff.modified.finalLifetimeAthleteLevel} (${fmtSignedInt(diff.deltaLifetimeLevel)})",
    )
    appendLine(
      "Seasonal Level (${diff.baseline.currentSeasonId}): Lv.${diff.baseline.finalCurrentSeasonAthleteLevel} -> " +
        "Lv.${diff.modified.finalCurrentSeasonAthleteLevel} (${fmtSignedInt(diff.deltaCurrentSeasonLevel)})",
    )
    appendLine("Neglected Muscles: ${diff.baseline.neglectedMuscleCount} -> ${diff.modified.neglectedMuscleCount} (${fmtSignedInt(diff.deltaNeglectedCount)})")
    appendLine("Note: ${diff.note}")
  }

  private fun fmt(v: Double): String = String.format("%.2f", v)
  private fun fmtSigned(v: Double): String = String.format("%+.2f", v)
  private fun fmtSignedInt(v: Int): String = if (v >= 0) "+$v" else "$v"
  private fun fmtOpt(v: Double?): String = v?.let(::fmt) ?: "n/a"
}
