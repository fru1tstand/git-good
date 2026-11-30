package me.fru1t.gitgood.feature.datalab.deepdive

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.datalab.MuscleDeepDiveState
import me.fru1t.gitgood.core.contracts.datalab.ObserveDataLabUseCase
import me.fru1t.gitgood.core.contracts.datalab.PerExerciseAnalytics
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.UserPreferences

/** Assembles the reactive [MuscleDeepDiveContentUi] stream for [MuscleDeepDiveViewModel]. */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
internal object MuscleDeepDiveStreamBuilder {

  private const val SEARCH_DEBOUNCE_MS = 100L

  data class MappedEmission(
    val content: MuscleDeepDiveContentUi,
    val deepDive: MuscleDeepDiveState,
    val prefs: UserPreferences,
    val hasBodyweight: Boolean,
  )

  fun buildStream(
    observeDataLabUseCase: ObserveDataLabUseCase,
    bodyweightStore: BodyweightStore,
    exerciseStore: ExerciseStore,
    preferencesStore: PreferencesStore,
    selectedMuscleFlow: StateFlow<MajorMuscleGroup>,
    subRegionWindowFlow: StateFlow<SubRegionWindow>,
    normalizedFlow: StateFlow<Boolean>,
    timeframeFlow: StateFlow<ChartTimeframe>,
    activeTabFlow: StateFlow<DeepDiveTab>,
    activeHeroMetricsFlow: StateFlow<Set<HeroMetricToggle>>,
    overlayBodyweightFlow: StateFlow<Boolean>,
    subRegionEditorFlow: StateFlow<SubRegionEditorUi?>,
    searchQueryFlow: StateFlow<String>,
    selectedExerciseIdFlow: StateFlow<String?>,
    selectedPinnedTupleFlow: StateFlow<String?>,
    calibrationInspectorOpenFlow: StateFlow<Boolean>,
    isSubmittingFlow: StateFlow<Boolean>,
  ): Flow<MappedEmission> {
    val queryParamsFlow = combine(
      selectedMuscleFlow,
      subRegionWindowFlow,
      normalizedFlow,
      timeframeFlow,
    ) { muscle, window, norm, timeframe -> QueryParams(muscle, window, norm, timeframe) }

    val deepDiveFlow = queryParamsFlow.flatMapLatest { params ->
      observeDataLabUseCase.observeMuscleDeepDive(
        muscleId = params.muscleId,
        window = params.window,
        normalized = params.normalized,
        timeframe = params.timeframe,
      )
    }

    val exercisesFlow = flow { emit(exerciseStore.getAllExercises()) }

    val effectiveExerciseIdFlow = combine(
      selectedExerciseIdFlow,
      deepDiveFlow,
      exercisesFlow,
    ) { explicit, dd, catalog ->
      explicit ?: dd.topExercises.firstOrNull()?.exerciseId
        ?: catalog.firstOrNull { dd.muscleId in it.activeVersion.majorSubregionRatios.majorWeights }
          ?.exercise?.uuid
    }.distinctUntilChanged()

    val perExerciseFlow = combine(effectiveExerciseIdFlow, selectedPinnedTupleFlow) { id, tuple ->
      id to tuple
    }.distinctUntilChanged().flatMapLatest { (id, tuple) ->
      if (id == null) flowOf(null) else observeDataLabUseCase.observePerExerciseDetail(id, tuple)
    }

    val debouncedQueryFlow = searchQueryFlow.debounce(SEARCH_DEBOUNCE_MS)
      .onStart { emit(searchQueryFlow.value) }
      .distinctUntilChanged()

    val domainBundleFlow = combine(
      deepDiveFlow,
      perExerciseFlow,
      preferencesStore.observePreferences(),
      bodyweightStore.observeLatest(),
      exercisesFlow,
    ) { dd, perEx, prefs, latestBw, catalog ->
      DomainBundle(dd, perEx, prefs, latestBw != null, catalog)
    }

    val controlsBundleFlow = combine(
      activeTabFlow,
      activeHeroMetricsFlow,
      overlayBodyweightFlow,
      subRegionEditorFlow,
      combine(searchQueryFlow, debouncedQueryFlow, effectiveExerciseIdFlow) { q, dq, eid ->
        SearchSelection(q, dq, eid)
      },
    ) { tab, metrics, overlayBw, editor, search ->
      ControlsBundle(tab, metrics, overlayBw, editor, search)
    }

    return combine(
      domainBundleFlow,
      controlsBundleFlow,
      calibrationInspectorOpenFlow,
      isSubmittingFlow,
    ) { domain, controls, inspectorOpen, submitting ->
      val hasBw = domain.deepDive.hasBodyweightRecords || domain.hasStoredBodyweight
      val options = buildExerciseOptions(domain.deepDive, domain.catalog)
      val mapped = MuscleDeepDiveUiMapper.map(
        deepDive = domain.deepDive,
        perExercise = domain.perExercise,
        prefs = domain.prefs,
        activeTab = controls.tab,
        activeHeroMetrics = controls.metrics,
        overlayBodyweight = controls.overlayBw && hasBw,
        hasBodyweightRecords = hasBw,
        subRegionEditor = controls.editor,
        allExerciseOptions = options,
        searchQuery = controls.search.rawQuery,
        debouncedQuery = controls.search.debouncedQuery,
        selectedExerciseId = controls.search.selectedExerciseId,
        isCalibrationInspectorOpen = inspectorOpen,
        isSubmitting = submitting,
      )
      MappedEmission(
        content = mapped,
        deepDive = domain.deepDive,
        prefs = domain.prefs,
        hasBodyweight = hasBw,
      )
    }
  }

  private fun buildExerciseOptions(
    deepDive: MuscleDeepDiveState,
    catalog: List<ExerciseWithActiveVersion>,
  ): List<ExerciseSearchOptionUi> {
    val seen = LinkedHashMap<String, ExerciseSearchOptionUi>()
    deepDive.topExercises.forEach { ex ->
      seen[ex.exerciseId] = ExerciseSearchOptionUi(
        exerciseId = ex.exerciseId,
        canonicalName = ex.canonicalName,
        roleLabel = if (ex.isPrimary) "Primary" else "Secondary",
      )
    }
    catalog.forEach { item ->
      val weight = item.activeVersion.majorSubregionRatios.majorWeights[deepDive.muscleId] ?: 0.0
      if (weight > 0.0 && item.exercise.uuid !in seen) {
        val role = if (deepDive.muscleId in item.activeVersion.majorSubregionRatios.primaryMuscles()) {
          "Primary"
        } else {
          "Secondary"
        }
        seen[item.exercise.uuid] = ExerciseSearchOptionUi(
          exerciseId = item.exercise.uuid,
          canonicalName = item.exercise.canonicalName,
          roleLabel = role,
        )
      }
    }
    return seen.values.toList()
  }

  private data class QueryParams(
    val muscleId: MajorMuscleGroup,
    val window: SubRegionWindow,
    val normalized: Boolean,
    val timeframe: ChartTimeframe,
  )

  private data class DomainBundle(
    val deepDive: MuscleDeepDiveState,
    val perExercise: PerExerciseAnalytics?,
    val prefs: UserPreferences,
    val hasStoredBodyweight: Boolean,
    val catalog: List<ExerciseWithActiveVersion>,
  )

  private data class SearchSelection(
    val rawQuery: String,
    val debouncedQuery: String,
    val selectedExerciseId: String?,
  )

  private data class ControlsBundle(
    val tab: DeepDiveTab,
    val metrics: Set<HeroMetricToggle>,
    val overlayBw: Boolean,
    val editor: SubRegionEditorUi?,
    val search: SearchSelection,
  )
}
