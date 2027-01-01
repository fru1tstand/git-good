package me.fru1t.gitgood.core.domain.workout

import javax.inject.Inject
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.contracts.workout.ObserveActiveDraftUseCase
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.core.model.deriveDraftState
import me.fru1t.gitgood.engine.prediction.PredictionMath

/**
 * Observes the active workout [DraftAggregate] and maps it into a view-ready [ActiveDraftState],
 * lazily evaluating staleness (`> 18h`) without persisting `STALE`, canonical effective loads,
 * PR flags, synergist pre-fatigue warnings, and `showDoneButton`.
 */
class ObserveActiveDraftUseCaseImpl @Inject constructor(
  private val draftStore: DraftStore,
  private val exerciseStore: ExerciseStore,
  private val commitStore: CommitStore,
  private val calibrationStore: CalibrationStore,
  private val derivedCacheStore: DerivedCacheStore,
  private val recoveryStore: RecoveryStore,
  private val bodyweightStore: BodyweightStore,
  private val mapperHelper: ActiveDraftMapperHelper,
  private val liveAdjustmentCache: LiveAdjustmentCache,
  private val clockProvider: ClockProvider,
  private val dispatcherProvider: DispatcherProvider,
) : ObserveActiveDraftUseCase {

  override fun observe(): Flow<ActiveDraftState?> =
    combine(
      draftStore.observeActiveDraft(),
      liveAdjustmentCache.chipsFlow,
      exerciseStore.observeCatalog(CatalogFilter(showHidden = true)),
    ) { draftAgg, chips, _ ->
      if (draftAgg == null) return@combine null
      buildState(draftAgg, chips)
    }.flowOn(dispatcherProvider.default)

  private suspend fun buildState(
    draftAgg: DraftAggregate,
    chips: Map<String, LiveAdjustmentChip>,
  ): ActiveDraftState {
    val draft = draftAgg.draft
    // Lazily evaluate staleness at read time; never persist STALE back to DraftStore.
    val isStale = deriveDraftState(draft, clockProvider.nowUtcMillis()) == DerivedDraftState.STALE

    val catalog = exerciseStore.getAllExercises()
    val byExerciseId = catalog.associateBy { it.exercise.uuid }
    val byVersionId = catalog.associateBy { it.activeVersion.id }

    val bwEffKg = WorkoutAnalyticsHelpers.computeBodyweightEffKg(bodyweightStore, draft.originLocalDate)
    val windows = recoveryStore.getWindowsOverlapping(draft.originLocalDate, draft.originLocalDate)
    val injuries = WorkoutAnalyticsHelpers.resolveInjuries(windows, draft.originLocalDate)
    val calib = calibrationStore.getAllCalibrationState()
    val commits = commitStore.getCommitsFromDate(draft.originLocalDate.minusDays(180))
    val snapshots = derivedCacheStore.getLatestSnapshots()
    val warningsByExercise = if (isStale) {
      emptyMap()
    } else {
      mapperHelper.computePreFatigueWarningsByExercise(
        draftAgg = draftAgg,
        byExerciseId = byExerciseId,
        calib = calib,
        snapshots = snapshots,
        bwEffKg = bwEffKg,
      )
    }

    val historyByExercise = HashMap<String, List<CommitSet>>()
    var missingBw = false
    var hasManualPins = false
    var completedRows = 0
    var totalRows = 0
    var completedExercises = 0
    var completedReps = 0

    val sectionItems = draftAgg.sections.sortedBy { it.section.sortOrder }.map { secAgg ->
      val exerciseItems = secAgg.exercises.sortedBy { it.exercise.sortOrder }.map { exAgg ->
        val exInfo = byExerciseId[exAgg.exercise.exerciseId]
        val canonicalEx = exInfo?.exercise
        val activeVer = exInfo?.activeVersion
        val isBwRel = canonicalEx?.isBodyweightRelative ?: false
        if (isBwRel && bwEffKg == null) missingBw = true

        val unitClass = activeVer?.measurementProfile?.anchorUnitClass ?: AnchorUnitClass.MASS_KG
        val hasInjury = exAgg.exercise.exerciseId in injuries.injuredExercises ||
          (activeVer?.majorSubregionRatios?.majorWeights?.keys?.any { it in injuries.injuredMuscles } == true)
        val restEffective = exAgg.exercise.restSecondsOverride
          ?: canonicalEx?.defaultRestSeconds
          ?: XpEconomyConfig.Default.fallbackRestSeconds

        val orderedSets = exAgg.sets.sortedBy { it.sequenceIndex }
        val completedBefore = ArrayList<PrBaselineRecord>()

        val mappedSets = orderedSets.map { dSet ->
          totalRows += 1
          val setExInfo = byVersionId[dSet.exerciseVersionId] ?: exInfo
          val setUnitClass = setExInfo?.activeVersion?.measurementProfile?.anchorUnitClass ?: unitClass
        val setBwFrac = setExInfo?.exercise?.bodyweightFraction
          ?: canonicalEx?.bodyweightFraction
          ?: dSet.stationSnapshot.bodyweightFraction
        val displayAnchor = if (dSet.isCompleted) {
          dSet.actualAnchor ?: dSet.plannedAnchor ?: 0.0
        } else {
          dSet.plannedAnchor ?: 0.0
        }
        val dualLoad = WorkoutAnalyticsHelpers.resolveDualEffectiveLoadSi(
          rawAnchor = displayAnchor,
          station = dSet.stationSnapshot,
          anchorUnitClass = setUnitClass,
          bodyweightFraction = setBwFrac,
          bwEffKg = bwEffKg,
        )
        val effLoadPreview = dualLoad.totalEffectiveLoadSi

        val setExId = setExInfo?.exercise?.uuid ?: exAgg.exercise.exerciseId
        val setHistory = historyByExercise.getOrPut(setExId) {
          WorkoutAnalyticsHelpers.extractHistorySets(commits, setExId, null)
        }.filter { it.pinnedTupleKey == dSet.pinnedTupleKey }
        val ke = calib.exerciseCalibrations.firstOrNull {
          it.exerciseId == setExId && it.pinnedTupleKey == dSet.pinnedTupleKey
        }?.ke ?: PredictionMath.DEFAULT_DECAY_KE
        val baselines = PrEvaluationHelper.toHistoryBaselineRecords(setHistory) + completedBefore

        val evaluatedPrTypes = PrEvaluationHelper.evaluateDraftSetPrTypes(
          set = dSet,
          effectiveSi = effLoadPreview,
          anchorUnitClass = setUnitClass,
          bodyweightFraction = setBwFrac,
          priorBaselines = baselines,
          ke = ke,
          isCutShort = exAgg.exercise.isCutShort,
        )
        if (!dSet.isCompleted && (dSet.isAnchorPinned || dSet.isReactivePinned)) {
          hasManualPins = true
        }
        if (dSet.isCompleted) {
          completedRows += 1
          completedReps += if (
            dSet.isUnilateralSplit && dSet.actualReactiveLeft != null && dSet.actualReactiveRight != null
          ) {
            ((dSet.actualReactiveLeft!! + dSet.actualReactiveRight!!) / 2.0).roundToInt()
          } else {
            dSet.actualReactive ?: 0
          }
          if (dSet.attributes.isEligibleForPr && !exAgg.exercise.isCutShort) {
            val effR = if (dSet.isUnilateralSplit && dSet.actualReactiveLeft != null && dSet.actualReactiveRight != null) {
              min(dSet.actualReactiveLeft!!, dSet.actualReactiveRight!!)
            } else {
              dSet.actualReactive ?: 0
            }
            if (effR > 0) completedBefore.add(PrBaselineRecord(effLoadPreview, effR))
          }
        }

          ActiveDraftSetItem(
            setId = dSet.id,
            draftExerciseId = dSet.draftExerciseId,
            exerciseId = setExInfo?.exercise?.uuid ?: exAgg.exercise.exerciseId,
            exerciseCanonicalName = setExInfo?.exercise?.canonicalName ?: exAgg.exercise.exerciseId,
            exerciseVersionId = dSet.exerciseVersionId,
            sequenceIndex = dSet.sequenceIndex,
            isCompleted = dSet.isCompleted,
            completedAtUtc = dSet.completedAtUtc,
            plannedAnchor = dSet.plannedAnchor,
            plannedReactive = dSet.plannedReactive,
            actualAnchor = dSet.actualAnchor,
            actualReactive = dSet.actualReactive,
            isUnilateralSplit = dSet.isUnilateralSplit,
            actualReactiveLeft = dSet.actualReactiveLeft,
            actualReactiveRight = dSet.actualReactiveRight,
            pinnedTupleKey = dSet.pinnedTupleKey,
            pinnedValues = dSet.pinnedValues,
            stationSnapshot = dSet.stationSnapshot,
            effectiveLoadPreviewSi = effLoadPreview,
            perSideEffectiveLoadPreviewSi = dualLoad.perSideEffectiveLoadSi,
            targetZone = dSet.targetZone ?: exAgg.exercise.targetZone,
            largeIncrementStep = dSet.stationSnapshot.largeIncrementStep,
            attributes = dSet.attributes,
            autoFailureTriggered = dSet.autoFailureTriggered,
            wasSwapped = dSet.wasSwapped,
            prTypes = evaluatedPrTypes,
            isPrFlagged = evaluatedPrTypes.isNotEmpty(),
            predictionTier = dSet.predictionTier,
            liveAdjustmentChip = if (!dSet.isCompleted) chips[dSet.id] else null,
            isAnchorPinned = dSet.isAnchorPinned,
            isReactivePinned = dSet.isReactivePinned,
            plannedReactiveLeft = dSet.plannedReactiveLeft,
            plannedReactiveRight = dSet.plannedReactiveRight,
            targetReactiveMin = dSet.targetReactiveMin,
            targetReactiveMax = dSet.targetReactiveMax,
          )
        }

        if (orderedSets.any { it.isCompleted } && (orderedSets.all { it.isCompleted } || exAgg.exercise.isCutShort)) {
          completedExercises += 1
        }

        ActiveDraftExerciseItem(
          draftExerciseId = exAgg.exercise.id,
          exerciseId = exAgg.exercise.exerciseId,
          exerciseVersionId = exAgg.exercise.exerciseVersionId,
          canonicalName = canonicalEx?.canonicalName ?: exAgg.exercise.exerciseId,
          customSectionTitle = exAgg.exercise.customSectionTitle,
          setupNotes = exAgg.exercise.setupNotesOverride ?: canonicalEx?.setupNotes,
          restSecondsEffective = restEffective,
          restSecondsOverride = exAgg.exercise.restSecondsOverride,
          stationSnapshot = exAgg.exercise.stationSnapshot,
          measurementProfile = activeVer?.measurementProfile ?: mapperHelper.defaultProfile(),
          defaultLoadMode = canonicalEx?.defaultLoadMode ?: exAgg.exercise.stationSnapshot.loadMode,
          bodyweightFraction = canonicalEx?.bodyweightFraction ?: exAgg.exercise.stationSnapshot.bodyweightFraction,
          targetZone = exAgg.exercise.targetZone,
          largeIncrementStep = exAgg.exercise.stationSnapshot.largeIncrementStep,
          isCutShort = exAgg.exercise.isCutShort,
          rirFeedback = exAgg.exercise.rirFeedback,
          autoFilledFromMuscleSlotId = exAgg.exercise.autoFilledFromMuscleSlotId,
          hasActiveInjury = hasInjury,
          preFatigueWarnings = warningsByExercise[exAgg.exercise.id].orEmpty(),
          sets = mappedSets,
          preferredSpeedUnit = canonicalEx?.preferredSpeedUnit,
        )
      }

      val allSectionSets = exerciseItems.flatMap { it.sets }.sortedWith(
        compareBy<ActiveDraftSetItem> { it.sequenceIndex }.thenBy { it.setId },
      )
      ActiveDraftSectionItem(
        sectionId = secAgg.section.id,
        sortOrder = secAgg.section.sortOrder,
        isSupersetGroup = secAgg.section.isSupersetGroup,
        exercises = exerciseItems,
        completedSets = allSectionSets.filter { it.isCompleted },
        plannedSets = allSectionSets.filter { !it.isCompleted },
      )
    }

    val warnings = warningsByExercise.values
      .asSequence()
      .flatten()
      .sortedBy { it.readinessPct }
      .distinctBy { it.muscleId }
      .toList()

    return ActiveDraftState(
      draftId = draft.id,
      state = draft.state,
      originType = draft.originType,
      originLocalDate = draft.originLocalDate,
      workoutTemplateId = draft.workoutTemplateId,
      branchId = draft.branchId,
      copiedFromTemplateName = draft.copiedFromTemplateName,
      effortSlider = draft.effortSlider,
      completedSetRowsCount = completedRows,
      totalSetRowsCount = totalRows,
      totalCompletedExercises = completedExercises,
      totalCompletedReps = completedReps,
      sections = sectionItems,
      synergistPreFatigueWarnings = warnings,
      showDoneButton = totalRows >= 1 && completedRows == totalRows,
      missingBodyweightForRelativeExercise = missingBw,
      bwEffKg = bwEffKg,
      setCountMode = draft.setCountMode,
      hasManualPins = hasManualPins,
      muscleSlots = mapperHelper.mapMuscleSlots(draftAgg, catalog, injuries),
      isEffortLocked = draft.isEffortLocked,
    )
  }
}
