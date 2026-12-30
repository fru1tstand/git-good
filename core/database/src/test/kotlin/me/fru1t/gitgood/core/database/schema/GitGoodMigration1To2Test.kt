package me.fru1t.gitgood.core.database.schema

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftSectionAggregate
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.store.planning.BranchTemplateStoreImpl
import me.fru1t.gitgood.core.database.store.planning.DraftStoreImpl
import me.fru1t.gitgood.core.model.Draft
import me.fru1t.gitgood.core.model.DraftExercise
import me.fru1t.gitgood.core.model.DraftSection
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.WorkoutTemplate
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GitGoodMigration1To2Test {

  // Room 2.8 SupportSQLiteDriver checks substringAfterLast('/'), which mismatches Windows
  // backslash paths from Robolectric's getDatabasePath(); match openConnection()'s absolutePath.
  private val crossPlatformOpenFactory = SupportSQLiteOpenHelper.Factory { config ->
    val delegate = FrameworkSQLiteOpenHelperFactory().create(config)
    val expectedPath = config.name?.let { config.context.getDatabasePath(it).absolutePath }
    object : SupportSQLiteOpenHelper by delegate {
      override val databaseName: String? get() = expectedPath ?: delegate.databaseName
    }
  }

  @get:Rule
  val helper = MigrationTestHelper(
    InstrumentationRegistry.getInstrumentation(),
    GitGoodDatabase::class.java,
    emptyList(),
    crossPlatformOpenFactory,
  )

  @Test
  fun migrate1To2_preservesExistingDataAndSupportsNewColumns() = runBlocking {
    val dbName = "migration_1_2_test.db"
    helper.createDatabase(dbName, 1).use { v1Db ->
      v1Db.execSQL(
        """
        INSERT INTO workout_templates (id, name, created_at_utc, updated_at_utc)
        VALUES ('tpl_v1', 'Upper A', 1000, 1000)
        """.trimIndent(),
      )
      v1Db.execSQL(
        """
        INSERT INTO template_items (
          id, template_id, sort_order, item_type, exercise_id,
          slot_family_id, slot_major_muscle_id, slot_sub_region_id, slot_movement_verb,
          custom_section_title, target_set_count, reactive_goal_min, reactive_goal_max,
          warmup_set_count, warmup_flags_json, rest_seconds_override, superset_group_id, target_zone
        ) VALUES (
          'ti_v1', 'tpl_v1', 0, 'EXACT_EXERCISE', 'ex_bench',
          NULL, NULL, NULL, NULL,
          NULL, 3, 6, 10,
          0, '[]', NULL, NULL, NULL
        )
        """.trimIndent(),
      )
      v1Db.execSQL(
        """
        INSERT INTO drafts (
          id, state, origin_type, origin_local_date, workout_template_id, branch_id,
          copied_from_template_name, effort_slider, started_at_utc, last_activity_at_utc,
          first_set_timestamp_utc, elapsed_ms, set_count_mode, muscle_slots_json
        ) VALUES (
          'draft_v1', 'DRAFT', 'TEMPLATE', '2026-02-01', 'tpl_v1', NULL,
          NULL, 6, 1000, 1000,
          NULL, 0, 'FIXED_3', '[]'
        )
        """.trimIndent(),
      )
      v1Db.execSQL(
        """
        INSERT INTO draft_sections (id, draft_id, sort_order, is_superset_group)
        VALUES ('dsec_v1', 'draft_v1', 0, 0)
        """.trimIndent(),
      )
      v1Db.execSQL(
        """
        INSERT INTO draft_exercises (
          id, section_id, exercise_id, exercise_version_id, sort_order,
          custom_section_title, rest_seconds_override, station_snapshot_json, target_zone,
          is_cut_short, rir_feedback, auto_filled_from_muscle_slot_id, is_set_count_manually_edited
        ) VALUES (
          'dex_v1', 'dsec_v1', 'ex_bench', 'ex_bench_v1', 0,
          NULL, NULL, '{}', NULL,
          0, NULL, NULL, 0
        )
        """.trimIndent(),
      )
    }

    helper.runMigrationsAndValidate(dbName, 2, true, GitGoodDatabase.MIGRATION_1_2).close()

    val context = ApplicationProvider.getApplicationContext<Context>()
    val migratedDb = Room.databaseBuilder(context, GitGoodDatabase::class.java, dbName)
      .addMigrations(GitGoodDatabase.MIGRATION_1_2)
      .allowMainThreadQueries()
      .build()

    try {
      val dispatchers = FakeDispatcherProvider()
      val planningStore = BranchTemplateStoreImpl(migratedDb.planningDao(), dispatchers)
      val draftStore = DraftStoreImpl(migratedDb.draftDao(), dispatchers)

      val tpl = planningStore.getTemplate("tpl_v1")
      assertNotNull(tpl)
      assertEquals(1, tpl!!.items.size)
      assertNull(tpl.items.single().stationPresetOverrideId)
      assertNull(tpl.items.single().setupNotesOverride)

      val draft = draftStore.getActiveDraft()
      assertNotNull(draft)
      assertFalse(draft!!.draft.isEffortLocked)
      assertNull(draft.sections.single().exercises.single().exercise.setupNotesOverride)

      planningStore.upsertTemplate(
        WorkoutTemplateWithItems(
          template = WorkoutTemplate("tpl_v2", "Upper B", 2000L, 2000L),
          items = listOf(
            TemplateItem(
              id = "ti_v2",
              templateId = "tpl_v2",
              sortOrder = 0,
              itemType = TemplateItemType.EXACT_EXERCISE,
              exerciseId = "ex_bench",
              targetSetCount = 3,
              reactiveGoalMin = 6,
              reactiveGoalMax = 10,
              stationPresetOverrideId = "preset_cable",
              setupNotesOverride = "Pin 5, wide bar",
            ),
          ),
        ),
      )
      val roundTripTpl = planningStore.getTemplate("tpl_v2")!!
      assertEquals("preset_cable", roundTripTpl.items.single().stationPresetOverrideId)
      assertEquals("Pin 5, wide bar", roundTripTpl.items.single().setupNotesOverride)

      draftStore.upsertDraft(
        DraftAggregate(
          draft = Draft(
            id = "draft_v2",
            state = DraftState.ACTIVE,
            originType = OriginType.TEMPLATE,
            originLocalDate = LocalDate.of(2026, 2, 2),
            workoutTemplateId = "tpl_v2",
            effortSlider = 7,
            startedAtUtc = 2000L,
            lastActivityAtUtc = 2000L,
            isEffortLocked = true,
          ),
          sections = listOf(
            DraftSectionAggregate(
              section = DraftSection("dsec_v2", "draft_v2", sortOrder = 0),
              exercises = listOf(
                DraftExerciseAggregate(
                  exercise = DraftExercise(
                    id = "dex_v2",
                    sectionId = "dsec_v2",
                    exerciseId = "ex_bench",
                    exerciseVersionId = "ex_bench_v1",
                    sortOrder = 0,
                    stationSnapshot = StationSnapshot(),
                    setupNotesOverride = "Seat 4, pause at chest",
                  ),
                  sets = emptyList(),
                ),
              ),
            ),
          ),
        ),
      )
      val roundTripDraft = draftStore.getActiveDraft()!!
      assertTrue(roundTripDraft.draft.isEffortLocked)
      assertEquals(
        "Seat 4, pause at chest",
        roundTripDraft.sections.single().exercises.single().exercise.setupNotesOverride,
      )
    } finally {
      migratedDb.close()
    }
  }
}
