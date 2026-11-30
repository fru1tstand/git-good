package me.fru1t.gitgood.feature.settings.viewmodel

import androidx.lifecycle.SavedStateHandle
import java.time.DayOfWeek
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.SettingsSection
import me.fru1t.gitgood.core.model.BiologicalSex
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.VibrateIntensity
import me.fru1t.gitgood.core.model.VibratePattern
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.gateway.FakeGeminiGateway
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.store.FakeCredentialStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeExportDataFileUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeImportDataFileUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.settings.contract.SettingsBannerKind
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

  private fun createViewModel(
    preferencesStore: FakePreferencesStore = FakePreferencesStore(),
    credentialStore: FakeCredentialStore = FakeCredentialStore(),
    geminiGateway: FakeGeminiGateway = FakeGeminiGateway(),
    timerController: FakeTimerServiceController = FakeTimerServiceController(),
    focusSection: SettingsSection? = null,
    dispatcherProvider: FakeDispatcherProvider = FakeDispatcherProvider(StandardTestDispatcher()),
  ): SettingsViewModel = SettingsViewModel(
    preferencesStore = preferencesStore,
    credentialStore = credentialStore,
    exportDataFileUseCase = FakeExportDataFileUseCase(),
    importDataFileUseCase = FakeImportDataFileUseCase(),
    geminiGateway = geminiGateway,
    timerServiceController = timerController,
    clockProvider = FakeClockProvider(),
    dispatchers = dispatcherProvider,
    savedStateHandle = SavedStateHandle(
      buildMap {
        if (focusSection != null) put("focusSection", focusSection.name)
      },
    ),
  )

  @Test
  fun preferencesToggleUnitsScheduleTimersAndClearDemographics() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val prefsStore = FakePreferencesStore(
      UserPreferences(
        unitSystem = UnitSystem.IMPERIAL,
        age = 29,
        sex = BiologicalSex.MALE,
      ),
    )
    val timerController = FakeTimerServiceController()
    val vm = createViewModel(
      preferencesStore = prefsStore,
      timerController = timerController,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    val initial = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(UnitSystem.IMPERIAL, initial.unitSystem)
    assertEquals("29", initial.ageInput)
    assertEquals(BiologicalSex.MALE, initial.selectedSex)
    assertEquals("Never exported", initial.lastExportLabel)

    vm.onEvent(SettingsUiEvent.UnitSystemSelected(UnitSystem.METRIC))
    advanceUntilIdle()
    assertEquals(UnitSystem.METRIC, prefsStore.getPreferences().unitSystem)
    assertEquals(
      UnitSystem.METRIC,
      (vm.uiState.value.loadState as UiLoadState.Success).data.unitSystem,
    )

    vm.onEvent(SettingsUiEvent.WeekStartDaySelected(DayOfWeek.SUNDAY))
    vm.onEvent(SettingsUiEvent.DefaultRestSecondsConfirmed(180))
    vm.onEvent(SettingsUiEvent.VibrateEnabledChanged(false))
    vm.onEvent(SettingsUiEvent.VibratePatternSelected(VibratePattern.TRIPLE))
    vm.onEvent(SettingsUiEvent.VibrateIntensitySelected(VibrateIntensity.STRONG))
    vm.onEvent(SettingsUiEvent.AudioAlertEnabledChanged(false))
    vm.onEvent(SettingsUiEvent.ChimeVolumeChanged(0.5f))
    vm.onEvent(SettingsUiEvent.StickFigureModeChanged(true))
    vm.onEvent(SettingsUiEvent.TestAlertClicked)
    advanceUntilIdle()

    val updatedPrefs = prefsStore.getPreferences()
    assertEquals(DayOfWeek.SUNDAY, updatedPrefs.weekStartDay)
    assertEquals(180, updatedPrefs.defaultRestSeconds)
    assertFalse(updatedPrefs.vibrateEnabled)
    assertEquals(VibratePattern.TRIPLE, updatedPrefs.vibratePattern)
    assertEquals(VibrateIntensity.STRONG, updatedPrefs.vibrateIntensity)
    assertEquals(ChimeSound.NONE, updatedPrefs.chimeSound)
    assertEquals(0.5f, updatedPrefs.chimeVolume, 0.001f)
    assertTrue(updatedPrefs.stickFigureMode)
    assertEquals(1, timerController.testAlertCallCount)

    vm.onEvent(SettingsUiEvent.AudioAlertEnabledChanged(true))
    advanceUntilIdle()
    assertEquals(ChimeSound.DEFAULT_CHIME, prefsStore.getPreferences().chimeSound)

    vm.onEvent(SettingsUiEvent.AgeInputChanged("999"))
    advanceUntilIdle()
    assertNotNull((vm.uiState.value.loadState as UiLoadState.Success).data.ageError)
    assertEquals(29, prefsStore.getPreferences().age)

    vm.onEvent(SettingsUiEvent.ClearDemographicsClicked)
    advanceUntilIdle()
    val clearedState = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals("", clearedState.ageInput)
    assertNull(clearedState.ageError)
    assertNull(clearedState.selectedSex)
    assertNull(prefsStore.getPreferences().age)
    assertNull(prefsStore.getPreferences().sex)
  }

  @Test
  fun geminiApiKeyFlow_masksAndClearsPlaintextDraftTestsAndRequiresRemoveConfirm() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val credStore = FakeCredentialStore()
    val geminiGateway = FakeGeminiGateway()
    val vm = createViewModel(
      credentialStore = credStore,
      geminiGateway = geminiGateway,
      focusSection = SettingsSection.GEMINI_API_KEY,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    val initial = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(initial.geminiModal.isOpen)
    assertFalse(initial.isGeminiKeyConfigured)

    vm.onEvent(SettingsUiEvent.GeminiApiKeyDraftChanged("   "))
    vm.onEvent(SettingsUiEvent.SaveGeminiApiKeyClicked)
    assertNotNull((vm.uiState.value.loadState as UiLoadState.Success).data.geminiModal.keyInputError)
    assertFalse(credStore.isGeminiKeyConfigured().first())

    vm.onEvent(SettingsUiEvent.GeminiApiKeyDraftChanged("synthetic-test-key-123"))
    vm.onEvent(SettingsUiEvent.SaveGeminiApiKeyClicked)
    advanceUntilIdle()

    val afterSave = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(afterSave.isGeminiKeyConfigured)
    assertEquals("", afterSave.geminiModal.apiKeyDraft)
    assertEquals("synthetic-test-key-123", credStore.getGeminiApiKey())
    assertEquals(SettingsBannerKind.SUCCESS, afterSave.geminiModal.testFeedback?.kind)

    geminiGateway.testConnectionResponse = AppResult.Err(AppError.AuthInvalid)
    vm.onEvent(SettingsUiEvent.TestGeminiConnectionClicked)
    advanceUntilIdle()

    val afterFailTest = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(SettingsBannerKind.ERROR, afterFailTest.geminiModal.testFeedback?.kind)
    assertTrue(afterFailTest.isGeminiKeyConfigured)
    assertEquals("synthetic-test-key-123", credStore.getGeminiApiKey())

    geminiGateway.testConnectionResponse = AppResult.Ok(Unit)
    vm.onEvent(SettingsUiEvent.TestGeminiConnectionClicked)
    advanceUntilIdle()
    assertEquals(
      SettingsBannerKind.SUCCESS,
      (vm.uiState.value.loadState as UiLoadState.Success).data.geminiModal.testFeedback?.kind,
    )

    vm.onEvent(SettingsUiEvent.RequestRemoveGeminiApiKey)
    assertTrue(
      (vm.uiState.value.loadState as UiLoadState.Success).data.geminiModal.showRemoveConfirmation,
    )
    assertTrue(credStore.isGeminiKeyConfigured().first())

    vm.onEvent(SettingsUiEvent.ConfirmRemoveGeminiApiKey)
    advanceUntilIdle()
    val afterRemove = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertFalse(afterRemove.isGeminiKeyConfigured)
    assertFalse(afterRemove.geminiModal.showRemoveConfirmation)
    assertNull(credStore.getGeminiApiKey())
  }
}
