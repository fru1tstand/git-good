package me.fru1t.gitgood.core.domain.workout

import kotlin.math.min
import kotlin.math.pow
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.prediction.PredictionMath

internal data class PrBaselineRecord(
  val effectiveAnchorSi: Double,
  val reactiveCount: Int,
)

/**
 * Pure canonical-SI Personal Record evaluator (`0.25 kg` PR epsilon for `MASS_KG`).
 * Unilateral sets require `min(L, R)`. Exact-rep PRs remain eligible for `R > 30`,
 * while `ESTIMATED_MAX` applies strictly to `R in 1..30`.
 */
internal object PrEvaluationHelper {

  /**
   * Stateful sequential tracker for ordered sets within a draft exercise, keyed by
   * `(exerciseId, pinnedTupleKey)` so swapped sets never leak projected baselines across exercises.
   * Actual completed sets compare only against prior actual sets; uncompleted planned sets compare
   * against prior actual + prior planned PR-eligible sets so identical targets don't duplicate PR pills.
   */
  internal class DraftExercisePrTracker {
    private val completedBaselinesByKey = HashMap<Pair<String, String>, MutableList<PrBaselineRecord>>()
    private val projectedBaselinesByKey = HashMap<Pair<String, String>, MutableList<PrBaselineRecord>>()

    fun evaluateAndTrack(
      set: DraftSet,
      setExerciseId: String,
      effectiveSi: Double,
      anchorUnitClass: AnchorUnitClass,
      bodyweightFraction: Double,
      historyBaselines: List<PrBaselineRecord>,
      ke: Double,
      isCutShort: Boolean,
    ): Set<PrType> {
      val key = setExerciseId to set.pinnedTupleKey
      val priorSameSession = if (set.isCompleted) {
        completedBaselinesByKey[key].orEmpty()
      } else {
        projectedBaselinesByKey[key].orEmpty()
      }
      val prTypes = evaluateDraftSetPrTypes(
        set = set,
        effectiveSi = effectiveSi,
        anchorUnitClass = anchorUnitClass,
        bodyweightFraction = bodyweightFraction,
        priorBaselines = historyBaselines + priorSameSession,
        ke = ke,
        isCutShort = isCutShort,
      )
      if (set.attributes.isEligibleForPr && !isCutShort) {
        if (set.isCompleted) {
          val effR = if (set.isUnilateralSplit && set.actualReactiveLeft != null && set.actualReactiveRight != null) {
            min(set.actualReactiveLeft!!, set.actualReactiveRight!!)
          } else {
            set.actualReactive ?: 0
          }
          if (effR > 0) {
            val record = PrBaselineRecord(effectiveSi, effR)
            completedBaselinesByKey.getOrPut(key) { ArrayList() }.add(record)
            projectedBaselinesByKey.getOrPut(key) { ArrayList() }.add(record)
          }
        } else if (set.plannedAnchor != null || bodyweightFraction > 0.0) {
          val effR = if (set.isUnilateralSplit && set.plannedReactiveLeft != null && set.plannedReactiveRight != null) {
            min(set.plannedReactiveLeft!!, set.plannedReactiveRight!!)
          } else {
            set.plannedReactive ?: 0
          }
          if (effR > 0) {
            projectedBaselinesByKey.getOrPut(key) { ArrayList() }.add(PrBaselineRecord(effectiveSi, effR))
          }
        }
      }
      return prTypes
    }
  }

  fun evaluatePrFlags(
    candidateEffectiveSi: Double,
    candidateReactive: Int,
    isUnilateralSplit: Boolean,
    leftReactive: Int?,
    rightReactive: Int?,
    anchorUnitClass: AnchorUnitClass,
    priorBaselines: List<PrBaselineRecord>,
    ke: Double,
    isEligibleByAttribute: Boolean,
    isCutShort: Boolean,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Set<PrType> {
    if (!isEligibleByAttribute || isCutShort) return emptySet()
    val effectiveR = if (isUnilateralSplit && leftReactive != null && rightReactive != null) {
      min(leftReactive, rightReactive)
    } else {
      candidateReactive
    }
    if (effectiveR <= 0 || priorBaselines.isEmpty()) return emptySet()

    val epsilon = if (anchorUnitClass == AnchorUnitClass.MASS_KG) config.prEpsilonKg else 1e-6
    val safeKe = PredictionMath.safeDecayExponent(ke)
    val result = LinkedHashSet<PrType>()

    val bestAtOrAboveR = priorBaselines.filter { it.reactiveCount >= effectiveR }
      .maxOfOrNull { it.effectiveAnchorSi }
    if (bestAtOrAboveR != null && SiConversions.isStrictlyBetter(candidateEffectiveSi, bestAtOrAboveR, epsilon)) {
      result.add(PrType.ANCHOR_AT_REACTIVE)
    }

    val isDominatedForReps = priorBaselines.any {
      SiConversions.isAtLeast(it.effectiveAnchorSi, candidateEffectiveSi, epsilon) &&
        it.reactiveCount >= effectiveR
    }
    val beatsPriorAtOrBelowAnchor = priorBaselines.any {
      SiConversions.isAtLeast(candidateEffectiveSi, it.effectiveAnchorSi, epsilon) &&
        effectiveR > it.reactiveCount
    }
    if (!isDominatedForReps && beatsPriorAtOrBelowAnchor) {
      result.add(PrType.REACTIVE_AT_ANCHOR)
    }

    if (effectiveR <= config.maxEffectiveReps && candidateEffectiveSi > 0.0) {
      val candA1 = candidateEffectiveSi * effectiveR.toDouble().pow(safeKe)
      val priorBestA1 = priorBaselines
        .filter { it.reactiveCount in 1..config.maxEffectiveReps && it.effectiveAnchorSi > 0.0 }
        .maxOfOrNull { it.effectiveAnchorSi * it.reactiveCount.toDouble().pow(safeKe) }
      if (priorBestA1 != null && SiConversions.isStrictlyBetter(candA1, priorBestA1, epsilon)) {
        result.add(PrType.ESTIMATED_MAX)
      }
    }

    return result
  }

  fun evaluateDraftSetPrTypes(
    set: DraftSet,
    effectiveSi: Double,
    anchorUnitClass: AnchorUnitClass,
    bodyweightFraction: Double,
    priorBaselines: List<PrBaselineRecord>,
    ke: Double,
    isCutShort: Boolean,
  ): Set<PrType> {
    if (set.isCompleted) {
      return evaluatePrFlags(
        candidateEffectiveSi = effectiveSi,
        candidateReactive = set.actualReactive ?: 0,
        isUnilateralSplit = set.isUnilateralSplit,
        leftReactive = set.actualReactiveLeft,
        rightReactive = set.actualReactiveRight,
        anchorUnitClass = anchorUnitClass,
        priorBaselines = priorBaselines,
        ke = ke,
        isEligibleByAttribute = set.attributes.isEligibleForPr,
        isCutShort = isCutShort,
      )
    }
    val plannedR = set.plannedReactive ?: return emptySet()
    if ((set.plannedAnchor == null && bodyweightFraction <= 0.0) || plannedR <= 0) return emptySet()
    return evaluatePrFlags(
      candidateEffectiveSi = effectiveSi,
      candidateReactive = plannedR,
      isUnilateralSplit = set.isUnilateralSplit,
      leftReactive = set.plannedReactiveLeft,
      rightReactive = set.plannedReactiveRight,
      anchorUnitClass = anchorUnitClass,
      priorBaselines = priorBaselines,
      ke = ke,
      isEligibleByAttribute = set.attributes.isEligibleForPr,
      isCutShort = isCutShort,
    )
  }

  fun toDraftBaselineRecords(
    sets: List<DraftSet>,
    isCutShort: Boolean,
    anchorUnitClass: AnchorUnitClass,
    bodyweightFraction: Double,
    bwEffKg: Double?,
  ): List<PrBaselineRecord> {
    if (isCutShort) return emptyList()
    return sets.mapNotNull { set ->
      if (!set.isCompleted || !set.attributes.isEligibleForPr) return@mapNotNull null
      val r = if (set.isUnilateralSplit && set.actualReactiveLeft != null && set.actualReactiveRight != null) {
        min(set.actualReactiveLeft!!, set.actualReactiveRight!!)
      } else {
        set.actualReactive ?: 0
      }
      if (r <= 0) return@mapNotNull null
      val rawAnchor = set.actualAnchor ?: set.plannedAnchor ?: 0.0
      val si = WorkoutAnalyticsHelpers.resolveEffectiveLoadSi(
        rawAnchor = rawAnchor,
        station = set.stationSnapshot,
        anchorUnitClass = anchorUnitClass,
        bodyweightFraction = bodyweightFraction,
        bwEffKg = bwEffKg,
      )
      PrBaselineRecord(effectiveAnchorSi = si, reactiveCount = r)
    }
  }

  fun toHistoryBaselineRecords(history: List<CommitSet>): List<PrBaselineRecord> =
    history.mapNotNull { set ->
      if (!set.attributes.isEligibleForPr) return@mapNotNull null
      val r = if (set.isUnilateralSplit && set.actualReactiveLeft != null && set.actualReactiveRight != null) {
        min(set.actualReactiveLeft!!, set.actualReactiveRight!!)
      } else {
        set.rawReactive
      }
      if (r <= 0) return@mapNotNull null
      PrBaselineRecord(effectiveAnchorSi = set.effectiveLoadSi, reactiveCount = r)
    }
}
