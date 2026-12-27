package me.fru1t.gitgood.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Canonical Obsidian Forge corner radii (`DESIGN_TOKENS.md` §7). */
object GitGoodRadii {
  val xs: Dp = 6.dp
  val sm: Dp = 10.dp
  val md: Dp = 14.dp
  val lg: Dp = 20.dp
  val full: Dp = 9999.dp
}

/** Canonical Obsidian Forge 4/8dp spacing scale (`DESIGN_TOKENS.md` §7). */
object GitGoodSpacing {
  val xxs: Dp = 4.dp
  val xs: Dp = 8.dp
  val sm: Dp = 12.dp
  val md: Dp = 16.dp
  val lg: Dp = 20.dp
  val xl: Dp = 24.dp
  val xxl: Dp = 32.dp

  /** Canonical near edge-to-edge horizontal screen padding (`8.dp`), matching TemplatePicker. */
  val screenHorizontal: Dp = xs
}

val ObsidianDarkColorScheme: ColorScheme = darkColorScheme(
  primary = ObsidianForgeColors.xp,
  onPrimary = ObsidianForgeColors.inkInverse,
  primaryContainer = ObsidianForgeColors.elevated,
  onPrimaryContainer = ObsidianForgeColors.inkPrimary,
  secondary = ObsidianForgeColors.commit,
  onSecondary = ObsidianForgeColors.inkInverse,
  secondaryContainer = ObsidianForgeColors.interactive,
  onSecondaryContainer = ObsidianForgeColors.inkPrimary,
  tertiary = ObsidianForgeColors.legendary,
  onTertiary = ObsidianForgeColors.inkInverse,
  tertiaryContainer = ObsidianForgeColors.elevated,
  onTertiaryContainer = ObsidianForgeColors.legendaryHi,
  background = ObsidianForgeColors.canvas,
  onBackground = ObsidianForgeColors.inkPrimary,
  surface = ObsidianForgeColors.card,
  onSurface = ObsidianForgeColors.inkPrimary,
  surfaceVariant = ObsidianForgeColors.elevated,
  onSurfaceVariant = ObsidianForgeColors.inkSecondary,
  surfaceContainerLowest = ObsidianForgeColors.canvas,
  surfaceContainerLow = ObsidianForgeColors.completed,
  surfaceContainer = ObsidianForgeColors.card,
  surfaceContainerHigh = ObsidianForgeColors.elevated,
  surfaceContainerHighest = ObsidianForgeColors.interactive,
  outline = ObsidianForgeColors.border,
  outlineVariant = ObsidianForgeColors.borderStrong,
  error = ObsidianForgeColors.destructive,
  onError = ObsidianForgeColors.inkPrimary,
  errorContainer = ObsidianForgeColors.roughDaySurface,
  onErrorContainer = ObsidianForgeColors.destructive,
  scrim = ObsidianForgeColors.scrim,
)

/** Convenience accessors for the active Obsidian Forge theme tokens. */
object GitGoodTheme {
  val colors: GitGoodColors
    @Composable
    @ReadOnlyComposable
    get() = LocalGitGoodColors.current

  val typography: GitGoodTypography
    @Composable
    @ReadOnlyComposable
    get() = LocalGitGoodTypography.current
}

/** Dark-only Obsidian Forge theme wrapping Material 3 and Git Good composition locals. */
@Composable
fun GitGoodTheme(
  content: @Composable () -> Unit,
) {
  CompositionLocalProvider(
    LocalGitGoodColors provides ObsidianForgeColors,
    LocalGitGoodTypography provides ObsidianForgeTypography,
  ) {
    MaterialTheme(
      colorScheme = ObsidianDarkColorScheme,
      typography = ObsidianForgeTypography.toMaterialTypography(),
      content = content,
    )
  }
}
