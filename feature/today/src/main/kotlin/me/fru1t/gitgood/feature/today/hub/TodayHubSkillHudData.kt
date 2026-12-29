package me.fru1t.gitgood.feature.today.hub

import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.ui.components.MajorLiftingMuscle
import me.fru1t.gitgood.core.ui.components.shortLabel
import me.fru1t.gitgood.core.ui.displayName

internal enum class HudFocusMode {
  OVERVIEW,
  NONAGON,
  SKILL,
}

internal val LEFT_FLANK_MUSCLES = listOf(
  MajorMuscleGroup.CHEST,
  MajorMuscleGroup.SHOULDERS,
  MajorMuscleGroup.LEGS,
)

/** Target muscle or aggregated `Arms` group open inside TodayHub's inline skill HUD. */
internal sealed interface HudSelection {
  data class Single(val muscle: MajorMuscleGroup) : HudSelection
  data object Arms : HudSelection
}

internal fun HudSelection.displayLabel(node: MuscleNodeUi?): String = when (this) {
  HudSelection.Arms -> MajorLiftingMuscle.ARMS.displayName
  is HudSelection.Single -> node?.label ?: muscle.shortLabel
}

internal fun HudSelection.iconMuscle(): MajorMuscleGroup = when (this) {
  HudSelection.Arms -> MajorLiftingMuscle.ARMS.iconMuscle
  is HudSelection.Single -> muscle
}

internal fun HudSelection.selectedBodyMuscles(): Set<MajorMuscleGroup> = when (this) {
  HudSelection.Arms -> MajorLiftingMuscle.ARMS.memberMuscles.toSet()
  is HudSelection.Single -> setOf(muscle)
}

internal fun HudSelection.reticleAnchor(): MajorMuscleGroup = when (this) {
  HudSelection.Arms -> MajorLiftingMuscle.ARMS.iconMuscle
  is HudSelection.Single -> muscle
}

internal data class HudSubRegionEstimate(
  val subRegion: MuscleSubRegion,
  val targetPct: Int,
  val actualPct: Int,
  val isGap: Boolean = false,
) {
  val name: String get() = subRegion.displayName
  val isBonusOnly: Boolean get() = targetPct <= 0
}

internal fun subRegionEstimatesFor(group: MajorMuscleGroup): List<HudSubRegionEstimate> = when (group) {
  MajorMuscleGroup.CHEST -> listOf(
    HudSubRegionEstimate(MuscleSubRegion.MID_CHEST, 45, 51),
    HudSubRegionEstimate(MuscleSubRegion.UPPER_CHEST, 40, 31, isGap = true),
    HudSubRegionEstimate(MuscleSubRegion.LOWER_CHEST, 15, 18),
  )
  MajorMuscleGroup.BACK -> listOf(
    HudSubRegionEstimate(MuscleSubRegion.LATS, 40, 44),
    HudSubRegionEstimate(MuscleSubRegion.UPPER_BACK, 30, 29),
    HudSubRegionEstimate(MuscleSubRegion.TRAPS, 15, 14),
    HudSubRegionEstimate(MuscleSubRegion.LOWER_BACK, 15, 13),
  )
  MajorMuscleGroup.SHOULDERS -> listOf(
    HudSubRegionEstimate(MuscleSubRegion.SIDE_DELT, 45, 37, isGap = true),
    HudSubRegionEstimate(MuscleSubRegion.REAR_DELT, 35, 29),
    HudSubRegionEstimate(MuscleSubRegion.FRONT_DELT, 20, 34),
  )
  MajorMuscleGroup.LEGS -> listOf(
    HudSubRegionEstimate(MuscleSubRegion.QUADS, 35, 38),
    HudSubRegionEstimate(MuscleSubRegion.HAMSTRINGS, 25, 20, isGap = true),
    HudSubRegionEstimate(MuscleSubRegion.GLUTES, 25, 25),
    HudSubRegionEstimate(MuscleSubRegion.CALVES, 10, 9),
    HudSubRegionEstimate(MuscleSubRegion.ADDUCTORS, 5, 5),
    HudSubRegionEstimate(MuscleSubRegion.ABDUCTORS, 0, 3),
  )
  MajorMuscleGroup.BICEPS -> listOf(
    HudSubRegionEstimate(MuscleSubRegion.LONG_HEAD_BICEPS, 40, 42),
    HudSubRegionEstimate(MuscleSubRegion.SHORT_HEAD_BICEPS, 35, 34),
    HudSubRegionEstimate(MuscleSubRegion.BRACHIALIS, 25, 24),
  )
  MajorMuscleGroup.TRICEPS -> listOf(
    HudSubRegionEstimate(MuscleSubRegion.LONG_HEAD, 45, 40, isGap = true),
    HudSubRegionEstimate(MuscleSubRegion.LATERAL_HEAD, 35, 39),
    HudSubRegionEstimate(MuscleSubRegion.MEDIAL_HEAD, 20, 21),
  )
  MajorMuscleGroup.CORE -> listOf(
    HudSubRegionEstimate(MuscleSubRegion.UPPER_ABS, 40, 44),
    HudSubRegionEstimate(MuscleSubRegion.LOWER_ABS, 30, 26, isGap = true),
    HudSubRegionEstimate(MuscleSubRegion.OBLIQUES, 30, 30),
  )
  MajorMuscleGroup.FOREARMS -> listOf(
    HudSubRegionEstimate(MuscleSubRegion.BRACHIORADIALIS, 40, 42),
    HudSubRegionEstimate(MuscleSubRegion.WRIST_FLEXORS_GRIP, 40, 39),
    HudSubRegionEstimate(MuscleSubRegion.WRIST_EXTENSORS, 20, 19),
  )
  MajorMuscleGroup.CARDIO -> listOf(
    HudSubRegionEstimate(MuscleSubRegion.ZONE_2, 65, 68),
    HudSubRegionEstimate(MuscleSubRegion.ZONE_3_4, 25, 22),
    HudSubRegionEstimate(MuscleSubRegion.ZONE_5, 10, 10),
  )
}
