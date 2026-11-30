package me.fru1t.gitgood.infra.fitnotes

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.history.FitNotesBodyweightRow
import me.fru1t.gitgood.core.contracts.history.FitNotesExerciseMetadata
import me.fru1t.gitgood.core.contracts.history.FitNotesParsedBundle
import me.fru1t.gitgood.core.contracts.history.FitNotesSource
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceReader
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutRow

/**
 * Dual-format [FitNotesSourceReader] supporting both native `.fitnotes` SQLite backups and
 * FitNotes Workout / Body Tracker CSV exports via Android SAF (`content://`) or `file://` URIs.
 */
@Singleton
class FitNotesSourceReaderImpl @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val dispatchers: DispatcherProvider,
) : FitNotesSourceReader {

  private val sqliteParser = FitNotesSqliteParser()
  private val csvParser = FitNotesCsvParser()

  override suspend fun readSource(source: FitNotesSource): AppResult<FitNotesParsedBundle> =
    withContext(dispatchers.io) {
      when (source) {
        is FitNotesSource.SqliteBackup -> readSqliteBackup(source.uri)
        is FitNotesSource.CsvExports -> readCsvExports(source.workoutCsvUri, source.bodyTrackerCsvUri)
      }
    }

  private fun readSqliteBackup(uriString: String): AppResult<FitNotesParsedBundle> {
    if (uriString.isBlank()) {
      return AppResult.Err(AppError.ValidationError("uri", "SQLite backup URI must not be blank"))
    }
    var tempFile: File? = null
    return try {
      val inputStream = openUriStream(uriString)
        ?: return AppResult.Err(AppError.StorageCorrupt("Unable to open FitNotes backup URI"))

      context.cacheDir.mkdirs()
      val createdFile = File.createTempFile("fn_", ".db", context.cacheDir)
      tempFile = createdFile

      inputStream.use { input ->
        FileOutputStream(createdFile).use { output ->
          input.copyTo(output)
        }
      }

      if (!hasSqliteMagicHeader(createdFile)) {
        return AppResult.Err(
          AppError.StorageCorrupt("Selected file is not a valid SQLite 3 .fitnotes backup"),
        )
      }

      sqliteParser.parse(createdFile)
    } catch (e: IOException) {
      AppResult.Err(AppError.StorageCorrupt("Failed to read FitNotes backup: ${e.message ?: "IOException"}"))
    } catch (e: SecurityException) {
      AppResult.Err(AppError.StorageCorrupt("Permission denied reading FitNotes URI: ${e.message ?: "SecurityException"}"))
    } finally {
      tempFile?.let { file ->
        runCatching { file.delete() }
        runCatching { File("${file.path}-journal").delete() }
        runCatching { File("${file.path}-wal").delete() }
        runCatching { File("${file.path}-shm").delete() }
      }
    }
  }

  private fun readCsvExports(
    workoutCsvUri: String?,
    bodyTrackerCsvUri: String?,
  ): AppResult<FitNotesParsedBundle> {
    val hasWorkout = !workoutCsvUri.isNullOrBlank()
    val hasBodyTracker = !bodyTrackerCsvUri.isNullOrBlank()
    if (!hasWorkout && !hasBodyTracker) {
      return AppResult.Err(
        AppError.ValidationError("csvUri", "At least one FitNotes CSV file URI is required"),
      )
    }

    var workoutRows: List<FitNotesWorkoutRow> = emptyList()
    var exerciseMetadata: List<FitNotesExerciseMetadata> = emptyList()
    var bodyweightRows: List<FitNotesBodyweightRow> = emptyList()
    var ignoredTapeCount = 0

    if (hasWorkout) {
      val text = when (val read = readUtf8FromUri(workoutCsvUri!!)) {
        is AppResult.Ok -> read.value
        is AppResult.Err -> return read
      }
      when (val parsed = csvParser.parseWorkoutCsv(text)) {
        is AppResult.Ok -> {
          workoutRows = parsed.value.workoutRows
          exerciseMetadata = parsed.value.exerciseMetadata
        }
        is AppResult.Err -> return parsed
      }
    }

    if (hasBodyTracker) {
      val text = when (val read = readUtf8FromUri(bodyTrackerCsvUri!!)) {
        is AppResult.Ok -> read.value
        is AppResult.Err -> return read
      }
      when (val parsed = csvParser.parseBodyTrackerCsv(text)) {
        is AppResult.Ok -> {
          bodyweightRows = parsed.value.bodyweightRows
          ignoredTapeCount = parsed.value.ignoredNonBodyweightRowCount
        }
        is AppResult.Err -> return parsed
      }
    }

    return AppResult.Ok(
      FitNotesParsedBundle(
        sourceFormat = FitNotesSourceFormat.FITNOTES_CSV,
        workoutRows = workoutRows,
        exerciseMetadata = exerciseMetadata,
        bodyweightRows = bodyweightRows,
        ignoredNonBodyweightRowCount = ignoredTapeCount,
      ),
    )
  }

  private fun readUtf8FromUri(uriString: String): AppResult<String> {
    return try {
      val stream = openUriStream(uriString)
        ?: return AppResult.Err(AppError.StorageCorrupt("Unable to open FitNotes CSV URI"))
      val bytes = stream.use { it.readBytes() }
      if (bytes.size >= SQLITE_MAGIC_BYTES.size &&
        bytes.sliceArray(0 until SQLITE_MAGIC_BYTES.size).contentEquals(SQLITE_MAGIC_BYTES)
      ) {
        AppResult.Err(
          AppError.StorageCorrupt("Expected FitNotes CSV file but received SQLite binary"),
        )
      } else {
        AppResult.Ok(String(bytes, StandardCharsets.UTF_8))
      }
    } catch (e: IOException) {
      AppResult.Err(AppError.StorageCorrupt("Failed to read FitNotes CSV: ${e.message ?: "IOException"}"))
    } catch (e: SecurityException) {
      AppResult.Err(AppError.StorageCorrupt("Permission denied reading FitNotes CSV: ${e.message ?: "SecurityException"}"))
    }
  }

  private fun openUriStream(uriString: String): InputStream? {
    val parsedUri = Uri.parse(uriString)
    val scheme = parsedUri.scheme?.lowercase()
    return when (scheme) {
      null -> FileInputStream(File(uriString))
      "file" -> parsedUri.path?.let { FileInputStream(File(it)) }
      else -> context.contentResolver.openInputStream(parsedUri)
    }
  }

  private fun hasSqliteMagicHeader(file: File): Boolean {
    if (!file.isFile || file.length() < SQLITE_MAGIC_BYTES.size) return false
    val header = ByteArray(SQLITE_MAGIC_BYTES.size)
    val bytesRead = FileInputStream(file).use { it.read(header) }
    return bytesRead == SQLITE_MAGIC_BYTES.size && header.contentEquals(SQLITE_MAGIC_BYTES)
  }

  private companion object {
    val SQLITE_MAGIC_BYTES: ByteArray = "SQLite format 3\u0000".toByteArray(StandardCharsets.US_ASCII)
  }
}
