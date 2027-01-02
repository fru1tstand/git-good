package me.fru1t.gitgood.core.contracts.nav

import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup

/** Launch presentation mode for the Post-Workout Debrief screen. */
@Serializable
enum class DebriefLaunchMode {
  LIVE,
  PENDING_LOOTBOX,
}

/** Caller screen context for the Quick Bodyweight Entry modal. */
@Serializable
enum class BodyweightCallerContext {
  TODAY_HUB,
  CHARACTER_SHEET,
  ACTIVE_WORKOUT,
  DATA_LAB,
}

/** Caller screen context for the Canonical Sub-Region Overlay. */
@Serializable
enum class SubRegionCallerView {
  TODAY_HUB,
  CHARACTER_SHEET,
}

/** Operating mode for the Station Preset, Load Mode & Plate Calculator sheet. */
@Serializable
enum class StationSheetMode {
  DRAFT_APPLY,
  LIBRARY_MANAGE,
  DEFAULT_PICK,
}

/** Caller flow mode for the Exercise Selector sheet. */
@Serializable
enum class ExerciseSelectorMode {
  ACTIVE_WORKOUT,
  TEMPLATE_BUILDER,
  RETRO_LOGGER,
  AMEND_COMMIT,
  FITNOTES_MAP,
}

/** Deep-link target section inside Settings. */
@Serializable
enum class SettingsSection {
  UNITS,
  AUDIO_HAPTICS,
  DATA_PORTABILITY,
  GEMINI_API_KEY,
}

/** Active tab destination inside the unified Library hub (`View 13`). */
@Serializable
enum class LibraryTab {
  ROTATIONS,
  WORKOUTS,
  EXERCISES,
}

/**
 * Type-safe cross-feature navigation destinations wired in `:app`.
 * Constructor properties are restricted to primitives and `@Serializable` enums for direct
 * Navigation Compose compatibility without custom `NavType` adapters.
 */
@Serializable
sealed interface NavRoute {
  @Serializable
  data object TodayHub : NavRoute

  @Serializable
  data class StaleDraftModal(
    val draftId: String,
  ) : NavRoute

  @Serializable
  data class TemplatePicker(
    val preselectedTemplateId: String? = null,
  ) : NavRoute

  @Serializable
  data class QuickBodyweightModal(
    val editRecordId: String? = null,
    val callerContext: BodyweightCallerContext,
  ) : NavRoute

  @Serializable
  data object ActiveWorkout : NavRoute

  @Serializable
  data class Debrief(
    val commitId: String,
    val segmentId: String,
    val mode: DebriefLaunchMode,
  ) : NavRoute

  @Serializable
  data class Library(
    val initialTab: LibraryTab = LibraryTab.ROTATIONS,
  ) : NavRoute

  @Serializable
  data class ManualTemplateBuilder(
    val templateId: String? = null,
    val branchId: String? = null,
    val contextTemplateIdsCsv: String? = null,
    val fromRotationBuilder: Boolean = false,
    val contextRotationName: String? = null,
  ) : NavRoute

  @Serializable
  data class ManualBranchBuilder(
    val branchId: String? = null,
    val fromProposalKey: String? = null,
  ) : NavRoute

  @Serializable
  data class CompetingPlanner(
    val initialEffortSlider: Int = EffortLevelSpec.DEFAULT,
  ) : NavRoute

  @Serializable
  data object AiBranchArchitect : NavRoute

  @Serializable
  data object DataLabOverview : NavRoute

  @Serializable
  data class MuscleDeepDive(
    val muscleId: MajorMuscleGroup,
    val initialExerciseId: String? = null,
  ) : NavRoute

  @Serializable
  data class CustomChartBuilder(
    val chartId: String? = null,
  ) : NavRoute

  @Serializable
  data class RecoveryWindowManager(
    val focusCheckinWindowId: String? = null,
  ) : NavRoute

  @Serializable
  data class WorkoutHistory(
    val pickerMode: Boolean = false,
    val filterLocalDate: String? = null,
  ) : NavRoute

  @Serializable
  data class CommitDetail(
    val commitId: String,
    val startInAmendMode: Boolean = false,
  ) : NavRoute

  @Serializable
  data class RetroactiveLogger(
    val initialLocalDate: String? = null,
  ) : NavRoute

  @Serializable
  data object FitNotesImportWizard : NavRoute

  @Serializable
  data object CharacterSheet : NavRoute

  @Serializable
  data class SubRegionOverlay(
    val muscleId: MajorMuscleGroup,
    val callerView: SubRegionCallerView,
  ) : NavRoute

  @Serializable
  data class QuarterlyRewind(
    val seasonId: String? = null,
  ) : NavRoute

  @Serializable
  data class ExerciseEditor(
    val exerciseId: String? = null,
    val seedName: String? = null,
    val seedMuscleId: MajorMuscleGroup? = null,
    val isMidWorkout: Boolean = false,
  ) : NavRoute

  @Serializable
  data class StationPresetSheet(
    val mode: StationSheetMode,
    val draftExerciseId: String? = null,
    val exerciseId: String? = null,
    val equipmentType: EquipmentType? = null,
    val initialPresetId: String? = null,
    val exerciseName: String? = null,
    val loadMode: LoadMode? = null,
    val implementCount: Int? = null,
  ) : NavRoute

  @Serializable
  data class ExerciseSelector(
    val mode: ExerciseSelectorMode,
    val initialMuscleFilter: MajorMuscleGroup? = null,
    val lockMuscleFilter: Boolean = false,
  ) : NavRoute

  @Serializable
  data class SmartSwap(
    val draftSetId: String,
    val defaultSameFamilyOnly: Boolean = false,
  ) : NavRoute

  @Serializable
  data class Settings(
    val focusSection: SettingsSection? = null,
  ) : NavRoute
}
