package me.fru1t.gitgood.feature.datalab.deepdive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.ChartTimeframe

@Composable
internal fun MuscleSummaryStatusCard(content: MuscleDeepDiveContentUi) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_deepdive_summary_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(text = "Muscle Readiness & Capacity")
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(text = "42d Cap: ${content.capacityLabel}")
        Text(text = "7d Acute: ${content.acuteLabel}")
        Text(text = "Fresh: ${content.freshnessLabel}")
      }
      Text(text = "${content.neglectLabel} (${content.neglectState.name})")

      if (content.isColdStart) {
        OutlinedCard(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("datalab_deepdive_cold_start_banner"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "Cold Start (${content.coldStartSessionsCount}/6 sessions) — neglect warnings suppressed.",
            )
            val floorText = content.populationFloorLabel
              ?: "Set Age/Sex in Settings for population reference floor."
            Text(
              text = floorText,
              modifier = Modifier.testTag("datalab_deepdive_population_floor"),
            )
          }
        }
      }

      content.activeInjuryNote?.let { note ->
        Text(
          text = note,
          modifier = Modifier.testTag("datalab_deepdive_injury_banner"),
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HeroCombinationChartCard(
  hero: HeroSeriesSectionUi,
  onEvent: (MuscleDeepDiveUiEvent) -> Unit,
) {
  val timeframes = listOf(
    ChartTimeframe.DAYS_30,
    ChartTimeframe.DAYS_90,
    ChartTimeframe.SEASON,
    ChartTimeframe.YEAR_1,
    ChartTimeframe.ALL_TIME,
  )

  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_deepdive_hero_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Hero Combination Chart")

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        timeframes.forEach { tf ->
          val label = MuscleDeepDiveUiMapper.formatTimeframeLabel(tf)
          val tag = "datalab_deepdive_timeframe_${tf.name}"
          if (hero.timeframe == tf) {
            Button(
              onClick = { onEvent(MuscleDeepDiveUiEvent.SelectTimeframe(tf)) },
              modifier = Modifier.testTag(tag),
            ) { Text(text = label) }
          } else {
            OutlinedButton(
              onClick = { onEvent(MuscleDeepDiveUiEvent.SelectTimeframe(tf)) },
              modifier = Modifier.testTag(tag),
            ) { Text(text = label) }
          }
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        OutlinedButton(
          onClick = { onEvent(MuscleDeepDiveUiEvent.ToggleNormalized) },
          modifier = Modifier.testTag("datalab_deepdive_norm_toggle"),
        ) {
          Text(text = if (hero.isNormalized) "Scale: Normalized" else "Scale: Raw")
        }

        val bwLabel = when {
          hero.overlayBodyweight -> "Bodyweight Overlay: ON"
          hero.hasBodyweightRecords -> "Overlay Bodyweight"
          else -> "Overlay Bodyweight (Log BW)"
        }
        if (hero.overlayBodyweight) {
          Button(
            onClick = { onEvent(MuscleDeepDiveUiEvent.ToggleOverlayBodyweight) },
            modifier = Modifier.testTag("datalab_deepdive_overlay_bodyweight"),
          ) { Text(text = bwLabel) }
        } else {
          OutlinedButton(
            onClick = { onEvent(MuscleDeepDiveUiEvent.ToggleOverlayBodyweight) },
            modifier = Modifier.testTag("datalab_deepdive_overlay_bodyweight"),
          ) { Text(text = bwLabel) }
        }
      }

      if (!hero.hasBodyweightRecords) {
        Text(
          text = "No bodyweight logs yet — tap Overlay Bodyweight to add a reading.",
          modifier = Modifier.testTag("datalab_deepdive_bw_empty_hint"),
        )
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        HeroMetricToggle.entries.forEach { metric ->
          val enabled = metric in hero.activeMetrics
          val tag = "datalab_deepdive_metric_${metric.name}"
          val text = if (enabled) "${metric.label} ✓" else metric.label
          if (enabled) {
            Button(
              onClick = { onEvent(MuscleDeepDiveUiEvent.ToggleHeroMetric(metric)) },
              modifier = Modifier.testTag(tag),
            ) { Text(text = text) }
          } else {
            OutlinedButton(
              onClick = { onEvent(MuscleDeepDiveUiEvent.ToggleHeroMetric(metric)) },
              modifier = Modifier.testTag(tag),
            ) { Text(text = text) }
          }
        }
      }

      if (HeroMetricToggle.MSI in hero.activeMetrics) {
        SeriesPreviewRow("MSI", hero.msiPoints, "datalab_deepdive_series_msi")
      }
      if (HeroMetricToggle.CAPACITY in hero.activeMetrics) {
        SeriesPreviewRow("Capacity", hero.capacityPoints, "datalab_deepdive_series_capacity")
      }
      if (HeroMetricToggle.VOLUME in hero.activeMetrics) {
        SeriesPreviewRow("Volume", hero.volumePoints, "datalab_deepdive_series_volume")
      }
      if (HeroMetricToggle.EFFORT in hero.activeMetrics) {
        SeriesPreviewRow("Effort", hero.effortPoints, "datalab_deepdive_series_effort")
      }
      if (hero.overlayBodyweight) {
        SeriesPreviewRow("Bodyweight_eff", hero.bodyweightPoints, "datalab_deepdive_series_bodyweight")
      }
    }
  }
}

@Composable
private fun SeriesPreviewRow(
  label: String,
  points: List<HeroSeriesPointUi>,
  tag: String,
) {
  val latest = points.lastOrNull()
  val summary = if (latest == null) {
    "$label: No data"
  } else {
    "$label (${points.size} pts): latest ${latest.valueLabel} on ${latest.dateLabel}"
  }
  Text(text = summary, modifier = Modifier.testTag(tag))
}

@Composable
internal fun DecayCurveCard(decay: DecayCurveSectionUi) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_deepdive_decay_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(text = "Strength-Endurance Decay Curve")
      Text(
        text = "R ∈ [1, 30] — sets with R > 30 excluded from k_e / s_{e,m} curve fitting",
        modifier = Modifier.testTag("datalab_deepdive_decay_boundary"),
      )
      val refName = decay.referenceExerciseName ?: "No reference anchor yet"
      Text(text = "Reference: $refName")
      if (decay.a1eLabel != null || decay.keLabel != null) {
        Text(text = "A_{1,e}: ${decay.a1eLabel ?: "—"} • ${decay.keLabel ?: "k_e = —"}")
      }
      if (decay.curvePoints.isEmpty()) {
        Text(text = "No decay curve points projected yet.")
      } else {
        val sampleReps = listOf(1, 5, 10, 15, 30)
        val preview = decay.curvePoints
          .filter { it.reactive in sampleReps }
          .joinToString(" | ") { "${it.reactive}R: ${it.projectedLabel}" }
        Text(
          text = preview.ifEmpty { "${decay.curvePoints.size} curve points (R ≤ 30)" },
          modifier = Modifier.testTag("datalab_deepdive_decay_points"),
        )
      }
      val excludedCount = decay.scatterPoints.count { it.excludedFromCurveFit }
      if (decay.scatterPoints.isNotEmpty()) {
        Text(
          text = "${decay.scatterPoints.size} logged set scatter pts ($excludedCount excluded with R > 30)",
        )
      }
    }
  }
}
