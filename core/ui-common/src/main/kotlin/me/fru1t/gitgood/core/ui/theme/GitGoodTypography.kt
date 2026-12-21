package me.fru1t.gitgood.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Obsidian Forge typography scale (`DESIGN_TOKENS.md` §6).
 *
 * All numeric readouts (weights, reps, timers, levels, XP counters, and `[W][D][F]` pills)
 * should use the `mono*` tabular styles (`fontFeatureSettings = "tnum"`).
 */
@Immutable
data class GitGoodTypography(
  val displayLg: TextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Bold,
    fontSize = 28.sp,
    lineHeight = 32.sp,
    letterSpacing = (-0.56).sp,
  ),
  val titleLg: TextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Bold,
    fontSize = 20.sp,
    lineHeight = 26.sp,
    letterSpacing = (-0.30).sp,
  ),
  val titleMd: TextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.SemiBold,
    fontSize = 16.sp,
    lineHeight = 22.sp,
    letterSpacing = (-0.16).sp,
  ),
  val bodyMd: TextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Medium,
    fontSize = 14.sp,
    lineHeight = 20.sp,
    letterSpacing = 0.sp,
  ),
  val labelSm: TextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.SemiBold,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.24.sp,
  ),
  val micro: TextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Bold,
    fontSize = 10.sp,
    lineHeight = 14.sp,
    letterSpacing = 0.60.sp,
  ),
  val monoDisplayLg: TextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Bold,
    fontSize = 28.sp,
    lineHeight = 32.sp,
    letterSpacing = (-0.56).sp,
    fontFeatureSettings = TABULAR_NUMS,
  ),
  val monoTitleLg: TextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Bold,
    fontSize = 20.sp,
    lineHeight = 26.sp,
    letterSpacing = (-0.30).sp,
    fontFeatureSettings = TABULAR_NUMS,
  ),
  val monoTitleMd: TextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.SemiBold,
    fontSize = 16.sp,
    lineHeight = 22.sp,
    letterSpacing = (-0.16).sp,
    fontFeatureSettings = TABULAR_NUMS,
  ),
  val monoBodyMd: TextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Medium,
    fontSize = 14.sp,
    lineHeight = 20.sp,
    letterSpacing = 0.sp,
    fontFeatureSettings = TABULAR_NUMS,
  ),
  val monoLabelSm: TextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.SemiBold,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.24.sp,
    fontFeatureSettings = TABULAR_NUMS,
  ),
  val monoMicro: TextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Bold,
    fontSize = 10.sp,
    lineHeight = 14.sp,
    letterSpacing = 0.60.sp,
    fontFeatureSettings = TABULAR_NUMS,
  ),
) {
  /** Maps Obsidian Forge typography roles onto Material 3 [Typography]. */
  fun toMaterialTypography(): Typography = Typography(
    displaySmall = displayLg,
    headlineMedium = displayLg,
    headlineSmall = titleLg,
    titleLarge = titleLg,
    titleMedium = titleMd,
    titleSmall = labelSm,
    bodyLarge = bodyMd,
    bodyMedium = bodyMd,
    bodySmall = labelSm,
    labelLarge = titleMd,
    labelMedium = labelSm,
    labelSmall = micro,
  )

  companion object {
    const val TABULAR_NUMS: String = "tnum"
  }
}

val ObsidianForgeTypography: GitGoodTypography = GitGoodTypography()

val LocalGitGoodTypography = staticCompositionLocalOf { ObsidianForgeTypography }
