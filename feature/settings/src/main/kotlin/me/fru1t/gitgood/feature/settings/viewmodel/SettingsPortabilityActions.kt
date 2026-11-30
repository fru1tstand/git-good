package me.fru1t.gitgood.feature.settings.viewmodel

import me.fru1t.gitgood.core.contracts.branches.GeminiGateway
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.settings.CredentialStore
import me.fru1t.gitgood.core.contracts.settings.ExportDataFileUseCase
import me.fru1t.gitgood.core.contracts.settings.ImportDataFileUseCase
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.feature.settings.contract.GeminiModalState
import me.fru1t.gitgood.feature.settings.contract.PendingRestorePreview
import me.fru1t.gitgood.feature.settings.contract.SettingsBanner
import me.fru1t.gitgood.feature.settings.contract.SettingsBannerKind
import me.fru1t.gitgood.feature.settings.mapper.SettingsUiMapper

/**
 * Coordinates async Gemini credential actions and SAF portability export/inspect/restore calls
 * on behalf of [SettingsViewModel].
 */
internal class SettingsPortabilityActions(
  private val preferencesStore: PreferencesStore,
  private val credentialStore: CredentialStore,
  private val exportDataFileUseCase: ExportDataFileUseCase,
  private val importDataFileUseCase: ImportDataFileUseCase,
  private val geminiGateway: GeminiGateway,
  private val clockProvider: ClockProvider,
) {

  suspend fun saveGeminiKey(rawKey: String): SettingsBanner {
    credentialStore.saveGeminiApiKey(rawKey)
    return SettingsBanner(SettingsBannerKind.SUCCESS, "API key saved securely.")
  }

  suspend fun testGeminiConnection(): SettingsBanner =
    when (val result = geminiGateway.testConnection()) {
      is AppResult.Ok -> SettingsBanner(SettingsBannerKind.SUCCESS, "Gemini connection verified.")
      is AppResult.Err -> SettingsBanner(
        SettingsBannerKind.ERROR,
        SettingsUiMapper.formatAppError(result.error),
      )
    }

  suspend fun removeGeminiKey(isModalOpen: Boolean): GeminiModalState {
    credentialStore.clearGeminiApiKey()
    return GeminiModalState(
      isOpen = isModalOpen,
      testFeedback = SettingsBanner(SettingsBannerKind.INFO, "Gemini API key removed."),
    )
  }

  suspend fun exportToUri(destUri: String): SettingsBanner =
    when (val result = exportDataFileUseCase.exportToUri(destUri)) {
      is AppResult.Ok -> {
        val receipt = result.value
        preferencesStore.updatePreferences { prefs ->
          if (prefs.lastExportAtUtc == receipt.exportedAtUtc) {
            prefs
          } else {
            prefs.copy(lastExportAtUtc = receipt.exportedAtUtc)
          }
        }
        SettingsBanner(
          SettingsBannerKind.SUCCESS,
          "Exported ${receipt.commitCount} workouts (${receipt.byteCount} bytes).",
        )
      }
      is AppResult.Err -> SettingsBanner(
        SettingsBannerKind.ERROR,
        SettingsUiMapper.formatAppError(result.error),
      )
    }

  suspend fun inspectImportUri(srcUri: String): AppResult<PendingRestorePreview> =
    when (val result = importDataFileUseCase.inspectUri(srcUri)) {
      is AppResult.Ok -> {
        val meta = result.value
        val formattedDate = SettingsUiMapper.formatUtcTimestamp(
          meta.exportedAtUtc,
          clockProvider.currentZoneId(),
        )
        AppResult.Ok(
          PendingRestorePreview(
            srcUri = srcUri,
            meta = meta,
            exportedAtFormatted = formattedDate,
          ),
        )
      }
      is AppResult.Err -> result
    }

  suspend fun restoreOverwrite(srcUri: String): AppResult<Unit> =
    when (val result = importDataFileUseCase.restoreOverwrite(srcUri)) {
      is AppResult.Ok -> AppResult.Ok(Unit)
      is AppResult.Err -> result
    }
}
