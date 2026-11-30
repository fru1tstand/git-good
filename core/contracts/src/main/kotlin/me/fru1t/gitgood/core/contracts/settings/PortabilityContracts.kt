package me.fru1t.gitgood.core.contracts.settings

import me.fru1t.gitgood.core.contracts.common.AppResult

/**
 * Platform SAF gateway (`:infra:portability`) reading, inspecting, migrating, and writing
 * versioned [FullDataSnapshot] JSON files.
 */
interface DataFilePortabilityGateway {
  suspend fun writeDataFile(
    destUri: String,
    payload: FullDataSnapshot,
  ): AppResult<ExportReceipt>

  suspend fun inspectDataFile(srcUri: String): AppResult<DataFileMeta>

  suspend fun readAndMigrateDataFile(srcUri: String): AppResult<FullDataSnapshot>

  companion object {
    const val CURRENT_SCHEMA_VERSION: Int = 1
  }
}

/** Exports all non-secret user data to a user-chosen SAF destination URI (`View 30`). */
interface ExportDataFileUseCase {
  suspend fun exportToUri(destUri: String): AppResult<ExportReceipt>
}

/** Validates, migrates, and overwrite-restores local data from a user-chosen SAF JSON file (`View 30`). */
interface ImportDataFileUseCase {
  suspend fun inspectUri(srcUri: String): AppResult<DataFileMeta>

  suspend fun restoreOverwrite(srcUri: String): AppResult<RestoreReceipt>
}
