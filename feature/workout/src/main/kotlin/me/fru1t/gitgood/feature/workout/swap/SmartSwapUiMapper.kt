package me.fru1t.gitgood.feature.workout.swap

import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.SwapCandidate
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters

internal data class SwapDraftContext(
  val sourceExerciseName: String,
  val remainingUncompletedSetsCount: Int,
  val inheritsSupersetGroup: Boolean,
)

internal object SmartSwapUiMapper {

  fun resolveDraftContext(
    draftAgg: DraftAggregate?,
    draftSetId: String,
    catalogById: Map<String, ExerciseWithActiveVersion>,
  ): SwapDraftContext {
    if (draftAgg == null) {
      return SwapDraftContext(
        sourceExerciseName = "",
        remainingUncompletedSetsCount = 0,
        inheritsSupersetGroup = false,
      )
    }
    for (sectionAgg in draftAgg.sections) {
      for (exAgg in sectionAgg.exercises) {
        if (exAgg.sets.any { it.id == draftSetId }) {
          val sourceName = catalogById[exAgg.exercise.exerciseId]?.exercise?.canonicalName
            ?: exAgg.exercise.customSectionTitle
            ?: exAgg.exercise.exerciseId
          return SwapDraftContext(
            sourceExerciseName = sourceName,
            remainingUncompletedSetsCount = exAgg.sets.count { !it.isCompleted },
            inheritsSupersetGroup = sectionAgg.section.isSupersetGroup,
          )
        }
      }
    }
    return SwapDraftContext(
      sourceExerciseName = "",
      remainingUncompletedSetsCount = 0,
      inheritsSupersetGroup = false,
    )
  }

  fun mapCandidates(
    candidates: List<SwapCandidate>,
    catalogById: Map<String, ExerciseWithActiveVersion>,
    unitSystem: UnitSystem,
  ): List<SwapCandidateRowUi> = candidates.map { cand ->
    val unitClass = catalogById[cand.exerciseId]
      ?.activeVersion
      ?.measurementProfile
      ?.anchorUnitClass
      ?: AnchorUnitClass.MASS_KG
    val overlapPct = cand.overlapScorePct.roundToInt().coerceIn(0, 100)
    val target = cand.predictedTarget
    val isTier0NoBaseline = target.predictionTier == 0 && target.predictedAnchor == null
    val previewLabel = formatTargetPreview(
      tier = target.predictionTier,
      predictedAnchor = target.predictedAnchor,
      predictedReactive = target.predictedReactive,
      isReactiveInfinity = target.isReactiveInfinity,
      isTier0NoBaseline = isTier0NoBaseline,
      unitClass = unitClass,
      unitSystem = unitSystem,
    )
    SwapCandidateRowUi(
      exerciseId = cand.exerciseId,
      canonicalName = cand.canonicalName,
      overlapPct = overlapPct,
      overlapLabel = "$overlapPct% Overlap",
      sameFamily = cand.sameFamily,
      sameSubRegion = cand.sameSubRegion,
      equipmentLabel = formatEnumLabel(cand.equipmentType.name),
      isHidden = cand.isHidden,
      predictionTier = target.predictionTier,
      targetPreviewLabel = previewLabel,
      isTier0NoBaseline = isTier0NoBaseline,
      activeInjuryFlag = cand.activeInjuryFlag,
      activeInjurySwapRecommended = cand.activeInjurySwapRecommended,
    )
  }

  fun formatEnumLabel(raw: String): String =
    raw.lowercase()
      .split('_')
      .joinToString(" ") { part ->
        part.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
      }

  fun formatError(error: AppError): String = when (error) {
    is AppError.ValidationError -> "${error.field}: ${error.reason}"
    is AppError.InvariantBlocked -> error.reason
    is AppError.NotFound -> "${error.entity} not found"
    else -> "Unable to complete exercise swap."
  }

  private fun formatTargetPreview(
    tier: Int,
    predictedAnchor: Double?,
    predictedReactive: Int?,
    isReactiveInfinity: Boolean,
    isTier0NoBaseline: Boolean,
    unitClass: AnchorUnitClass,
    unitSystem: UnitSystem,
  ): String {
    if (isTier0NoBaseline) {
      return "Tier 0 · No baseline yet"
    }
    val reactiveText = when {
      isReactiveInfinity -> "∞"
      predictedReactive != null -> "$predictedReactive"
      else -> "—"
    }
    val anchorText = predictedAnchor?.let { anchor ->
      when (unitClass) {
        AnchorUnitClass.MASS_KG -> UnitFormatters.formatWeight(anchor, unitSystem)
        AnchorUnitClass.DISTANCE_M -> UnitFormatters.formatDistance(anchor, unitSystem)
        AnchorUnitClass.DURATION_S -> UnitFormatters.formatDuration(anchor.roundToInt())
        AnchorUnitClass.PRESSURE_PSI -> "${anchor.roundToInt()} psi"
        AnchorUnitClass.MACHINE_LEVEL -> "Level ${anchor.roundToInt()}"
        AnchorUnitClass.SPEED_MPS -> String.format(java.util.Locale.US, "%.1f m/s", anchor)
        AnchorUnitClass.INCLINE_PCT -> String.format(java.util.Locale.US, "%.1f%%", anchor)
        AnchorUnitClass.REPS_COUNT -> "${anchor.roundToInt()} reps"
      }
    }
    return if (anchorText != null) {
      "Tier $tier · $anchorText × $reactiveText"
    } else {
      "Tier $tier · $reactiveText"
    }
  }
}
