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
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.PlayerVisualMode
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
  fun preferencesToggleGeneralAndTargetedAlertPreviews() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val prefsStore = FakePreferencesStore(
      UserPreferences(
        unitSystem = UnitSystem.IMPERIAL,
        playerVisualMode = PlayerVisualMode.MALE,
        chimeSound = ChimeSound.DEFAULT_CHIME,
        chimeVolume = 0.8f,
        vibratePattern = VibratePattern.DOUBLE,
        vibrateIntensity = VibrateIntensity.MEDIUM,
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
    assertEquals(PlayerVisualMode.MALE, initial.playerVisualMode)
    assertEquals("Never exported", initial.lastExportLabel)

    vm.onEvent(SettingsUiEvent.UnitSystemSelected(UnitSystem.METRIC))
    vm.onEvent(SettingsUiEvent.WeekStartDaySelected(DayOfWeek.SUNDAY))
    vm.onEvent(SettingsUiEvent.PlayerVisualModeSelected(PlayerVisualMode.FEMALE))
    advanceUntilIdle()

    val generalPrefs = prefsStore.getPreferences()
    assertEquals(UnitSystem.METRIC, generalPrefs.unitSystem)
    assertEquals(DayOfWeek.SUNDAY, generalPrefs.weekStartDay)
    assertEquals(PlayerVisualMode.FEMALE, generalPrefs.playerVisualMode)

    vm.onEvent(SettingsUiEvent.ChimeSoundSelected(ChimeSound.BELL))
    vm.onEvent(SettingsUiEvent.ChimeSoundSelected(ChimeSound.BELL))
    advanceUntilIdle()
    assertEquals(
      listOf(ChimeSound.BELL to 0.8f, ChimeSound.BELL to 0.8f),
      timerController.previewedChimes,
    )
    assertTrue(timerController.previewedVibrations.isEmpty())

    vm.onEvent(SettingsUiEvent.ChimeVolumeChanged(0.45f))
    advanceUntilIdle()
    assertEquals(
      0.45f,
      (vm.uiState.value.loadState as UiLoadState.Success).data.chimeVolume,
      0.001f,
    )
    assertEquals(0.8f, prefsStore.getPreferences().chimeVolume, 0.001f)
    assertEquals(2, timerController.previewedChimes.size)

    vm.onEvent(SettingsUiEvent.ChimeVolumeChangeFinished)
    advanceUntilIdle()
    assertEquals(0.45f, prefsStore.getPreferences().chimeVolume, 0.001f)
    assertEquals(ChimeSound.BELL to 0.45f, timerController.previewedChimes.last())

    vm.onEvent(SettingsUiEvent.ChimeSoundSelected(ChimeSound.NONE))
    advanceUntilIdle()
    assertEquals(ChimeSound.NONE, prefsStore.getPreferences().chimeSound)
    assertEquals(3, timerController.previewedChimes.size)

    vm.onEvent(SettingsUiEvent.VibratePatternSelected(VibratePattern.TRIPLE))
    vm.onEvent(SettingsUiEvent.VibratePatternSelected(VibratePattern.TRIPLE))
    vm.onEvent(SettingsUiEvent.VibrateIntensitySelected(VibrateIntensity.STRONG))
    advanceUntilIdle()

    assertEquals(
      listOf(
        VibratePattern.TRIPLE to VibrateIntensity.MEDIUM,
        VibratePattern.TRIPLE to VibrateIntensity.MEDIUM,
        VibratePattern.TRIPLE to VibrateIntensity.STRONG,
      ),
      timerController.previewedVibrations,
    )
    assertEquals(3, timerController.previewedChimes.size)

    vm.onEvent(SettingsUiEvent.VibratePatternSelected(VibratePattern.NONE))
    advanceUntilIdle()
    assertEquals(VibratePattern.NONE, prefsStore.getPreferences().vibratePattern)
    assertEquals(3, timerController.previewedVibrations.size)
  }

  @Test
  fun inlineGeminiFlow_focusesClearsPlaintextDraftTestsAndRequiresRemoveConfirm() = runTest {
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
    assertEquals(1, initial.focusGeminiInputNonce)
    assertFalse(initial.isGeminiKeyConfigured)

    vm.onEvent(SettingsUiEvent.GeminiApiKeyDraftChanged("   "))
    vm.onEvent(SettingsUiEvent.SaveGeminiApiKeyClicked)
    assertNotNull((vm.uiState.value.loadState as UiLoadState.Success).data.geminiKeyInputError)
    assertFalse(credStore.isGeminiKeyConfigured().first())

    vm.onEvent(SettingsUiEvent.GeminiApiKeyDraftChanged("synthetic-test-key-123"))
    vm.onEvent(SettingsUiEvent.SaveGeminiApiKeyClicked)
    advanceUntilIdle()

    val afterSave = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(afterSave.isGeminiKeyConfigured)
    assertEquals("", afterSave.geminiApiKeyDraft)
    assertEquals("synthetic-test-key-123", credStore.getGeminiApiKey())
    assertEquals(SettingsBannerKind.SUCCESS, afterSave.geminiFeedback?.kind)

    geminiGateway.testConnectionResponse = AppResult.Err(AppError.AuthInvalid)
    vm.onEvent(SettingsUiEvent.TestGeminiConnectionClicked)
    advanceUntilIdle()

    val afterFailTest = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(SettingsBannerKind.ERROR, afterFailTest.geminiFeedback?.kind)
    assertTrue(afterFailTest.isGeminiKeyConfigured)
    assertEquals("synthetic-test-key-123", credStore.getGeminiApiKey())

    geminiGateway.testConnectionResponse = AppResult.Ok(Unit)
    vm.onEvent(SettingsUiEvent.TestGeminiConnectionClicked)
    advanceUntilIdle()
    assertEquals(
      SettingsBannerKind.SUCCESS,
      (vm.uiState.value.loadState as UiLoadState.Success).data.geminiFeedback?.kind,
    )

    vm.onEvent(SettingsUiEvent.RequestRemoveGeminiApiKey)
    assertTrue(
      (vm.uiState.value.loadState as UiLoadState.Success).data.showRemoveGeminiConfirmation,
    )
    assertTrue(credStore.isGeminiKeyConfigured().first())

    vm.onEvent(SettingsUiEvent.ConfirmRemoveGeminiApiKey)
    advanceUntilIdle()
    val afterRemove = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertFalse(afterRemove.isGeminiKeyConfigured)
    assertFalse(afterRemove.showRemoveGeminiConfirmation)
    assertNull(credStore.getGeminiApiKey())
  }
}
