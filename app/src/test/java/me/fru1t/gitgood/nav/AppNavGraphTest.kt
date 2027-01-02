package me.fru1t.gitgood.nav

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.NavTestActivity
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.LibraryTab
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SettingsSection
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.contracts.nav.SubRegionCallerView
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies complete `AppNavHost` assembly across all 27 `NavRoute`s, shared modal parameters, and
 * `SavedStateHandle` modal result propagation (`P5-T1b`).
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [35])
class AppNavGraphTest {

  @get:Rule(order = 0)
  val hiltRule = HiltAndroidRule(this)

  @get:Rule(order = 1)
  val composeRule = createAndroidComposeRule<NavTestActivity>()

  @Inject lateinit var database: GitGoodDatabase

  @Before
  fun setUp() {
    hiltRule.inject()
  }

  @After
  fun tearDown() {
    database.close()
  }

  @Test
  fun appNavHost_registersAndNavigatesAcrossAll27RoutesAndSharedModalModes() {
    lateinit var navController: NavHostController
    composeRule.setContent {
      navController = rememberNavController()
      AppNavHost(navController = navController)
    }
    composeRule.waitForIdle()
    assertTrue(navController.currentBackStackEntry?.destination?.hasRoute<NavRoute.TodayHub>() == true)

    val allRoutes = listOf<Pair<NavRoute, (NavHostController) -> Boolean>>(
      NavRoute.StaleDraftModal("draft_1") to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.StaleDraftModal>() == true },
      NavRoute.TemplatePicker("tpl_1") to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.TemplatePicker>() == true },
      NavRoute.QuickBodyweightModal("bw_1", BodyweightCallerContext.TODAY_HUB) to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.QuickBodyweightModal>() == true },
      NavRoute.ActiveWorkout to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.ActiveWorkout>() == true },
      NavRoute.Debrief("commit_1", "seg_1", DebriefLaunchMode.LIVE) to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.Debrief>() == true },
      NavRoute.Library() to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.Library>() == true },
      NavRoute.ManualTemplateBuilder("tpl_1") to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.ManualTemplateBuilder>() == true },
      NavRoute.ManualBranchBuilder("br_1", "prop_1") to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.ManualBranchBuilder>() == true },
      NavRoute.CompetingPlanner(7) to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.CompetingPlanner>() == true },
      NavRoute.AiBranchArchitect to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.AiBranchArchitect>() == true },
      NavRoute.DataLabOverview to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.DataLabOverview>() == true },
      NavRoute.MuscleDeepDive(MajorMuscleGroup.CHEST, "ex_1") to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.MuscleDeepDive>() == true },
      NavRoute.CustomChartBuilder("chart_1") to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.CustomChartBuilder>() == true },
      NavRoute.RecoveryWindowManager("win_1") to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.RecoveryWindowManager>() == true },
      NavRoute.WorkoutHistory(pickerMode = true, filterLocalDate = "2026-03-01") to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.WorkoutHistory>() == true },
      NavRoute.CommitDetail("commit_1", startInAmendMode = true) to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.CommitDetail>() == true },
      NavRoute.RetroactiveLogger("2026-02-28") to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.RetroactiveLogger>() == true },
      NavRoute.FitNotesImportWizard to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.FitNotesImportWizard>() == true },
      NavRoute.CharacterSheet to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.CharacterSheet>() == true },
      NavRoute.SubRegionOverlay(MajorMuscleGroup.BACK, SubRegionCallerView.TODAY_HUB) to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.SubRegionOverlay>() == true },
      NavRoute.QuarterlyRewind("2025-Q4") to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.QuarterlyRewind>() == true },
      NavRoute.ExerciseEditor("ex_1", "Incline Press", MajorMuscleGroup.CHEST, isMidWorkout = true) to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.ExerciseEditor>() == true },
      NavRoute.StationPresetSheet(StationSheetMode.DRAFT_APPLY, "de_1") to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.StationPresetSheet>() == true },
      NavRoute.ExerciseSelector(ExerciseSelectorMode.TEMPLATE_BUILDER) to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.ExerciseSelector>() == true },
      NavRoute.SmartSwap("set_1") to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.SmartSwap>() == true },
      NavRoute.Settings(SettingsSection.GEMINI_API_KEY) to { it.currentBackStackEntry?.destination?.hasRoute<NavRoute.Settings>() == true },
    )

    for ((route, assertion) in allRoutes) {
      composeRule.runOnUiThread {
        navController.popBackStack<NavRoute.TodayHub>(inclusive = false)
        navController.navigate(route)
      }
      composeRule.waitForIdle()
      assertTrue("Expected route $route to become active destination", assertion(navController))
    }

    // Verify all 3 LibraryTab modes, all 5 ExerciseSelector modes & all 3 StationPresetSheet modes resolve cleanly
    for (libraryTab in LibraryTab.entries) {
      composeRule.runOnUiThread {
        navController.popBackStack<NavRoute.TodayHub>(inclusive = false)
        navController.navigate(NavRoute.Library(libraryTab))
      }
      composeRule.waitForIdle()
      assertTrue(navController.currentBackStackEntry?.destination?.hasRoute<NavRoute.Library>() == true)
    }
    for (selectorMode in ExerciseSelectorMode.entries) {
      composeRule.runOnUiThread {
        navController.popBackStack<NavRoute.TodayHub>(inclusive = false)
        navController.navigate(NavRoute.ExerciseSelector(selectorMode))
      }
      composeRule.waitForIdle()
      assertTrue(navController.currentBackStackEntry?.destination?.hasRoute<NavRoute.ExerciseSelector>() == true)
    }
    for (stationMode in StationSheetMode.entries) {
      composeRule.runOnUiThread {
        navController.popBackStack<NavRoute.TodayHub>(inclusive = false)
        navController.navigate(
          NavRoute.StationPresetSheet(
            mode = stationMode,
            exerciseId = "ex_1",
            equipmentType = EquipmentType.BARBELL,
            initialPresetId = "preset_barbell_standard",
            exerciseName = "Synthetic Bench Press",
            loadMode = LoadMode.COMBINED_BILATERAL,
            implementCount = 1,
          ),
        )
      }
      composeRule.waitForIdle()
      assertTrue(navController.currentBackStackEntry?.destination?.hasRoute<NavRoute.StationPresetSheet>() == true)
    }
  }

  @Test
  fun savedStateHandleResultKeys_propagateAcrossSharedModals() = runBlocking {
    lateinit var navController: NavHostController
    composeRule.setContent {
      navController = rememberNavController()
      AppNavHost(navController = navController)
    }
    composeRule.waitForIdle()

    // TemplatePicker -> WorkoutHistory(pickerMode = true) -> RESULT_PICKED_COMMIT_ID
    composeRule.runOnUiThread {
      navController.navigate(NavRoute.TemplatePicker())
      navController.navigate(NavRoute.WorkoutHistory(pickerMode = true))
      navController.previousBackStackEntry
        ?.savedStateHandle
        ?.set(NavResultKeys.RESULT_PICKED_COMMIT_ID, "commit_abc")
      navController.popBackStack()
    }
    composeRule.waitForIdle()
    assertTrue(navController.currentBackStackEntry?.destination?.hasRoute<NavRoute.TemplatePicker>() == true)

    // ExerciseSelector -> ExerciseEditor -> RESULT_CREATED_EXERCISE_ID
    composeRule.runOnUiThread {
      navController.navigate(NavRoute.ExerciseSelector(ExerciseSelectorMode.FITNOTES_MAP))
      navController.navigate(NavRoute.ExerciseEditor(seedName = "Paused Squat"))
      navController.previousBackStackEntry
        ?.savedStateHandle
        ?.set(NavResultKeys.RESULT_CREATED_EXERCISE_ID, "ex_custom_1")
      navController.popBackStack()
    }
    assertEquals(
      "ex_custom_1",
      navController.currentBackStackEntry?.savedStateHandle?.get<String>(NavResultKeys.RESULT_CREATED_EXERCISE_ID),
    )

    // SubRegionOverlay(CHARACTER_SHEET) pops back to CharacterSheet
    composeRule.runOnUiThread {
      navController.popBackStack<NavRoute.TodayHub>(inclusive = false)
      navController.navigate(NavRoute.CharacterSheet)
      navController.navigate(NavRoute.SubRegionOverlay(MajorMuscleGroup.CHEST, SubRegionCallerView.CHARACTER_SHEET))
      navController.popBackStack<NavRoute.CharacterSheet>(inclusive = false)
    }
    composeRule.waitForIdle()
    assertTrue(navController.currentBackStackEntry?.destination?.hasRoute<NavRoute.CharacterSheet>() == true)
  }
}
