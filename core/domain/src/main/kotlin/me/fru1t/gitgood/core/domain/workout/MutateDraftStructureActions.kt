package me.fru1t.gitgood.core.domain.workout

import java.util.UUID
import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.CanvasOrderEntry
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftSectionAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.model.DraftExercise
import me.fru1t.gitgood.core.model.DraftMuscleSlot
import me.fru1t.gitgood.core.model.DraftSection
import me.fru1t.gitgood.core.model.SpeedDisplayUnit

/** Structural section, set-addition, ordering, and superset merge/extract mutations on [DraftAggregate]. */
class MutateDraftStructureActions @Inject constructor(
  private val draftStore: DraftStore,
  private val exerciseStore: ExerciseStore,
  private val preferencesStore: PreferencesStore,
  private val targetHelpers: MutateDraftTargetHelpers,
  private val transactionRunner: TransactionRunner,
  private val clockProvider: ClockProvider,
) {

  suspend fun addExerciseSection(exerciseId: String): AppResult<String> {
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    val detail = exerciseStore.getExerciseWithVersions(exerciseId)
      ?: return AppResult.Err(AppError.NotFound("Exercise", exerciseId))
    val presetsById = WorkoutAnalyticsHelpers.loadPresetsById(exerciseStore)
    val prefs = preferencesStore.getPreferences()
    val station = WorkoutAnalyticsHelpers.resolveStationSnapshot(
      exercise = detail.exercise,
      activeVersion = detail.activeVersion,
      presetsById = presetsById,
      unitSystem = prefs.unitSystem,
    )
    val sectionId = "sec_${UUID.randomUUID()}"
    val draftExerciseId = "dex_${UUID.randomUUID()}"
    val seededSets = targetHelpers.buildSeededWorkingSetsForExercise(
      draftAgg = draftAgg,
      draftExerciseId = draftExerciseId,
      exerciseInfo = detail.toWithActiveVersion(),
      station = station,
      baseWorkingSets = prefs.defaultWorkingSets,
      respectMode = true,
    )
    val newSection = DraftSectionAggregate(
      section = DraftSection(
        id = sectionId,
        draftId = draftAgg.draft.id,
        sortOrder = nextCanvasSortOrder(draftAgg),
      ),
      exercises = listOf(
        DraftExerciseAggregate(
          exercise = DraftExercise(
            id = draftExerciseId,
            sectionId = sectionId,
            exerciseId = detail.exercise.uuid,
            exerciseVersionId = detail.activeVersion.id,
            sortOrder = 0,
            stationSnapshot = station,
            isSetCountManuallyEdited = false,
          ),
          sets = seededSets,
        ),
      ),
    )
    persistDraft(draftAgg.copy(sections = draftAgg.sections + newSection))
    return AppResult.Ok(sectionId)
  }

  suspend fun addPlannedSets(
    draftExerciseId: String,
    request: AddSetsRequest,
  ): AppResult<List<String>> {
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    val exLoc = DraftTransformHelpers.findExerciseLocation(draftAgg, draftExerciseId)
      ?: return AppResult.Err(AppError.NotFound("DraftExercise", draftExerciseId))

    if (request is AddSetsRequest.Manual) {
      val exDetail = exerciseStore.getExerciseWithVersions(exLoc.exerciseAgg.exercise.exerciseId)
      val isBwRel = exDetail?.exercise?.isBodyweightRelative ?: false
      if (request.count < 1) {
        return AppResult.Err(AppError.ValidationError("count", "Set count must be >= 1."))
      }
      val reqReactive = request.reactive
      if (reqReactive != null && reqReactive < 0) {
        return AppResult.Err(AppError.ValidationError("reactive", "Reps must be >= 0."))
      }
      val reqAnchor = request.anchor
      if (reqAnchor != null && reqAnchor < 0.0 && !isBwRel) {
        return AppResult.Err(AppError.ValidationError("anchor", "Anchor cannot be negative."))
      }
    }

    val addedSets = targetHelpers.buildPlannedSetsFromRequest(draftAgg, exLoc.exerciseAgg, request)
    val addedWorkingSet = addedSets.any { it.attributes.isWorkingSet }
    val updated = DraftTransformHelpers.updateExerciseInDraft(draftAgg, draftExerciseId) { exAgg ->
      exAgg.copy(
        exercise = if (addedWorkingSet) exAgg.exercise.copy(isSetCountManuallyEdited = true) else exAgg.exercise,
        sets = exAgg.sets + addedSets,
      )
    }.let { d ->
      d.copy(
        sections = d.sections.mapIndexed { idx, sec ->
          if (idx == exLoc.sectionIndex) DraftTransformHelpers.resequenceSectionSets(sec) else sec
        },
      )
    }
    persistDraft(updated)
    return AppResult.Ok(addedSets.map { it.id })
  }

  suspend fun reorderSections(orderedSectionIds: List<String>): AppResult<Unit> {
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    val byId = draftAgg.sections.associateBy { it.section.id }
    val reordered = orderedSectionIds.mapNotNull { byId[it] } +
      draftAgg.sections.filter { it.section.id !in orderedSectionIds.toSet() }
    persistDraft(
      draftAgg.copy(
        sections = reordered.mapIndexed { idx, sec -> sec.copy(section = sec.section.copy(sortOrder = idx)) },
      ),
    )
    return AppResult.Ok(Unit)
  }

  suspend fun reorderCanvasItems(orderedItems: List<CanvasOrderEntry>): AppResult<Unit> {
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    val sectionsById = draftAgg.sections.associateBy { it.section.id }
    val slotsById = draftAgg.muscleSlots.associateBy { it.id }
    val seenSections = LinkedHashSet<String>()
    val seenSlots = LinkedHashSet<String>()
    val nextSections = mutableListOf<DraftSectionAggregate>()
    val nextSlots = mutableListOf<DraftMuscleSlot>()
    var nextOrder = 0

    for (entry in orderedItems) {
      when (entry) {
        is CanvasOrderEntry.Section -> {
          val sec = sectionsById[entry.sectionId] ?: continue
          if (seenSections.add(sec.section.id)) {
            nextSections += sec.copy(section = sec.section.copy(sortOrder = nextOrder++))
          }
        }
        is CanvasOrderEntry.MuscleSlot -> {
          val slot = slotsById[entry.slotId] ?: continue
          if (seenSlots.add(slot.id)) {
            nextSlots += slot.copy(sortOrder = nextOrder++)
          }
        }
      }
    }
    draftAgg.sections.filter { it.section.id !in seenSections }.sortedBy { it.section.sortOrder }
      .forEach { sec -> nextSections += sec.copy(section = sec.section.copy(sortOrder = nextOrder++)) }
    draftAgg.muscleSlots.filter { it.id !in seenSlots }.sortedBy { it.sortOrder }
      .forEach { slot -> nextSlots += slot.copy(sortOrder = nextOrder++) }

    persistDraft(draftAgg.copy(sections = nextSections, muscleSlots = nextSlots))
    return AppResult.Ok(Unit)
  }

  internal companion object {
    fun nextCanvasSortOrder(draftAgg: DraftAggregate): Int = maxOf(
      draftAgg.sections.maxOfOrNull { it.section.sortOrder } ?: -1,
      draftAgg.muscleSlots.maxOfOrNull { it.sortOrder } ?: -1,
    ) + 1
  }

  suspend fun reorderRowsInSection(sectionId: String, orderedSetIds: List<String>): AppResult<Unit> {
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    val secIdx = draftAgg.sections.indexOfFirst { it.section.id == sectionId }
    if (secIdx < 0) return AppResult.Err(AppError.NotFound("DraftSection", sectionId))
    val secAgg = draftAgg.sections[secIdx]
    val orderRank = orderedSetIds.withIndex().associate { (i, id) -> id to i }
    val updatedSec = secAgg.copy(
      exercises = secAgg.exercises.map { exAgg ->
        exAgg.copy(
          sets = exAgg.sets.map { set ->
            set.copy(sequenceIndex = orderRank[set.id] ?: (orderedSetIds.size + set.sequenceIndex))
          },
        )
      },
    ).let { DraftTransformHelpers.resequenceSectionSets(it) }
    persistDraft(draftAgg.copy(sections = draftAgg.sections.mapIndexed { idx, s -> if (idx == secIdx) updatedSec else s }))
    return AppResult.Ok(Unit)
  }

  suspend fun mergeSuperset(sourceSectionId: String, targetSectionId: String): AppResult<Unit> {
    if (sourceSectionId == targetSectionId) {
      return AppResult.Err(AppError.ValidationError("sectionId", "Cannot merge section into itself."))
    }
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    val sourceSec = draftAgg.sections.firstOrNull { it.section.id == sourceSectionId }
      ?: return AppResult.Err(AppError.NotFound("DraftSection", sourceSectionId))
    val targetSec = draftAgg.sections.firstOrNull { it.section.id == targetSectionId }
      ?: return AppResult.Err(AppError.NotFound("DraftSection", targetSectionId))

    val mergedSec = DraftTransformHelpers.riffleMergeSections(targetSec, sourceSec)
    val nextSections = draftAgg.sections
      .filterNot { it.section.id == sourceSectionId }
      .map { if (it.section.id == targetSectionId) mergedSec else it }
      .mapIndexed { idx, s -> s.copy(section = s.section.copy(sortOrder = idx)) }
    persistDraft(draftAgg.copy(sections = nextSections))
    return AppResult.Ok(Unit)
  }

  suspend fun extractFromSuperset(sectionId: String, draftExerciseId: String): AppResult<Unit> {
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    val secAgg = draftAgg.sections.firstOrNull { it.section.id == sectionId }
      ?: return AppResult.Err(AppError.NotFound("DraftSection", sectionId))
    if (secAgg.exercises.none { it.exercise.id == draftExerciseId }) {
      return AppResult.Err(AppError.NotFound("DraftExercise", draftExerciseId))
    }
    val updated = DraftTransformHelpers.extractExerciseFromSection(
      draft = draftAgg,
      sectionId = sectionId,
      draftExerciseId = draftExerciseId,
      newSectionId = "sec_${UUID.randomUUID()}",
    )
    persistDraft(updated)
    return AppResult.Ok(Unit)
  }

  /** Persists [Exercise.preferredSpeedUnit] non-structurally without bumping version or resetting calibration. */
  suspend fun setExercisePreferredSpeedUnit(
    exerciseId: String,
    unit: SpeedDisplayUnit?,
  ): AppResult<Unit> {
    val detail = exerciseStore.getExerciseWithVersions(exerciseId)
      ?: return AppResult.Err(AppError.NotFound("Exercise", exerciseId))
    if (detail.exercise.preferredSpeedUnit == unit) return AppResult.Ok(Unit)
    val updated = detail.exercise.copy(
      preferredSpeedUnit = unit,
      isUserEdited = true,
    )
    transactionRunner.inTransaction {
      exerciseStore.upsertExerciseAndVersion(updated, detail.activeVersion)
    }
    return AppResult.Ok(Unit)
  }

  private suspend fun persistDraft(draftAgg: DraftAggregate) {
    val stamped = draftAgg.copy(draft = draftAgg.draft.copy(lastActivityAtUtc = clockProvider.nowUtcMillis()))
    transactionRunner.inTransaction { draftStore.upsertDraft(stamped) }
  }

  private fun me.fru1t.gitgood.core.contracts.library.ExerciseDetail.toWithActiveVersion() =
    me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion(
      exercise = exercise,
      activeVersion = activeVersion,
      family = family,
    )
}
