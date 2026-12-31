package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.BringIntoViewSpec
import kotlin.math.abs
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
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
      Text(text = "EST. TIME", style = typography.monoLabelSm, color = colors.inkSecondary)
      Text(
        text = content.estimatedTimeLabel,
        style = typography.monoTitleMd.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
        color = colors.inkPrimary,
        maxLines = 1,
        modifier = Modifier.testTag("template_builder_footer_est_time"),
      )
    },
    middleColumn = {
      Text(text = "TOTAL REST", style = typography.monoLabelSm, color = colors.inkSecondary)
      Text(
        text = content.totalRestTimeLabel,
        style = typography.monoTitleMd.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
        color = colors.inkSecondary,
        maxLines = 1,
        modifier = Modifier.testTag("template_builder_footer_total_rest"),
      )
    },
    rightColumn = {
      Text(text = "SETTINGS", style = typography.monoLabelSm, color = colors.inkSecondary)
      Text(
        text = content.name.ifBlank { "Tap to set name" },
        style = typography.monoTitleMd,
        color = if (content.name.isBlank()) colors.xpHi else colors.inkPrimary,
        maxLines = 1,
        modifier = Modifier
          .basicMarquee(
            iterations = Int.MAX_VALUE,
            initialDelayMillis = 3_000,
            repeatDelayMillis = 3_000,
            velocity = 30.dp,
          )
          .testTag("template_builder_footer_name"),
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
  focusAndSelectName: Boolean,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
  initialShowSubRegions: Boolean = false,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var showSubRegions by rememberSaveable(initialShowSubRegions) { mutableStateOf(initialShowSubRegions) }
  val drawerScrollState = rememberScrollState()
  val keyboardController = LocalSoftwareKeyboardController.current
  val nameFocusRequester = remember { FocusRequester() }
  var nameFieldValue by remember {
    mutableStateOf(
      TextFieldValue(
        text = content.name,
        selection = TextRange(content.name.length),
      ),
    )
  }

  LaunchedEffect(content.name) {
    if (nameFieldValue.text != content.name) {
      nameFieldValue = TextFieldValue(
        text = content.name,
        selection = TextRange(content.name.length),
      )
    }
  }

  LaunchedEffect(focusAndSelectName) {
    if (focusAndSelectName || content.name.isBlank()) {
      nameFocusRequester.requestFocus()
      keyboardController?.show()
      if (focusAndSelectName && nameFieldValue.text.isNotEmpty()) {
        nameFieldValue = nameFieldValue.copy(selection = TextRange(0, nameFieldValue.text.length))
      }
      withFrameNanos { }
      keyboardController?.show()
      if (focusAndSelectName && nameFieldValue.text.isNotEmpty()) {
        nameFieldValue = nameFieldValue.copy(selection = TextRange(0, nameFieldValue.text.length))
      }
    }
  }

  ModalScrimScaffold(
    title = "Workout Settings",
    onDismiss = { onEvent(TemplateBuilderUiEvent.CloseSettingsDrawer) },
    dismissBehavior = ScrimDismissBehavior.SAVE,
    bodyScrollState = drawerScrollState,
    modifier = modifier.testTag("template_builder_settings_drawer"),
    footer = null,
  ) {
    OutlinedTextField(
      value = nameFieldValue,
      onValueChange = { incoming ->
        val textChanged = incoming.text != nameFieldValue.text
        nameFieldValue = incoming
        if (textChanged) {
          onEvent(TemplateBuilderUiEvent.NameChanged(incoming.text))
        }
      },
      label = { Text(text = "Workout Name") },
      singleLine = true,
      isError = content.nameError != null,
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
      keyboardActions = KeyboardActions(
        onDone = { onEvent(TemplateBuilderUiEvent.CloseSettingsDrawer) },
      ),
      shape = RoundedCornerShape(GitGoodRadii.md),
      textStyle = typography.bodyMd,
      colors = templateBuilderFieldColors(),
      modifier = Modifier
        .fillMaxWidth()
        .focusRequester(nameFocusRequester)
        .testTag("template_builder_name_input"),
    )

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

@OptIn(ExperimentalFoundationApi::class)
internal class FloatingFooterBringIntoViewSpec(
  private val bottomClearancePx: Float,
) : BringIntoViewSpec {
  override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
    val safeBottom = (containerSize - bottomClearancePx).coerceAtLeast(1f)
    val trailingEdge = offset + size
    return when {
      offset >= 0f && trailingEdge <= safeBottom -> 0f
      offset < 0f && trailingEdge > safeBottom -> 0f
      abs(offset) < abs(trailingEdge - safeBottom) -> offset
      else -> trailingEdge - safeBottom
    }
  }
}
