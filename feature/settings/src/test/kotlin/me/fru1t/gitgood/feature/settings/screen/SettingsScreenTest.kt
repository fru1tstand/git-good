package me.fru1t.gitgood.feature.settings.screen

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import me.fru1t.gitgood.core.contracts.settings.DataFileMeta
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.settings.contract.GeminiModalState
import me.fru1t.gitgood.feature.settings.contract.NotificationPermissionStatus
import me.fru1t.gitgood.feature.settings.contract.PendingRestorePreview
import me.fru1t.gitgood.feature.settings.contract.SettingsBanner
import me.fru1t.gitgood.feature.settings.contract.SettingsBannerKind
import me.fru1t.gitgood.feature.settings.contract.SettingsContent
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEvent
import me.fru1t.gitgood.feature.settings.contract.SettingsUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun loadingEmptyAndErrorStates_renderViaStateHostAndRetryDispatches() {
    val events = mutableListOf<SettingsUiEvent>()
    var uiState by mutableStateOf(SettingsUiState(loadState = UiLoadState.Loading))

    composeRule.setContent {
      SettingsContentView(
        state = uiState,
        onEvent = { events += it },
        onNavigateBack = {},
      )
    }
    composeRule.onNodeWithTag("state_loading").assertIsDisplayed()

    composeRule.runOnIdle {
      uiState = SettingsUiState(
        loadState = UiLoadState.Empty(message = "No preferences yet"),
      )
    }
    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()

    composeRule.runOnIdle {
      uiState = SettingsUiState(
        loadState = UiLoadState.Error(message = "Load failed", retryLabel = "Retry"),
      )
    }
    composeRule.onNodeWithTag("state_error").assertIsDisplayed()
    composeRule.onNodeWithTag("state_error_retry").performClick()
    assertTrue(events.contains(SettingsUiEvent.RetryLoad))
  }

  @Test
  fun successState_togglesUnitsClearsDemographicsAndShowsDeniedPermissionFallback() {
    val events = mutableListOf<SettingsUiEvent>()

    composeRule.setContent {
      SettingsContentView(
        state = SettingsUiState(
          loadState = UiLoadState.Success(
            SettingsContent(
              unitSystem = UnitSystem.IMPERIAL,
              ageInput = "31",
              isGeminiKeyConfigured = false,
              lastExportLabel = "Never exported",
              notificationPermissionStatus = NotificationPermissionStatus.DENIED,
            ),
          ),
        ),
        onEvent = { events += it },
        onNavigateBack = {},
      )
    }

    composeRule.onNodeWithTag("settings_unit_METRIC").performScrollTo().performClick()
    assertTrue(events.contains(SettingsUiEvent.UnitSystemSelected(UnitSystem.METRIC)))

    composeRule.onNodeWithTag("settings_list").performScrollToKey("timers")
    composeRule.onNodeWithTag("settings_test_alert_button").performScrollTo().performClick()
    assertTrue(events.contains(SettingsUiEvent.TestAlertClicked))

    composeRule.onNodeWithTag("settings_notification_status")
      .performScrollTo()
      .assertTextContains("Denied", substring = true)
    composeRule.onNodeWithTag("settings_request_notification_button").performScrollTo().performClick()
    assertTrue(events.contains(SettingsUiEvent.RequestNotificationPermissionClicked))

    composeRule.onNodeWithTag("settings_list").performScrollToKey("demographics")
    composeRule.onNodeWithTag("settings_demographics_clear_button").performScrollTo().performClick()
    assertTrue(events.contains(SettingsUiEvent.ClearDemographicsClicked))

    composeRule.onNodeWithTag("settings_list").performScrollToKey("gemini")
    composeRule.onNodeWithTag("settings_gemini_status")
      .performScrollTo()
      .assertTextContains("Local Planner remains active", substring = true)

    composeRule.onNodeWithTag("settings_list").performScrollToKey("portability")
    composeRule.onNodeWithTag("settings_last_export")
      .performScrollTo()
      .assertTextContains("Never exported", substring = true)
  }

  @Test
  fun geminiModal_showsPrivacyDisclosureHidesSavedKeyAndDispatchesSaveTestRemove() {
    val events = mutableListOf<SettingsUiEvent>()

    composeRule.setContent {
      SettingsContentView(
        state = SettingsUiState(
          loadState = UiLoadState.Success(
            SettingsContent(
              isGeminiKeyConfigured = true,
              geminiModal = GeminiModalState(
                isOpen = true,
                apiKeyDraft = "",
                testFeedback = SettingsBanner(SettingsBannerKind.SUCCESS, "API key saved securely."),
              ),
            ),
          ),
        ),
        onEvent = { events += it },
        onNavigateBack = {},
      )
    }

    composeRule.onNodeWithTag("settings_gemini_modal").assertIsDisplayed()
    composeRule.onNodeWithTag("settings_gemini_privacy_note")
      .assertTextContains("Raw workout logs, notes, and PII are never transmitted", substring = true)
    composeRule.onNodeWithTag("settings_gemini_modal_status")
      .assertTextContains("never displayed", substring = true)

    composeRule.onNodeWithTag("settings_gemini_key_input")
      .performScrollTo()
      .performTextReplacement("new-key-456")
    assertTrue(events.contains(SettingsUiEvent.GeminiApiKeyDraftChanged("new-key-456")))

    composeRule.onNodeWithTag("settings_gemini_save_button").performScrollTo().performClick()
    assertTrue(events.contains(SettingsUiEvent.SaveGeminiApiKeyClicked))

    composeRule.onNodeWithTag("settings_gemini_test_button").performScrollTo().performClick()
    assertTrue(events.contains(SettingsUiEvent.TestGeminiConnectionClicked))

    composeRule.onNodeWithTag("settings_gemini_remove_button").performScrollTo().performClick()
    assertTrue(events.contains(SettingsUiEvent.RequestRemoveGeminiApiKey))
  }

  @Test
  fun restoreConfirmationDialog_displaysMigrationNoticeWarningAndConfirmCancel() {
    val events = mutableListOf<SettingsUiEvent>()

    composeRule.setContent {
      SettingsContentView(
        state = SettingsUiState(
          loadState = UiLoadState.Success(
            SettingsContent(
              pendingRestore = PendingRestorePreview(
                srcUri = "content://backups/old.json",
                meta = DataFileMeta(
                  schemaVersion = 0,
                  exportedAtUtc = FakeClockProvider.DEFAULT_INITIAL_UTC_MILLIS,
                  appVersion = "0.9.0",
                  commitCount = 24,
                  exerciseCount = 40,
                  templateCount = 4,
                  migrationRequired = true,
                ),
                exportedAtFormatted = "2026-01-15 12:00",
              ),
            ),
          ),
        ),
        onEvent = { events += it },
        onNavigateBack = {},
      )
    }

    composeRule.onNodeWithTag("settings_restore_confirm_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("settings_restore_confirm_meta")
      .assertTextContains("Workouts: 24", substring = true)
    composeRule.onNodeWithTag("settings_restore_migration_notice")
      .assertTextContains("Forward migration required", substring = true)
    composeRule.onNodeWithTag("settings_restore_overwrite_warning")
      .assertTextContains("permanently overwritten", substring = true)

    composeRule.onNodeWithTag("settings_restore_cancel_button").performClick()
    assertTrue(events.contains(SettingsUiEvent.DismissRestoreConfirmation))

    composeRule.onNodeWithTag("settings_restore_confirm_button").performClick()
    assertTrue(events.contains(SettingsUiEvent.ConfirmRestoreOverwrite))
  }
}
