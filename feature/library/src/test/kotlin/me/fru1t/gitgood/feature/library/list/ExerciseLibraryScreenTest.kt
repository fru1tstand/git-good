package me.fru1t.gitgood.feature.library.list

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import me.fru1t.gitgood.core.contracts.library.ConsolidationSuggestion
import me.fru1t.gitgood.core.contracts.library.MergePreview
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ExerciseLibraryScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val sampleRow = ExerciseLibraryRowUi(
    id = "ex_1",
    canonicalName = "Barbell Bench Press",
    variantChipLabel = "Barbell",
    familyId = "fam_1",
    familyName = "Bench Press",
    primaryMuscle = MajorMuscleGroup.CHEST,
    movementVerb = MovementVerb.PRESS,
    equipmentType = EquipmentType.BARBELL,
    equipmentLabel = "Barbell",
    loadMode = LoadMode.COMBINED_BILATERAL,
    loadModeLabel = "Combined Bilateral",
    bodyweightFraction = 0.0,
    primaryMusclesLabel = "Chest",
    isHidden = false,
    activeVersionNum = 1,
    totalCommitsCount = 2,
    referencedByTemplateIds = emptyList(),
  )

  private val sampleGroup = ExerciseLibraryMuscleGroupUi(
    muscle = MajorMuscleGroup.CHEST,
    visibleVariantCount = 1,
    hiddenVariantCount = 2,
    families = listOf(
      ExerciseLibraryFamilyGroupUi(
        familyId = "fam_1",
        familyName = "Bench Press",
        primaryMuscle = MajorMuscleGroup.CHEST,
        reactiveDimension = ReactiveDimension.REPS,
        variants = listOf(sampleRow),
        hiddenVariantCount = 2,
      ),
    ),
  )

  @Test
  fun emptyWithHiddenMatches_showsPromptConsolidationBannerAndFilterDrawerHiddenCount() {
    val events = mutableListOf<ExerciseLibraryUiEvent>()
    composeRule.setContent {
      GitGoodTheme {
        LibraryExercisesTab(
          state = ExerciseLibraryUiState(
            hiddenMatchCount = 3,
            consolidationSuggestions = listOf(
              ConsolidationSuggestion(
                exerciseId = "ex_1",
                currentName = "Flat BB Bench",
                suggestedCanonicalName = "Barbell Bench Press",
                familyId = "fam_1",
                reason = "Matches family canonical name",
              ),
            ),
            loadState = UiLoadState.Empty("No visible exercises match (3 hidden exercises match)."),
          ),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("library_filters_toggle").performClick()
    composeRule.onNodeWithTag("library_show_hidden_chip").assertTextContains("Show hidden exercises (3)")
    composeRule.onNodeWithTag("library_filters_toggle").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("library_consolidation_banner").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("library_consolidation_rename_mine").performScrollTo().performClick()
    assertTrue(
      events.contains(
        ExerciseLibraryUiEvent.ConsolidationRenameMineClicked("ex_1", "Barbell Bench Press"),
      ),
    )

    composeRule.onNodeWithTag("library_empty_show_hidden_button").performScrollTo().assertIsDisplayed().performClick()
    assertTrue(events.contains(ExerciseLibraryUiEvent.ShowHiddenToggled))
  }

  @Test
  fun hierarchySections_renderVariantChipsHiddenBadgeAndRowOverflowMenu() {
    val events = mutableListOf<ExerciseLibraryUiEvent>()
    composeRule.setContent {
      GitGoodTheme {
        LibraryExercisesTab(
          state = ExerciseLibraryUiState(
            hiddenMatchCount = 2,
            muscleGroups = listOf(sampleGroup),
            expandedFamilyIds = setOf("fam_1"),
            loadState = UiLoadState.Success(listOf(sampleRow)),
          ),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("library_list")
      .performScrollToNode(hasTestTag("library_variant_chip_ex_1"))
    composeRule.onNodeWithTag("library_variant_chip_ex_1").assertIsDisplayed()
    composeRule.onNodeWithTag("library_row_ex_1")
      .assertIsDisplayed()
      .assertTextContains("Barbell")
    composeRule.onNodeWithTag("library_family_hidden_chip_fam_1")
      .assertIsDisplayed()
      .assertTextContains("+2 hidden")

    composeRule.onNodeWithTag("library_row_ex_1_overflow_trigger").performClick()
    composeRule.onNodeWithTag("library_row_ex_1_overflow_merge").performClick()
    assertTrue(events.contains(ExerciseLibraryUiEvent.OpenMergeModal("ex_1")))

    composeRule.onNodeWithTag("library_row_ex_1_overflow_trigger").performClick()
    composeRule.onNodeWithTag("library_row_ex_1_overflow_delete").performClick()
    assertTrue(events.contains(ExerciseLibraryUiEvent.RequestDeleteExercise("ex_1")))
  }

  @Test
  fun profilesSheet_rendersStandardProfilesAndDispatchesRowClick() {
    val clicked = mutableListOf<String>()
    composeRule.setContent {
      GitGoodTheme {
        MeasurementProfilesSheet(
          onProfileClick = { clicked += it },
          onDismiss = {},
        )
      }
    }

    composeRule.onNodeWithTag("library_profiles_sheet").assertIsDisplayed()
    composeRule.onNodeWithTag("library_profile_row_P01").performScrollTo().assertIsDisplayed().performClick()
    composeRule.onNodeWithTag("library_profile_row_P12").performScrollTo().assertIsDisplayed()
    assertTrue(clicked == listOf("P01"))
  }

  @Test
  fun mergeModal_disablesConfirmWhenReactiveIncompatible() {
    val incompatibleModal = MergeModalState(
      sourceExerciseId = "ex_1",
      sourceName = "Synthetic Bench",
      candidates = listOf(sampleRow.copy(id = "ex_2", canonicalName = "Synthetic Plank")),
      selectedTargetId = "ex_2",
      preview = MergePreview(
        sourceExerciseId = "ex_1",
        sourceName = "Synthetic Bench",
        targetExerciseId = "ex_2",
        targetName = "Synthetic Plank",
        historicalSetCount = 8,
        affectedTemplateCount = 1,
        reactiveCompatible = false,
        anchorUnitClassCompatible = false,
        calibrationResetWarning = false,
        blockingReason = "Incompatible reactive metrics: REPS vs DURATION",
      ),
    )
    composeRule.setContent {
      GitGoodTheme {
        MergeExerciseModal(modal = incompatibleModal, onEvent = {})
      }
    }
    composeRule.onNodeWithTag("library_merge_reactive_blocked_error").assertIsDisplayed()
    composeRule.onNodeWithTag("library_merge_confirm_button").assertIsNotEnabled()
  }

  @Test
  fun mergeModal_calibrationResetWarning_keepsConfirmEnabled() {
    val warningModal = MergeModalState(
      sourceExerciseId = "ex_1",
      sourceName = "Synthetic Bench",
      candidates = listOf(sampleRow.copy(id = "ex_2", canonicalName = "Synthetic Band Press")),
      selectedTargetId = "ex_2",
      preview = MergePreview(
        sourceExerciseId = "ex_1",
        sourceName = "Synthetic Bench",
        targetExerciseId = "ex_2",
        targetName = "Synthetic Band Press",
        historicalSetCount = 8,
        affectedTemplateCount = 1,
        reactiveCompatible = true,
        anchorUnitClassCompatible = false,
        calibrationResetWarning = true,
      ),
    )
    composeRule.setContent {
      GitGoodTheme {
        MergeExerciseModal(modal = warningModal, onEvent = {})
      }
    }
    composeRule.onNodeWithTag("library_merge_calibration_warning").assertIsDisplayed()
    composeRule.onNodeWithTag("library_merge_confirm_button").assertIsEnabled()
  }

  @Test
  fun deleteModals_enforceBlockedAndTemplateReplacementGuardrails() {
    val events = mutableListOf<ExerciseLibraryUiEvent>()
    composeRule.setContent {
      GitGoodTheme {
        DeleteExerciseModal(
          modal = DeleteModalState.NeedsTemplateReplacement(
            exerciseId = "ex_1",
            exerciseName = "Synthetic Bench",
            templateCount = 2,
            replacementCandidates = listOf(sampleRow.copy(id = "ex_2", canonicalName = "Synthetic Incline")),
            selectedReplacementId = null,
          ),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("library_delete_replacement_prompt").assertIsDisplayed()
    composeRule.onNodeWithTag("library_delete_replacement_confirm").assertIsNotEnabled()
    composeRule.onNodeWithTag("library_delete_replacement_option_ex_2").performClick()
    assertTrue(events.contains(ExerciseLibraryUiEvent.DeleteReplacementSelected("ex_2")))
  }
}
