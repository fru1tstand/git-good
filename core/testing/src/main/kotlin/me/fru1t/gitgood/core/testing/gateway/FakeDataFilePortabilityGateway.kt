package me.fru1t.gitgood.core.testing.gateway

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.settings.DataFileMeta
import me.fru1t.gitgood.core.contracts.settings.DataFilePortabilityGateway
import me.fru1t.gitgood.core.contracts.settings.ExportReceipt
import me.fru1t.gitgood.core.contracts.settings.FullDataSnapshot
import me.fru1t.gitgood.core.testing.common.FakeClockProvider

/**
 * In-memory [DataFilePortabilityGateway] keyed by SAF URI with configurable error injection
 * and schema-version validation.
 */
@Singleton
class FakeDataFilePortabilityGateway(
  private val clock: FakeClockProvider = FakeClockProvider(),
) : DataFilePortabilityGateway {
  @Inject
  constructor() : this(FakeClockProvider())

  private val filesByUri = LinkedHashMap<String, FullDataSnapshot>()
  private val json = Json { encodeDefaults = true }

  var forcedWriteError: AppError? = null
  var forcedInspectError: AppError? = null
  var forcedReadError: AppError? = null

  val writtenUris = mutableListOf<String>()
  val readUris = mutableListOf<String>()

  fun seedFile(uri: String, snapshot: FullDataSnapshot) {
    filesByUri[uri] = snapshot
  }

  fun getFile(uri: String): FullDataSnapshot? = filesByUri[uri]

  fun clear() {
    filesByUri.clear()
    writtenUris.clear()
    readUris.clear()
    forcedWriteError = null
    forcedInspectError = null
    forcedReadError = null
  }

  override suspend fun writeDataFile(
    destUri: String,
    payload: FullDataSnapshot,
  ): AppResult<ExportReceipt> {
    forcedWriteError?.let { return AppResult.Err(it) }
    filesByUri[destUri] = payload
    writtenUris.add(destUri)
    val bytes = json.encodeToString(FullDataSnapshot.serializer(), payload).toByteArray().size.toLong()
    return AppResult.Ok(
      ExportReceipt(
        destUri = destUri,
        schemaVersion = payload.schemaVersion,
        exportedAtUtc = payload.exportedAtUtc,
        commitCount = payload.commits.size,
        byteCount = bytes,
      ),
    )
  }

  override suspend fun inspectDataFile(srcUri: String): AppResult<DataFileMeta> {
    forcedInspectError?.let { return AppResult.Err(it) }
    val snapshot = filesByUri[srcUri] ?: return AppResult.Err(AppError.NotFound("DataFile", srcUri))
    if (snapshot.schemaVersion > DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION) {
      return AppResult.Err(
        AppError.UnsupportedSchemaVersion(
          found = snapshot.schemaVersion,
          maxSupported = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
        ),
      )
    }
    return AppResult.Ok(
      DataFileMeta(
        schemaVersion = snapshot.schemaVersion,
        exportedAtUtc = snapshot.exportedAtUtc,
        appVersion = snapshot.appVersion,
        commitCount = snapshot.commits.size,
        exerciseCount = snapshot.exercises.size,
        templateCount = snapshot.workoutTemplates.size,
        migrationRequired = snapshot.schemaVersion < DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
      ),
    )
  }

  override suspend fun readAndMigrateDataFile(srcUri: String): AppResult<FullDataSnapshot> {
    forcedReadError?.let { return AppResult.Err(it) }
    readUris.add(srcUri)
    val snapshot = filesByUri[srcUri] ?: return AppResult.Err(AppError.NotFound("DataFile", srcUri))
    if (snapshot.schemaVersion > DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION) {
      return AppResult.Err(
        AppError.UnsupportedSchemaVersion(
          found = snapshot.schemaVersion,
          maxSupported = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
        ),
      )
    }
    val migrated = if (snapshot.schemaVersion < DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION) {
      snapshot.copy(
        schemaVersion = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
        exportedAtUtc = clock.nowUtcMillis(),
      )
    } else {
      snapshot
    }
    return AppResult.Ok(migrated)
  }
}
