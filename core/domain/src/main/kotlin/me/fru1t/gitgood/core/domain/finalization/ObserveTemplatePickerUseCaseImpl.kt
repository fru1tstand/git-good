package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import me.fru1t.gitgood.core.contracts.branches.BranchCycleWithStates
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.XpLedgerEngine
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.NonagonVertex
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.InactiveBranchPickerGroup
import me.fru1t.gitgood.core.contracts.workout.MuscleHubSummary
import me.fru1t.gitgood.core.contracts.workout.ObserveTemplatePickerUseCase
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerItem
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerState
import me.fru1t.gitgood.core.domain.analytics.TodayHubMuscleSummaryBuilder
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Computes `nextExpectedTemplate` and Freshness/Neglect-ranked `bestFitTemplate` (respecting
 * active Injury exclusions) for Workout Template Picker (`View 3`).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObserveTemplatePickerUseCaseImpl @Inject constructor(
  private val branchTemplateStore: BranchTemplateStore,
  private val exerciseStore: ExerciseStore,
  private val recoveryStore: RecoveryStore,
  private val derivedCacheStore: DerivedCacheStore,
  private val commitStore: CommitStore,
  private val preferencesStore: PreferencesStore,
  private val clockProvider: ClockProvider,
  private val dispatchers: DispatcherProvider,
  private val ledgerStore: LedgerStore,
  private val xpLedgerEngine: XpLedgerEngine,
) : ObserveTemplatePickerUseCase {

  override fun observe(): Flow<TemplatePickerState> {
    val activeCycleFlow: Flow<BranchCycleWithStates?> = preferencesStore.observePreferences()
      .flatMapLatest { prefs ->
        val activeId = prefs.activeBranchId
        if (activeId == null) flowOf(null) else branchTemplateStore.observeOpenCycle(activeId)
      }

    val coreFlow = combine(
      branchTemplateStore.observeBranches(),
      branchTemplateStore.observeStandaloneTemplates(),
      preferencesStore.observePreferences(),
      activeCycleFlow,
      recoveryStore.observeAllWindows(),
    ) { branches, standalone, prefs, openCycle, windows ->
      CoreInputs(branches, standalone, prefs, openCycle, windows)
    }

    return combine(
      coreFlow,
      exerciseStore.observeCatalog(CatalogFilter(showHidden = true)),
      exerciseStore.observeFamilies(),
    ) { inputs, catalog, families ->
      val today = clockProvider.currentLocalDate()
      val recovery = FinalizationEvaluators.resolveActiveRecovery(today, inputs.windows)
      val snapshots = derivedCacheStore.getLatestSnapshots()
      val snapByMuscle = snapshots.associateBy { it.muscleId }
      val freshnessByMuscle = snapshots.associate { it.muscleId to it.freshness }
      val neglectByMuscle = snapshots.associate { it.muscleId to it.neglectRatio }
      val muscleSummaries = buildMuscleSummaries(today, snapByMuscle, recovery.injuredMuscles)
      val muscleReadinessPct = muscleSummaries.associate { it.muscleId to (it.readinessPct?.roundToInt() ?: 100) }
      val hasAnyCommits = commitStore.getCommitsPage(limit = 1).items.isNotEmpty()

      val familiesById = families.associateBy { it.id }
      val exercisesById = catalog.associate { item ->
        val family = familiesById[item.activeVersion.familyId] ?: ExerciseFamily(
          id = item.activeVersion.familyId,
          name = item.familyName,
          primaryMuscle = item.activeVersion.majorSubregionRatios.primaryMuscleOrNull()
            ?: item.activeVersion.majorSubregionRatios.majorWeights.keys.firstOrNull()
            ?: MajorMuscleGroup.CHEST,
          reactiveDimension = item.activeVersion.measurementProfile.reactiveDimension,
        )
        item.exercise.uuid to ExerciseWithActiveVersion(
          exercise = item.exercise,
          activeVersion = item.activeVersion,
          family = family,
        )
      }

      val activeBranch = inputs.prefs.activeBranchId?.let { id ->
        inputs.branches.firstOrNull { it.branch.id == id }
      }
      val statusByTemplateId = inputs.openCycle?.templateStates?.associate {
        it.templateId to it.status
      }.orEmpty()

      val branchItems = activeBranch?.templates?.map { tpl ->
        toPickerItem(
          tpl = tpl,
          cycleStatus = statusByTemplateId[tpl.template.id] ?: CycleTemplateStatus.PENDING,
          exercisesById = exercisesById,
          familiesById = familiesById,
          defaultRestSeconds = XpEconomyConfig.Default.fallbackRestSeconds,
        )
      }.orEmpty()

      val branchTemplateIds = branchItems.mapTo(HashSet()) { it.templateId }
      val otherTemplates = (inputs.standalone +
        inputs.branches.filter { it.branch.id != activeBranch?.branch?.id }.flatMap { it.templates })
        .distinctBy { it.template.id }
        .filterNot { it.template.id in branchTemplateIds }
      val standaloneItems = otherTemplates.map { tpl ->
        toPickerItem(
          tpl = tpl,
          cycleStatus = null,
          exercisesById = exercisesById,
          familiesById = familiesById,
          defaultRestSeconds = XpEconomyConfig.Default.fallbackRestSeconds,
        )
      }

      val inactiveBranches = inputs.branches
        .filter { it.branch.id != activeBranch?.branch?.id }
        .map { branchWithTpls ->
          InactiveBranchPickerGroup(
            branchId = branchWithTpls.branch.id,
            branchName = branchWithTpls.branch.name,
            templates = branchWithTpls.templates.map { tpl ->
              toPickerItem(
                tpl = tpl,
                cycleStatus = null,
                exercisesById = exercisesById,
                familiesById = familiesById,
                defaultRestSeconds = XpEconomyConfig.Default.fallbackRestSeconds,
              )
            },
          )
        }

      val nextExpected = branchItems.firstOrNull { it.cycleStatus == CycleTemplateStatus.PENDING }
      val allItems = branchItems + standaloneItems
      val bestFit = pickBestFitTemplate(
        candidates = allItems,
        freshnessByMuscle = freshnessByMuscle,
        neglectByMuscle = neglectByMuscle,
        injuredMuscles = recovery.injuredMuscles,
      )

      TemplatePickerState(
        activeBranchId = activeBranch?.branch?.id,
        nextExpectedTemplate = nextExpected,
        bestFitTemplate = bestFit,
        branchTemplates = branchItems,
        standaloneTemplates = standaloneItems,
        activeDeload = recovery.isDeloadActive,
        injuredMuscleIds = recovery.injuredMuscles,
        defaultEffortSlider = DEFAULT_EFFORT_SLIDER,
        hasAnyCommitsForCopy = hasAnyCommits,
        activeBranchName = activeBranch?.branch?.name,
        inactiveBranches = inactiveBranches,
        muscleReadinessPct = muscleReadinessPct,
        muscleSummaries = muscleSummaries,
        playerVisualMode = inputs.prefs.playerVisualMode,
      )
    }.flowOn(dispatchers.default)
  }

  private suspend fun buildMuscleSummaries(
    today: LocalDate,
    snapByMuscle: Map<MajorMuscleGroup, DerivedDailySnapshot>,
    injuredMuscles: Set<MajorMuscleGroup>,
  ): List<MuscleHubSummary> {
    val config = XpEconomyConfig.Default
    val vertices = MajorMuscleGroup.entries.map { m ->
      val cap = snapByMuscle[m]?.capacity42d ?: 0.0
      NonagonVertex(m, cap, 0.0, 0.0, 0.0, activeThresholdMet = cap >= config.activeMuscleCapacityThreshold)
    }
    val coldStart = MajorMuscleGroup.entries.associateWith { m ->
      if ((snapByMuscle[m]?.capacity42d ?: 0.0) <= 1e-6) 0 else config.coldStartSessionThreshold
    }
    return TodayHubMuscleSummaryBuilder.build(
      vertices, snapByMuscle, coldStart, injuredMuscles,
      ledgerStore.getTotalsByMuscleAndSeason(SeasonId.fromLocalDate(today)), xpLedgerEngine, config,
    )
  }

  private fun toPickerItem(
    tpl: WorkoutTemplateWithItems,
    cycleStatus: CycleTemplateStatus?,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily>,
    defaultRestSeconds: Int,
  ): TemplatePickerItem = TemplatePickerItem(
    templateId = tpl.template.id,
    name = tpl.template.name,
    targetedMuscleIds = BranchBalanceCalculator.deriveTargetedMuscles(tpl.items, exercisesById, familiesById),
    exerciseCount = tpl.items.size,
    hasMuscleSlots = tpl.items.any {
      it.itemType == TemplateItemType.MUSCLE_SLOT || it.itemType == TemplateItemType.FAMILY_SLOT
    },
    estimatedDurationMinutes = BranchBalanceCalculator.estimateTemplateDurationMinutes(
      tpl.items, exercisesById, defaultRestSeconds, familiesById,
    ),
    cycleStatus = cycleStatus,
    muscleSetCounts = deriveMuscleSetCounts(tpl, exercisesById, familiesById),
  )

  private fun deriveMuscleSetCounts(
    tpl: WorkoutTemplateWithItems,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily>,
  ): Map<MajorMuscleGroup, Int> {
    val counts = LinkedHashMap<MajorMuscleGroup, Int>()
    for (item in tpl.items) {
      val sets = item.targetSetCount.coerceAtLeast(1)
      val muscles = when (item.itemType) {
        TemplateItemType.EXACT_EXERCISE ->
          item.exerciseId?.let { exercisesById[it]?.activeVersion?.majorSubregionRatios?.primaryMuscles() }.orEmpty()
        TemplateItemType.MUSCLE_SLOT -> listOfNotNull(item.slotMajorMuscleId)
        TemplateItemType.FAMILY_SLOT -> listOfNotNull(
          item.slotFamilyId?.let { familiesById[it]?.primaryMuscle } ?: item.slotMajorMuscleId,
        )
      }
      for (muscle in muscles) {
        counts[muscle] = (counts[muscle] ?: 0) + sets
      }
    }
    return counts
  }

  private fun pickBestFitTemplate(
    candidates: List<TemplatePickerItem>,
    freshnessByMuscle: Map<MajorMuscleGroup, Double>,
    neglectByMuscle: Map<MajorMuscleGroup, Double>,
    injuredMuscles: Set<MajorMuscleGroup>,
  ): TemplatePickerItem? {
    if (candidates.isEmpty()) return null
    val nonInjured = candidates.filter { item -> item.targetedMuscleIds.none { it in injuredMuscles } }
    if (nonInjured.isEmpty()) return null

    return nonInjured.maxWithOrNull(
      compareBy<TemplatePickerItem> { item ->
        if (item.targetedMuscleIds.isEmpty()) 0.0 else item.targetedMuscleIds.sumOf { muscle ->
          val neglect = (neglectByMuscle[muscle] ?: 1.0).coerceIn(0.0, 2.0)
          val freshness = freshnessByMuscle[muscle] ?: 0.0
          (1.0 - neglect) * 2.0 + freshness
        } / item.targetedMuscleIds.size
      }.thenByDescending { it.cycleStatus == CycleTemplateStatus.PENDING }.thenBy { it.name },
    )
  }

  private data class CoreInputs(
    val branches: List<me.fru1t.gitgood.core.contracts.branches.BranchWithTemplates>,
    val standalone: List<WorkoutTemplateWithItems>,
    val prefs: me.fru1t.gitgood.core.model.UserPreferences,
    val openCycle: BranchCycleWithStates?,
    val windows: List<me.fru1t.gitgood.core.model.RecoveryWindow>,
  )

  companion object {
    private const val DEFAULT_EFFORT_SLIDER = EffortLevelSpec.DEFAULT
  }
}
