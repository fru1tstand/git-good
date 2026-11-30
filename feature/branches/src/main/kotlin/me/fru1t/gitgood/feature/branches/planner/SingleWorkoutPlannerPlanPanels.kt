package me.fru1t.gitgood.feature.branches.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState

@Composable
internal fun LocalPlanPanelCard(
  localPlanState: UiLoadState<WorkoutPlanProposalUi>,
  isSubmitting: Boolean,
  onEvent: (SingleWorkoutPlannerUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("planner_local_panel"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Local Deterministic (Offline)")
      HorizontalDivider()

      StateHost(
        state = localPlanState,
        onEmptyAction = { onEvent(SingleWorkoutPlannerUiEvent.GenerateBothPlans) },
      ) { proposal ->
        ProposalBodyContent(
          proposal = proposal,
          isSubmitting = isSubmitting,
          onEvent = onEvent,
        )
      }
    }
  }
}

@Composable
internal fun GeminiPlanPanelCard(
  geminiState: GeminiPlanPanelState,
  isSubmitting: Boolean,
  onEvent: (SingleWorkoutPlannerUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("planner_gemini_panel"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Gemini AI Planner")
      Text(
        text = "Privacy Notice: Only anonymized muscle freshness/neglect ratios and catalog metadata are sent (zero raw logs or PII).",
        modifier = Modifier.testTag("planner_gemini_privacy_notice"),
      )
      HorizontalDivider()

      when (geminiState) {
        GeminiPlanPanelState.Idle -> {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("planner_gemini_idle"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(text = "Ready to generate an AI workout proposal.")
            Button(
              onClick = { onEvent(SingleWorkoutPlannerUiEvent.GenerateGeminiPlan) },
              modifier = Modifier.testTag("planner_gemini_generate_button"),
            ) {
              Text(text = "Generate Gemini Plan")
            }
          }
        }

        GeminiPlanPanelState.Loading -> {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 8.dp)
              .testTag("planner_gemini_loading"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CircularProgressIndicator()
            Text(text = "Generating Gemini AI proposal...")
            OutlinedButton(
              onClick = { onEvent(SingleWorkoutPlannerUiEvent.CancelGeminiGeneration) },
              modifier = Modifier.testTag("planner_gemini_cancel_button"),
            ) {
              Text(text = "Cancel")
            }
          }
        }

        is GeminiPlanPanelState.Error -> {
          OutlinedCard(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("planner_gemini_error_banner"),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = geminiState.message,
                modifier = Modifier.testTag("planner_gemini_error_message"),
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = { onEvent(SingleWorkoutPlannerUiEvent.RetryGeminiGeneration) },
                  modifier = Modifier.testTag("planner_gemini_retry_button"),
                ) {
                  Text(text = "Retry")
                }
                if (geminiState.isAuthError) {
                  TextButton(
                    onClick = { onEvent(SingleWorkoutPlannerUiEvent.ConfigureGeminiClicked) },
                    modifier = Modifier.testTag("planner_gemini_settings_button"),
                  ) {
                    Text(text = "Configure Gemini")
                  }
                }
              }
            }
          }
        }

        is GeminiPlanPanelState.Success -> {
          ProposalBodyContent(
            proposal = geminiState.proposal,
            isSubmitting = isSubmitting,
            onEvent = onEvent,
          )
        }
      }
    }
  }
}

@Composable
private fun ProposalBodyContent(
  proposal: WorkoutPlanProposalUi,
  isSubmitting: Boolean,
  onEvent: (SingleWorkoutPlannerUiEvent) -> Unit,
) {
  val sourcePrefix = if (proposal.source == PlanSource.LOCAL) "local" else "gemini"
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = "${proposal.title} · ~${proposal.estimatedDurationMinutes} min",
      modifier = Modifier.testTag("planner_${sourcePrefix}_title"),
    )
    if (proposal.targetedMuscles.isNotEmpty()) {
      Text(
        text = "Muscles: ${proposal.targetedMuscles.joinToString(", ") { it.name }}",
        modifier = Modifier.testTag("planner_${sourcePrefix}_muscles"),
      )
    }
    Text(
      text = proposal.rationale,
      modifier = Modifier.testTag("planner_${sourcePrefix}_rationale"),
    )

    proposal.exercises.forEach { row ->
      PlannedExerciseRowCard(
        row = row,
        source = proposal.source,
        onEvent = onEvent,
      )
    }

    OutlinedButton(
      onClick = { onEvent(SingleWorkoutPlannerUiEvent.RerollUnlocked(proposal.source)) },
      enabled = !isSubmitting,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("planner_${sourcePrefix}_reroll_button"),
    ) {
      Text(text = "Reroll Unlocked")
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Button(
        onClick = { onEvent(SingleWorkoutPlannerUiEvent.StartWorkoutNow(proposal.source)) },
        enabled = !isSubmitting && proposal.exercises.isNotEmpty(),
        modifier = Modifier
          .weight(1f)
          .testTag("planner_${sourcePrefix}_start_button"),
      ) {
        Text(text = "Start Workout Now")
      }
      OutlinedButton(
        onClick = { onEvent(SingleWorkoutPlannerUiEvent.RequestSaveAsTemplate(proposal.source)) },
        enabled = !isSubmitting && proposal.exercises.isNotEmpty(),
        modifier = Modifier
          .weight(1f)
          .testTag("planner_${sourcePrefix}_save_template_button"),
      ) {
        Text(text = "Save as Template")
      }
    }
  }
}
