package me.fru1t.gitgood.core.database.store.planning

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.database.dao.DraftDao

/** Room-backed [DraftStore] persisting the single active [DraftAggregate] tree atomically. */
@Singleton
class DraftStoreImpl @Inject constructor(
  private val draftDao: DraftDao,
  private val dispatcherProvider: DispatcherProvider,
) : DraftStore {

  @OptIn(ExperimentalCoroutinesApi::class)
  override fun observeActiveDraft(): Flow<DraftAggregate?> =
    draftDao.observeActiveDraft()
      .flatMapLatest { draftEntity ->
        if (draftEntity == null) {
          flowOf(null)
        } else {
          combine(
            draftDao.observeSectionsForDraft(draftEntity.id),
            draftDao.observeExercisesForDraft(draftEntity.id),
            draftDao.observeSetsForDraft(draftEntity.id),
          ) { sections, exercises, sets ->
            assembleDraftAggregate(draftEntity, sections, exercises, sets)
          }
        }
      }
      .flowOn(dispatcherProvider.default)

  override suspend fun getActiveDraft(): DraftAggregate? =
    withContext(dispatcherProvider.io) {
      val draftEntity = draftDao.getActiveDraft() ?: return@withContext null
      val sections = draftDao.getSectionsForDraft(draftEntity.id)
      val exercises = draftDao.getExercisesForDraft(draftEntity.id)
      val sets = draftDao.getSetsForDraft(draftEntity.id)
      assembleDraftAggregate(draftEntity, sections, exercises, sets)
    }

  override suspend fun upsertDraft(draft: DraftAggregate) {
    withContext(dispatcherProvider.io) {
      val draftId = draft.draft.id
      val sectionEntities = draft.sections.map {
        it.section.toEntity(draftIdOverride = draftId)
      }
      val exerciseEntities = draft.sections.flatMap { secAgg ->
        val sectionId = secAgg.section.id
        secAgg.exercises.map { exAgg ->
          exAgg.exercise.toEntity(sectionIdOverride = sectionId)
        }
      }
      val setEntities = draft.sections.flatMap { secAgg ->
        secAgg.exercises.flatMap { exAgg ->
          val exerciseId = exAgg.exercise.id
          exAgg.sets.map { set ->
            set.toEntity(draftExerciseIdOverride = exerciseId)
          }
        }
      }
      draftDao.replaceActiveDraftTree(
        draft = draft.draft.toEntity(muscleSlots = draft.muscleSlots),
        sections = sectionEntities,
        exercises = exerciseEntities,
        sets = setEntities,
      )
    }
  }

  override suspend fun deleteDraft(draftId: String) {
    withContext(dispatcherProvider.io) {
      draftDao.deleteDraftById(draftId)
    }
  }
}
