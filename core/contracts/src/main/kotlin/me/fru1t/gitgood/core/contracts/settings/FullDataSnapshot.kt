package me.fru1t.gitgood.core.contracts.settings

import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.AchievementProgress
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.Branch
import me.fru1t.gitgood.core.model.BranchCycle
import me.fru1t.gitgood.core.model.BranchTemplateLink
import me.fru1t.gitgood.core.model.CachedInsight
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSection
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.CycleTemplateState
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.Draft
import me.fru1t.gitgood.core.model.DraftExercise
import me.fru1t.gitgood.core.model.DraftMuscleSlot
import me.fru1t.gitgood.core.model.DraftSection
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.PredictionTelemetry
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.SoftConsolidationDismissal
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateMuscleBaseline
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.WorkoutTemplate

/** Header metadata parsed from a SAF data file prior to destructive overwrite confirmation (`View 30`). */
@Serializable
data class DataFileMeta(
  val schemaVersion: Int,
  val exportedAtUtc: Long,
  val appVersion: String,
  val commitCount: Int,
  val exerciseCount: Int,
  val templateCount: Int,
  val migrationRequired: Boolean,
)

/** Confirmation receipt returned after writing a versioned full-data JSON file via SAF. */
@Serializable
data class ExportReceipt(
  val destUri: String,
  val schemaVersion: Int,
  val exportedAtUtc: Long,
  val commitCount: Int,
  val byteCount: Long,
)

/** Confirmation receipt returned after completing an overwrite restore from a SAF JSON file. */
@Serializable
data class RestoreReceipt(
  val sourceSchemaVersion: Int,
  val migratedToSchemaVersion: Int,
  val restoredCommitCount: Int,
  val restoredExerciseCount: Int,
  val restoredAtUtc: Long,
)

/**
 * Versioned full-data portability snapshot serialized to/from a single JSON file via Android SAF.
 * Includes all non-secret Room tables and [UserPreferences], and strictly excludes Gemini API keys.
 */
@Serializable
data class FullDataSnapshot(
  val schemaVersion: Int = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
  val exportedAtUtc: Long,
  val appVersion: String,
  // Catalog & Equipment
  val exerciseFamilies: List<ExerciseFamily> = emptyList(),
  val exercises: List<Exercise> = emptyList(),
  val exerciseVersions: List<ExerciseVersion> = emptyList(),
  val softConsolidationDismissals: List<SoftConsolidationDismissal> = emptyList(),
  val stationPresets: List<StationPreset> = emptyList(),
  // Planning
  val branches: List<Branch> = emptyList(),
  val workoutTemplates: List<WorkoutTemplate> = emptyList(),
  val branchTemplateLinks: List<BranchTemplateLink> = emptyList(),
  val templateItems: List<TemplateItem> = emptyList(),
  val branchCycles: List<BranchCycle> = emptyList(),
  val cycleTemplateStates: List<CycleTemplateState> = emptyList(),
  // Active Workout Draft
  val drafts: List<Draft> = emptyList(),
  val draftSections: List<DraftSection> = emptyList(),
  val draftExercises: List<DraftExercise> = emptyList(),
  val draftSets: List<DraftSet> = emptyList(),
  val draftMuscleSlots: List<DraftMuscleSlot> = emptyList(),
  // Commits & Frozen History
  val commits: List<Commit> = emptyList(),
  val commitSegments: List<CommitSegment> = emptyList(),
  val commitSections: List<CommitSection> = emptyList(),
  val commitExercises: List<CommitExercise> = emptyList(),
  val commitSets: List<CommitSet> = emptyList(),
  val predictionTelemetry: List<PredictionTelemetry> = emptyList(),
  // Progression, Health & Recovery
  val ledgerEntries: List<LedgerEntry> = emptyList(),
  val achievementProgress: List<AchievementProgress> = emptyList(),
  val quarterlyRewindSnapshots: List<QuarterlyRewindSnapshot> = emptyList(),
  val bodyweightRecords: List<BodyweightRecord> = emptyList(),
  val recoveryWindows: List<RecoveryWindow> = emptyList(),
  // Calibration, Derived Cache, Analytics & Preferences
  val exerciseCalibrations: List<ExerciseCalibration> = emptyList(),
  val exerciseMuscleScales: List<ExerciseMuscleScale> = emptyList(),
  val muscleStrengthIndices: List<MuscleStrengthIndex> = emptyList(),
  val templateMuscleBaselines: List<TemplateMuscleBaseline> = emptyList(),
  val derivedDailySnapshots: List<DerivedDailySnapshot> = emptyList(),
  val customChartConfigs: List<CustomChartConfig> = emptyList(),
  val cachedInsights: List<CachedInsight> = emptyList(),
  val userPreferences: UserPreferences = UserPreferences(),
)
