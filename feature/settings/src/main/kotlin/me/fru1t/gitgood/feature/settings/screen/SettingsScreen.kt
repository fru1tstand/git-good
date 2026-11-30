package me.fru1t.gitgood.feature.settings.screen

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.settings.contract.NotificationPermissionStatus
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEffect
import me.fru1t.gitgood.feature.settings.contract.SettingsUiEvent
import me.fru1t.gitgood.feature.settings.contract.SettingsUiState
import me.fru1t.gitgood.feature.settings.viewmodel.SettingsViewModel

@Composable
fun SettingsRoute(
  onNavigate: (NavRoute) -> Unit,
  onRestartAtTodayHub: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: SettingsViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    val status = if (granted) {
      NotificationPermissionStatus.GRANTED
    } else {
      NotificationPermissionStatus.DENIED
    }
    viewModel.onEvent(SettingsUiEvent.NotificationPermissionUpdated(status))
  }

  val exportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json"),
  ) { uri ->
    if (uri != null) {
      viewModel.onEvent(SettingsUiEvent.ExportDestinationSelected(uri.toString()))
    } else {
      viewModel.onEvent(SettingsUiEvent.SafPickerCancelled)
    }
  }

  val importLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      viewModel.onEvent(SettingsUiEvent.ImportSourceSelected(uri.toString()))
    } else {
      viewModel.onEvent(SettingsUiEvent.SafPickerCancelled)
    }
  }

  DisposableEffect(lifecycleOwner, context) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_START) {
        viewModel.onEvent(
          SettingsUiEvent.NotificationPermissionUpdated(resolveNotificationStatus(context)),
        )
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(viewModel, context) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is SettingsUiEffect.LaunchExportDocumentPicker -> {
          exportLauncher.launch(effect.suggestedFilename)
        }
        SettingsUiEffect.LaunchImportDocumentPicker -> {
          importLauncher.launch(arrayOf("application/json", "*/*"))
        }
        SettingsUiEffect.RequestNotificationPermission -> {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          } else {
            viewModel.onEvent(
              SettingsUiEvent.NotificationPermissionUpdated(NotificationPermissionStatus.NOT_REQUIRED),
            )
          }
        }
        SettingsUiEffect.NavigateToFitNotesImport -> {
          onNavigate(NavRoute.FitNotesImportWizard)
        }
        SettingsUiEffect.RestartAtTodayHub -> onRestartAtTodayHub()
      }
    }
  }

  SettingsContentView(
    state = state,
    onEvent = viewModel::onEvent,
    onNavigateBack = onNavigateBack,
    modifier = modifier,
  )
}

@Composable
fun SettingsContentView(
  state: SettingsUiState,
  onEvent: (SettingsUiEvent) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxSize()
      .testTag("settings_root"),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Settings",
          modifier = Modifier.testTag("settings_title"),
        )
        TextButton(
          onClick = onNavigateBack,
          modifier = Modifier.testTag("settings_back_button"),
        ) {
          Text(text = "Back")
        }
      }
      HorizontalDivider()

      StateHost(
        state = state.loadState,
        onRetry = { onEvent(SettingsUiEvent.RetryLoad) },
        modifier = Modifier.weight(1f).fillMaxWidth(),
      ) { content ->
        SettingsSectionsList(
          content = content,
          onEvent = onEvent,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }

    val successContent = (state.loadState as? UiLoadState.Success)?.data
    if (successContent != null) {
      SettingsModalHost(content = successContent, onEvent = onEvent)
    }
  }
}

private fun resolveNotificationStatus(context: Context): NotificationPermissionStatus {
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
    return NotificationPermissionStatus.NOT_REQUIRED
  }
  val granted = ContextCompat.checkSelfPermission(
    context,
    Manifest.permission.POST_NOTIFICATIONS,
  ) == PackageManager.PERMISSION_GRANTED
  return if (granted) NotificationPermissionStatus.GRANTED else NotificationPermissionStatus.DENIED
}
