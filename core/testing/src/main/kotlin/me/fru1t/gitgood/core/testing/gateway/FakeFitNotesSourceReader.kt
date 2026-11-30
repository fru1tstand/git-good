package me.fru1t.gitgood.core.testing.gateway

import javax.inject.Inject
import javax.inject.Singleton
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.FitNotesParsedBundle
import me.fru1t.gitgood.core.contracts.history.FitNotesSource
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceReader

/**
 * Configurable pure-JVM [FitNotesSourceReader] returning per-URI [FitNotesParsedBundle]s or
 * injected [AppError]s without touching Android SQLite or real filesystem paths.
 */
@Singleton
class FakeFitNotesSourceReader(
  initialResponses: Map<String, AppResult<FitNotesParsedBundle>> = emptyMap(),
) : FitNotesSourceReader {
  @Inject
  constructor() : this(emptyMap())

  private val responsesByKey = LinkedHashMap(initialResponses)
  var defaultResult: AppResult<FitNotesParsedBundle>? = null
  val recordedSources = mutableListOf<FitNotesSource>()

  fun setResultForUri(uri: String, result: AppResult<FitNotesParsedBundle>) {
    responsesByKey[uri] = result
  }

  fun setErrorForUri(uri: String, error: AppError) {
    responsesByKey[uri] = AppResult.Err(error)
  }

  override suspend fun readSource(source: FitNotesSource): AppResult<FitNotesParsedBundle> {
    recordedSources.add(source)
    val key = when (source) {
      is FitNotesSource.SqliteBackup -> source.uri
      is FitNotesSource.CsvExports -> source.workoutCsvUri ?: source.bodyTrackerCsvUri.orEmpty()
    }
    responsesByKey[key]?.let { return it }
    defaultResult?.let { return it }
    val format = when (source) {
      is FitNotesSource.SqliteBackup -> FitNotesSourceFormat.FITNOTES_SQLITE
      is FitNotesSource.CsvExports -> FitNotesSourceFormat.FITNOTES_CSV
    }
    return AppResult.Ok(FitNotesParsedBundle(sourceFormat = format))
  }
}
