package me.fru1t.gitgood.infra.portability

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.settings.DataFileMeta
import me.fru1t.gitgood.core.contracts.settings.DataFilePortabilityGateway
import me.fru1t.gitgood.core.contracts.settings.ExportReceipt
import me.fru1t.gitgood.core.contracts.settings.FullDataSnapshot

/**
 * Android SAF implementation of [DataFilePortabilityGateway] writing and reading a single
 * versioned JSON file containing all non-secret user data.
 */
@Singleton
class DataFilePortabilityGatewayImpl internal constructor(
  @param:ApplicationContext private val context: Context,
  private val dispatcherProvider: DispatcherProvider,
  private val clockProvider: ClockProvider,
  private val migratorChain: SchemaMigratorChain,
) : DataFilePortabilityGateway {

  @Inject
  constructor(
    @ApplicationContext context: Context,
    dispatcherProvider: DispatcherProvider,
    clockProvider: ClockProvider,
  ) : this(
    context = context,
    dispatcherProvider = dispatcherProvider,
    clockProvider = clockProvider,
    migratorChain = SchemaMigratorChain.default(),
  )

  private val json = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
    allowStructuredMapKeys = true
  }

  override suspend fun writeDataFile(
    destUri: String,
    payload: FullDataSnapshot,
  ): AppResult<ExportReceipt> = withContext(dispatcherProvider.io) {
    if (destUri.isBlank()) {
      return@withContext AppResult.Err(
        AppError.ValidationError("destUri", "Destination URI must not be blank."),
      )
    }
    val uri = resolveUri(destUri)
    val exportPayload = payload.copy(
      schemaVersion = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
      exportedAtUtc = if (payload.exportedAtUtc > 0L) {
        payload.exportedAtUtc
      } else {
        clockProvider.nowUtcMillis()
      },
    )
    val encodedBytes = try {
      val tree = json.encodeToJsonElement(FullDataSnapshot.serializer(), exportPayload)
      val sanitized = PortabilityJsonSanitizer.stripSecrets(tree)
      json.encodeToString(JsonElement.serializer(), sanitized).toByteArray(Charsets.UTF_8)
    } catch (e: CancellationException) {
      throw e
    } catch (e: RuntimeException) {
      return@withContext AppResult.Err(
        AppError.SchemaInvalid("Failed to serialize export payload: ${e.message}"),
      )
    }

    try {
      val stream = context.contentResolver.openOutputStream(uri, "wt")
        ?: return@withContext AppResult.Err(
          AppError.StorageCorrupt("Unable to open destination URI for writing: $destUri"),
        )
      stream.use { out ->
        out.write(encodedBytes)
        out.flush()
      }
      AppResult.Ok(
        ExportReceipt(
          destUri = destUri,
          schemaVersion = exportPayload.schemaVersion,
          exportedAtUtc = exportPayload.exportedAtUtc,
          commitCount = exportPayload.commits.size,
          byteCount = encodedBytes.size.toLong(),
        ),
      )
    } catch (e: CancellationException) {
      throw e
    } catch (_: FileNotFoundException) {
      AppResult.Err(AppError.NotFound("DataFile", destUri))
    } catch (e: SecurityException) {
      AppResult.Err(AppError.StorageCorrupt("Permission denied writing '$destUri': ${e.message}"))
    } catch (e: IOException) {
      AppResult.Err(AppError.StorageCorrupt("Failed writing '$destUri': ${e.message}"))
    }
  }

  override suspend fun inspectDataFile(srcUri: String): AppResult<DataFileMeta> =
    withContext(dispatcherProvider.io) {
      when (val outcomeResult = readAndMigrateEnvelope(srcUri)) {
        is AppResult.Err -> outcomeResult
        is AppResult.Ok -> {
          val (outcome, snapshot) = outcomeResult.value
          AppResult.Ok(
            DataFileMeta(
              schemaVersion = outcome.sourceVersion,
              exportedAtUtc = snapshot.exportedAtUtc,
              appVersion = snapshot.appVersion,
              commitCount = snapshot.commits.size,
              exerciseCount = snapshot.exercises.size,
              templateCount = snapshot.workoutTemplates.size,
              migrationRequired = outcome.sourceVersion < migratorChain.targetVersion,
            ),
          )
        }
      }
    }

  override suspend fun readAndMigrateDataFile(srcUri: String): AppResult<FullDataSnapshot> =
    withContext(dispatcherProvider.io) {
      when (val outcomeResult = readAndMigrateEnvelope(srcUri)) {
        is AppResult.Err -> outcomeResult
        is AppResult.Ok -> {
          val snapshot = outcomeResult.value.second
          when (val validation = SnapshotIntegrityValidator.validate(snapshot)) {
            is AppResult.Ok -> AppResult.Ok(snapshot)
            is AppResult.Err -> validation
          }
        }
      }
    }

  private fun readAndMigrateEnvelope(
    srcUri: String,
  ): AppResult<Pair<MigrationOutcome, FullDataSnapshot>> {
    val root = when (val readResult = readRootJsonObject(srcUri)) {
      is AppResult.Ok -> readResult.value
      is AppResult.Err -> return readResult
    }
    val outcome = when (val migrateResult = migratorChain.migrateToTarget(root)) {
      is AppResult.Ok -> migrateResult.value
      is AppResult.Err -> return migrateResult
    }
    val snapshot = try {
      val decoded = json.decodeFromJsonElement(FullDataSnapshot.serializer(), outcome.migratedJson)
      PortabilityLegacyStationNormalizer.normalize(decoded, outcome.migratedJson)
    } catch (e: SerializationException) {
      return AppResult.Err(AppError.SchemaInvalid("Invalid snapshot schema: ${e.message}"))
    } catch (e: IllegalArgumentException) {
      return AppResult.Err(AppError.SchemaInvalid("Invalid snapshot field value: ${e.message}"))
    }
    return AppResult.Ok(outcome to snapshot)
  }

  private fun readRootJsonObject(srcUri: String): AppResult<JsonObject> {
    if (srcUri.isBlank()) {
      return AppResult.Err(AppError.ValidationError("srcUri", "Source URI must not be blank."))
    }
    val uri = resolveUri(srcUri)
    val rawText = try {
      val stream = context.contentResolver.openInputStream(uri)
        ?: return AppResult.Err(AppError.StorageCorrupt("Unable to open source URI: $srcUri"))
      stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    } catch (e: CancellationException) {
      throw e
    } catch (_: FileNotFoundException) {
      return AppResult.Err(AppError.NotFound("DataFile", srcUri))
    } catch (e: SecurityException) {
      return AppResult.Err(AppError.StorageCorrupt("Permission denied reading '$srcUri': ${e.message}"))
    } catch (e: IOException) {
      return AppResult.Err(AppError.StorageCorrupt("Failed reading '$srcUri': ${e.message}"))
    }

    if (rawText.isBlank()) {
      return AppResult.Err(AppError.StorageCorrupt("Data file is empty."))
    }
    val element = try {
      json.parseToJsonElement(rawText)
    } catch (e: SerializationException) {
      return AppResult.Err(AppError.StorageCorrupt("Malformed JSON data file: ${e.message}"))
    } catch (e: IllegalArgumentException) {
      return AppResult.Err(AppError.StorageCorrupt("Malformed JSON data file: ${e.message}"))
    }
    val root = element as? JsonObject
      ?: return AppResult.Err(AppError.StorageCorrupt("Data file root must be a JSON object."))
    return AppResult.Ok(root)
  }

  private fun resolveUri(rawUri: String): Uri {
    val parsed = Uri.parse(rawUri)
    return if (parsed.scheme.isNullOrBlank()) Uri.fromFile(File(rawUri)) else parsed
  }
}
