package me.fru1t.gitgood.feature.datalab.recovery

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.datalab.LayoffReentryStatus
import me.fru1t.gitgood.core.contracts.datalab.RecoveryManagerState
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RecoveryWindowManagerScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val today: LocalDate = LocalDate.of(2026, 3, 20)

  @Test
  fun rendersLoadingEmptyErrorAndFocusedCheckinWithVacationWarnings() {
    val emptyMapped = RecoveryWindowUiMapper.map(
      state = RecoveryManagerState(),
      today = today,
      focusCheckinWindowId = null,
      editorForm = null,
      exercises = emptyList(),
    )
    var uiState by mutableStateOf(RecoveryWindowManagerUiState(loadState = UiLoadState.Loading))
    val events = mutableListOf<RecoveryWindowManagerUiEvent>()

    composeRule.setContent {
      RecoveryWindowManagerContentView(
        state = uiState,
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("state_loading").assertIsDisplayed()

    uiState = RecoveryWindowManagerUiState(
      loadState = UiLoadState.Empty(message = "No active Recovery Windows"),
      emptyContent = emptyMapped,
    )
    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("recovery_add_deload").performClick()
    assertTrue(events.contains(RecoveryWindowManagerUiEvent.OpenCreateForm(RecoveryWindowType.DELOAD)))

    uiState = RecoveryWindowManagerUiState(
      loadState = UiLoadState.Error(message = "DB error", retryLabel = "Retry"),
    )
    composeRule.onNodeWithTag("state_error").assertIsDisplayed()
    composeRule.onNodeWithTag("state_error_retry").performClick()
    assertTrue(events.contains(RecoveryWindowManagerUiEvent.RetryObserve))

    val injWindow = SyntheticFixtures.recoveryWindow(
      id = "inj_1",
      type = RecoveryWindowType.INJURY,
      startLocalDate = today.minusDays(14),
      endLocalDate = null,
      targetMuscleIds = setOf(MajorMuscleGroup.LEGS),
    )
    val vacationForm = RecoveryWindowFormUi(
      type = RecoveryWindowType.VACATION,
      startDateText = today.minusDays(10).toString(),
      endDateText = today.plusDays(40).toString(),
    )
    val populated = RecoveryWindowUiMapper.map(
      state = RecoveryManagerState(
        activeWindows = listOf(injWindow),
        layoffReentry = LayoffReentryStatus(isActive = true, qualifyingIdleDays = 45, reentryRampDaysRemaining = 12),
        pendingCheckinWindowIds = setOf("inj_1"),
      ),
      today = today,
      focusCheckinWindowId = "inj_1",
      editorForm = vacationForm,
      exercises = emptyList(),
    )

    uiState = RecoveryWindowManagerUiState(loadState = UiLoadState.Success(populated))
    composeRule.onNodeWithTag("state_success").assertIsDisplayed()

    // Focused 14d check-in card and actions
    composeRule.onNodeWithTag("recovery_checkin_focus_inj_1").assertIsDisplayed()
    composeRule.onNodeWithTag("recovery_checkin_snooze_inj_1").performClick()
    assertTrue(events.contains(RecoveryWindowManagerUiEvent.SnoozeInjuryCheckin14d("inj_1")))
    composeRule.onNodeWithTag("recovery_checkin_resolve_inj_1").performClick()
    assertTrue(events.contains(RecoveryWindowManagerUiEvent.ResolveInjuryCheckin("inj_1")))

    // Vacation 7d clamp error & >= 42d layoff warning + Read-only Layoff Re-Entry card
    composeRule.onNodeWithTag("recovery_manager_list")
      .performScrollToNode(hasTestTag("recovery_form_card"))
    composeRule.onNodeWithTag("recovery_form_start_error", useUnmergedTree = true).assertIsDisplayed()

    composeRule.onNodeWithTag("recovery_manager_list")
      .performScrollToNode(hasTestTag("recovery_layoff_card"))
    composeRule.onNodeWithTag("recovery_vacation_layoff_warning", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("recovery_layoff_card").assertIsDisplayed()

    composeRule.onNodeWithTag("recovery_manager_list")
      .performScrollToNode(hasTestTag("recovery_window_row_inj_1"))
    composeRule.onNodeWithTag("recovery_window_inj_1_overflow_trigger").performClick()
    composeRule.onNodeWithTag("recovery_window_inj_1_overflow_end_now").performClick()
    assertTrue(events.contains(RecoveryWindowManagerUiEvent.EndWindowNowClicked("inj_1")))
  }
}
