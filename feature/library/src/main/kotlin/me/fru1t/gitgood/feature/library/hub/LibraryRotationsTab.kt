package me.fru1t.gitgood.feature.library.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.NoActiveRotationCard
import me.fru1t.gitgood.core.ui.components.ObsidianActionButton
import me.fru1t.gitgood.core.ui.components.ObsidianActionButtonDefaults
import me.fru1t.gitgood.core.ui.components.ObsidianButtonSize
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Rotations tab inside the unified Library hub (`View 13`), with inactive rotations expanded by default. */
@Composable
internal fun LibraryRotationsTab(
  content: LibraryHubContent,
  isSubmitting: Boolean,
  collapsedBranchIds: Set<String>,
  onToggleCollapse: (String) -> Unit,
  onEvent: (LibraryHubUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .testTag("library_rotations_tab"),
    contentPadding = PaddingValues(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item(key = "rotations_actions") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ObsidianActionButton(
          label = "New Rotation",
          onClick = { onEvent(LibraryHubUiEvent.CreateRotationClicked) },
          size = ObsidianButtonSize.CARD,
          colors = ObsidianActionButtonDefaults.primary(
            containerColor = colors.commit,
            contentColor = colors.inkInverse,
          ),
          leadingIcon = GitGoodIconType.ADD,
          modifier = Modifier
            .weight(1f)
            .testTag("library_create_rotation_button"),
        )
        ObsidianActionButton(
          label = "AI Architect",
          onClick = { onEvent(LibraryHubUiEvent.AiArchitectClicked) },
          size = ObsidianButtonSize.CARD,
          colors = ObsidianActionButtonDefaults.softAccent(),
          leadingIcon = GitGoodIconType.SPARKLE,
          modifier = Modifier
            .weight(1f)
            .testTag("library_ai_architect_button"),
        )
      }
    }

    item(key = "active_rotation") {
      val active = content.activeRotation
      if (active != null) {
        ActiveLibraryRotationCard(
          active = active,
          expanded = active.branchId !in collapsedBranchIds,
          hasActiveDraft = content.hasActiveDraft,
          isSubmitting = isSubmitting,
          onToggleExpand = { onToggleCollapse(active.branchId) },
          onEvent = onEvent,
        )
      } else {
        NoActiveRotationCard(
          hasAnyRotations = content.inactiveRotations.isNotEmpty(),
          cardTestTag = "library_no_rotations_card",
          bodyTestTag = "library_no_rotations_body",
        )
      }
    }

    if (content.inactiveRotations.isNotEmpty()) {
      item(key = "inactive_rotations_divider") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          HorizontalDivider(modifier = Modifier.weight(1f), color = colors.borderStrong)
          Text(
            text = "OTHER ROTATIONS (${content.inactiveRotations.size})",
            style = typography.monoLabelSm,
            color = colors.inkMuted,
          )
          HorizontalDivider(modifier = Modifier.weight(1f), color = colors.borderStrong)
        }
      }

      items(content.inactiveRotations, key = { "inactive_${it.branchId}" }) { rotation ->
        InactiveLibraryRotationCard(
          rotation = rotation,
          expanded = rotation.branchId !in collapsedBranchIds,
          hasActiveDraft = content.hasActiveDraft,
          isSubmitting = isSubmitting,
          onToggleExpand = { onToggleCollapse(rotation.branchId) },
          onEvent = onEvent,
        )
      }
    }
  }
}
