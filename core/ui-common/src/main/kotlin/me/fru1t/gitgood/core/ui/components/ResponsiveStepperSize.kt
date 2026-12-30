package me.fru1t.gitgood.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Breakpoint-consistent square stepper button size for folded (`< 360dp`) vs standard phone
 * (`>= 360dp`) layouts.
 */
fun responsiveSquareStepperSize(availableWidth: Dp): Dp =
  if (availableWidth < 360.dp) 38.dp else 44.dp

/** Reads `LocalConfiguration.current.screenWidthDp` to resolve [responsiveSquareStepperSize]. */
@Composable
fun rememberResponsiveSquareStepperSize(): Dp =
  responsiveSquareStepperSize(LocalConfiguration.current.screenWidthDp.dp)
