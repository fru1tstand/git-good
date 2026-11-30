package me.fru1t.gitgood.feature.character.sheet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.NeglectState

@Composable
internal fun AthleteHeroSection(
  hero: AthleteHeroUi,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("character_hero_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "Athlete Hero — Season ${hero.currentSeasonId.value}",
        modifier = Modifier.testTag("character_hero_season"),
      )

      Text(
        text = "Seasonal Athlete Lv. ${hero.seasonalLevel} (${hero.seasonalXpLabel})",
        modifier = Modifier.testTag("character_hero_seasonal_level"),
      )
      LinearProgressIndicator(
        progress = { hero.seasonalProgressFraction },
        modifier = Modifier.fillMaxWidth(),
      )

      Text(
        text = "Lifetime Athlete Lv. ${hero.lifetimeLevel} (${hero.lifetimeXpLabel})",
        modifier = Modifier.testTag("character_hero_lifetime_level"),
      )
      LinearProgressIndicator(
        progress = { hero.lifetimeProgressFraction },
        modifier = Modifier.fillMaxWidth(),
      )

      Text(
        text = "Strength Track: ${hero.strengthTrackSummary}",
        modifier = Modifier.testTag("character_hero_strength_track"),
      )
      Text(
        text = "Consistency Track: ${hero.consistencyTrackSummary}",
        modifier = Modifier.testTag("character_hero_consistency_track"),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Streak: ${hero.streakLabel}",
          modifier = Modifier.testTag("character_hero_streak"),
        )
        Text(
          text = hero.freeRestLabel,
          modifier = Modifier.testTag("character_hero_free_rest"),
        )
      }
      Text(
        text = hero.multiplierLabel,
        modifier = Modifier.testTag("character_hero_multipliers"),
      )
      Text(
        text = hero.cardioStaminaLabel,
        modifier = Modifier.testTag("character_hero_cardio_stamina"),
      )
    }
  }
}

@Composable
internal fun MuscleSkillGridSection(
  muscles: List<MuscleSkillUi>,
  onMuscleClick: (MuscleSkillUi) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("character_muscle_grid"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(text = "9-Muscle Skill Grid (Tap for Sub-Regions)")
    muscles.chunked(3).forEach { rowMuscles ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        rowMuscles.forEach { muscle ->
          MuscleSkillTile(
            muscle = muscle,
            onClick = { onMuscleClick(muscle) },
            modifier = Modifier.weight(1f),
          )
        }
        repeat(3 - rowMuscles.size) {
          Column(modifier = Modifier.weight(1f)) {}
        }
      }
    }
  }
}

@Composable
private fun MuscleSkillTile(
  muscle: MuscleSkillUi,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .testTag("character_muscle_card_${muscle.muscleId.name}")
      .clickable(onClick = onClick),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(8.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(text = muscle.label)
      Text(text = "S Lv.${muscle.seasonalLevel} | L Lv.${muscle.lifetimeLevel}")
      Text(text = muscle.capacityLabel)
      Text(text = muscle.freshnessLabel)
      val statusBadges = buildList {
        if (muscle.isColdStart) add("Cold Start")
        if (muscle.isInjuryFlagged) add("Injured")
        if (muscle.neglectState != NeglectState.NONE) add(muscle.neglectState.name)
        if (muscle.activeThresholdMet) add("Active")
      }
      if (statusBadges.isNotEmpty()) {
        Text(text = statusBadges.joinToString(" • "))
      }
    }
  }
}
