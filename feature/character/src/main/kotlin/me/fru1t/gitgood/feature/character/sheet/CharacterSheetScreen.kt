package me.fru1t.gitgood.feature.character.sheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.ConfirmationDialog
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
fun CharacterSheetRoute(
  onNavigate: (NavRoute) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: CharacterSheetViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val lifecycleOwner = LocalLifecycleOwner.current

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_START) {
        viewModel.onEvent(CharacterSheetUiEvent.OnForeground)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is CharacterSheetUiEffect.Navigate -> onNavigate(effect.route)
      }
    }
  }

  CharacterSheetContentView(
    state = state,
    onEvent = viewModel::onEvent,
    onNavigateBack = onNavigateBack,
    modifier = modifier,
  )
}

@Composable
fun CharacterSheetContentView(
  state: CharacterSheetUiState,
  onEvent: (CharacterSheetUiEvent) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("character_sheet_root"),
  ) {
    GitGoodTopHeader(
      title = "Character Sheet",
      onBackClick = onNavigateBack,
      backButtonTestTag = "character_sheet_back",
      titleTestTag = "character_sheet_title",
      actions = {
        OutlinedButton(
          onClick = { onEvent(CharacterSheetUiEvent.RecoveryWindowsClicked) },
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier
            .heightIn(min = 40.dp)
            .testTag("character_recovery_button"),
        ) {
          Text(
            text = "Recovery",
            style = GitGoodTheme.typography.labelSm,
            maxLines = 1,
          )
        }
      },
    )

    state.actionErrorMessage?.let { errorMsg ->
      OutlinedCard(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 4.dp)
          .testTag("character_action_error_banner"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = errorMsg, modifier = Modifier.weight(1f))
          TextButton(
            onClick = { onEvent(CharacterSheetUiEvent.DismissActionError) },
            modifier = Modifier.testTag("character_action_error_dismiss"),
          ) {
            Text(text = "Dismiss")
          }
        }
      }
    }

    StateHost(
      state = state.loadState,
      onRetry = { onEvent(CharacterSheetUiEvent.RetryObserve) },
      modifier = Modifier.fillMaxSize(),
    ) { content ->
      CharacterSheetLazyBody(
        content = content,
        onEvent = onEvent,
      )
    }
  }

  state.pendingDeleteBodyweight?.let { pending ->
    ConfirmationDialog(
      title = "Delete Bodyweight Entry?",
      body = "Remove ${pending.valueLabel} on ${pending.dateLabel}? Deleting a same-day check-in reverses its +20 XP reward.",
      confirmLabel = "Delete",
      dismissLabel = "Cancel",
      isDestructive = true,
      tagPrefix = "character_bw_delete_dialog",
      onConfirm = { onEvent(CharacterSheetUiEvent.ConfirmDeleteBodyweight) },
      onDismiss = { onEvent(CharacterSheetUiEvent.CancelDeleteBodyweight) },
    )
  }
}

@Composable
private fun CharacterSheetLazyBody(
  content: CharacterSheetContent,
  onEvent: (CharacterSheetUiEvent) -> Unit,
) {
  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("character_sheet_list"),
    contentPadding = PaddingValues(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item(key = "hero") {
      AthleteHeroSection(hero = content.athleteHero)
    }

    item(key = "muscle_grid") {
      MuscleSkillGridSection(
        muscles = content.muscleSkillGrid,
        onMuscleClick = { onEvent(CharacterSheetUiEvent.MuscleCardClicked(it.muscleId)) },
      )
    }

    item(key = "bw_header") {
      BodyweightSectionHeader(
        bodyweightEffLabel = content.bodyweightEffLabel,
        bodyweightEffSourceLabel = content.bodyweightEffSourceLabel,
        todayCheckinLogged = content.todayCheckinLogged,
        bodyweightError = content.bodyweightError,
        isEmpty = content.bodyweightItems.isEmpty() && !content.bodyweightLoadingMore,
        onLogClick = { onEvent(CharacterSheetUiEvent.LogBodyweightClicked) },
        onRetryClick = { onEvent(CharacterSheetUiEvent.RetryBodyweight) },
      )
    }

    items(items = content.bodyweightItems, key = { "bw_${it.id}" }) { row ->
      BodyweightRowItem(
        row = row,
        onEditClick = { onEvent(CharacterSheetUiEvent.EditBodyweightClicked(row.id)) },
        onDeleteRequest = { onEvent(CharacterSheetUiEvent.RequestDeleteBodyweight(row)) },
      )
    }

    if (content.bodyweightHasMore) {
      item(key = "bw_load_more") {
        LoadMoreFooterButton(
          tag = "character_bw_load_more",
          isLoading = content.bodyweightLoadingMore,
          onClick = { onEvent(CharacterSheetUiEvent.LoadMoreBodyweight) },
        )
      }
    }

    item(key = "ach_header") {
      AchievementsHeader(
        selectedFilter = content.achievementFilter,
        isEmpty = content.achievements.isEmpty(),
        onFilterSelect = { onEvent(CharacterSheetUiEvent.AchievementFilterSelected(it)) },
      )
    }

    items(items = content.achievements, key = { "ach_${it.id.name}" }) { row ->
      AchievementRowItem(row = row)
    }

    item(key = "ledger_header") {
      XpLedgerHeader(
        selectedBucket = content.ledgerBucketFilter,
        selectedSource = content.ledgerSourceFilter,
        ledgerError = content.ledgerError,
        isEmpty = content.ledgerItems.isEmpty() && !content.ledgerLoadingMore,
        onBucketSelect = { onEvent(CharacterSheetUiEvent.LedgerBucketFilterSelected(it)) },
        onSourceSelect = { onEvent(CharacterSheetUiEvent.LedgerSourceFilterSelected(it)) },
        onRetryClick = { onEvent(CharacterSheetUiEvent.RetryLedger) },
      )
    }

    items(items = content.ledgerItems, key = { "ledger_${it.id}" }) { row ->
      XpLedgerRowItem(
        row = row,
        onClick = { onEvent(CharacterSheetUiEvent.LedgerRowClicked(row)) },
      )
    }

    if (content.ledgerHasMore) {
      item(key = "ledger_load_more") {
        LoadMoreFooterButton(
          tag = "character_ledger_load_more",
          isLoading = content.ledgerLoadingMore,
          onClick = { onEvent(CharacterSheetUiEvent.LoadMoreLedger) },
        )
      }
    }

    item(key = "rewinds_header") {
      PastRewindsHeader(
        rewindsEmpty = content.archivedRewinds.isEmpty(),
        emptyRewindsMessage = content.emptyRewindsMessage,
      )
    }

    items(items = content.archivedRewinds, key = { "rewind_${it.seasonId.value}" }) { row ->
      PastRewindRowItem(
        row = row,
        onClick = { onEvent(CharacterSheetUiEvent.RewindClicked(row.seasonId)) },
      )
    }
  }
}
