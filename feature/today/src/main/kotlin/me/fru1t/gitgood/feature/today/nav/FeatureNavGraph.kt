package me.fru1t.gitgood.feature.today.nav

import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import me.fru1t.gitgood.core.contracts.nav.NavRoute

fun NavGraphBuilder.todayNavGraph(navController: NavHostController) {
  composable<NavRoute.TodayHub> {
    Text(
      text = "Git Good — Today Hub",
      modifier = Modifier.testTag("today_hub_skeleton"),
    )
  }
}
