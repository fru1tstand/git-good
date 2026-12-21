package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.branches.BranchCycleWithStates
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitExerciseAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSectionAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.settings.DataFilePortabilityGateway
import me.fru1t.gitgood.core.contracts.settings.FullDataSnapshot
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftSectionAggregate
import me.fru1t.gitgood.core.model.BranchTemplateLink
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.TemplateMuscleBaseline

/** Pure assembly and validation helpers for [FullDataSnapshot] export and restore. */
internal object PortabilitySnapshotMapper {

  fun validateSnapshot(snapshot: FullDataSnapshot): AppError? {
    if (snapshot.schemaVersion > DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION) {
      return AppError.UnsupportedSchemaVersion(
        found = snapshot.schemaVersion,
        maxSupported = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
      )
    }
    val commitIds = snapshot.commits.mapTo(HashSet()) { it.id }
    val segmentIds = snapshot.commitSegments.mapTo(HashSet()) { it.id }
    val sectionIds = snapshot.commitSections.mapTo(HashSet()) { it.id }
    val commitExIds = snapshot.commitExercises.mapTo(HashSet()) { it.id }
    if (snapshot.commitSegments.any { it.commitId !in commitIds } ||
      snapshot.commitSections.any { it.segmentId !in segmentIds } ||
      snapshot.commitExercises.any { it.sectionId !in sectionIds } ||
      snapshot.commitSets.any { it.commitExerciseId !in commitExIds }
    ) {
      return AppError.SchemaInvalid("Snapshot contains orphaned commit hierarchy rows.")
    }
    return null
  }

  fun rebuildCommitAggregates(snapshot: FullDataSnapshot): List<CommitAggregate> {
    val setsByEx = snapshot.commitSets.groupBy { it.commitExerciseId }
    val exsBySec = snapshot.commitExercises.groupBy { it.sectionId }
    val secsBySeg = snapshot.commitSections.groupBy { it.segmentId }
    val segsByCommit = snapshot.commitSegments.groupBy { it.commitId }

    return snapshot.commits.map { commit ->
      val segAggs = segsByCommit[commit.id].orEmpty()
        .sortedBy { it.segmentIndex }
        .map { seg ->
          val secAggs = secsBySeg[seg.id].orEmpty()
            .sortedBy { it.sortOrder }
            .map { sec ->
              val exAggs = exsBySec[sec.id].orEmpty()
                .sortedBy { it.sortOrder }
                .map { ex ->
                  CommitExerciseAggregate(
                    exercise = ex,
                    sets = setsByEx[ex.id].orEmpty().sortedBy { it.sequenceIndex },
                  )
                }
              CommitSectionAggregate(section = sec, exercises = exAggs)
            }
          CommitSegmentAggregate(segment = seg, sections = secAggs)
        }
      CommitAggregate(commit = commit, segments = segAggs)
    }
  }

  fun rebuildDraftAggregate(snapshot: FullDataSnapshot): DraftAggregate? {
    val draft = snapshot.drafts.firstOrNull() ?: return null
    val setsByEx = snapshot.draftSets.groupBy { it.draftExerciseId }
    val exsBySec = snapshot.draftExercises.groupBy { it.sectionId }
    val secs = snapshot.draftSections.filter { it.draftId == draft.id }.sortedBy { it.sortOrder }
    return DraftAggregate(
      draft = draft,
      sections = secs.map { sec ->
        val exAggs = exsBySec[sec.id].orEmpty().sortedBy { it.sortOrder }.map { ex ->
          DraftExerciseAggregate(
            exercise = ex,
            sets = setsByEx[ex.id].orEmpty().sortedBy { it.sequenceIndex },
          )
        }
        DraftSectionAggregate(section = sec, exercises = exAggs)
      },
      muscleSlots = snapshot.draftMuscleSlots.sortedBy { it.sortOrder },
    )
  }

  suspend fun collectAllTemplatesAndBaselines(
    branchesTemplates: List<WorkoutTemplateWithItems>,
    standaloneTemplates: List<WorkoutTemplateWithItems>,
    branchTemplateStore: BranchTemplateStore,
  ): Pair<List<WorkoutTemplateWithItems>, List<TemplateMuscleBaseline>> {
    val allTemplates = (branchesTemplates + standaloneTemplates).distinctBy { it.template.id }
    val baselines = allTemplates.flatMap { tpl ->
      branchTemplateStore.getTemplateMuscleBaselines(tpl.template.id)
    }
    return allTemplates to baselines
  }

  fun flattenBranchLinks(
    branchId: String,
    templates: List<WorkoutTemplateWithItems>,
  ): List<BranchTemplateLink> = templates.mapIndexed { idx, tpl ->
    BranchTemplateLink(branchId = branchId, templateId = tpl.template.id, sortOrder = idx)
  }

  fun flattenOpenCycles(cycles: List<BranchCycleWithStates>) =
    cycles.map { it.cycle } to cycles.flatMap { it.templateStates }

  fun sortExerciseVersions(versions: List<ExerciseVersion>, activeVersionId: String): List<ExerciseVersion> {
    val nonActive = versions.filter { it.id != activeVersionId }.sortedBy { it.versionNum }
    val active = versions.filter { it.id == activeVersionId }
    return nonActive + active
  }

  fun earliestCommitDate(snapshot: FullDataSnapshot): LocalDate? =
    snapshot.commits.minOfOrNull { it.localDate }
}
