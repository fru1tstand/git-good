package me.fru1t.gitgood.infra.fitnotes

import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult

internal object Rfc4180CsvReader {

  fun parse(rawText: String): AppResult<List<List<String>>> {
    if (rawText.indexOf('\u0000') >= 0) {
      return AppResult.Err(AppError.StorageCorrupt("Binary data detected; expected UTF-8 FitNotes CSV"))
    }
    val text = rawText.removePrefix("\uFEFF")
    if (text.isBlank()) return AppResult.Ok(emptyList())

    val rows = mutableListOf<List<String>>()
    var currentRow = mutableListOf<String>()
    val currentField = StringBuilder()
    var inQuotes = false
    var fieldStarted = false
    var i = 0

    while (i < text.length) {
      val ch = text[i]
      if (inQuotes) {
        if (ch == '"') {
          if (i + 1 < text.length && text[i + 1] == '"') {
            currentField.append('"')
            i += 2
            continue
          } else {
            inQuotes = false
            i++
            continue
          }
        } else {
          currentField.append(ch)
          i++
          continue
        }
      }

      when (ch) {
        '"' -> {
          if (!fieldStarted && currentField.isEmpty()) {
            inQuotes = true
            fieldStarted = true
          } else {
            currentField.append('"')
          }
        }
        ',' -> {
          currentRow.add(currentField.toString())
          currentField.setLength(0)
          fieldStarted = false
        }
        '\r' -> {
          currentRow.add(currentField.toString())
          currentField.setLength(0)
          rows.add(currentRow)
          currentRow = mutableListOf()
          fieldStarted = false
          if (i + 1 < text.length && text[i + 1] == '\n') i++
        }
        '\n' -> {
          currentRow.add(currentField.toString())
          currentField.setLength(0)
          rows.add(currentRow)
          currentRow = mutableListOf()
          fieldStarted = false
        }
        else -> {
          currentField.append(ch)
          fieldStarted = true
        }
      }
      i++
    }

    if (inQuotes) {
      return AppResult.Err(AppError.StorageCorrupt("Malformed CSV: unclosed quoted field"))
    }

    if (fieldStarted || currentField.isNotEmpty() || currentRow.isNotEmpty()) {
      currentRow.add(currentField.toString())
      rows.add(currentRow)
    }

    return AppResult.Ok(rows)
  }
}
