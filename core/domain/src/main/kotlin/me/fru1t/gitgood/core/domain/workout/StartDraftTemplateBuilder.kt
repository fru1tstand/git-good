package me.fru1t.gitgood.core.domain.workout

import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.CatalogExerciseInput
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.PredictionEngine
import me.fru1t.gitgood.core.contracts.workout.WorkoutPlanProposal
import me.fru1t.gitgood.core.model.Draft
import me.fru1t.gitgood.core.model.DraftExercise
import me.fru1t.gitgood.core.model.DraftMuscleSlot
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.prediction.LocalWorkoutPlanner
import me.fru1t.gitgood.engine.prediction.PredictionMath

internal data class DraftPlanningContext(
  val catalogById: Map<String, ExerciseWithActiveVersion>,
  val catalogInputs: List<CatalogExerciseInput>,
  val familiesById: Map<String, ExerciseFamily> = emptyMap(),
  val presetsById: Map<String, StationPreset>,
  val unitSystem: UnitSystem,
  val deloadActive: Boolean,
  val injuries: ActiveInjuryContext,
  val freshness: Map<MajorMuscleGroup, Double>,
  val calib: CalibrationSnapshot,
  val commits: List<CommitAggregate>,
  val bwEffKg: Double?,
)

/** Builds [DraftAggregate] trees from templates and workout proposals with Deload/slot resolution. */
class StartDraftTemplateBuilder @Inject constructor(
  private val predictionEngine: PredictionEngine,
) {

  internal fun buildFromTemplate(
    template: WorkoutTemplateWithItems,
    branchId: String?,
    ctx: DraftPlanningContext,
    effort: Int,
    today: LocalDate,
    nowUtc: Long,
  ): DraftAggregate {
    val draftId = "draft_${UUID.randomUUID()}"
    val sectionBuilders = mutableListOf<SectionAccumulator>()
    val supersetIndices = LinkedHashMap<String, Int>()
    val selectedExerciseIds = LinkedHashSet<String>()
    val cumulativeStimulus = LinkedHashMap<MajorMuscleGroup, Double>()
    val unresolvedSlots = mutableListOf<DraftMuscleSlot>()
    val sectionSortOrders = LinkedHashMap<String, Int>()
    var nextCanvasOrder = 0

    for (item in template.items.sortedBy { it.sortOrder }) {
      val resolved = when (item.itemType) {
        TemplateItemType.EXACT_EXERCISE -> item.exerciseId?.let { ctx.catalogById[it] }
        TemplateItemType.MUSCLE_SLOT -> {
          val major = item.slotMajorMuscleId ?: MajorMuscleGroup.CHEST
          val picked = LocalWorkoutPlanner.resolveMuscleSlot(
            slotMajorMuscleId = major,
            slotSubRegionId = item.slotSubRegionId,
            slotMovementVerb = item.slotMovementVerb,
            catalog = ctx.catalogInputs,
            injuredMuscles = ctx.injuries.injuredMuscles,
            injuredExercises = ctx.injuries.injuredExercises,
            alreadySelectedExerciseIds = selectedExerciseIds,
          )?.let { ctx.catalogById[it.exercise.uuid] }
          if (picked == null) {
            unresolvedSlots.add(
              DraftMuscleSlot(
                id = item.id,
                majorMuscleId = major,
                targetWorkingSets = item.targetSetCount.coerceAtLeast(1),
                sortOrder = nextCanvasOrder++,
              ),
            )
          }
          picked
        }
        TemplateItemType.FAMILY_SLOT -> {
          val famId = item.slotFamilyId.orEmpty()
          val picked = LocalWorkoutPlanner.resolveFamilySlot(
            slotFamilyId = famId,
            catalog = ctx.catalogInputs,
            injuredMuscles = ctx.injuries.injuredMuscles,
            injuredExercises = ctx.injuries.injuredExercises,
            alreadySelectedExerciseIds = selectedExerciseIds,
          )?.let { ctx.catalogById[it.exercise.uuid] }
          if (picked == null) {
            val fallbackMuscle = ctx.familiesById[famId]?.primaryMuscle
              ?: item.slotMajorMuscleId
              ?: MajorMuscleGroup.CHEST
            unresolvedSlots.add(
              DraftMuscleSlot(
                id = item.id,
                majorMuscleId = fallbackMuscle,
                targetWorkingSets = item.targetSetCount.coerceAtLeast(1),
                sortOrder = nextCanvasOrder++,
              ),
            )
          }
          picked
        }
      } ?: continue

      selectedExerciseIds.add(resolved.exercise.uuid)
      val station = WorkoutAnalyticsHelpers.resolveStationSnapshot(
        exercise = resolved.exercise,
        activeVersion = resolved.activeVersion,
        presetsById = ctx.presetsById,
        unitSystem = ctx.unitSystem,
        stationPresetOverrideId = item.stationPresetOverrideId,
      )
      val workingSetCount = if (ctx.deloadActive) {
        max(1, (item.targetSetCount.coerceAtLeast(1) * (1.0 - XpEconomyConfig.Default.deloadSetReductionFraction)).roundToInt())
      } else {
        item.targetSetCount.coerceAtLeast(1)
      }
      val warmupCount = item.warmupSetCount.coerceAtLeast(0)
      val priorStimulus = resolved.activeVersion.majorSubregionRatios.primaryMuscles()
        .maxOfOrNull { cumulativeStimulus[it] ?: 0.0 } ?: 0.0
      val target = DraftSectionBuilderSupport.predictForExercise(
        predictionEngine = predictionEngine,
        resolved = resolved,
        ctx = ctx,
        intraFatigue = PredictionMath.computeIntraSessionFatigue(priorStimulus),
        effort = effort,
        minR = item.reactiveGoalMin,
        maxR = item.reactiveGoalMax,
        station = station,
      )

      for ((muscle, weight) in resolved.activeVersion.majorSubregionRatios.majorWeights) {
        cumulativeStimulus[muscle] = (cumulativeStimulus[muscle] ?: 0.0) + workingSetCount * weight
      }

      val secIdx = item.supersetGroupId?.let { groupId ->
        supersetIndices.getOrPut(groupId) {
          val secId = "sec_${UUID.randomUUID()}"
          sectionSortOrders[secId] = nextCanvasOrder++
          sectionBuilders.add(SectionAccumulator(secId))
          sectionBuilders.lastIndex
        }
      } ?: run {
        val secId = "sec_${UUID.randomUUID()}"
        sectionSortOrders[secId] = nextCanvasOrder++
        sectionBuilders.add(SectionAccumulator(secId))
        sectionBuilders.lastIndex
      }

      val acc = sectionBuilders[secIdx]
      val exId = "dex_${UUID.randomUUID()}"
      acc.exercises.add(
        DraftExerciseAggregate(
          exercise = DraftExercise(
            id = exId,
            sectionId = acc.sectionId,
            exerciseId = resolved.exercise.uuid,
            exerciseVersionId = resolved.activeVersion.id,
            sortOrder = acc.exercises.size,
            customSectionTitle = item.customSectionTitle,
            restSecondsOverride = item.restSecondsOverride,
            stationSnapshot = station,
            targetZone = item.targetZone,
            autoFilledFromMuscleSlotId = if (
              item.itemType == TemplateItemType.MUSCLE_SLOT || item.itemType == TemplateItemType.FAMILY_SLOT
            ) {
              item.id
            } else {
              null
            },
            setupNotesOverride = item.setupNotesOverride,
          ),
          sets = DraftSectionBuilderSupport.buildPlannedSets(
            exId, resolved.activeVersion.id, station, workingSetCount, warmupCount, target, item.targetZone,
            resolved.activeVersion.measurementProfile, item.reactiveGoalMin, item.reactiveGoalMax,
          ),
        ),
      )
    }

    val finalizedSections = DraftSectionBuilderSupport.finalizeSections(draftId, sectionBuilders).map { secAgg ->
      secAgg.copy(
        section = secAgg.section.copy(
          sortOrder = sectionSortOrders[secAgg.section.id] ?: secAgg.section.sortOrder,
        ),
      )
    }

    return DraftAggregate(
      draft = Draft(
        id = draftId,
        state = DraftState.DRAFT,
        originType = OriginType.TEMPLATE,
        originLocalDate = today,
        workoutTemplateId = template.template.id,
        branchId = branchId,
        effortSlider = effort,
        startedAtUtc = nowUtc,
        lastActivityAtUtc = nowUtc,
      ),
      sections = finalizedSections,
      muscleSlots = unresolvedSlots,
    )
  }

  internal fun buildFromPlan(
    proposal: WorkoutPlanProposal,
    originType: OriginType,
    ctx: DraftPlanningContext,
    effort: Int,
    today: LocalDate,
    nowUtc: Long,
  ): DraftAggregate {
    val draftId = "draft_${UUID.randomUUID()}"
    val sectionBuilders = mutableListOf<SectionAccumulator>()
    val supersetIndices = LinkedHashMap<Int, Int>()

    for (item in proposal.exercises) {
      val resolved = ctx.catalogById[item.exerciseId] ?: continue
      val station = WorkoutAnalyticsHelpers.resolveStationSnapshot(
        exercise = resolved.exercise,
        activeVersion = resolved.activeVersion,
        presetsById = ctx.presetsById,
        unitSystem = ctx.unitSystem,
      )
      val target = DraftSectionBuilderSupport.predictForExercise(
        predictionEngine = predictionEngine,
        resolved = resolved,
        ctx = ctx,
        intraFatigue = 1.0,
        effort = effort,
        minR = item.reactiveGoalMin,
        maxR = item.reactiveGoalMax,
        station = station,
      )
      val secIdx = item.supersetGroupIndex?.let { gIdx ->
        supersetIndices.getOrPut(gIdx) {
          sectionBuilders.add(SectionAccumulator("sec_${UUID.randomUUID()}"))
          sectionBuilders.lastIndex
        }
      } ?: run {
        sectionBuilders.add(SectionAccumulator("sec_${UUID.randomUUID()}"))
        sectionBuilders.lastIndex
      }

      val acc = sectionBuilders[secIdx]
      val exId = "dex_${UUID.randomUUID()}"
      acc.exercises.add(
        DraftExerciseAggregate(
          exercise = DraftExercise(
            id = exId,
            sectionId = acc.sectionId,
            exerciseId = resolved.exercise.uuid,
            exerciseVersionId = resolved.activeVersion.id,
            sortOrder = acc.exercises.size,
            restSecondsOverride = item.restSeconds,
            stationSnapshot = station,
          ),
          sets = DraftSectionBuilderSupport.buildPlannedSets(
            exId, resolved.activeVersion.id, station, item.targetSetCount.coerceAtLeast(1),
            item.warmupSetCount.coerceAtLeast(0), target, null,
            resolved.activeVersion.measurementProfile, item.reactiveGoalMin, item.reactiveGoalMax,
          ),
        ),
      )
    }

    return DraftAggregate(
      draft = Draft(
        id = draftId,
        state = DraftState.DRAFT,
        originType = originType,
        originLocalDate = today,
        effortSlider = effort,
        startedAtUtc = nowUtc,
        lastActivityAtUtc = nowUtc,
      ),
      sections = DraftSectionBuilderSupport.finalizeSections(draftId, sectionBuilders),
    )
  }
}
