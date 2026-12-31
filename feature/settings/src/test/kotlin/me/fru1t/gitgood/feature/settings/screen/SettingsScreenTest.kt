package me.fru1t.gitgood.feature.settings.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import me.fru1t.gitgood.core.contracts.settings.DataFileMeta
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.VibrateIntensity
import me.fru1t.gitgood.core.model.VibratePattern
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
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
      GitGoodTheme {
        SettingsContentView(
          state = uiState,
          onEvent = { events += it },
          onNavigateBack = {},
        )
      }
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
  fun generalAndTimers_dispatchControlsAndDisableVolumeAndIntensityWhenNone() {
    val events = mutableListOf<SettingsUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        SettingsContentView(
          state = SettingsUiState(
            loadState = UiLoadState.Success(
              SettingsContent(
                unitSystem = UnitSystem.IMPERIAL,
                playerVisualMode = PlayerVisualMode.MALE,
                chimeSound = ChimeSound.NONE,
                vibratePattern = VibratePattern.NONE,
                vibrateIntensity = VibrateIntensity.MEDIUM,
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
    }

    composeRule.onNodeWithTag("settings_unit_METRIC").performScrollTo().performClick()
    assertTrue(events.contains(SettingsUiEvent.UnitSystemSelected(UnitSystem.METRIC)))

    composeRule.onNodeWithTag("settings_player_visual_FEMALE").performScrollTo().performClick()
    assertTrue(events.contains(SettingsUiEvent.PlayerVisualModeSelected(PlayerVisualMode.FEMALE)))

    composeRule.onNodeWithTag("settings_list").performScrollToKey("timers")
    composeRule.onNodeWithTag("settings_notification_status")
      .performScrollTo()
      .assertTextContains("Denied", substring = true)
    composeRule.onNodeWithTag("settings_request_notification_button").performScrollTo().performClick()
    assertTrue(events.contains(SettingsUiEvent.RequestNotificationPermissionClicked))

    composeRule.onNodeWithTag("settings_chime_volume_slider").performScrollTo().assertIsNotEnabled()
    composeRule.onNodeWithTag("settings_vibrate_intensity_STRONG").performScrollTo().assertIsNotEnabled()

    composeRule.onNodeWithTag("settings_chime_sound_BELL").performScrollTo().performClick()
    assertTrue(events.contains(SettingsUiEvent.ChimeSoundSelected(ChimeSound.BELL)))

    composeRule.onNodeWithTag("settings_vibrate_pattern_PULSE").performScrollTo().performClick()
    assertTrue(events.contains(SettingsUiEvent.VibratePatternSelected(VibratePattern.PULSE)))
  }

  @Test
  fun inlineGeminiRow_masksConfiguredKeyWithoutSavedSuffixAndDispatchesSaveTestRemove() {
    val events = mutableListOf<SettingsUiEvent>()
    var content by mutableStateOf(
      SettingsContent(
        isGeminiKeyConfigured = true,
        geminiApiKeyDraft = "",
        geminiFeedback = SettingsBanner(SettingsBannerKind.SUCCESS, "API key saved securely."),
      ),
    )

    composeRule.setContent {
      GitGoodTheme {
        SettingsContentView(
          state = SettingsUiState(loadState = UiLoadState.Success(content)),
          onEvent = { event ->
            events += event
            if (event is SettingsUiEvent.GeminiApiKeyDraftChanged) {
              content = content.copy(geminiApiKeyDraft = event.value)
            }
          },
          onNavigateBack = {},
        )
      }
    }

    composeRule.onAllNodesWithText("••••••••", useUnmergedTree = true).assertCountEquals(1)
    composeRule.onAllNodesWithText("(saved)", substring = true, useUnmergedTree = true)
      .assertCountEquals(0)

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
  @Config(sdk = [35], qualifiers = "w344dp-h760dp-xxhdpi")
  fun folded344dp_fitsGeneralTableAndFiveOptionHoloPickersWithoutClippingOrOverlap() {
    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(344.dp)) {
          SettingsContentView(
            state = SettingsUiState(
              loadState = UiLoadState.Success(
                SettingsContent(
                  notificationPermissionStatus = NotificationPermissionStatus.GRANTED,
                ),
              ),
            ),
            onEvent = {},
            onNavigateBack = {},
          )
        }
      }
    }

    fun assertRowTagsFitWithoutOverlap(tags: List<String>) {
      val bounds = tags.map { tag ->
        tag to composeRule.onNodeWithTag(tag, useUnmergedTree = true).performScrollTo().getBoundsInRoot()
      }
      bounds.forEach { (tag, rect) ->
        assertTrue("$tag left=${rect.left} < 0", rect.left >= -(0.5.dp))
        assertTrue("$tag right=${rect.right} > 344.5dp", rect.right <= 344.5.dp)
        assertTrue("$tag height=${rect.height} < 40dp", rect.height >= 40.dp)
      }
      bounds.zipWithNext().forEach { (a, b) ->
        assertTrue(
          "${a.first} right=${a.second.right} overlaps ${b.first} left=${b.second.left}",
          a.second.right <= b.second.left + 0.5.dp,
        )
      }
    }

    assertRowTagsFitWithoutOverlap(
      UnitSystem.entries.map { "settings_unit_${it.name}" },
    )
    assertRowTagsFitWithoutOverlap(
      PlayerVisualMode.entries.map { "settings_player_visual_${it.name}" },
    )

    composeRule.onNodeWithTag("settings_list").performScrollToKey("timers")
    assertRowTagsFitWithoutOverlap(
      ChimeSound.entries.map { "settings_chime_sound_${it.name}" },
    )
    assertRowTagsFitWithoutOverlap(
      VibratePattern.entries.map { "settings_vibrate_pattern_${it.name}" },
    )
    assertRowTagsFitWithoutOverlap(
      VibrateIntensity.entries.map { "settings_vibrate_intensity_${it.name}" },
    )
  }

  @Test
  fun restoreConfirmationDialog_displaysMigrationNoticeWarningAndConfirmCancel() {
    val events = mutableListOf<SettingsUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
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
