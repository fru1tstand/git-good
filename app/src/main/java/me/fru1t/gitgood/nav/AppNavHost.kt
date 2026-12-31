package me.fru1t.gitgood.nav

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.LocalDesignReviewDialogModifier
import me.fru1t.gitgood.core.ui.components.LocalWormholeTransitionController
import me.fru1t.gitgood.core.ui.components.WormholeTransitionOverlay
import me.fru1t.gitgood.core.ui.components.rememberWormholeTransitionController
import me.fru1t.gitgood.debug.DebugLaunchHook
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
  val wormholeController = rememberWormholeTransitionController()
  val currentBackStackEntry by navController.currentBackStackEntryAsState()
  val currentRouteTag = remember(currentBackStackEntry) {
    currentBackStackEntry?.destination?.route
      .orEmpty()
      .substringBefore('/')
      .substringBefore('?')
      .substringAfterLast('.')
      .ifBlank { "TodayHub" }
  }

  DebugLaunchHook.ObserveNavigation(navController)

  CompositionLocalProvider(
    LocalWormholeTransitionController provides wormholeController,
    LocalDesignReviewDialogModifier provides Modifier.debugDesignReviewRoot(currentRouteTag),
  ) {
    Box(
      modifier = modifier
        .fillMaxSize()
        .debugDesignReviewRoot(currentRouteTag),
    ) {
      NavHost(
        navController = navController,
        startDestination = NavRoute.TodayHub,
        modifier = Modifier.fillMaxSize(),
        enterTransition = {
          if (wormholeController.activeTransition != null) {
            EnterTransition.None
          } else {
            fadeIn(animationSpec = tween(durationMillis = 180))
          }
        },
        exitTransition = {
          if (wormholeController.activeTransition != null) {
            ExitTransition.None
          } else {
            fadeOut(animationSpec = tween(durationMillis = 140))
          }
        },
        popEnterTransition = {
          if (wormholeController.activeTransition != null) {
            EnterTransition.None
          } else {
            fadeIn(animationSpec = tween(durationMillis = 180))
          }
        },
        popExitTransition = {
          if (wormholeController.activeTransition != null) {
            ExitTransition.None
          } else {
            fadeOut(animationSpec = tween(durationMillis = 140))
          }
        },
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

      WormholeTransitionOverlay(
        controller = wormholeController,
        modifier = Modifier.fillMaxSize(),
      )

      DebugLaunchHook.Overlay(
        navController = navController,
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}
