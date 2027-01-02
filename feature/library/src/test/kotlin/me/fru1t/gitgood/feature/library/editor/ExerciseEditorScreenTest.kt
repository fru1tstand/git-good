package me.fru1t.gitgood.feature.library.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.library.ExerciseListItem
import me.fru1t.gitgood.core.model.MajorMuscleGroup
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
class ExerciseEditorScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun editorScreen_displaysMidWorkoutVersionImpactGeminiOfflineAnd3TierCredits() {
    val events = mutableListOf<ExerciseEditorUiEvent>()
    val (hiddenEx, hiddenVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_dup",
      canonicalName = "Synthetic Hidden Cable Press",
      isHidden = true,
    )
    val content = ExerciseEditorContent(
      exerciseId = "ex_1",
      isMidWorkout = true,
      totalCommitsCount = 3,
      canonicalName = "Synthetic Cable Press",
      needsStationDefaultPrompt = true,
      muscleWeights = mapOf(MajorMuscleGroup.CHEST to 1.0),
      geminiError = "Offline — Gemini AI unavailable. Manual entry remains ready.",
      localDuplicates = listOf(
        ExerciseListItem(
          exercise = hiddenEx,
          activeVersion = hiddenVer,
          familyName = "Press",
        ),
      ),
      versionImpact = VersionImpactInfo(
        nextVersionNum = 2,
        createsNewVersion = true,
        calibrationResets = false,
        isMidWorkout = true,
        summaryText = "Creates Exercise Version v2 (applies to future/unlogged sets only). Calibration carries over from v1.",
      ),
      versionHistory = listOf(
        VersionHistoryRowUi(
          id = "ver_1",
          versionNum = 1,
          commitsCount = 3,
          familyName = "Press",
          profileSummary = "P01 (WEIGHT × REPS)",
          systemicCostFactor = 1.0,
          musclesSummary = "Chest (1.00)",
          createdAtUtc = 1L,
        ),
      ),
      isVersionHistoryExpanded = true,
    )

    composeRule.setContent {
      GitGoodTheme {
        ExerciseEditorScreenContent(
          state = ExerciseEditorUiState(UiLoadState.Success(content)),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("editor_title").assertTextContains("Edit Exercise: Synthetic Cable Press")
    composeRule.onNodeWithTag("editor_mid_workout_banner").assertIsDisplayed()
    composeRule.onNodeWithTag("editor_version_impact_banner")
      .assertIsDisplayed()
      .assertTextContains("Creates Exercise Version v2", substring = true)

    composeRule.onNodeWithTag("editor_gemini_error_banner").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("editor_gemini_retry_button").performScrollTo().performClick()
    assertTrue(events.contains(ExerciseEditorUiEvent.RetryGeminiClicked))

    composeRule.onNodeWithTag("editor_duplicate_name_ex_dup")
      .performScrollTo()
      .assertTextContains("[Hidden]", substring = true)
    composeRule.onNodeWithTag("editor_duplicate_use_ex_dup").performScrollTo().performClick()
    assertTrue(events.contains(ExerciseEditorUiEvent.UseDuplicateClicked("ex_dup", isHidden = true)))

    composeRule.onNodeWithTag("editor_muscle_role_CHEST_PRIMARY")
      .performScrollTo()
      .assertTextContains("Primary - 1.0x")
    composeRule.onNodeWithTag("editor_muscle_role_CHEST_SYNERGIST")
      .performScrollTo()
      .assertTextContains("Synergist - 0.5x")
    composeRule.onNodeWithTag("editor_muscle_role_CHEST_STABILIZER")
      .performScrollTo()
      .assertTextContains("Stabilizer - 0.25x")

    composeRule.onNodeWithTag("editor_profile_chip_P01").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("editor_implement_count_2").performScrollTo().performClick()
    assertTrue(events.contains(ExerciseEditorUiEvent.DefaultImplementCountSelected(2)))
    composeRule.onNodeWithTag("editor_station_removed_prompt").performScrollTo().performClick()
    assertTrue(events.contains(ExerciseEditorUiEvent.PickDefaultStationClicked))
    composeRule.onNodeWithTag("editor_bw_fraction_chip_65").performScrollTo().performClick()
    assertTrue(events.contains(ExerciseEditorUiEvent.BodyweightFractionSelected(0.65)))

    composeRule.onNodeWithTag("editor_version_history_list").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun editorScreen_displaysValidationErrorsInline() {
    val content = ExerciseEditorContent(
      muscleWeights = mapOf(MajorMuscleGroup.CHEST to 1.0),
      isCustomSubRegionsEnabled = true,
      validationErrors = EditorValidationErrors(
        nameError = "Exercise name is required.",
        subRegionErrors = mapOf(MajorMuscleGroup.CHEST to "Sub-region shares for CHEST sum to 50% (must be 100%)."),
        profileError = "Anchor and Reactive dimensions cannot be identical.",
        systemicCostError = "Systemic cost factor must be between 0.5 and 2.0.",
      ),
    )

    composeRule.setContent {
      ExerciseEditorScreenContent(
        state = ExerciseEditorUiState(UiLoadState.Success(content)),
        onEvent = {},
      )
    }

    composeRule.onNodeWithTag("editor_name_error").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("editor_subregion_error_CHEST").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("editor_profile_error").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("editor_systemic_cost_error").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun editorScreenAt344dp_pickStationAndSetRestRemainSingleLineWithLongStationLabel() {
    val content = ExerciseEditorContent(
      canonicalName = "Cable Fly",
      muscleWeights = mapOf(MajorMuscleGroup.CHEST to 1.0),
      defaultStationPresetId = "st_long",
      defaultStationLabel = "Dual Pulley Functional Trainer Cable Tower 2:1",
      defaultRestSeconds = 120,
    )

    composeRule.setContent {
      Box(modifier = Modifier.width(344.dp)) {
        ExerciseEditorScreenContent(
          state = ExerciseEditorUiState(UiLoadState.Success(content)),
          onEvent = {},
        )
      }
    }

    val pickStationBounds = composeRule.onNodeWithTag("editor_station_pick_button")
      .performScrollTo()
      .fetchSemanticsNode().boundsInRoot
    val setRestBounds = composeRule.onNodeWithTag("editor_rest_pick_button")
      .performScrollTo()
      .fetchSemanticsNode().boundsInRoot
    val maxSingleLineHeightPx = 56f * composeRule.density.density
    assertTrue(pickStationBounds.height <= maxSingleLineHeightPx)
    assertTrue(setRestBounds.height <= maxSingleLineHeightPx)
    assertTrue(pickStationBounds.width >= 60f * composeRule.density.density)
  }
}
