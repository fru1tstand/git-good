package me.fru1t.gitgood.debug

import android.content.Context
import android.net.Uri
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.FinishWorkoutUseCase
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveActiveDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.PendingDebriefRef
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.contracts.workout.StartDraftUseCase
import me.fru1t.gitgood.core.model.PrType

/** Reactive UI snapshot rendered by the collapsed/expanded debug queue pill. */
internal data class DebugQueueUiState(
  val isLoaded: Boolean = false,
  val date: LocalDate? = null,
  val workoutName: String? = null,
  val completedCount: Int = 0,
  val totalCount: Int = 0,
  val nextSetLabel: String? = null,
  val lastMessage: String? = null,
  val lastPendingDebrief: PendingDebriefRef? = null,
  val isBusy: Boolean = false,
) {
  val remainingCount: Int get() = (totalCount - completedCount).coerceAtLeast(0)
}

/** Result returned after stepping one queued set against the live DI graph. */
internal data class DebugStepOutcome(
  val completedSetId: String,
  val label: String,
  val triggeredPrTypes: Set<PrType>,
  val queueFinished: Boolean,
)

/**
 * Drives `day_workout.json` queues through live `StartDraftUseCase`, `MutateDraftUseCase`,
 * `CompleteSetUseCase`, and `FinishWorkoutUseCase` so engineers can watch Compose UI react set-by-set.
 */
internal class DebugWorkoutQueuePlayer(
  private val exerciseStore: ExerciseStore,
  private val startDraft: StartDraftUseCase,
  private val observeActiveDraft: ObserveActiveDraftUseCase,
  private val mutateDraft: MutateDraftUseCase,
  private val completeSet: CompleteSetUseCase,
  private val finishWorkout: FinishWorkoutUseCase,
) {
  private val mutex = Mutex()
  private var queuedSets: List<DebugQueuedSet> = emptyList()
  private var cursor: Int = 0

  private val _state = MutableStateFlow(DebugQueueUiState())
  val state: StateFlow<DebugQueueUiState> = _state.asStateFlow()

  suspend fun loadFromPath(
    context: Context,
    pathOrUri: String,
  ): AppResult<DebugQueueUiState> {
    val rawText = try {
      val parsed = Uri.parse(pathOrUri)
      if (!parsed.scheme.isNullOrBlank() && parsed.scheme != "file") {
        context.contentResolver.openInputStream(parsed)
          ?.bufferedReader(Charsets.UTF_8)
          ?.use { it.readText() }
          ?: return fail("Unable to open queue URI: $pathOrUri")
      } else {
        val file = if (parsed.scheme == "file") File(parsed.path.orEmpty()) else File(pathOrUri)
        if (!file.isFile) return fail("Queue file not found: $pathOrUri")
        file.readText(Charsets.UTF_8)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      return fail("Failed reading queue file: ${e.message}")
    }
    return loadFromJson(rawText)
  }

  suspend fun loadFromJson(rawJson: String): AppResult<DebugQueueUiState> = mutex.withLock {
    val parsed = try {
      DebugWorkoutQueueParser.parse(rawJson)
    } catch (e: Exception) {
      return@withLock fail("Invalid day_workout.json: ${e.message}")
    }
    queuedSets = parsed.sets
    cursor = 0
    val nextState = DebugQueueUiState(
      isLoaded = parsed.sets.isNotEmpty(),
      date = parsed.date,
      workoutName = parsed.workoutName,
      completedCount = 0,
      totalCount = parsed.sets.size,
      nextSetLabel = parsed.sets.firstOrNull()?.displayLabel,
      lastMessage = if (parsed.sets.isEmpty()) "Queue contained 0 sets." else "Loaded ${parsed.sets.size} queued sets.",
    )
    _state.value = nextState
    AppResult.Ok(nextState)
  }

  suspend fun simulateNextSet(): AppResult<DebugStepOutcome> = mutex.withLock {
    simulateNextSetLocked()
  }

  suspend fun simulateNextWorkout(): AppResult<PendingDebriefRef> = mutex.withLock {
    if (queuedSets.isEmpty()) {
      return@withLock AppResult.Err(AppError.ValidationError("queue", "No workout queue is loaded."))
    }
    _state.value = _state.value.copy(isBusy = true)
    try {
      while (cursor < queuedSets.size) {
        val step = simulateNextSetLocked()
        if (step is AppResult.Err) return@withLock step
      }
      when (val finishRes = finishWorkout.finish()) {
        is AppResult.Ok -> {
          val ref = finishRes.value
          _state.value = _state.value.copy(
            isBusy = false,
            lastPendingDebrief = ref,
            lastMessage = "Finished workout → pending debrief (${ref.segmentId.takeLast(6)}).",
          )
          AppResult.Ok(ref)
        }
        is AppResult.Err -> {
          _state.value = _state.value.copy(
            isBusy = false,
            lastMessage = "Finish failed: ${finishRes.error}",
          )
          finishRes
        }
      }
    } finally {
      if (_state.value.isBusy) _state.value = _state.value.copy(isBusy = false)
    }
  }

  suspend fun clear() = mutex.withLock {
    queuedSets = emptyList()
    cursor = 0
    _state.value = DebugQueueUiState()
  }

  private suspend fun simulateNextSetLocked(): AppResult<DebugStepOutcome> {
    if (cursor >= queuedSets.size) {
      return AppResult.Err(AppError.ValidationError("queue", "All queued sets are already completed."))
    }
    val step = queuedSets[cursor]
    val resolvedExerciseId = resolveExerciseId(step)
      ?: return fail("No catalog exercise matched '${step.exerciseName ?: step.exerciseId}'.")

    var activeDraft = observeActiveDraft.observe().first()
    if (activeDraft == null) {
      val startRes = startDraft.start(LaunchSource.BlankSlate, effortSlider = 5)
      if (startRes is AppResult.Err) return startRes
      activeDraft = observeActiveDraft.observe().first()
        ?: return fail("Draft failed to start for queued workout.")
    }

    val existingDraftExercise = activeDraft.sections
      .flatMap { it.exercises }
      .firstOrNull { it.exerciseId == resolvedExerciseId }

    val draftExerciseId = if (existingDraftExercise != null) {
      existingDraftExercise.draftExerciseId
    } else {
      val addSectionRes = mutateDraft.addExerciseSection(resolvedExerciseId)
      if (addSectionRes is AppResult.Err) return addSectionRes
      val addedSectionId = (addSectionRes as AppResult.Ok).value
      val afterAdd = observeActiveDraft.observe().first()
      afterAdd?.sections
        ?.firstOrNull { it.sectionId == addedSectionId }
        ?.exercises
        ?.firstOrNull { it.exerciseId == resolvedExerciseId }
        ?.draftExerciseId
        ?: return fail("Added section '$addedSectionId' did not contain exercise '$resolvedExerciseId'.")
    }

    val refreshedDraft = observeActiveDraft.observe().first()
    val refreshedEx = refreshedDraft?.sections
      ?.flatMap { it.exercises }
      ?.firstOrNull { it.draftExerciseId == draftExerciseId }

    val targetSet = refreshedEx?.sets?.firstOrNull { !it.isCompleted }
    val setId = if (targetSet != null) {
      syncAttributes(targetSet.setId, targetSet.attributes, step.attributes)
      targetSet.setId
    } else {
      val addSetsRes = mutateDraft.addPlannedSets(
        draftExerciseId = draftExerciseId,
        request = AddSetsRequest.Manual(
          anchor = step.weightKg,
          reactive = step.reps,
          count = 1,
          attributes = step.attributes,
        ),
      )
      if (addSetsRes is AppResult.Err) return addSetsRes
      (addSetsRes as AppResult.Ok).value.single()
    }

    step.note?.let { mutateDraft.setSetNote(setId, it) }

    val completionRes = completeSet.completeWithCustom(
      setId = setId,
      actualAnchor = step.weightKg,
      actualReactive = step.reps,
    )
    if (completionRes is AppResult.Err) return completionRes
    val receipt = (completionRes as AppResult.Ok).value

    cursor += 1
    val finished = cursor >= queuedSets.size
    val prSuffix = if (receipt.triggeredPrTypes.isNotEmpty()) {
      " · PR(${receipt.triggeredPrTypes.joinToString(",")})"
    } else {
      ""
    }
    _state.value = _state.value.copy(
      completedCount = cursor,
      nextSetLabel = queuedSets.getOrNull(cursor)?.displayLabel,
      lastMessage = "Logged ${step.displayLabel}$prSuffix",
    )
    return AppResult.Ok(
      DebugStepOutcome(
        completedSetId = setId,
        label = step.displayLabel,
        triggeredPrTypes = receipt.triggeredPrTypes,
        queueFinished = finished,
      ),
    )
  }

  private suspend fun resolveExerciseId(step: DebugQueuedSet): String? {
    val all = exerciseStore.getAllExercises()
    if (all.isEmpty()) return null
    val id = step.exerciseId?.trim()
    if (!id.isNullOrEmpty()) {
      all.firstOrNull { it.exercise.uuid == id }?.let { return it.exercise.uuid }
    }
    val name = step.exerciseName?.trim()?.lowercase()
    if (!name.isNullOrEmpty()) {
      all.firstOrNull { it.exercise.canonicalName.lowercase() == name }?.let { return it.exercise.uuid }
      all.firstOrNull { ex -> ex.exercise.synonyms.any { it.lowercase() == name } }?.let { return it.exercise.uuid }
      all.firstOrNull { it.exercise.canonicalName.lowercase().contains(name) }?.let { return it.exercise.uuid }
    }
    return null
  }

  private suspend fun syncAttributes(
    setId: String,
    current: me.fru1t.gitgood.core.model.SetAttributes,
    desired: me.fru1t.gitgood.core.model.SetAttributes,
  ) {
    if (current.warmup != desired.warmup) mutateDraft.toggleSetAttribute(setId, SetAttribute.WARMUP)
    if (current.dropSet != desired.dropSet) mutateDraft.toggleSetAttribute(setId, SetAttribute.DROP_SET)
    if (current.failure != desired.failure) mutateDraft.toggleSetAttribute(setId, SetAttribute.FAILURE)
    if (current.finisher != desired.finisher) mutateDraft.toggleSetAttribute(setId, SetAttribute.FINISHER)
    if (current.restPause != desired.restPause) mutateDraft.toggleSetAttribute(setId, SetAttribute.REST_PAUSE)
  }

  private fun fail(message: String): AppResult.Err {
    _state.value = _state.value.copy(lastMessage = message)
    return AppResult.Err(AppError.ValidationError("debugQueue", message))
  }
}
