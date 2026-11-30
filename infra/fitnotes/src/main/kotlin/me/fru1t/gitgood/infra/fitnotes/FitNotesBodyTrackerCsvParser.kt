package me.fru1t.gitgood.infra.fitnotes

import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.FitNotesBodyweightRow
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.WeightUnit

internal class FitNotesBodyTrackerCsvParser {

  data class BodyTrackerCsvParseResult(
    val bodyweightRows: List<FitNotesBodyweightRow>,
    val ignoredNonBodyweightRowCount: Int,
  )

  fun parse(text: String): AppResult<BodyTrackerCsvParseResult> {
    val rows = when (val parsed = Rfc4180CsvReader.parse(text)) {
      is AppResult.Ok -> parsed.value
      is AppResult.Err -> return parsed
    }
    if (rows.isEmpty()) {
      return AppResult.Err(AppError.StorageCorrupt("Empty FitNotes Body Tracker CSV file"))
    }
    val headers = rows.first().map { it.trim() }
    val colIndex = headers.withIndex().associate { (idx, name) ->
      FitNotesCsvParser.normalizeHeader(name) to idx
    }
    val dateIdx = colIndex["date"]
      ?: return AppResult.Err(AppError.StorageCorrupt("Invalid Body Tracker CSV: missing Date header"))
    val timeIdx = colIndex["time"]
    val commentIdx = colIndex["comment"] ?: colIndex["comments"] ?: colIndex["notes"]

    val measurementColIdx = colIndex["measurement"]
    val valueColIdx = colIndex["value"]
    if (measurementColIdx != null && valueColIdx != null) {
      return parseLongFormat(
        rows = rows,
        dateIdx = dateIdx,
        timeIdx = timeIdx,
        measurementIdx = measurementColIdx,
        valueIdx = valueColIdx,
        unitIdx = colIndex["unit"],
        commentIdx = commentIdx,
      )
    }

    return parseWideFormat(rows, headers, dateIdx, timeIdx, commentIdx)
  }

  private fun parseWideFormat(
    rows: List<List<String>>,
    headers: List<String>,
    dateIdx: Int,
    timeIdx: Int?,
    commentIdx: Int?,
  ): AppResult<BodyTrackerCsvParseResult> {
    val reservedCols = setOfNotNull(dateIdx, timeIdx, commentIdx)
    var bwColIdx: Int? = null
    var bwUnit = WeightUnit.KG
    val tapeColIndices = mutableListOf<Int>()

    for ((idx, header) in headers.withIndex()) {
      if (idx in reservedCols || header.isBlank()) continue
      val baseName = header.substringBefore('(').trim()
      if (FitNotesParseHelpers.isBodyweightMeasurementName(baseName)) {
        bwColIdx = idx
        bwUnit = FitNotesParseHelpers.parseWeightUnitToken(header) ?: WeightUnit.KG
      } else {
        tapeColIndices.add(idx)
      }
    }

    if (bwColIdx == null && tapeColIndices.isEmpty()) {
      return AppResult.Err(
        AppError.StorageCorrupt("Invalid Body Tracker CSV: no measurement columns found"),
      )
    }

    val bodyweightRows = mutableListOf<FitNotesBodyweightRow>()
    var ignoredTapeCount = 0

    for (rowIndex in 1 until rows.size) {
      val cells = rows[rowIndex]
      if (cells.all { it.isBlank() }) continue

      val lineNum = rowIndex + 1
      val rawDate = cells.getOrNull(dateIdx)?.trim().orEmpty()
      val localDate = FitNotesParseHelpers.parseLocalDate(rawDate)
        ?: return AppResult.Err(
          AppError.StorageCorrupt("Invalid Date '$rawDate' at Body Tracker CSV row $lineNum"),
        )
      val timestampUtc = FitNotesParseHelpers.parseTimeToUtcOnDate(
        localDate,
        timeIdx?.let { cells.getOrNull(it) },
      )
      val comment = commentIdx?.let { cells.getOrNull(it)?.trim()?.takeIf(String::isNotEmpty) }

      if (bwColIdx != null) {
        val rawBw = cells.getOrNull(bwColIdx)?.trim().orEmpty()
        if (rawBw.isNotEmpty()) {
          val parsedVal = rawBw.toDoubleOrNull()
            ?: return AppResult.Err(
              AppError.StorageCorrupt("Invalid Body Weight '$rawBw' at Body Tracker CSV row $lineNum"),
            )
          bodyweightRows.add(
            FitNotesBodyweightRow(
              localDate = localDate,
              timestampUtc = timestampUtc,
              rawValue = SiConversions.weightToKg(parsedVal, bwUnit),
              unit = WeightUnit.KG,
              comment = comment,
            ),
          )
        }
      }

      for (tapeIdx in tapeColIndices) {
        if (!cells.getOrNull(tapeIdx).isNullOrBlank()) {
          ignoredTapeCount++
        }
      }
    }

    return AppResult.Ok(
      BodyTrackerCsvParseResult(
        bodyweightRows = bodyweightRows,
        ignoredNonBodyweightRowCount = ignoredTapeCount,
      ),
    )
  }

  private fun parseLongFormat(
    rows: List<List<String>>,
    dateIdx: Int,
    timeIdx: Int?,
    measurementIdx: Int,
    valueIdx: Int,
    unitIdx: Int?,
    commentIdx: Int?,
  ): AppResult<BodyTrackerCsvParseResult> {
    val bodyweightRows = mutableListOf<FitNotesBodyweightRow>()
    var ignoredTapeCount = 0

    for (rowIndex in 1 until rows.size) {
      val cells = rows[rowIndex]
      if (cells.all { it.isBlank() }) continue

      val lineNum = rowIndex + 1
      val rawDate = cells.getOrNull(dateIdx)?.trim().orEmpty()
      val localDate = FitNotesParseHelpers.parseLocalDate(rawDate)
        ?: return AppResult.Err(
          AppError.StorageCorrupt("Invalid Date '$rawDate' at Body Tracker CSV row $lineNum"),
        )
      val measurement = cells.getOrNull(measurementIdx)?.trim().orEmpty()
      if (!FitNotesParseHelpers.isBodyweightMeasurementName(measurement)) {
        if (measurement.isNotEmpty() || !cells.getOrNull(valueIdx).isNullOrBlank()) {
          ignoredTapeCount++
        }
        continue
      }
      val rawVal = cells.getOrNull(valueIdx)?.trim().orEmpty()
      val parsedVal = rawVal.toDoubleOrNull()
        ?: return AppResult.Err(
          AppError.StorageCorrupt("Invalid Value '$rawVal' at Body Tracker CSV row $lineNum"),
        )
      val unit = FitNotesParseHelpers.parseWeightUnitToken(unitIdx?.let { cells.getOrNull(it) })
        ?: WeightUnit.KG
      val timestampUtc = FitNotesParseHelpers.parseTimeToUtcOnDate(
        localDate,
        timeIdx?.let { cells.getOrNull(it) },
      )
      val comment = commentIdx?.let { cells.getOrNull(it)?.trim()?.takeIf(String::isNotEmpty) }
      bodyweightRows.add(
        FitNotesBodyweightRow(
          localDate = localDate,
          timestampUtc = timestampUtc,
          rawValue = SiConversions.weightToKg(parsedVal, unit),
          unit = WeightUnit.KG,
          comment = comment,
        ),
      )
    }

    return AppResult.Ok(
      BodyTrackerCsvParseResult(
        bodyweightRows = bodyweightRows,
        ignoredNonBodyweightRowCount = ignoredTapeCount,
      ),
    )
  }
}
