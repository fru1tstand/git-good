package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleCreditTier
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
class ExerciseSelectorPolishScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun sampleRow(
    id: String,
    name: String,
    familyId: String,
    familyName: String,
    equipmentLabel: String = "Barbell",
    isHidden: Boolean = false,
    commits: Int = 2,
    primaryMuscle: MajorMuscleGroup = MajorMuscleGroup.CHEST,
    focusTier: MuscleCreditTier? = MuscleCreditTier.PRIMARY,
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
    hasActiveInjury = false,
    totalCommitsCount = commits,
    primaryMuscle = primaryMuscle,
    focusTierForSelectedMuscle = focusTier,
  )

  private fun sampleFamily(
    familyId: String,
    familyName: String,
    rows: List<ExerciseSelectorRowUi>,
    hiddenRows: List<ExerciseSelectorRowUi> = emptyList(),
    focusTier: MuscleCreditTier? = MuscleCreditTier.PRIMARY,
  ) = ExerciseFamilyGroupUi(
    familyId = familyId,
    familyName = familyName,
    primaryMuscle = rows.first().primaryMuscle,
    variants = rows,
    hiddenVariants = hiddenRows,
    equipmentLabels = rows.map { it.equipmentLabel }.distinct(),
    totalCommitsCount = rows.sumOf { it.totalCommitsCount } + hiddenRows.sumOf { it.totalCommitsCount },
    isMuscleMatch = focusTier != null,
    focusTier = focusTier,
    hasActiveInjury = false,
  )

  @Test
  fun familyCardExposesInlineHiddenRevealChipAndFamilySlotInTemplateBuilder() {
    val events = mutableListOf<ExerciseSelectorUiEvent>()
    val hiddenRow = sampleRow(
      id = "ex_hidden",
      name = "Floor Press",
      familyId = "fam_1",
      familyName = "Horizontal Press",
      isHidden = true,
    )
    val family = sampleFamily(
      familyId = "fam_1",
      familyName = "Horizontal Press",
      rows = listOf(
        sampleRow(
          id = "ex_bb",
          name = "Barbell Bench",
          familyId = "fam_1",
          familyName = "Horizontal Press",
        ),
      ),
      hiddenRows = listOf(hiddenRow),
    )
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

  @Test
  fun focusTierHeadersSeparateMatchesWithoutMatchPillsAndOmitEmptyTiers() {
    val primaryFamily = sampleFamily(
      familyId = "fam_prim",
      familyName = "Horizontal Press",
      rows = listOf(
        sampleRow("ex_p", "Barbell", "fam_prim", "Horizontal Press", focusTier = MuscleCreditTier.PRIMARY),
      ),
      focusTier = MuscleCreditTier.PRIMARY,
    )
    val stabilizerFamily = sampleFamily(
      familyId = "fam_stab",
      familyName = "Horizontal Row",
      rows = listOf(
        sampleRow(
          id = "ex_s",
          name = "Cable",
          familyId = "fam_stab",
          familyName = "Horizontal Row",
          primaryMuscle = MajorMuscleGroup.BACK,
          focusTier = MuscleCreditTier.STABILIZER,
        ),
      ),
      focusTier = MuscleCreditTier.STABILIZER,
    )
    val families = listOf(primaryFamily, stabilizerFamily)
    composeRule.setContent {
      ExerciseSelectorScreenContent(
        state = ExerciseSelectorUiState(
          selectedMuscle = MajorMuscleGroup.CHEST,
          loadState = UiLoadState.Success(
            ExerciseSelectorCatalogContent(
              items = families.flatMap { it.variants },
              families = families,
              focusSections = ExerciseSelectorUiMapper.groupFamiliesByFocusTier(families),
            ),
          ),
        ),
        onEvent = {},
      )
    }

    composeRule.onNodeWithTag("selector_focus_header_PRIMARY").assertIsDisplayed()
    val leadingHrBounds = composeRule
      .onNodeWithTag("selector_focus_header_PRIMARY_leading_hr", useUnmergedTree = true)
      .assertIsDisplayed()
      .fetchSemanticsNode().boundsInRoot
    val primaryTextBounds = composeRule
      .onNodeWithText("PRIMARY", useUnmergedTree = true)
      .assertIsDisplayed()
      .fetchSemanticsNode().boundsInRoot
    assertTrue(
      "Expected PRIMARY text (${primaryTextBounds.left}) right of leading HR (${leadingHrBounds.right})",
      primaryTextBounds.left > leadingHrBounds.right,
    )
    composeRule.onNodeWithTag("selector_focus_header_STABILIZER").assertIsDisplayed()
    composeRule.onNodeWithTag("selector_focus_header_SYNERGIST").assertDoesNotExist()
    assertEquals(0, composeRule.onAllNodesWithText("MATCH").fetchSemanticsNodes().size)
  }

  @Test
  fun polishMetricsSubtitlesHiddenChipHeightAndSearchBarMatchSpec() {
    val famWithHidden = sampleFamily(
      familyId = "fam_1",
      familyName = "Horizontal Press",
      rows = listOf(
        sampleRow("ex_bb", "Barbell", "fam_1", "Horizontal Press", commits = 2),
      ),
      hiddenRows = listOf(
        sampleRow("ex_h1", "Floor", "fam_1", "Horizontal Press", isHidden = true, commits = 2),
        sampleRow("ex_h2", "Chain", "fam_1", "Horizontal Press", isHidden = true, commits = 1),
      ),
      focusTier = null,
    )
    val famZeroLogs = sampleFamily(
      familyId = "fam_zero",
      familyName = "Flyes",
      rows = listOf(
        sampleRow("ex_fly", "Cable", "fam_zero", "Flyes", commits = 0),
      ),
      focusTier = null,
    )
    val families = listOf(famWithHidden, famZeroLogs)
    composeRule.setContent {
      ExerciseSelectorScreenContent(
        state = ExerciseSelectorUiState(
          expandedFamilyIds = setOf("fam_1"),
          loadState = UiLoadState.Success(
            ExerciseSelectorCatalogContent(
              items = families.flatMap { it.variants },
              families = families,
            ),
          ),
        ),
        onEvent = {},
      )
    }

    // No header hidden badge
    assertEquals(0, composeRule.onAllNodesWithTag("selector_family_fam_1_hidden_badge").fetchSemanticsNodes().size)

    // Family subtitle sums visible + hidden commits (2 + 2 + 1 = 5), and omits 0
    composeRule.onNodeWithTag("selector_family_fam_1_subtitle", useUnmergedTree = true)
      .assert(hasAnyDescendant(hasText("1 variant", substring = true)))
      .assert(hasAnyDescendant(hasText("5", substring = true)))
    composeRule.onNodeWithTag("selector_family_fam_zero_subtitle", useUnmergedTree = true)
      .assert(hasAnyDescendant(hasText("1 variant", substring = true)))
    assertEquals(0, composeRule.onAllNodesWithText("0").fetchSemanticsNodes().size)

    // Variant compact log count without "logs"
    composeRule.onNodeWithTag("selector_row_ex_bb_log_count", useUnmergedTree = true).assertTextContains("2")
    assertEquals(0, composeRule.onAllNodesWithText("logs", substring = true).fetchSemanticsNodes().size)

    // 2-line reveal chip ("+2" / "hidden") matches sibling variant chip height & top alignment
    composeRule.onNodeWithText("+2").assertIsDisplayed()
    composeRule.onNodeWithText("hidden").assertIsDisplayed()
    val variantBounds = composeRule.onNodeWithTag("selector_row_ex_bb_chip").fetchSemanticsNode().boundsInRoot
    val revealBounds = composeRule.onNodeWithTag("selector_family_fam_1_reveal_hidden").fetchSemanticsNode().boundsInRoot
    val twoDpPx = with(composeRule.density) { 2.dp.toPx() }
    val fourDpPx = with(composeRule.density) { 4.dp.toPx() }
    assertTrue(
      "Expected reveal height (${revealBounds.height}) within 2dp of variant chip (${variantBounds.height})",
      abs(revealBounds.height - variantBounds.height) <= twoDpPx,
    )
    assertTrue(
      "Expected reveal top (${revealBounds.top}) within 4dp of variant chip (${variantBounds.top})",
      abs(revealBounds.top - variantBounds.top) <= fourDpPx,
    )

    // Search bar container matches 48dp "+" button height
    composeRule.onNodeWithTag("selector_search_container").assertHeightIsEqualTo(48.dp)
    composeRule.onNodeWithTag("selector_add_new_exercise_button").assertHeightIsEqualTo(48.dp)
  }
}
