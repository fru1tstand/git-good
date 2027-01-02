package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TemplateBuilderStationNotesScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun exactExerciseCard_showsStationAndSetupNotes_whileMuscleSlotHidesThem() {
    val fam = SyntheticFixtures.exerciseFamily("fam_1", "Bench", MajorMuscleGroup.CHEST, ReactiveDimension.REPS)
    val (baseEx, ver) = SyntheticFixtures.exerciseWithVersion("ex_1", canonicalName = "Bench Press", familyId = "fam_1")
    val ex = baseEx.copy(defaultStationPresetId = "st_1", setupNotes = "Pin 4")
    val stOverride = SyntheticFixtures.stationPreset(id = "st_2", name = "Smith Rack")
    val items = listOf(
      EditableTemplateItem(
        localId = "i_ex",
        itemType = TemplateItemType.EXACT_EXERCISE,
        exerciseId = "ex_1",
        targetSetCount = 3,
        stationPresetOverrideId = "st_2",
        needsStationDefaultPrompt = true,
      ),
      EditableTemplateItem("i_slot", itemType = TemplateItemType.MUSCLE_SLOT, slotMajorMuscle = MajorMuscleGroup.BACK, targetSetCount = 3),
    )
    val content = TemplateBuilderUiMapper.mapContent(
      name = "Upper",
      items = items,
      exercisesById = mapOf("ex_1" to ExerciseWithActiveVersion(ex, ver, fam)),
      defaultRestSeconds = 120,
      hasUnsavedChanges = true,
      isSubmitting = false,
      stationPresetsById = mapOf("st_2" to stOverride),
    )
    val events = mutableListOf<TemplateBuilderUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(344.dp)) {
          TemplateBuilderScreenContent(
            state = TemplateBuilderUiState(loadState = UiLoadState.Success(content)),
            onEvent = { events += it },
          )
        }
      }
    }

    composeRule.scrollBuilderNodeAboveFooter("template_builder_station_i_ex")
      .assertTextContains("Smith Rack", substring = true)
    composeRule.onNodeWithTag("template_builder_station_i_ex").performClick()
    assertTrue(events.contains(TemplateBuilderUiEvent.ItemPickStationClicked("i_ex")))

    events.clear()
    composeRule.scrollBuilderNodeAboveFooter("template_builder_station_removed_i_ex")
      .assertTextContains("Default station removed — Pick station", substring = true)
      .performClick()
    assertTrue(events.contains(TemplateBuilderUiEvent.ItemPickStationClicked("i_ex")))

    composeRule.scrollBuilderNodeAboveFooter("template_builder_station_reset_i_ex").performClick()
    assertTrue(events.contains(TemplateBuilderUiEvent.ItemClearStationOverride("i_ex")))

    composeRule.scrollBuilderNodeAboveFooter("template_builder_setup_notes_i_ex").performTextInput("Narrow grip")
    assertTrue(events.contains(TemplateBuilderUiEvent.ItemSetupNotesChanged("i_ex", "Narrow grip")))

    composeRule.onNodeWithTag("template_builder_station_i_slot").assertDoesNotExist()
    composeRule.onNodeWithTag("template_builder_station_removed_i_slot").assertDoesNotExist()
    composeRule.onNodeWithTag("template_builder_setup_notes_i_slot").assertDoesNotExist()
  }
}

internal fun ComposeTestRule.scrollBuilderNodeAboveFooter(tag: String): SemanticsNodeInteraction {
  val node = onNodeWithTag(tag)
  node.performScrollTo()
  val nodeBounds = node.fetchSemanticsNode().boundsInRoot
  val footerTop = onNodeWithTag("template_builder_footer_bar").fetchSemanticsNode().boundsInRoot.top
  if (nodeBounds.bottom > footerTop - 4f) {
    val deltaY = (nodeBounds.bottom - footerTop) + 24f
    onNodeWithTag("template_builder_list").performSemanticsAction(SemanticsActions.ScrollBy) { action ->
      action(0f, deltaY)
    }
    waitForIdle()
  }
  return node
}
