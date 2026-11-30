package me.fru1t.gitgood.core.testing.usecase

import javax.inject.Inject
import javax.inject.Singleton
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.settings.DataFileMeta
import me.fru1t.gitgood.core.contracts.settings.DataFilePortabilityGateway
import me.fru1t.gitgood.core.contracts.settings.ExportDataFileUseCase
import me.fru1t.gitgood.core.contracts.settings.ExportReceipt
import me.fru1t.gitgood.core.contracts.settings.ImportDataFileUseCase
import me.fru1t.gitgood.core.contracts.settings.RestoreReceipt
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures

@Singleton
class FakeExportDataFileUseCase(
  var nextResult: AppResult<ExportReceipt>? = null,
) : ExportDataFileUseCase {
  @Inject
  constructor() : this(null)

  val recordedUris = mutableListOf<String>()

  override suspend fun exportToUri(destUri: String): AppResult<ExportReceipt> {
    recordedUris.add(destUri)
    return nextResult ?: AppResult.Ok(
      ExportReceipt(
        destUri = destUri,
        schemaVersion = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
        exportedAtUtc = SyntheticFixtures.DEFAULT_UTC_MILLIS,
        commitCount = 0,
        byteCount = 256L,
      ),
    )
  }
}

@Singleton
class FakeImportDataFileUseCase : ImportDataFileUseCase {
  @Inject
  constructor()

  var nextInspectResult: AppResult<DataFileMeta>? = null
  var nextRestoreResult: AppResult<RestoreReceipt>? = null

  val recordedInspectUris = mutableListOf<String>()
  val recordedRestoreUris = mutableListOf<String>()

  override suspend fun inspectUri(srcUri: String): AppResult<DataFileMeta> {
    recordedInspectUris.add(srcUri)
    return nextInspectResult ?: AppResult.Ok(
      DataFileMeta(
        schemaVersion = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
        exportedAtUtc = SyntheticFixtures.DEFAULT_UTC_MILLIS,
        appVersion = "1.0.0-test",
        commitCount = 0,
        exerciseCount = 0,
        templateCount = 0,
        migrationRequired = false,
      ),
    )
  }

  override suspend fun restoreOverwrite(srcUri: String): AppResult<RestoreReceipt> {
    recordedRestoreUris.add(srcUri)
    return nextRestoreResult ?: AppResult.Ok(
      RestoreReceipt(
        sourceSchemaVersion = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
        migratedToSchemaVersion = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
        restoredCommitCount = 0,
        restoredExerciseCount = 0,
        restoredAtUtc = SyntheticFixtures.DEFAULT_UTC_MILLIS,
      ),
    )
  }
}
