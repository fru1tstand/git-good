package me.fru1t.gitgood.core.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.mutableIntStateOf
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.components.CompactFilterPillChip
import me.fru1t.gitgood.core.ui.components.FadingHorizontalChipRow
import me.fru1t.gitgood.core.ui.components.InlineNumericInputField
import me.fru1t.gitgood.core.ui.components.MuscleSlotCard
import me.fru1t.gitgood.core.ui.components.horizontalEdgeFade
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UiCommonPrimitivesTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun stateHost_rendersAllFourBranchesAndInvokesRetry() {
    var uiState by mutableStateOf<UiLoadState<String>>(UiLoadState.Loading)
    var retryClicks = 0
    var emptyActionClicks = 0

    composeRule.setContent {
      StateHost(
        state = uiState,
        onRetry = { retryClicks++ },
        onEmptyAction = { emptyActionClicks++ },
      ) { data ->
        Text(text = data)
      }
    }

    composeRule.onNodeWithTag("state_loading").assertIsDisplayed()

    uiState = UiLoadState.Empty(message = "Nothing logged", actionLabel = "Create")
    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("state_empty_action").performClick()
    assertEquals(1, emptyActionClicks)

    uiState = UiLoadState.Error(message = "Load failed", retryLabel = "Try Again")
    composeRule.onNodeWithTag("state_error").assertIsDisplayed()
    composeRule.onNodeWithTag("state_error_retry").performClick()
    assertEquals(1, retryClicks)

    uiState = UiLoadState.Success("Workout ready")
    composeRule.onNodeWithTag("state_success").assertIsDisplayed()
    composeRule.onNodeWithText("Workout ready").assertIsDisplayed()
  }

  @Test
  fun rowOverflowFallbackMenu_opensOnClickAndInvokesAction() {
    val clickedIds = mutableListOf<String>()
    val actions = listOf(
      OverflowMenuAction(id = "swap", label = "Swap Exercise"),
      OverflowMenuAction(id = "delete", label = "Delete Set", isDestructive = true),
      OverflowMenuAction(id = "disabled", label = "Locked", enabled = false),
    )

    composeRule.setContent {
      RowOverflowFallbackMenu(
        actions = actions,
        onActionClick = { clickedIds += it.id },
        tagPrefix = "set_row_1",
      )
    }

    composeRule.onNodeWithTag("set_row_1_overflow_trigger").assertIsDisplayed().performClick()
    composeRule.onNodeWithTag("set_row_1_overflow_swap").assertIsDisplayed().performClick()
    assertEquals(listOf("swap"), clickedIds)

    composeRule.onNodeWithTag("set_row_1_overflow_trigger").performClick()
    composeRule.onNodeWithTag("set_row_1_overflow_delete").performClick()
    assertEquals(listOf("swap", "delete"), clickedIds)
  }

  @Test
  fun modalScrimScaffold_dismissButtonAndBackdropTriggerOnDismiss() {
    var dismissCount = 0
    composeRule.setContent {
      ModalScrimScaffold(
        title = "Exercise Scrim",
        onDismiss = { dismissCount++ },
      ) {
        Text(text = "Scrim Body")
      }
    }

    composeRule.onNodeWithTag("scrim_sheet").assertIsDisplayed()
    composeRule.onNodeWithTag("scrim_body").assertIsDisplayed()
    composeRule.onNodeWithTag("scrim_dismiss").performClick()
    composeRule.waitForIdle()
    assertEquals(1, dismissCount)

    composeRule.onNodeWithTag("scrim_backdrop").performClick()
    composeRule.waitForIdle()
    assertEquals(2, dismissCount)
  }

  @Test
  fun modalScrimScaffold_crossDismissLabelRendersIconAndTriggersOnDismiss() {
    var dismissCount = 0
    composeRule.setContent {
      ModalScrimScaffold(
        title = "Bodyweight",
        dismissBehavior = ScrimDismissBehavior.CANCEL,
        dismissAsCloseIcon = true,
        dismissLabel = "Close",
        onDismiss = { dismissCount++ },
      ) {
        Text(text = "Bodyweight Body")
      }
    }

    composeRule.onNodeWithContentDescription("Close").assertIsDisplayed()
    composeRule.onNodeWithTag("scrim_drag_handle_hint").assertTextContains("Swipe down to cancel")
    composeRule.onNodeWithTag("scrim_dismiss").performClick()
    composeRule.waitForIdle()
    assertEquals(1, dismissCount)
  }

  @Test
  fun modalScrimScaffold_semanticDismissBehaviorsSetDefaultHintsAndLabels() {
    var behavior by mutableStateOf(ScrimDismissBehavior.SAVE)
    composeRule.setContent {
      GitGoodTheme {
        ModalScrimScaffold(
          title = "Semantic",
          dismissBehavior = behavior,
          onDismiss = {},
        ) {
          Text("Body")
        }
      }
    }

    composeRule.onNodeWithTag("scrim_dismiss").assertTextContains("Save")
    composeRule.onNodeWithTag("scrim_drag_handle_hint").assertTextContains("Swipe down to save")

    behavior = ScrimDismissBehavior.CLOSE
    composeRule.onNodeWithTag("scrim_dismiss").assertTextContains("Close")
    composeRule.onNodeWithTag("scrim_drag_handle_hint").assertTextContains("Swipe down to close")
  }

  @Test
  fun stateHost_customEmptyContentRendersInsideStateEmpty() {
    composeRule.setContent {
      GitGoodTheme {
        StateHost(
          state = UiLoadState.Empty(message = "Ignored"),
          emptyContent = { Text("Custom Empty Card", modifier = Modifier.testTag("custom_empty")) },
        ) {}
      }
    }

    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("custom_empty").assertIsDisplayed()
  }

  @Test
  fun modalScrimScaffold_optInHandleHintHiddenDismissAndDismissSignalWork() {
    var dismissCount = 0
    var signal by mutableIntStateOf(0)
    composeRule.setContent {
      GitGoodTheme {
        ModalScrimScaffold(
          onDismiss = { dismissCount++ },
          showDismissButton = false,
          dragHandleHint = "Swipe down to save",
          dismissSignal = signal,
          header = { Text("Exercise Header") },
        ) {
          Text("Body")
        }
      }
    }

    composeRule.onNodeWithTag("scrim_dismiss").assertDoesNotExist()
    composeRule.onNodeWithTag("scrim_drag_handle_hint").assertTextContains("Swipe down to save")

    signal = 1
    composeRule.waitForIdle()
    assertEquals(1, dismissCount)
  }

  @Test
  fun confirmationDialog_invokesConfirmAndDismiss() {
    var confirmed = 0
    var dismissed = 0
    composeRule.setContent {
      ConfirmationDialog(
        title = "Delete Commit?",
        body = "This reverses XP.",
        confirmLabel = "Delete",
        isDestructive = true,
        onConfirm = { confirmed++ },
        onDismiss = { dismissed++ },
      )
    }

    composeRule.onNodeWithTag("confirm_dialog_title").assertTextContains("Delete Commit?")
    composeRule.onNodeWithTag("confirm_dialog_body").assertTextContains("This reverses XP.")
    composeRule.onNodeWithTag("confirm_dialog_confirm").performClick()
    composeRule.onNodeWithTag("confirm_dialog_dismiss").performClick()

    assertEquals(1, confirmed)
    assertEquals(1, dismissed)
  }

  @Test
  fun durationPickerDialog_presetsSteppersAndDirectInputWork() {
    val saved = mutableListOf<Int>()
    composeRule.setContent {
      DurationPickerDialog(
        initialSeconds = 90,
        onConfirm = { saved += it },
        onDismiss = {},
      )
    }

    composeRule.onNodeWithTag("duration_dialog_preview").assertTextContains("Currently: 01:30")
    composeRule.onNodeWithTag("duration_dialog_preset_180").performClick()
    composeRule.onNodeWithTag("duration_dialog_preview").assertTextContains("Currently: 03:00")

    composeRule.onNodeWithTag("duration_dialog_step_minus").performClick()
    composeRule.onNodeWithTag("duration_dialog_preview").assertTextContains("Currently: 02:45")

    composeRule.onNodeWithTag("duration_dialog_input").performTextReplacement("75")
    composeRule.onNodeWithTag("duration_dialog_preview").assertTextContains("Currently: 01:15")
    composeRule.onNodeWithTag("duration_dialog_confirm").performClick()

    composeRule.onNodeWithTag("duration_dialog_input").performTextReplacement("9999")
    composeRule.onNodeWithTag("duration_dialog_error").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("duration_dialog_confirm").assertIsNotEnabled()

    assertEquals(listOf(75), saved)
  }

  @Test
  fun fadingHorizontalChipRow_andCompactFilterPillChip_renderAndInvokeClick() {
    val clicked = mutableListOf<String>()
    composeRule.setContent {
      GitGoodTheme {
        val scrollState = rememberScrollState()
        FadingHorizontalChipRow(modifier = Modifier.testTag("fading_chip_row")) {
          items(3) { idx ->
            CompactFilterPillChip(
              label = "Chip $idx",
              selected = idx == 0,
              enabled = idx != 2,
              onClick = { clicked += "chip_$idx" },
              modifier = Modifier.testTag("fading_chip_$idx"),
            )
          }
        }
        Row(
          modifier = Modifier
            .horizontalEdgeFade(scrollState)
            .horizontalScroll(scrollState)
            .testTag("fading_scroll_row"),
        ) {
          Text("Scroll Item")
        }
      }
    }

    composeRule.onNodeWithTag("fading_chip_row").assertIsDisplayed()
    composeRule.onNodeWithTag("fading_chip_0").performClick()
    composeRule.onNodeWithTag("fading_chip_2").assertIsNotEnabled()
    composeRule.onNodeWithTag("fading_scroll_row").assertIsDisplayed()
    assertEquals(listOf("chip_0"), clicked)
  }

  @Test
  fun modalScrimScaffold_tapInsideSheetClearsFocusAndDoesNotDismiss() {
    var dismissCount = 0
    var text by mutableStateOf("8")
    composeRule.setContent {
      GitGoodTheme {
        ModalScrimScaffold(title = "Sheet", onDismiss = { dismissCount++ }) {
          Text("Dead Space", modifier = Modifier.testTag("sheet_dead_space"))
          InlineNumericInputField(
            value = text,
            onValueChange = { text = it },
            keyboardType = KeyboardType.Number,
            textStyle = GitGoodTheme.typography.bodyMd,
            modifier = Modifier.testTag("sheet_input"),
          )
        }
      }
    }

    composeRule.onNodeWithTag("sheet_input").performClick()
    composeRule.onNodeWithTag("sheet_input").assertIsFocused()
    composeRule.onNodeWithTag("sheet_dead_space").performTouchInput { click() }
    composeRule.onNodeWithTag("sheet_input").assertIsNotFocused()
    assertEquals(0, dismissCount)
  }

  @Test
  fun muscleSlotCard_hidesSetCountBadgeWhenShowSetCountBadgeIsFalse() {
    composeRule.setContent {
      GitGoodTheme {
        MuscleSlotCard(
          muscle = MajorMuscleGroup.CHEST,
          targetWorkingSets = 3,
          onPickExercise = {},
          onAutoFill = {},
          onRemove = {},
          showSetCountBadge = false,
        )
      }
    }

    composeRule.onNodeWithText("✦ Chest Slot").assertIsDisplayed()
    composeRule.onNodeWithText("3 sets").assertDoesNotExist()
  }
}
