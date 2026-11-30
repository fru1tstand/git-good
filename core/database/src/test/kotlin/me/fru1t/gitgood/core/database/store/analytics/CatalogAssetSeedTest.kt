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
      clockProvider = FakeClockProvider(),
      dispatcherProvider = FakeDispatcherProvider(),
    )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun catalogSeedLoaderLoadsBundled235CuratedExercisesIdempotently() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()

    val firstResult = seedLoader.seedFromAssetsIfPresent(context)
    assertTrue(firstResult.loaded)
    assertEquals(235, firstResult.exercisesInserted)

    val catalogDao = db.catalogDao()
    assertEquals(235, catalogDao.getAllExercises().size)
    assertEquals(235, catalogDao.getAllVersions().size)
    assertTrue(catalogDao.getAllFamilies().isNotEmpty())
    assertTrue(catalogDao.getAllStationPresets().isNotEmpty())

    val secondResult = seedLoader.seedFromAssetsIfPresent(context)
    assertTrue(secondResult.loaded)
    assertEquals(0, secondResult.exercisesInserted)
    assertEquals(0, secondResult.familiesInserted)
    assertEquals(0, secondResult.stationPresetsInserted)
    assertEquals(235, catalogDao.getAllExercises().size)
  }
}
