package me.fru1t.gitgood.core.database.store.analytics

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.seedloader.CatalogSeedLoader
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CatalogAssetSeedTest {
  private lateinit var db: GitGoodDatabase
  private lateinit var seedLoader: CatalogSeedLoader

  @Before
  fun setup() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, GitGoodDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    seedLoader = CatalogSeedLoader(
      db = db,
      catalogDao = db.catalogDao(),
      planningDao = db.planningDao(),
      clockProvider = FakeClockProvider(),
      dispatcherProvider = FakeDispatcherProvider(),
    )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun catalogSeedLoaderLoadsBundledCatalogAndStarterPlansOnceIdempotently() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()

    val firstResult = seedLoader.seedFromAssetsIfPresent(context)
    assertTrue(firstResult.loaded)
    assertEquals(16, firstResult.stationPresetsInserted)
    assertEquals(58, firstResult.familiesInserted)
    assertEquals(260, firstResult.exercisesInserted)
    assertEquals(8, firstResult.starterWorkoutsInserted)
    assertEquals(2, firstResult.starterRotationsInserted)

    val catalogDao = db.catalogDao()
    val planningDao = db.planningDao()
    assertEquals(260, catalogDao.getAllExercises().size)
    assertEquals(260, catalogDao.getAllVersions().size)
    val cableChestPress = catalogDao.getAllExercises().firstOrNull { it.catalogSlug == "ex_cable_chest_press" }
    assertNotNull(cableChestPress)
    assertTrue(cableChestPress!!.isHidden)
    assertEquals(58, catalogDao.getAllFamilies().size)
    assertEquals(16, catalogDao.getAllStationPresets().size)
    assertEquals(8, planningDao.countTemplates())
    assertEquals(2, planningDao.countBranches())

    // Preserve a user edit and delete one starter template + one branch; re-seeding must not overwrite or re-seed.
    val bench = catalogDao.getAllExercises().first { it.catalogSlug == "ex_barbell_bench_press" }
    catalogDao.upsertExercise(
      bench.copy(canonicalName = "My Bench", isUserEdited = true),
    )
    planningDao.deleteTemplateById("wkt_3d_fb_a")
    planningDao.deleteBranchById("rot_3day_maintenance")

    val secondResult = seedLoader.seedFromAssetsIfPresent(context)
    assertTrue(secondResult.loaded)
    assertEquals(0, secondResult.exercisesInserted)
    assertEquals(0, secondResult.familiesInserted)
    assertEquals(0, secondResult.stationPresetsInserted)
    assertEquals(0, secondResult.starterWorkoutsInserted)
    assertEquals(0, secondResult.starterRotationsInserted)
    assertEquals(260, catalogDao.getAllExercises().size)
    assertEquals(7, planningDao.countTemplates())
    assertEquals(1, planningDao.countBranches())
    assertEquals("My Bench", catalogDao.getExerciseById(bench.uuid)!!.canonicalName)
  }
}
