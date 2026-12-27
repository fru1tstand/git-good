package me.fru1t.gitgood.debug

import android.content.Context
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.FinishWorkoutUseCase
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.ObserveActiveDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.PendingDebriefRef
import me.fru1t.gitgood.core.contracts.workout.StartDraftUseCase
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.seedloader.CatalogSeedLoader
import me.fru1t.gitgood.core.model.DEFAULT_STALE_DRAFT_THRESHOLD_MS
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateItemType

/** Result metadata describing entities created by [DebugScenarioSeeder.seed]. */
internal data class DebugScenarioResult(
  val scenario: DebugScenario,
  val activeDraftId: String? = null,
  val pendingDebrief: PendingDebriefRef? = null,
  val prTriggeredOnSeed: Boolean = false,
)

/**
 * Seeds deterministic synthetic debug scenarios through real Room stores and domain UseCases.
 * Contains strictly synthetic exercise/template fixtures (zero PII).
 */
internal class DebugScenarioSeeder(
  context: Context,
  database: GitGoodDatabase,
  catalogSeedLoader: CatalogSeedLoader,
  private val exerciseStore: ExerciseStore,
  private val draftStore: DraftStore,
  private val commitStore: CommitStore,
  private val manageBranchCycle: ManageBranchCycleUseCase,
  private val startDraft: StartDraftUseCase,
  private val observeActiveDraft: ObserveActiveDraftUseCase,
  private val completeSet: CompleteSetUseCase,
  private val finishWorkout: FinishWorkoutUseCase,
  private val finalizeSegment: FinalizeSegmentUseCase,
  private val clockProvider: ClockProvider,
) {
  private val catalogHelper = DebugScenarioCatalogHelper(
    context = context,
    database = database,
    catalogSeedLoader = catalogSeedLoader,
    exerciseStore = exerciseStore,
    clockProvider = clockProvider,
  )

  suspend fun seed(scenario: DebugScenario): DebugScenarioResult {
    catalogHelper.resetDatabaseWithCatalog(seedStarterPlans = scenario != DebugScenario.EMPTY)
    return when (scenario) {
      DebugScenario.EMPTY -> DebugScenarioResult(scenario = scenario)
      DebugScenario.MID_WORKOUT_PR -> seedMidWorkoutPr()
      DebugScenario.STALE_DRAFT -> seedStaleDraft()
      DebugScenario.PENDING_DEBRIEF -> seedPendingDebrief()
    }
  }

  private suspend fun seedMidWorkoutPr(): DebugScenarioResult {
    val (pressId, rowId) = pickTwoSyntheticFriendlyExercises()
    val templateId = createTemplate(
      name = "Debug Upper PR",
      firstExerciseId = pressId,
      secondExerciseId = rowId,
      setsPerExercise = 3,
    )

    // Seed a lighter finalized baseline segment first so the subsequent working set beats history.
    startAndCompleteAll(templateId = templateId, loadKg = 60.0, reps = 8)
    val baselineRef = (finishWorkout.finish() as AppResult.Ok).value
    finalizeSegment.finalize(baselineRef.segmentId)

    // Start the live draft and complete Set 1 heavier to surface an active PR badge mid-workout.
    val draftId = (startDraft.start(LaunchSource.FromTemplate(templateId), effortSlider = 6) as AppResult.Ok).value
    val active = observeActiveDraft.observe().first()
      ?: return DebugScenarioResult(DebugScenario.MID_WORKOUT_PR, activeDraftId = draftId)
    val firstSetId = active.sections.first().exercises.first().sets.first().setId
    val receipt = (completeSet.completeWithCustom(firstSetId, 85.0, 10) as AppResult.Ok).value

    return DebugScenarioResult(
      scenario = DebugScenario.MID_WORKOUT_PR,
      activeDraftId = draftId,
      prTriggeredOnSeed = receipt.triggeredPrTypes.isNotEmpty(),
    )
  }

  private suspend fun seedStaleDraft(): DebugScenarioResult {
    val (pressId, rowId) = pickTwoSyntheticFriendlyExercises()
    val templateId = createTemplate(
      name = "Debug Stale Session",
      firstExerciseId = pressId,
      secondExerciseId = rowId,
      setsPerExercise = 2,
    )
    val draftId = (startDraft.start(LaunchSource.FromTemplate(templateId), effortSlider = 5) as AppResult.Ok).value
    val active = observeActiveDraft.observe().first()!!
    val firstSetId = active.sections.first().exercises.first().sets.first().setId
    completeSet.completeWithCustom(firstSetId, 65.0, 8)

    val staleTimestamp = clockProvider.nowUtcMillis() - (DEFAULT_STALE_DRAFT_THRESHOLD_MS + STALE_BUFFER_MS)
    val persisted = draftStore.getActiveDraft()!!
    draftStore.upsertDraft(
      persisted.copy(
        draft = persisted.draft.copy(
          startedAtUtc = staleTimestamp - 600_000L,
          lastActivityAtUtc = staleTimestamp,
        ),
      ),
    )

    return DebugScenarioResult(
      scenario = DebugScenario.STALE_DRAFT,
      activeDraftId = draftId,
    )
  }

  private suspend fun seedPendingDebrief(): DebugScenarioResult {
    val (pressId, rowId) = pickTwoSyntheticFriendlyExercises()
    val templateId = createTemplate(
      name = "Debug Debrief Session",
      firstExerciseId = pressId,
      secondExerciseId = rowId,
      setsPerExercise = 2,
    )
    startAndCompleteAll(templateId = templateId, loadKg = 70.0, reps = 8)
    val ref = (finishWorkout.finish() as AppResult.Ok).value
    check(commitStore.getPendingDebriefSegments().any { it.segmentId == ref.segmentId })
    return DebugScenarioResult(
      scenario = DebugScenario.PENDING_DEBRIEF,
      pendingDebrief = ref,
    )
  }

  private suspend fun startAndCompleteAll(
    templateId: String,
    loadKg: Double,
    reps: Int,
  ) {
    startDraft.start(LaunchSource.FromTemplate(templateId), effortSlider = 5)
    val draft = observeActiveDraft.observe().first() ?: return
    val setIds = draft.sections.flatMap { it.exercises }.flatMap { it.sets }.map { it.setId }
    for (setId in setIds) {
      completeSet.completeWithCustom(setId, loadKg, reps)
    }
  }

  private suspend fun createTemplate(
    name: String,
    firstExerciseId: String,
    secondExerciseId: String,
    setsPerExercise: Int,
  ): String = (
    manageBranchCycle.saveTemplate(
      TemplateDraft(
        name = name,
        items = listOf(
          TemplateItemDraft(
            itemType = TemplateItemType.EXACT_EXERCISE,
            exerciseId = firstExerciseId,
            targetSetCount = setsPerExercise,
            reactiveGoalMin = 6,
            reactiveGoalMax = 10,
          ),
          TemplateItemDraft(
            itemType = TemplateItemType.EXACT_EXERCISE,
            exerciseId = secondExerciseId,
            targetSetCount = setsPerExercise,
            reactiveGoalMin = 8,
            reactiveGoalMax = 12,
          ),
        ),
      ),
    ) as AppResult.Ok
  ).value

  private suspend fun pickTwoSyntheticFriendlyExercises(): Pair<String, String> {
    val visible = exerciseStore.getAllExercises().filter { !it.exercise.isHidden }
    val chest = visible.firstOrNull {
      it.activeVersion.majorSubregionRatios.primaryMuscles().contains(MajorMuscleGroup.CHEST)
    } ?: visible.first()
    val back = visible.firstOrNull {
      it.exercise.uuid != chest.exercise.uuid &&
        it.activeVersion.majorSubregionRatios.primaryMuscles().contains(MajorMuscleGroup.BACK)
    } ?: visible.first { it.exercise.uuid != chest.exercise.uuid }
    return chest.exercise.uuid to back.exercise.uuid
  }

  private companion object {
    const val STALE_BUFFER_MS = 6L * 3_600_000L
  }
}
