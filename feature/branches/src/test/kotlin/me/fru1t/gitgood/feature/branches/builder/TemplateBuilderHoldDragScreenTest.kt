package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TemplateBuilderHoldDragScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun buildContent(items: List<EditableTemplateItem>): TemplateBuilderContent {
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion(id = "ex_1", canonicalName = "Synthetic Bench")
    val fam = SyntheticFixtures.exerciseFamily()
    return TemplateBuilderUiMapper.mapContent(
      name = "Upper A",
      items = items,
      exercisesById = mapOf("ex_1" to ExerciseWithActiveVersion(ex, ver, fam)),
      defaultRestSeconds = 120,
      hasUnsavedChanges = true,
      isSubmitting = false,
    )
  }

  @Test
  fun holdDragReordersMultipleItems_andTalkBackCustomActionsWork() {
    val items = listOf(
      EditableTemplateItem("slot_1", itemType = TemplateItemType.MUSCLE_SLOT, slotMajorMuscle = MajorMuscleGroup.BACK, targetSetCount = 2),
      EditableTemplateItem("sec_1", itemType = TemplateItemType.EXACT_EXERCISE, exerciseId = "ex_1", targetSetCount = 2),
    )
    val events = mutableListOf<TemplateBuilderUiEvent>()
    composeRule.setContent {
      GitGoodTheme {
        TemplateBuilderScreenContent(
          state = TemplateBuilderUiState(loadState = UiLoadState.Success(buildContent(items))),
          onEvent = { events += it },
        )
      }
    }

    // TalkBack customActions on slot and section
    val slotActions = composeRule.onNodeWithTag("template_builder_slot_slot_1")
      .fetchSemanticsNode().config[SemanticsActions.CustomActions]
    slotActions.first { it.label == "Move down" }.action()
    assertEquals(TemplateBuilderUiEvent.ItemMoveDown("slot_1"), events.last())

    val secActions = composeRule.onNodeWithTag("template_builder_item_sec_1")
      .fetchSemanticsNode().config[SemanticsActions.CustomActions]
    secActions.first { it.label == "Move up" }.action()
    assertEquals(TemplateBuilderUiEvent.ItemMoveUp("sec_1"), events.last())

    // Quick taps on slot pick, slot remove, slot header, and inline remove; exercise header click is a no-op
    events.clear()
    composeRule.onAllNodesWithText("2 sets", substring = true).assertCountEquals(0)
    composeRule.onNodeWithTag("template_builder_slot_slot_1_pick").performClick()
    assertTrue(events.contains(TemplateBuilderUiEvent.ReplaceMuscleSlotClicked("slot_1")))
    composeRule.onNodeWithTag("template_builder_slot_slot_1_remove").performClick()
    assertTrue(events.contains(TemplateBuilderUiEvent.ItemRemoved("slot_1")))
    composeRule.onNodeWithTag("template_builder_slot_slot_1_header", useUnmergedTree = true).performClick()
    assertTrue(events.contains(TemplateBuilderUiEvent.OpenItemConfigSheet("slot_1")))
    events.clear()
    composeRule.onNodeWithTag("template_builder_slot_slot_1").performTouchInput { click(Offset(8f, 8f)) }
    assertTrue(events.contains(TemplateBuilderUiEvent.OpenItemConfigSheet("slot_1")))

    events.clear()
    composeRule.onNodeWithTag("template_builder_section_header_sec_1").performClick()
    assertFalse(events.any { it is TemplateBuilderUiEvent.OpenItemConfigSheet })
    composeRule.onNodeWithTag("template_builder_remove_sec_1").performClick()
    assertTrue(events.contains(TemplateBuilderUiEvent.ClearExerciseToSlot("sec_1")))

    // Stationary hold-drag on muscle slot down past section -> ItemsReordered
    events.clear()
    composeRule.mainClock.autoAdvance = false
    composeRule.onNodeWithTag("template_builder_slot_slot_1").performTouchInput {
      down(Offset(24f, 20f))
    }
    composeRule.mainClock.advanceTimeBy(360L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("template_builder_drag_overlay").assertIsDisplayed().performTouchInput {
      moveBy(Offset(0f, 240f))
      up()
    }
    composeRule.mainClock.autoAdvance = true
    composeRule.waitForIdle()
    assertTrue(events.contains(TemplateBuilderUiEvent.ItemsReordered(listOf("sec_1", "slot_1"))))
  }

  @Test
  fun singleItemHoldDragEngagesOverlayWithoutEmittingReorder() {
    val items = listOf(
      EditableTemplateItem("slot_only", itemType = TemplateItemType.MUSCLE_SLOT, slotMajorMuscle = MajorMuscleGroup.CHEST, targetSetCount = 3),
    )
    val events = mutableListOf<TemplateBuilderUiEvent>()
    composeRule.setContent {
      GitGoodTheme {
        TemplateBuilderScreenContent(
          state = TemplateBuilderUiState(loadState = UiLoadState.Success(buildContent(items))),
          onEvent = { events += it },
        )
      }
    }

    composeRule.mainClock.autoAdvance = false
    composeRule.onNodeWithTag("template_builder_slot_slot_only").performTouchInput {
      down(Offset(24f, 20f))
    }
    composeRule.mainClock.advanceTimeBy(360L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("template_builder_drag_overlay").assertIsDisplayed().performTouchInput {
      moveBy(Offset(0f, 180f))
      up()
    }
    composeRule.mainClock.autoAdvance = true
    composeRule.waitForIdle()
    assertFalse(events.any { it is TemplateBuilderUiEvent.ItemsReordered })
  }
}
