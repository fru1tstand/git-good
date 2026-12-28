package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.components.HoloDeckTabBar
import me.fru1t.gitgood.core.ui.components.HoloDeckTabItem
import me.fru1t.gitgood.core.ui.components.PinnedThreeColumnFooterBar
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun TemplateBuilderFooterBar(
  content: TemplateBuilderContent,
  isDrawerOpen: Boolean,
  onOpenDrawer: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  PinnedThreeColumnFooterBar(
    onBarClick = onOpenDrawer,
    modifier = modifier,
    barModifier = Modifier.testTag("template_builder_footer_bar"),
    borderColor = if (isDrawerOpen) colors.xp else colors.borderStrong,
    leftColumn = {
      Text(text = "EST. TIME", style = typography.monoMicro, color = colors.inkSecondary)
      Text(
        text = content.estimatedTimeLabel,
        style = typography.monoTitleMd,
        color = colors.inkPrimary,
        maxLines = 1,
        modifier = Modifier.testTag("template_builder_footer_est_time"),
      )
    },
    middleColumn = {
      Text(text = "TOTAL REST", style = typography.monoMicro, color = colors.inkSecondary)
      Text(
        text = content.totalRestTimeLabel,
        style = typography.monoTitleMd,
        color = colors.inkSecondary,
        maxLines = 1,
        modifier = Modifier.testTag("template_builder_footer_total_rest"),
      )
    },
    rightColumn = {
      Text(text = "SETTINGS", style = typography.monoMicro, color = colors.inkSecondary)
      Text(
        text = content.name.ifBlank { "Tap to set name" },
        style = typography.monoBodyMd,
        color = if (content.name.isBlank()) colors.xpHi else colors.inkPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("template_builder_footer_name"),
      )
    },
  )
}

@Composable
internal fun templateBuilderFieldColors() = OutlinedTextFieldDefaults.colors(
  focusedBorderColor = GitGoodTheme.colors.xp,
  unfocusedBorderColor = GitGoodTheme.colors.borderStrong,
  errorBorderColor = GitGoodTheme.colors.destructive,
  focusedContainerColor = GitGoodTheme.colors.card,
  unfocusedContainerColor = GitGoodTheme.colors.card,
  focusedTextColor = GitGoodTheme.colors.inkPrimary,
  unfocusedTextColor = GitGoodTheme.colors.inkPrimary,
  focusedLabelColor = GitGoodTheme.colors.xp,
  unfocusedLabelColor = GitGoodTheme.colors.inkSecondary,
  cursorColor = GitGoodTheme.colors.xp,
)

@Composable
internal fun TemplateBuilderFooterDrawer(
  content: TemplateBuilderContent,
  activeTab: TemplateBalanceTab,
  isSubmitting: Boolean,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var showSubRegions by rememberSaveable { mutableStateOf(false) }

  ModalScrimScaffold(
    title = "Workout Settings",
    onDismiss = { onEvent(TemplateBuilderUiEvent.CloseSettingsDrawer) },
    modifier = modifier.testTag("template_builder_settings_drawer"),
    footer = {
      Button(
        onClick = { onEvent(TemplateBuilderUiEvent.SaveClicked) },
        enabled = content.isSaveEnabled,
        shape = RoundedCornerShape(GitGoodRadii.md),
        colors = ButtonDefaults.buttonColors(
          containerColor = colors.commit,
          contentColor = colors.inkInverse,
          disabledContainerColor = colors.interactive,
          disabledContentColor = colors.inkMuted,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .defaultMinSize(minHeight = 46.dp)
          .testTag("template_builder_save_button"),
      ) {
        Text(
          text = if (isSubmitting) "Saving…" else "Save Workout",
          style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
        )
      }
    },
  ) {
    OutlinedTextField(
      value = content.name,
      onValueChange = { onEvent(TemplateBuilderUiEvent.NameChanged(it)) },
      label = { Text(text = "Workout Name") },
      singleLine = true,
      isError = content.nameError != null,
      shape = RoundedCornerShape(GitGoodRadii.md),
      textStyle = typography.bodyMd,
      colors = templateBuilderFieldColors(),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("template_builder_name_input"),
    )

    val validationSummary = content.validationErrorSummary
    if (validationSummary != null) {
      Text(
        text = validationSummary,
        style = typography.labelSm,
        color = colors.destructive,
        modifier = Modifier.testTag("template_builder_validation_summary"),
      )
    }

    val tabs = listOf(
      HoloDeckTabItem(
        id = TemplateBalanceTab.WORKOUT.name,
        label = "Workout",
        accent = colors.xp,
        testTag = "template_builder_tab_workout",
      ),
      HoloDeckTabItem(
        id = TemplateBalanceTab.ROTATION.name,
        label = "Rotation",
        accent = colors.commit,
        testTag = "template_builder_tab_rotation",
      ),
    )
    HoloDeckTabBar(
      tabs = tabs,
      selectedTabId = activeTab.name,
      onSelectTab = { id -> onEvent(TemplateBuilderUiEvent.SelectBalanceTab(TemplateBalanceTab.valueOf(id))) },
      compact = true,
      modifier = Modifier.testTag("template_builder_balance_tabs"),
    )

    when (activeTab) {
      TemplateBalanceTab.WORKOUT -> WorkoutBalanceTabContent(
        content = content,
        showSubRegions = showSubRegions,
        onToggleSubRegions = { showSubRegions = !showSubRegions },
      )
      TemplateBalanceTab.ROTATION -> RotationBalanceTabContent(
        content = content,
        showSubRegions = showSubRegions,
        onToggleSubRegions = { showSubRegions = !showSubRegions },
      )
    }
  }
}
