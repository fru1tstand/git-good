package me.fru1t.gitgood.feature.settings.screen

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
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
  var permissionRequestedOnce by rememberSaveable { mutableStateOf(false) }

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
            val activity = context.findActivity()
            val shouldShowRationale = activity != null &&
              ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.POST_NOTIFICATIONS,
              )
            if (permissionRequestedOnce && activity != null && !shouldShowRationale) {
              openAppNotificationSettings(context)
            } else {
              permissionRequestedOnce = true
              permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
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
      .background(GitGoodTheme.colors.canvas)
      .testTag("settings_root"),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      GitGoodTopHeader(
        title = "Settings",
        onBackClick = onNavigateBack,
        backButtonTestTag = "settings_back_button",
        titleTestTag = "settings_title",
      )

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

private tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

private fun openAppNotificationSettings(context: Context) {
  val notificationIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  }
  val launched = runCatching { context.startActivity(notificationIntent) }.isSuccess
  if (!launched) {
    val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
      data = Uri.fromParts("package", context.packageName, null)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(appDetailsIntent) }
  }
}
