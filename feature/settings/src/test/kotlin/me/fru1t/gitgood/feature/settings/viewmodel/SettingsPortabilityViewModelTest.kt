package me.fru1t.gitgood.feature.settings.viewmodel

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.settings.DataFileMeta
import me.fru1t.gitgood.core.contracts.settings.ExportReceipt
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.gateway.FakeGeminiGateway
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.store.FakeCredentialStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeExportDataFileUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeImportDataFileUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.settings.contract.NotificationPermissionStatus
import me.fru1t.gitgood.feature.settings.contract.SettingsBannerKind
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEffect
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsPortabilityViewModelTest {

  private fun createViewModel(
    preferencesStore: FakePreferencesStore = FakePreferencesStore(),
    exportUseCase: FakeExportDataFileUseCase = FakeExportDataFileUseCase(),
    importUseCase: FakeImportDataFileUseCase = FakeImportDataFileUseCase(),
    dispatcherProvider: FakeDispatcherProvider = FakeDispatcherProvider(StandardTestDispatcher()),
  ): SettingsViewModel = SettingsViewModel(
    preferencesStore = preferencesStore,
    credentialStore = FakeCredentialStore(),
    exportDataFileUseCase = exportUseCase,
    importDataFileUseCase = importUseCase,
    geminiGateway = FakeGeminiGateway(),
    timerServiceController = FakeTimerServiceController(),
    clockProvider = FakeClockProvider(),
    dispatchers = dispatcherProvider,
    savedStateHandle = SavedStateHandle(),
  )

  @Test
  fun exportAndRestore_guardsOverwriteWithConfirmAndRejectsNewerSchema() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val exportUseCase = FakeExportDataFileUseCase(
      nextResult = AppResult.Ok(
        ExportReceipt(
          destUri = "content://backups/gitgood.json",
          schemaVersion = 1,
          exportedAtUtc = FakeClockProvider.DEFAULT_INITIAL_UTC_MILLIS,
          commitCount = 42,
          byteCount = 4096L,
        ),
      ),
    )
    val importUseCase = FakeImportDataFileUseCase()
    val vm = createViewModel(
      exportUseCase = exportUseCase,
      importUseCase = importUseCase,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()

      vm.onEvent(SettingsUiEvent.ExportAllDataClicked)
      assertEquals(
        SettingsUiEffect.LaunchExportDocumentPicker("gitgood-backup-2026-01-15.json"),
        awaitItem(),
      )

      vm.onEvent(SettingsUiEvent.ExportDestinationSelected("content://backups/gitgood.json"))
      advanceUntilIdle()
      val afterExport = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(FakeClockProvider.DEFAULT_INITIAL_UTC_MILLIS, afterExport.lastExportAtUtc)
      assertTrue(afterExport.lastExportLabel.startsWith("Last exported:"))
      assertEquals(SettingsBannerKind.SUCCESS, afterExport.banner?.kind)

      importUseCase.nextInspectResult = AppResult.Err(
        AppError.UnsupportedSchemaVersion(found = 99, maxSupported = 1),
      )
      vm.onEvent(SettingsUiEvent.ImportDataFileClicked)
      assertEquals(SettingsUiEffect.LaunchImportDocumentPicker, awaitItem())

      vm.onEvent(SettingsUiEvent.ImportSourceSelected("content://backups/newer.json"))
      advanceUntilIdle()
      val afterUnsupported = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertNull(afterUnsupported.pendingRestore)
      assertEquals(SettingsBannerKind.ERROR, afterUnsupported.banner?.kind)
      assertTrue(afterUnsupported.banner!!.message.contains("v99"))
      assertTrue(importUseCase.recordedRestoreUris.isEmpty())

      importUseCase.nextInspectResult = AppResult.Ok(
        DataFileMeta(
          schemaVersion = 0,
          exportedAtUtc = FakeClockProvider.DEFAULT_INITIAL_UTC_MILLIS,
          appVersion = "0.9.0",
          commitCount = 15,
          exerciseCount = 20,
          templateCount = 3,
          migrationRequired = true,
        ),
      )
      vm.onEvent(SettingsUiEvent.ImportSourceSelected("content://backups/old.json"))
      advanceUntilIdle()
      val withPending = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertNotNull(withPending.pendingRestore)
      assertTrue(withPending.pendingRestore!!.meta.migrationRequired)
      assertTrue(importUseCase.recordedRestoreUris.isEmpty())

      vm.onEvent(SettingsUiEvent.DismissRestoreConfirmation)
      assertNull((vm.uiState.value.loadState as UiLoadState.Success).data.pendingRestore)
      assertTrue(importUseCase.recordedRestoreUris.isEmpty())

      vm.onEvent(SettingsUiEvent.ImportSourceSelected("content://backups/old.json"))
      advanceUntilIdle()
      vm.onEvent(SettingsUiEvent.ConfirmRestoreOverwrite)
      advanceUntilIdle()

      assertEquals(listOf("content://backups/old.json"), importUseCase.recordedRestoreUris)
      assertEquals(SettingsUiEffect.RestartAtTodayHub, awaitItem())

      vm.onEvent(SettingsUiEvent.FitNotesImportClicked)
      assertEquals(SettingsUiEffect.NavigateToFitNotesImport, awaitItem())

      vm.onEvent(SettingsUiEvent.RequestNotificationPermissionClicked)
      assertEquals(SettingsUiEffect.RequestNotificationPermission, awaitItem())
      vm.onEvent(SettingsUiEvent.NotificationPermissionUpdated(NotificationPermissionStatus.DENIED))
      assertEquals(
        NotificationPermissionStatus.DENIED,
        (vm.uiState.value.loadState as UiLoadState.Success).data.notificationPermissionStatus,
      )
    }
  }

  @Test
  fun corruptFileAndPickerCancel_surfaceNonMutatingErrorsAndNotices() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val importUseCase = FakeImportDataFileUseCase().apply {
      nextInspectResult = AppResult.Err(AppError.StorageCorrupt("unexpected EOF"))
    }
    val vm = createViewModel(
      importUseCase = importUseCase,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    vm.onEvent(SettingsUiEvent.ImportSourceSelected("content://backups/corrupt.json"))
    advanceUntilIdle()

    val afterCorrupt = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertNull(afterCorrupt.pendingRestore)
    assertEquals(SettingsBannerKind.ERROR, afterCorrupt.banner?.kind)
    assertTrue(afterCorrupt.banner!!.message.contains("corrupted"))
    assertTrue(importUseCase.recordedRestoreUris.isEmpty())

    vm.onEvent(SettingsUiEvent.SafPickerCancelled)
    val afterCancel = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(SettingsBannerKind.INFO, afterCancel.banner?.kind)
  }
}
