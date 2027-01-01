package me.fru1t.gitgood.feature.workout.swap

import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.SwapCandidate
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.deriveVariantChipLabel
import me.fru1t.gitgood.core.ui.displayLabel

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
    val entry = catalogById[cand.exerciseId]
    val unitClass = entry
      ?.activeVersion
      ?.measurementProfile
      ?.anchorUnitClass
      ?: AnchorUnitClass.MASS_KG
    val familyId = cand.familyId.ifBlank { entry?.family?.id.orEmpty() }
    val familyName = cand.familyName.ifBlank { entry?.family?.name.orEmpty() }
    val primaryMuscle = entry?.family?.primaryMuscle
      ?: entry?.activeVersion?.majorSubregionRatios?.primaryMuscleOrNull()
    val baseChip = if (familyName.isNotBlank()) {
      deriveVariantChipLabel(cand.canonicalName, familyName)
    } else {
      cand.canonicalName
    }
    val chipLabel = if (cand.defaultLoadMode == LoadMode.INDEPENDENT_PER_SIDE &&
      !baseChip.contains("1-", ignoreCase = true) &&
      !baseChip.contains("L/R", ignoreCase = true)
    ) {
      "$baseChip (L/R)"
    } else {
      baseChip
    }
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
      preferredSpeedUnit = entry?.exercise?.preferredSpeedUnit,
    )
    SwapCandidateRowUi(
      exerciseId = cand.exerciseId,
      canonicalName = cand.canonicalName,
      variantChipLabel = chipLabel,
      familyId = familyId,
      familyName = familyName,
      primaryMuscle = primaryMuscle,
      overlapPct = overlapPct,
      overlapLabel = "$overlapPct% Overlap",
      sameFamily = cand.sameFamily,
      sameSubRegion = cand.sameSubRegion,
      equipmentLabel = cand.equipmentType.displayLabel(),
      isHidden = cand.isHidden,
      predictionTier = target.predictionTier,
      targetPreviewLabel = previewLabel,
      isTier0NoBaseline = isTier0NoBaseline,
      activeInjuryFlag = cand.activeInjuryFlag,
      activeInjurySwapRecommended = cand.activeInjurySwapRecommended,
    )
  }

  fun groupCandidates(
    rows: List<SwapCandidateRowUi>,
  ): Pair<List<SwapCandidateRowUi>, List<SwapMuscleSectionUi>> {
    val sameFamily = rows.filter { it.sameFamily }
    val crossFamily = rows.filter { !it.sameFamily }
    val byMuscle = LinkedHashMap<MajorMuscleGroup?, MutableList<SwapCandidateRowUi>>()
    for (row in crossFamily) {
      byMuscle.getOrPut(row.primaryMuscle) { mutableListOf() }.add(row)
    }
    val sections = byMuscle.map { (muscle, muscleRows) ->
      val byFamily = LinkedHashMap<String, MutableList<SwapCandidateRowUi>>()
      for (r in muscleRows) {
        val key = r.familyId.ifBlank { "fam_${r.familyName.ifBlank { r.exerciseId }}" }
        byFamily.getOrPut(key) { mutableListOf() }.add(r)
      }
      val families = byFamily.map { (famId, famRows) ->
        SwapFamilyGroupUi(
          familyId = famId,
          familyName = famRows.first().familyName.ifBlank { "Other Variants" },
          primaryMuscle = muscle,
          variants = famRows,
        )
      }
      SwapMuscleSectionUi(
        muscle = muscle,
        label = muscle?.displayName ?: "Other",
        families = families,
      )
    }
    return sameFamily to sections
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
    preferredSpeedUnit: SpeedDisplayUnit? = null,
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
      UnitFormatters.formatAnchorByUnitClass(
        valueSi = anchor,
        unitClass = unitClass,
        unitSystem = unitSystem,
        preferredSpeedUnit = preferredSpeedUnit,
      )
    }
    return if (anchorText != null) {
      "Tier $tier · $anchorText × $reactiveText"
    } else {
      "Tier $tier · $reactiveText"
    }
  }
}
