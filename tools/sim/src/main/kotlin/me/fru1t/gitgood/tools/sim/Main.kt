package me.fru1t.gitgood.tools.sim

import java.io.File
import java.time.LocalDate
import kotlin.system.exitProcess
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.common.AppResult

private val prettyJson = Json {
  encodeDefaults = true
  prettyPrint = true
}

/**
 * Pure-JVM CLI entrypoint for Git Good's FitNotes simulation, tracing, A/B config diffing,
 * and Time-Machine snapshot export tool (`:tools:sim`).
 */
fun main(args: Array<String>) {
  val exitCode = runBlocking {
    runCli(args)
  }
  if (exitCode != 0) {
    exitProcess(exitCode)
  }
}

internal suspend fun runCli(args: Array<String>): Int {
  if (args.isEmpty()) {
    printUsage()
    return 1
  }
  val subcommand = args[0]
  val flags = parseFlags(args.drop(1))
  val catalogPath = flags["--catalog"]

  return try {
    when (subcommand) {
      "replay" -> handleReplay(flags, catalogPath)
      "trace" -> handleTrace(flags, catalogPath)
      "diff" -> handleDiff(flags, catalogPath)
      "export-snapshot" -> handleExportSnapshot(flags, catalogPath)
      "export-day" -> handleExportDay(flags, catalogPath)
      "--help", "-h", "help" -> {
        printUsage()
        0
      }
      else -> {
        System.err.println("Unknown subcommand: '$subcommand'")
        printUsage()
        1
      }
    }
  } catch (e: IllegalArgumentException) {
    System.err.println("Error: ${e.message}")
    1
  } catch (e: IllegalStateException) {
    System.err.println("Error: ${e.message}")
    1
  }
}

private suspend fun handleReplay(flags: Map<String, String>, catalogPath: String?): Int {
  val dbPath = requireFlag(flags, "--db")
  val outDir = File(requireFlag(flags, "--out")).apply { mkdirs() }
  val bundle = loadBundle(File(dbPath))

  val execution = SimReplayRunner(catalogPath).run(bundle = bundle, verbose = true)
  val summaryFile = File(outDir, "summary.json")
  summaryFile.writeText(
    prettyJson.encodeToString(SimReplaySummary.serializer(), execution.summary),
    Charsets.UTF_8,
  )
  val reportFile = File(outDir, "report.html")
  reportFile.writeText(SimHtmlReportRenderer.render(execution.summary), Charsets.UTF_8)

  println(SimTracePrinter.formatSummary(execution.summary))
  println("Wrote summary: ${summaryFile.absolutePath}")
  println("Wrote HTML report: ${reportFile.absolutePath}")
  return 0
}

private suspend fun handleTrace(flags: Map<String, String>, catalogPath: String?): Int {
  val dbPath = requireFlag(flags, "--db")
  val targetDate = LocalDate.parse(requireFlag(flags, "--date"))
  val bundle = loadBundle(File(dbPath))

  val execution = SimReplayRunner(catalogPath).run(bundle = bundle, traceDate = targetDate)
  val trace = execution.traceReport
    ?: error("No workout found on $targetDate in $dbPath")
  println(SimTracePrinter.formatTrace(trace))
  return 0
}

private suspend fun handleDiff(flags: Map<String, String>, catalogPath: String?): Int {
  val dbPath = requireFlag(flags, "--db")
  val configFile = File(requireFlag(flags, "--config"))
  val outDir = File(requireFlag(flags, "--out")).apply { mkdirs() }
  val bundle = loadBundle(File(dbPath))
  val loadedOverride = XpEconomyConfigJsonLoader.loadOverride(configFile)

  val diff = SimConfigDiffRunner(catalogPath).runDiff(
    bundle = bundle,
    overrideConfig = loadedOverride.config,
    overriddenKeys = loadedOverride.overriddenKeys,
    configOverridePath = configFile.path,
  )
  val diffJsonFile = File(outDir, "diff.json")
  diffJsonFile.writeText(
    prettyJson.encodeToString(SimDiffReport.serializer(), diff),
    Charsets.UTF_8,
  )
  val diffHtmlFile = File(outDir, "diff.html")
  diffHtmlFile.writeText(SimDiffHtmlRenderer.render(diff), Charsets.UTF_8)

  println(SimTracePrinter.formatDiff(diff))
  println("Wrote diff JSON: ${diffJsonFile.absolutePath}")
  println("Wrote diff HTML: ${diffHtmlFile.absolutePath}")
  return 0
}

private suspend fun handleExportSnapshot(flags: Map<String, String>, catalogPath: String?): Int {
  val dbPath = requireFlag(flags, "--db")
  val targetDate = LocalDate.parse(requireFlag(flags, "--date"))
  val outDir = File(requireFlag(flags, "--out")).apply { mkdirs() }
  val bundle = loadBundle(File(dbPath))

  val execution = SimReplayRunner(catalogPath).run(
    bundle = bundle,
    stopBeforeDate = targetDate,
    verbose = true,
  )
  val exported = SimSnapshotExporter.export(
    harness = execution.harness,
    seedResult = execution.seedResult,
    bundle = bundle,
    targetDate = targetDate,
    outDir = outDir,
  )
  println("Exported Day T-1 snapshot through < $targetDate (${exported.snapshot.commits.size} commits, ${exported.snapshot.exercises.size} exercises)")
  println("Wrote snapshot: ${exported.snapshotFile.absolutePath}")
  println("Wrote Day-T workout queue (${exported.dayWorkout.sets.size} sets): ${exported.dayWorkoutFile.absolutePath}")
  return 0
}

private fun handleExportDay(flags: Map<String, String>, catalogPath: String?): Int {
  val dbPath = requireFlag(flags, "--db")
  val targetDate = LocalDate.parse(requireFlag(flags, "--date"))
  val outDir = File(requireFlag(flags, "--out")).apply { mkdirs() }
  val bundle = loadBundle(File(dbPath))

  val exported = SimSnapshotExporter.exportDay(
    bundle = bundle,
    targetDate = targetDate,
    outDir = outDir,
    catalogPath = catalogPath,
  )
  println("Exported Day-T workout queue for $targetDate (${exported.dayWorkout.exercises.size} exercises, ${exported.dayWorkout.sets.size} sets)")
  println("Wrote Day-T workout queue: ${exported.dayWorkoutFile.absolutePath}")
  return 0
}

private fun loadBundle(dbFile: File) = when (val res = FitNotesJvmSqliteReader().read(dbFile)) {
  is AppResult.Ok -> res.value
  is AppResult.Err -> error("Failed reading FitNotes DB '${dbFile.path}': ${res.error}")
}

private fun parseFlags(rawArgs: List<String>): Map<String, String> {
  val map = LinkedHashMap<String, String>()
  var i = 0
  while (i < rawArgs.size) {
    val token = rawArgs[i]
    if (token.startsWith("--")) {
      require(i + 1 < rawArgs.size) { "Missing value for flag '$token'" }
      map[token] = rawArgs[i + 1]
      i += 2
    } else {
      i += 1
    }
  }
  return map
}

private fun requireFlag(flags: Map<String, String>, key: String): String =
  flags[key]?.takeIf { it.isNotBlank() } ?: throw IllegalArgumentException("Missing required flag '$key'")

private fun printUsage() {
  println(
    """
    Usage:
      replay          --db <path.fitnotes> --out <dir> [--catalog <curated_exercises.json>]
      trace           --db <path.fitnotes> --date YYYY-MM-DD [--catalog <curated_exercises.json>]
      diff            --db <path.fitnotes> --config <override.json> --out <dir> [--catalog <curated_exercises.json>]
      export-snapshot --db <path.fitnotes> --date YYYY-MM-DD --out <dir> [--catalog <curated_exercises.json>]
      export-day      --db <path.fitnotes> --date YYYY-MM-DD --out <dir> [--catalog <curated_exercises.json>]
    """.trimIndent(),
  )
}
