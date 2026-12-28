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
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.debrief.MarkLootboxOpenedUseCase
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.FinishWorkoutUseCase
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveActiveDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.PendingDebriefRef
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
  val skippedExerciseName: String? = null,
)

/**
 * Thread-safe facade driving `day_workout.json` queues through [DebugWorkoutQueueExecutor]
 * and exposing reactive [DebugQueueUiState] for the debug overlay.
 */
internal class DebugWorkoutQueuePlayer(
  exerciseStore: ExerciseStore,
  startDraft: StartDraftUseCase,
  private val observeActiveDraft: ObserveActiveDraftUseCase,
  mutateDraft: MutateDraftUseCase,
  completeSet: CompleteSetUseCase,
  private val finishWorkout: FinishWorkoutUseCase,
  draftStore: DraftStore? = null,
  finalizeSegment: FinalizeSegmentUseCase? = null,
  markLootboxOpened: MarkLootboxOpenedUseCase? = null,
) {
  private val mutex = Mutex()
  private var queuedSets: List<DebugQueuedSet> = emptyList()
  private var cursor: Int = 0
  private val executor = DebugWorkoutQueueExecutor(
    exerciseStore = exerciseStore,
    draftStore = draftStore,
    startDraft = startDraft,
    observeActiveDraft = observeActiveDraft,
    mutateDraft = mutateDraft,
    completeSet = completeSet,
    finishWorkout = finishWorkout,
    finalizeSegment = finalizeSegment,
    markLootboxOpened = markLootboxOpened,
  )

  private val _state = MutableStateFlow(DebugQueueUiState())
  val state: StateFlow<DebugQueueUiState> = _state.asStateFlow()

  val lastDropReport: DebugDropReport
    get() = executor.lastDropReport

  suspend fun loadFromPath(context: Context, pathOrUri: String): AppResult<DebugQueueUiState> {
    val rawText = try {
      val parsed = Uri.parse(pathOrUri)
      if (!parsed.scheme.isNullOrBlank() && parsed.scheme != "file") {
        context.contentResolver.openInputStream(parsed)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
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

  suspend fun simulateNextSet(): AppResult<DebugStepOutcome> = mutex.withLock { simulateNextSetLocked() }

  suspend fun simulateNextWorkout(): AppResult<PendingDebriefRef> = mutex.withLock {
    if (queuedSets.isEmpty()) return@withLock fail("No workout queue is loaded.")
    _state.value = _state.value.copy(isBusy = true)
    try {
      var completedAny = false
      while (cursor < queuedSets.size) {
        val step = simulateNextSetLocked()
        if (step is AppResult.Err) return@withLock step
        if ((step as AppResult.Ok).value.skippedExerciseName == null) {
          completedAny = true
        }
      }
      if (!completedAny && (observeActiveDraft.observe().first()?.completedSetRowsCount ?: 0) == 0) {
        return@withLock fail("No catalog exercises matched any queued sets.")
      }
      when (val finishRes = finishWorkout.finish()) {
        is AppResult.Ok -> {
          val ref = finishRes.value
          _state.value = _state.value.copy(
            isBusy = false,
            lastPendingDebrief = ref,
            lastMessage = "Finished workout -> pending debrief (${ref.segmentId.takeLast(6)}).",
          )
          AppResult.Ok(ref)
        }
        is AppResult.Err -> {
          _state.value = _state.value.copy(isBusy = false, lastMessage = "Finish failed: ${finishRes.error}")
          finishRes
        }
      }
    } finally {
      if (_state.value.isBusy) _state.value = _state.value.copy(isBusy = false)
    }
  }

  suspend fun stageAll(): AppResult<DebugStageOutcome> = mutex.withLock {
    _state.value = _state.value.copy(isBusy = true)
    try {
      val result = executor.stageAll(queuedSets)
      when (result) {
        is AppResult.Ok -> {
          queuedSets = emptyList()
          cursor = 0
          val dropSuffix = if (result.value.droppedSetCount > 0) {
            " (dropped ${result.value.droppedSetCount} unmatched)."
          } else {
            "."
          }
          _state.value = _state.value.copy(
            isLoaded = false,
            isBusy = false,
            completedCount = 0,
            totalCount = 0,
            nextSetLabel = null,
            lastMessage = "Staged ${result.value.setCount} sets$dropSuffix",
          )
        }
        is AppResult.Err -> _state.value = _state.value.copy(isBusy = false, lastMessage = "Stage failed: ${result.error}")
      }
      result
    } finally {
      if (_state.value.isBusy) _state.value = _state.value.copy(isBusy = false)
    }
  }

  suspend fun finishAll(finalize: Boolean = true): AppResult<DebugFinishOutcome> = mutex.withLock {
    _state.value = _state.value.copy(isBusy = true)
    try {
      val result = executor.finishAll(queuedSets, finalize = finalize)
      when (result) {
        is AppResult.Ok -> {
          queuedSets = emptyList()
          cursor = 0
          val dropSuffix = if (result.value.droppedSetCount > 0) {
            " (dropped ${result.value.droppedSetCount} unmatched)."
          } else {
            "."
          }
          _state.value = _state.value.copy(
            isLoaded = false,
            isBusy = false,
            completedCount = 0,
            totalCount = 0,
            nextSetLabel = null,
            lastPendingDebrief = result.value.ref,
            lastMessage = "Saved finished workout (${result.value.setCount} sets)$dropSuffix",
          )
        }
        is AppResult.Err -> _state.value = _state.value.copy(isBusy = false, lastMessage = "Finish failed: ${result.error}")
      }
      result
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
    val res = executor.executeStep(step, queueFinishedAfter = (cursor + 1) >= queuedSets.size)
    if (res is AppResult.Err) {
      _state.value = _state.value.copy(lastMessage = res.error.toString())
      return res
    }
    val outcome = (res as AppResult.Ok).value
    cursor += 1
    val message = if (outcome.skippedExerciseName != null) {
      "Dropped unmatched: ${outcome.skippedExerciseName}"
    } else {
      val prSuffix = if (outcome.triggeredPrTypes.isNotEmpty()) {
        " · PR(${outcome.triggeredPrTypes.joinToString(",")})"
      } else {
        ""
      }
      "Logged ${step.displayLabel}$prSuffix"
    }
    _state.value = _state.value.copy(
      completedCount = cursor,
      nextSetLabel = queuedSets.getOrNull(cursor)?.displayLabel,
      lastMessage = message,
    )
    return res
  }

  private fun fail(message: String): AppResult.Err {
    _state.value = _state.value.copy(lastMessage = message)
    return AppResult.Err(AppError.ValidationError("debugQueue", message))
  }
}
