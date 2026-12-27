package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExerciseSelectorScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun sampleRow(
    id: String = "ex_1",
    name: String = "Synthetic Barbell Bench",
    familyId: String = "fam_1",
    familyName: String = "Horizontal Press",
    equipmentLabel: String = "Barbell",
    hasActiveInjury: Boolean = false,
    isHidden: Boolean = false,
  ) = ExerciseSelectorRowUi(
    exerciseId = id,
    canonicalName = name,
    variantChipLabel = name,
    familyId = familyId,
    familyName = familyName,
    primaryMusclesLabel = "Chest",
    movementVerbLabel = "Press",
    equipmentLabel = equipmentLabel,
    isHidden = isHidden,
    hasActiveInjury = hasActiveInjury,
    totalCommitsCount = 3,
    primaryMuscle = MajorMuscleGroup.CHEST,
  )

  private fun sampleFamily(
    rows: List<ExerciseSelectorRowUi> = listOf(sampleRow()),
    hiddenRows: List<ExerciseSelectorRowUi> = emptyList(),
    isMuscleMatch: Boolean = false,
  ) = ExerciseFamilyGroupUi(
    familyId = rows.first().familyId,
    familyName = rows.first().familyName,
    primaryMuscle = rows.first().primaryMuscle,
    variants = rows,
    hiddenVariants = hiddenRows,
    equipmentLabels = rows.map { it.equipmentLabel }.distinct(),
    totalCommitsCount = rows.sumOf { it.totalCommitsCount },
    isMuscleMatch = isMuscleMatch,
    hasActiveInjury = rows.any { it.hasActiveInjury },
  )

  @Test
  fun addMuscleSlotVisibleOnlyInTemplateBuilderAndHiddenInOtherFourModes() {
    var mode by mutableStateOf(ExerciseSelectorMode.ACTIVE_WORKOUT)
    composeRule.setContent {
      ExerciseSelectorScreenContent(
        state = ExerciseSelectorUiState(
          mode = mode,
          showMuscleSlotOption = mode == ExerciseSelectorMode.TEMPLATE_BUILDER,
          loadState = UiLoadState.Success(
            ExerciseSelectorCatalogContent(items = listOf(sampleRow()), families = listOf(sampleFamily())),
          ),
        ),
        onEvent = {},
      )
    }

    listOf(
      ExerciseSelectorMode.ACTIVE_WORKOUT,
      ExerciseSelectorMode.RETRO_LOGGER,
      ExerciseSelectorMode.AMEND_COMMIT,
      ExerciseSelectorMode.FITNOTES_MAP,
    ).forEach { nonTemplateMode ->
      mode = nonTemplateMode
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("selector_add_muscle_slot_button").assertDoesNotExist()
      composeRule.onNodeWithTag("selector_muscle_slot_panel").assertDoesNotExist()
    }

    mode = ExerciseSelectorMode.TEMPLATE_BUILDER
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("selector_add_muscle_slot_button").assertIsDisplayed()
  }

  @Test
  fun templateBuilderMuscleSlotFlowEmitsExpectedEvents() {
    val events = mutableListOf<ExerciseSelectorUiEvent>()
    composeRule.setContent {
      ExerciseSelectorScreenContent(
        state = ExerciseSelectorUiState(
          mode = ExerciseSelectorMode.TEMPLATE_BUILDER,
          showMuscleSlotOption = true,
          isMuscleSlotPanelExpanded = true,
          slotMajorMuscle = MajorMuscleGroup.BACK,
          slotSubRegion = MuscleSubRegion.LATS,
          slotMovementVerb = MovementVerb.PULLDOWN,
          loadState = UiLoadState.Success(
            ExerciseSelectorCatalogContent(items = listOf(sampleRow()), families = listOf(sampleFamily())),
          ),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("selector_add_muscle_slot_button").assertIsDisplayed()
    composeRule.onNodeWithTag("selector_muscle_slot_panel").assertIsDisplayed()
    composeRule.onNodeWithTag("selector_slot_subregion_UPPER_BACK").performClick()
    composeRule.onNodeWithTag("selector_insert_muscle_slot_button").performScrollTo().performClick()

    assertTrue(events.contains(ExerciseSelectorUiEvent.SlotSubRegionSelected(MuscleSubRegion.UPPER_BACK)))
    assertTrue(events.contains(ExerciseSelectorUiEvent.ConfirmMuscleSlotClicked))
  }

  @Test
  fun titleIsStaticWhenUnlockedAndMuscleSpecificOnlyWhenLocked() {
    var locked by mutableStateOf<MajorMuscleGroup?>(null)
    composeRule.setContent {
      ExerciseSelectorScreenContent(
        state = ExerciseSelectorUiState(
          selectedMuscle = MajorMuscleGroup.CHEST,
          lockedMuscle = locked,
          loadState = UiLoadState.Success(
            ExerciseSelectorCatalogContent(items = listOf(sampleRow()), families = listOf(sampleFamily())),
          ),
        ),
        onEvent = {},
      )
    }

    composeRule.onNodeWithTag("selector_title").assertTextEquals("Select Exercise")
    composeRule.onNodeWithTag("selector_filter_muscle_CHEST").assertIsEnabled()

    locked = MajorMuscleGroup.CHEST
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("selector_title").assertTextEquals("Select Chest Exercise")
    composeRule.onNodeWithTag("selector_filter_muscle_CHEST").assertIsNotEnabled()
    composeRule.onNodeWithTag("selector_muscle_chips")
      .performScrollToNode(hasTestTag("selector_filter_muscle_BACK"))
    composeRule.onNodeWithTag("selector_filter_muscle_BACK").assertIsNotEnabled()
  }

  @Test
  fun pinnedHeaderHasCompactAddButtonAndCollapsibleTableFilters() {
    val events = mutableListOf<ExerciseSelectorUiEvent>()
    var expanded by mutableStateOf(false)
    composeRule.setContent {
      ExerciseSelectorScreenContent(
        state = ExerciseSelectorUiState(
          isFiltersExpanded = expanded,
          selectedVerb = MovementVerb.PRESS,
          loadState = UiLoadState.Success(
            ExerciseSelectorCatalogContent(items = listOf(sampleRow()), families = listOf(sampleFamily())),
          ),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("selector_add_new_exercise_button").assertIsDisplayed().performClick()
    assertTrue(events.contains(ExerciseSelectorUiEvent.AddNewExerciseClicked))

    composeRule.onNodeWithTag("selector_filters_drawer").assertDoesNotExist()
    composeRule.onNodeWithTag("selector_filters_toggle").performClick()
    assertTrue(events.contains(ExerciseSelectorUiEvent.ToggleFiltersExpanded))

    expanded = true
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("selector_filters_drawer").assertIsDisplayed()
    composeRule.onNodeWithTag("selector_show_hidden_chip").assertTextContains("Show hidden exercises")
    composeRule.onNodeWithTag("selector_show_hidden_chip").performClick()
    assertTrue(events.contains(ExerciseSelectorUiEvent.ShowHiddenToggled))

    composeRule.onNodeWithTag("selector_clear_filters_button").assertIsDisplayed().performClick()
    assertTrue(events.contains(ExerciseSelectorUiEvent.ClearFiltersClicked))
  }

  @Test
  fun familyCardExpandsToRevealVariantsAndDispatchesSelection() {
    val events = mutableListOf<ExerciseSelectorUiEvent>()
    var expandedIds by mutableStateOf(emptySet<String>())
    val variants = listOf(
      sampleRow(id = "ex_bb", name = "Barbell Bench", equipmentLabel = "Barbell"),
      sampleRow(id = "ex_db", name = "Dumbbell Bench", equipmentLabel = "Dumbbell"),
    )
    composeRule.setContent {
      ExerciseSelectorScreenContent(
        state = ExerciseSelectorUiState(
          expandedFamilyIds = expandedIds,
          loadState = UiLoadState.Success(
            ExerciseSelectorCatalogContent(
              items = variants,
              families = listOf(sampleFamily(rows = variants, isMuscleMatch = true)),
            ),
          ),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("selector_family_fam_1").assertIsDisplayed()
    composeRule.onNodeWithTag("selector_row_ex_bb").assertDoesNotExist()
    composeRule.onNodeWithTag("selector_family_fam_1").performClick()
    assertTrue(events.contains(ExerciseSelectorUiEvent.FamilyToggled("fam_1")))

    expandedIds = setOf("fam_1")
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("selector_row_ex_bb").assertIsDisplayed()
    composeRule.onNodeWithTag("selector_row_ex_db").assertIsDisplayed().performClick()
    assertTrue(events.contains(ExerciseSelectorUiEvent.ExerciseClicked("ex_db")))
  }

  @Test
  fun emptyHiddenMatchesDisplaysCountWithoutDuplicateFilterControls() {
    val events = mutableListOf<ExerciseSelectorUiEvent>()
    composeRule.setContent {
      ExerciseSelectorScreenContent(
        state = ExerciseSelectorUiState(
          hiddenMatchCount = 2,
          loadState = UiLoadState.Empty("No visible exercises match (2 hidden matches).", "Show Hidden (2)"),
        ),
        onEvent = { events += it },
      )
    }

    assertEquals(1, composeRule.onAllNodesWithTag("selector_muscle_chips").fetchSemanticsNodes().size)
    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("selector_empty_message").performScrollTo().assertTextContains("2 hidden matches", substring = true)
    composeRule.onNodeWithTag("selector_empty_show_hidden_button").performScrollTo().performClick()
    assertTrue(events.contains(ExerciseSelectorUiEvent.ShowHiddenToggled))
    composeRule.onNodeWithTag("selector_empty_add_new_button").performScrollTo().performClick()
    assertTrue(events.contains(ExerciseSelectorUiEvent.AddNewExerciseClicked))
  }

  @Test
  fun successRowShowsInjuryBadgeAndOverflowActionsWork() {
    val events = mutableListOf<ExerciseSelectorUiEvent>()
    val row = sampleRow(id = "ex_bench", hasActiveInjury = true)
    composeRule.setContent {
      ExerciseSelectorScreenContent(
        state = ExerciseSelectorUiState(
          expandedFamilyIds = setOf("fam_1"),
          loadState = UiLoadState.Success(
            ExerciseSelectorCatalogContent(items = listOf(row), families = listOf(sampleFamily(rows = listOf(row)))),
          ),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("selector_search_input").performTextInput("Bench")
    assertTrue(events.contains(ExerciseSelectorUiEvent.SearchQueryChanged("Bench")))

    composeRule.onNodeWithTag("selector_list").performScrollToNode(hasTestTag("selector_row_ex_bench"))
    composeRule.onNodeWithTag("selector_row_ex_bench_injury_badge", useUnmergedTree = true).assertIsDisplayed()

    composeRule.onNodeWithTag("selector_row_ex_bench_overflow_trigger").performClick()
    composeRule.onNodeWithTag("selector_row_ex_bench_overflow_toggle_hidden").performClick()
    assertTrue(events.contains(ExerciseSelectorUiEvent.ToggleHiddenClicked("ex_bench", false)))

    composeRule.onNodeWithTag("selector_row_ex_bench_overflow_trigger").performClick()
    composeRule.onNodeWithTag("selector_row_ex_bench_overflow_edit").performClick()
    assertTrue(events.contains(ExerciseSelectorUiEvent.EditExerciseClicked("ex_bench")))
  }

  @Test
  fun familyCardExposesInlineHiddenRevealChipAndFamilySlotInTemplateBuilder() {
    val events = mutableListOf<ExerciseSelectorUiEvent>()
    val hiddenRow = sampleRow(id = "ex_hidden", name = "Floor Press", isHidden = true)
    val family = sampleFamily(rows = listOf(sampleRow(id = "ex_bb")), hiddenRows = listOf(hiddenRow))
    composeRule.setContent {
      ExerciseSelectorScreenContent(
        state = ExerciseSelectorUiState(
          mode = ExerciseSelectorMode.TEMPLATE_BUILDER,
          showMuscleSlotOption = true,
          expandedFamilyIds = setOf("fam_1"),
          loadState = UiLoadState.Success(
            ExerciseSelectorCatalogContent(items = family.variants, families = listOf(family)),
          ),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("selector_family_fam_1_slot_btn").performClick()
    assertTrue(events.contains(ExerciseSelectorUiEvent.ConfirmFamilySlotClicked("fam_1")))

    composeRule.onNodeWithTag("selector_family_fam_1_reveal_hidden").performClick()
    assertTrue(events.contains(ExerciseSelectorUiEvent.FamilyHiddenRevealedToggled("fam_1")))
  }
}
