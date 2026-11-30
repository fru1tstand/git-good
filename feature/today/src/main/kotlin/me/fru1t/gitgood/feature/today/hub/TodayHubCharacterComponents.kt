package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CharacterSummaryCard(
  summary: CharacterSummaryCardUi,
  onHeaderClick: () -> Unit,
  onMuscleClick: (MajorMuscleGroup) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_character_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedCard(
        onClick = onHeaderClick,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("today_character_header"),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(text = "Seasonal Lv. ${summary.seasonalLevel} (${summary.seasonalXp}/${summary.seasonalXpToNext} XP)")
            Text(text = "Lifetime Lv. ${summary.lifetimeLevel}")
          }
          Text(
            text = "${summary.streakLabel} • ${summary.freeRestLabel} • ${summary.cardioStaminaLabel}",
          )
          Text(
            text = if (summary.stickFigureMode) {
              "Body Map: Stick Figure Mode"
            } else {
              "Body Map & 9-Muscle Nonagon"
            },
            modifier = Modifier.testTag("today_stick_figure_indicator"),
          )
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        summary.muscles.forEach { muscle ->
          val neglectTag = when (muscle.neglectState) {
            NeglectState.NONE -> ""
            NeglectState.WARNING -> " [!]"
            NeglectState.NEGLECTED -> " [NEGLECTED]"
          }
          val coldTag = if (muscle.isColdStart) " (Cold)" else ""
          OutlinedButton(
            onClick = { onMuscleClick(muscle.muscleId) },
            modifier = Modifier.testTag("today_muscle_${muscle.muscleId.name}"),
          ) {
            Text(
              text = "${muscle.label} ${muscle.nonagonScoreLabel} ${muscle.freshnessLabel}$coldTag$neglectTag",
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun BodyweightSummaryCard(
  card: BodyweightCardUi,
  onClick: () -> Unit,
) {
  OutlinedCard(
    onClick = onClick,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_bodyweight_card"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = card.formattedBwEff ?: "No bodyweight logged",
          modifier = Modifier.testTag("today_bodyweight_value"),
        )
        Text(
          text = card.sourceLabel ?: "Tap to log bodyweight (+20 XP)",
          modifier = Modifier.testTag("today_bodyweight_source"),
        )
      }
      Text(
        text = if (card.todayCheckinLogged) "Logged today" else "Log BW",
      )
    }
  }
}
