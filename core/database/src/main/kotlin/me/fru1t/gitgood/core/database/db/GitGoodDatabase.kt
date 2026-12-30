package me.fru1t.gitgood.core.database.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import me.fru1t.gitgood.core.database.converter.RoomConverters
import me.fru1t.gitgood.core.database.dao.CalibrationCacheDao
import me.fru1t.gitgood.core.database.dao.CatalogDao
import me.fru1t.gitgood.core.database.dao.CommitDao
import me.fru1t.gitgood.core.database.dao.DraftDao
import me.fru1t.gitgood.core.database.dao.PlanningDao
import me.fru1t.gitgood.core.database.dao.ProgressionRecoveryDao
import me.fru1t.gitgood.core.database.entity.AchievementProgressEntity
import me.fru1t.gitgood.core.database.entity.AppMetadataEntity
import me.fru1t.gitgood.core.database.entity.BodyweightRecordEntity
import me.fru1t.gitgood.core.database.entity.BranchCycleEntity
import me.fru1t.gitgood.core.database.entity.BranchEntity
import me.fru1t.gitgood.core.database.entity.BranchTemplateLinkEntity
import me.fru1t.gitgood.core.database.entity.CachedInsightEntity
import me.fru1t.gitgood.core.database.entity.CommitEntity
import me.fru1t.gitgood.core.database.entity.CommitExerciseEntity
import me.fru1t.gitgood.core.database.entity.CommitSectionEntity
import me.fru1t.gitgood.core.database.entity.CommitSegmentEntity
import me.fru1t.gitgood.core.database.entity.CommitSetEntity
import me.fru1t.gitgood.core.database.entity.CustomChartConfigEntity
import me.fru1t.gitgood.core.database.entity.CycleTemplateStateEntity
import me.fru1t.gitgood.core.database.entity.DerivedDailySnapshotEntity
import me.fru1t.gitgood.core.database.entity.DraftEntity
import me.fru1t.gitgood.core.database.entity.DraftExerciseEntity
import me.fru1t.gitgood.core.database.entity.DraftSectionEntity
import me.fru1t.gitgood.core.database.entity.DraftSetEntity
import me.fru1t.gitgood.core.database.entity.ExerciseCalibrationEntity
import me.fru1t.gitgood.core.database.entity.ExerciseEntity
import me.fru1t.gitgood.core.database.entity.ExerciseFamilyEntity
import me.fru1t.gitgood.core.database.entity.ExerciseMuscleScaleEntity
import me.fru1t.gitgood.core.database.entity.ExerciseVersionEntity
import me.fru1t.gitgood.core.database.entity.LedgerEntryEntity
import me.fru1t.gitgood.core.database.entity.MuscleStrengthIndexEntity
import me.fru1t.gitgood.core.database.entity.PredictionTelemetryEntity
import me.fru1t.gitgood.core.database.entity.QuarterlyRewindSnapshotEntity
import me.fru1t.gitgood.core.database.entity.RecoveryWindowEntity
import me.fru1t.gitgood.core.database.entity.SoftConsolidationDismissalEntity
import me.fru1t.gitgood.core.database.entity.StationPresetEntity
import me.fru1t.gitgood.core.database.entity.TemplateItemEntity
import me.fru1t.gitgood.core.database.entity.TemplateMuscleBaselineEntity
import me.fru1t.gitgood.core.database.entity.WorkoutTemplateEntity

@Database(
  entities = [
    // Catalog & Equipment
    StationPresetEntity::class,
    ExerciseFamilyEntity::class,
    ExerciseEntity::class,
    ExerciseVersionEntity::class,
    SoftConsolidationDismissalEntity::class,
    AppMetadataEntity::class,
    // Planning
    BranchEntity::class,
    WorkoutTemplateEntity::class,
    BranchTemplateLinkEntity::class,
    TemplateItemEntity::class,
    BranchCycleEntity::class,
    CycleTemplateStateEntity::class,
    // Draft
    DraftEntity::class,
    DraftSectionEntity::class,
    DraftExerciseEntity::class,
    DraftSetEntity::class,
    // Commits & Telemetry
    CommitEntity::class,
    CommitSegmentEntity::class,
    CommitSectionEntity::class,
    CommitExerciseEntity::class,
    CommitSetEntity::class,
    PredictionTelemetryEntity::class,
    // Progression, Health & Recovery
    LedgerEntryEntity::class,
    AchievementProgressEntity::class,
    QuarterlyRewindSnapshotEntity::class,
    BodyweightRecordEntity::class,
    RecoveryWindowEntity::class,
    // Calibration & Derived Cache
    ExerciseCalibrationEntity::class,
    ExerciseMuscleScaleEntity::class,
    MuscleStrengthIndexEntity::class,
    TemplateMuscleBaselineEntity::class,
    DerivedDailySnapshotEntity::class,
    CustomChartConfigEntity::class,
    CachedInsightEntity::class,
  ],
  version = 2,
  exportSchema = true,
)
@TypeConverters(RoomConverters::class)
abstract class GitGoodDatabase : RoomDatabase() {
  abstract fun catalogDao(): CatalogDao
  abstract fun planningDao(): PlanningDao
  abstract fun draftDao(): DraftDao
  abstract fun commitDao(): CommitDao
  abstract fun progressionRecoveryDao(): ProgressionRecoveryDao
  abstract fun calibrationCacheDao(): CalibrationCacheDao

  companion object {
    const val DATABASE_NAME = "git_good.db"

    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE template_items ADD COLUMN station_preset_override_id TEXT")
        db.execSQL("ALTER TABLE template_items ADD COLUMN setup_notes_override TEXT")
        db.execSQL("ALTER TABLE draft_exercises ADD COLUMN setup_notes_override TEXT")
        db.execSQL("ALTER TABLE drafts ADD COLUMN effort_locked INTEGER NOT NULL DEFAULT 0")
      }
    }
  }
}
