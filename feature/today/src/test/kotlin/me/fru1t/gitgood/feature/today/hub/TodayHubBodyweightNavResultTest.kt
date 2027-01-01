package me.fru1t.gitgood.feature.today.hub

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.BodyweightSummary
import me.fru1t.gitgood.core.contracts.workout.BodyweightWriteReceipt
import me.fru1t.gitgood.core.contracts.workout.CharacterHubSummary
import me.fru1t.gitgood.core.contracts.workout.LogBodyweightUseCase
import me.fru1t.gitgood.core.contracts.workout.MuscleHubSummary
import me.fru1t.gitgood.core.contracts.workout.TodayHubSnapshot
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.store.FakeBodyweightStore
import me.fru1t.gitgood.core.testing.store.FakeCommitStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeLogBodyweightUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveCharacterUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveDataLabUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveTodayHubUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeRunLazyCatchUpUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeStartDraftUseCase
import me.fru1t.gitgood.core.ui.components.XP_COIN_FLIGHT_MS
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.today.bodyweight.QuickBodyweightViewModel
import me.fru1t.gitgood.feature.today.nav.todayNavGraph
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class TodayHubBodyweightNavResultTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun bodyweightCheckinXp_returnsViaSavedStateHandle_holdsBaselineAndAbsorbsAfterFlight() {
    val dispatchers = FakeDispatcherProvider()
    val clock = FakeClockProvider()
    val initialSnapshot = TodayHubSnapshot(
      characterSummary = CharacterHubSummary(
        seasonalLevel = 2,
        seasonalXp = 100,
        seasonalXpToNext = 900,
        lifetimeLevel = 3,
        effectiveStreakDisplay = 1.0,
        freeRestAllowed = 1,
        freeRestRemaining = 1,
        muscleSummaries = MajorMuscleGroup.entries.map { muscle ->
          MuscleHubSummary(
            muscleId = muscle,
            capacity42d = 100.0,
            nonagonNormalizedScore = 1.0,
            acute7d = 20.0,
            freshness = 0.85,
            neglectState = NeglectState.NONE,
            isColdStart = false,
            actualCapacityShare = muscle.defaultNonagonShare,
            targetCapacityShare = muscle.defaultNonagonShare,
          )
        },
        cardioStaminaRatio = 0.65,
        playerVisualMode = PlayerVisualMode.MALE,
        lifetimeXp = 200,
        lifetimeXpToNext = 1_200,
        consecutiveWorkoutDays = 1,
      ),
      bodyweightSummary = BodyweightSummary(todayCheckinLogged = false, preferredWeightUnit = WeightUnit.LB),
    )
    val observeTodayHub = FakeObserveTodayHubUseCase(initialSnapshot)
    val delegateLogBw = FakeLogBodyweightUseCase(initialSnapshot.bodyweightSummary)
    val syncingLogBw = object : LogBodyweightUseCase {
      override suspend fun save(
        recordId: String?,
        rawValue: Double,
        unit: WeightUnit,
        localDate: LocalDate,
      ): AppResult<BodyweightWriteReceipt> {
        val result = delegateLogBw.save(recordId, rawValue, unit, localDate)
        if (result is AppResult.Ok) {
          val cur = observeTodayHub.snapshotFlow.value
          val xp = result.value.awardedCheckinXp
          observeTodayHub.snapshotFlow.value = cur.copy(
            characterSummary = cur.characterSummary.copy(
              seasonalXp = cur.characterSummary.seasonalXp + xp,
              lifetimeXp = cur.characterSummary.lifetimeXp + xp,
            ),
            bodyweightSummary = delegateLogBw.summaryFlow.value,
          )
        }
        return result
      }

      override suspend fun delete(recordId: String): AppResult<Unit> = delegateLogBw.delete(recordId)
      override fun observeSummary(): Flow<BodyweightSummary> = delegateLogBw.observeSummary()
    }

    val todayHubVm = TodayHubViewModel(
      runLazyCatchUpUseCase = FakeRunLazyCatchUpUseCase(),
      observeTodayHubUseCase = observeTodayHub,
      startDraftUseCase = FakeStartDraftUseCase(),
      observeDataLabUseCase = FakeObserveDataLabUseCase(),
      observeCharacterUseCase = FakeObserveCharacterUseCase(),
      preferencesStore = FakePreferencesStore(),
      commitStore = FakeCommitStore(),
      timerServiceController = FakeTimerServiceController(),
      clockProvider = clock,
      dispatchers = dispatchers,
    )

    lateinit var navController: NavHostController
    composeRule.setContent {
      GitGoodTheme {
        navController = rememberNavController()
        NavHost(navController = navController, startDestination = NavRoute.TodayHub) {
          todayNavGraph(
            navController = navController,
            todayHubViewModelProvider = { todayHubVm },
            quickBodyweightViewModelProvider = { backStackEntry ->
              QuickBodyweightViewModel(
                logBodyweightUseCase = syncingLogBw,
                bodyweightStore = FakeBodyweightStore(),
                clockProvider = clock,
                savedStateHandle = backStackEntry.savedStateHandle,
                dispatchers = dispatchers,
              )
            },
          )
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("today_hub_list").performScrollToNode(hasTestTag("today_character_card"))
    composeRule.onNodeWithText("100 / 900 XP", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("today_bodyweight_card").performClick()
    composeRule.waitForIdle()

    assertTrue(navController.currentBackStackEntry?.destination?.hasRoute<NavRoute.QuickBodyweightModal>() == true)
    composeRule.onNodeWithTag("today_character_card").assertIsDisplayed()
    composeRule.onNodeWithTag("bodyweight_modal").assertIsDisplayed()
    composeRule.onNodeWithTag("bodyweight_weight_input").performScrollTo().performTextReplacement("178.0")

    composeRule.mainClock.autoAdvance = false
    composeRule.onNodeWithTag("bodyweight_save_button").performScrollTo().performClick()
    composeRule.mainClock.advanceTimeBy(250L)

    assertTrue(navController.currentBackStackEntry?.destination?.hasRoute<NavRoute.TodayHub>() == true)
    val todayEntry = navController.currentBackStackEntry!!
    assertNull(todayEntry.savedStateHandle.get<Int?>(NavResultKeys.RESULT_BODYWEIGHT_CHECKIN_XP))
    composeRule.onNodeWithTag("today_bodyweight_xp_flight_pill", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("100 / 900 XP", useUnmergedTree = true).assertIsDisplayed()

    composeRule.mainClock.advanceTimeBy(XP_COIN_FLIGHT_MS.toLong())
    composeRule.mainClock.autoAdvance = true
    composeRule.waitForIdle()

    composeRule.onNodeWithText("120 / 900 XP", useUnmergedTree = true).assertIsDisplayed()
    assertNull(todayHubVm.uiState.value.heldBodyweightXpBaseline)
    assertNull(todayHubVm.uiState.value.pendingBodyweightXpAward)
    composeRule.onNodeWithTag("today_bodyweight_xp_flight_pill", useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun bodyweightModalCancel_releasesHeldBaselineWithoutFlightPill() {
    val dispatchers = FakeDispatcherProvider()
    val clock = FakeClockProvider()
    val observeTodayHub = FakeObserveTodayHubUseCase(
      TodayHubSnapshot(
        characterSummary = CharacterHubSummary(
          seasonalLevel = 2,
          seasonalXp = 100,
          seasonalXpToNext = 900,
          lifetimeLevel = 3,
          effectiveStreakDisplay = 1.0,
          freeRestAllowed = 1,
          freeRestRemaining = 1,
          muscleSummaries = emptyList(),
          cardioStaminaRatio = 0.5,
          playerVisualMode = PlayerVisualMode.MALE,
        ),
        bodyweightSummary = BodyweightSummary(todayCheckinLogged = false),
      ),
    )
    val logBw = FakeLogBodyweightUseCase(BodyweightSummary(todayCheckinLogged = false))
    val todayHubVm = TodayHubViewModel(
      runLazyCatchUpUseCase = FakeRunLazyCatchUpUseCase(),
      observeTodayHubUseCase = observeTodayHub,
      startDraftUseCase = FakeStartDraftUseCase(),
      observeDataLabUseCase = FakeObserveDataLabUseCase(),
      observeCharacterUseCase = FakeObserveCharacterUseCase(),
      preferencesStore = FakePreferencesStore(),
      commitStore = FakeCommitStore(),
      timerServiceController = FakeTimerServiceController(),
      clockProvider = clock,
      dispatchers = dispatchers,
    )

    lateinit var navController: NavHostController
    composeRule.setContent {
      GitGoodTheme {
        navController = rememberNavController()
        NavHost(navController = navController, startDestination = NavRoute.TodayHub) {
          todayNavGraph(
            navController = navController,
            todayHubViewModelProvider = { todayHubVm },
            quickBodyweightViewModelProvider = { backStackEntry ->
              QuickBodyweightViewModel(
                logBodyweightUseCase = logBw,
                bodyweightStore = FakeBodyweightStore(),
                clockProvider = clock,
                savedStateHandle = backStackEntry.savedStateHandle,
                dispatchers = dispatchers,
              )
            },
          )
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("today_hub_list").performScrollToNode(hasTestTag("today_character_card"))
    composeRule.onNodeWithTag("today_bodyweight_card").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("scrim_dismiss").performClick()
    composeRule.waitForIdle()

    assertTrue(navController.currentBackStackEntry?.destination?.hasRoute<NavRoute.TodayHub>() == true)
    assertNull(todayHubVm.uiState.value.heldBodyweightXpBaseline)
    composeRule.onNodeWithTag("today_bodyweight_xp_flight_pill", useUnmergedTree = true).assertDoesNotExist()
  }
}
