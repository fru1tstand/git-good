package me.fru1t.gitgood.nav

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.feature.branches.nav.branchesNavGraph
import me.fru1t.gitgood.feature.character.nav.characterNavGraph
import me.fru1t.gitgood.feature.datalab.nav.dataLabNavGraph
import me.fru1t.gitgood.feature.debrief.nav.debriefNavGraph
import me.fru1t.gitgood.feature.history.nav.historyNavGraph
import me.fru1t.gitgood.feature.library.nav.libraryNavGraph
import me.fru1t.gitgood.feature.settings.nav.settingsNavGraph
import me.fru1t.gitgood.feature.today.nav.todayNavGraph
import me.fru1t.gitgood.feature.workout.nav.workoutNavGraph

@Composable
fun AppNavHost(
  modifier: Modifier = Modifier,
  navController: NavHostController = rememberNavController(),
) {
  NavHost(
    navController = navController,
    startDestination = NavRoute.TodayHub,
    modifier = modifier,
  ) {
    todayNavGraph(navController)
    workoutNavGraph(navController)
    debriefNavGraph(navController)
    branchesNavGraph(navController)
    dataLabNavGraph(navController)
    historyNavGraph(navController)
    characterNavGraph(navController)
    libraryNavGraph(navController)
    settingsNavGraph(navController)
  }
}
