package me.fru1t.gitgood.feature.datalab.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.MathFormulaText
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.SetStatusTagPill
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Engineering & model reference TODO cards rendered at the bottom of Data Lab Overview (`View 18`).
 */
@Composable
internal fun DataLabOverviewTodoNotesSection(
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("datalab_todo_notes_section"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      text = "DATA LAB · TODO NOTES",
      style = typography.monoMicro,
      color = colors.inkMuted,
    )

    TodoNoteCard(
      title = "Muscle Readiness & ACWR Fatigue Model",
      bullets = listOf(
        "Baseline = max(capacity42d, 6.0); ACWR = acute7d / baseline.",
        "readinessPct = clamp((1 - ACWR / 2) * 100, 0, 100).",
        "ReadinessStyle bands: 75–100% Fresh, 45–74% Recovering, 20–44% Fatigued, 0–19% Gone.",
        "Pre-fatigue pill cutoff: readinessPct < 45% (ACWR > 1.10) or intra-session phi <= 0.90.",
        "TODO: build interactive explainer & readiness gauge in Data Lab.",
      ),
      cardTag = "datalab_todo_card_acwr_readiness",
    )

    TodoNoteCard(
      title = "Power-Law Progression & Discrete Increments",
      bullets = listOf(
        "Power law: A(R) = A_1 * R^(-k_e) (k_e = 0.075 default vs Epley/Brzycki).",
        "7-tick 0..6 Session Effort curve: -10% Recovery -> +1.5% Improvement -> +6.5% To Failure.",
        "Double-progression residual-rep solving on 5 lb increments (5 lb x 8 + 1.5% -> 5 lb x 10, promoting +5 lb & dropping reps past maxR).",
        "TODO: visualize per-exercise k_e sensitivity & progression calculator in Data Lab.",
      ),
      cardTag = "datalab_todo_card_powerlaw_overload",
    )

    TodoNoteCard(
      title = "Specific Warmup & PAP Ramp Research",
      bullets = listOf(
        "Post-Activation Potentiation (PAP) & dose-response reviews (e.g. Viveiros et al., 2024): ramping load while dropping reps beats matching working reps at a single light weight.",
        "Resistance ramps: 1 set = 50–60% x 6–8 (groove); 2 sets (<40 kg) = 55% x 8 -> 75% x 4; 3 sets (>=40 kg) = 50% x 8 -> 65% x 5 -> 80% x 3.",
        "Modality divergence: cardio warmups are short easy-zone time (3–5m Z1–2), not 50% pace; isometric/BW warmups scale differently -> [W] sets stay manual after seeding.",
        "TODO: surface evidence-based warmup guidance & modality notes in Data Lab.",
      ),
      cardTag = "datalab_todo_card_warmup_pap",
    )

    TodoNoteCard(
      title = "Sex-Neutral Self-Calibration & Capacity Floor",
      bullets = listOf(
        "All Prediction, Calibration (MSI, s_{e,m}, k_e), and XP engines are 100% self-anchored to individual logged history with zero sex or age multipliers.",
        "Physiology evidence (Hunter 2016; Roberts et al., 2020 Sports Medicine) shows relative strength & hypertrophy gains match across sexes, and submaximal fatigue resistance is equal or higher in females.",
        "Cardio HP retains flat baseline population floors (3.0 large / 1.5 small set-eq/week) for cold-start denominators; PlayerVisualMode (Male/Female/Stick) is strictly cosmetic.",
        "TODO: add interactive self-calibration transparency card in Data Lab.",
      ),
      cardTag = "datalab_todo_card_sex_neutral_math",
    )

    // TODO(datalab-exercise-family): Add dedicated Exercise Family Data Lab page + upgrade individual Exercise analytics view with PredictionCurveChart (Station Input + Total Effective Load) and per-StationPreset HoloDeckTabBar tabs.
    TodoNoteCard(
      title = "Exercise Family & Per-Exercise Station Curves",
      bullets = listOf(
        "Build a dedicated Exercise Family Data Lab page aggregating shared movement patterns, A_{1,e} / k_e / s_{e,m} comparisons, and progression trends.",
        "Upgrade the individual Exercise analytics view (View 19 Per-Exercise tab & View 8 Scrim) with shared PredictionCurveChart rendering both Station Input Load and Total Effective Load.",
        "Add HoloDeckTabBar station-preset tabs (one tab per used StationPreset) so athletes can inspect curves and history per station configuration.",
        "TODO: wire Exercise Family NavRoute, per-StationPreset HoloDeckTabBar tabs, and Total Effective Load toggle in Data Lab.",
      ),
      cardTag = "datalab_todo_card_exercise_family_curves",
    )
  }
}

@Composable
private fun TodoNoteCard(
  title: String,
  bullets: List<String>,
  cardTag: String,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.border,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(14.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag(cardTag),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        SetStatusTagPill(
          label = "TODO",
          accent = colors.legendaryHi,
        )
        Text(
          text = title,
          style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
          color = colors.inkPrimary,
          modifier = Modifier.weight(1f),
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        bullets.forEach { bullet ->
          MathFormulaText(
            text = "• $bullet",
            style = typography.labelSm,
            color = colors.inkSecondary,
          )
        }
      }
    }
  }
}
