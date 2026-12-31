package me.fru1t.gitgood.core.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.cash.turbine.test
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.model.ChimeSound
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.VibrateIntensity
import me.fru1t.gitgood.core.model.VibratePattern
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PreferencesStoreImplTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var dataStoreScope: CoroutineScope
  private lateinit var dataStore: DataStore<Preferences>
  private lateinit var store: PreferencesStoreImpl

  @Before
  fun setUp() {
    dataStoreScope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    val prefsFile = File(tempFolder.root, "gitgood_user_preferences.preferences_pb")
    dataStore = PreferenceDataStoreFactory.create(
      scope = dataStoreScope,
      produceFile = { prefsFile },
    )
    store = PreferencesStoreImpl(dataStore)
  }

  @After
  fun tearDown() {
    dataStoreScope.cancel()
  }

  @Test
  fun firstLaunchDefaults_matchCanonicalUserPreferences() = runTest {
    val prefs = store.getPreferences()

    assertEquals(UserPreferences(), prefs)
    assertEquals(UnitSystem.IMPERIAL, prefs.unitSystem)
    assertEquals(DayOfWeek.MONDAY, prefs.weekStartDay)
    assertEquals(VibratePattern.DOUBLE, prefs.vibratePattern)
    assertEquals(VibrateIntensity.MEDIUM, prefs.vibrateIntensity)
    assertEquals(ChimeSound.DEFAULT_CHIME, prefs.chimeSound)
    assertEquals(0.8f, prefs.chimeVolume, 1e-6f)
    assertEquals(PlayerVisualMode.MALE, prefs.playerVisualMode)
    assertNull(prefs.activeBranchId)
    assertEquals(1.0, prefs.nonagonTargetSharesMap.values.sum(), 1e-6)
    assertEquals(0.22, prefs.nonagonTargetSharesMap.getValue(MajorMuscleGroup.LEGS), 1e-6)
    assertEquals(0.12, prefs.nonagonTargetSharesMap.getValue(MajorMuscleGroup.CARDIO), 1e-6)
    assertEquals(MajorMuscleGroup.defaultNonagonTargetShares(), prefs.nonagonTargetSharesMap)
    MajorMuscleGroup.entries.forEach { group ->
      val groupSum = MuscleSubRegion.forGroup(group).sumOf { prefs.subRegionTargetSharesMap.getValue(it) }
      assertEquals(1.0, groupSum, 1e-6)
    }
    assertNull(prefs.lastCatchupLocalDate)
    assertNull(prefs.unviewedRewindSeasonId)
    assertTrue(prefs.pendingInjuryCheckinIds.isEmpty())
    assertNull(prefs.lastExportAtUtc)
    assertEquals(0.0, prefs.effectiveStreakRaw, 1e-6)
    assertEquals(0, prefs.consecutiveMissedDays)
    assertNull(prefs.layoffReentryStartLocalDate)
  }

  @Test
  fun updatePreferences_roundTripsAllFieldsAndClearsNullables() = runTest {
    val customNonagon = MajorMuscleGroup.entries.associateWith { group ->
      if (group == MajorMuscleGroup.LEGS) 0.20 else 0.10
    }
    val customSubRegions = MuscleSubRegion.defaultTargetShares().toMutableMap().apply {
      put(MuscleSubRegion.MID_CHEST, 0.50)
      put(MuscleSubRegion.UPPER_CHEST, 0.35)
      put(MuscleSubRegion.LOWER_CHEST, 0.15)
    }

    val expected = UserPreferences(
      unitSystem = UnitSystem.METRIC,
      weekStartDay = DayOfWeek.SUNDAY,
      vibratePattern = VibratePattern.NONE,
      vibrateIntensity = VibrateIntensity.STRONG,
      chimeSound = ChimeSound.BELL,
      chimeVolume = 0.35f,
      playerVisualMode = PlayerVisualMode.FEMALE,
      activeBranchId = "branch-hypertrophy-1",
      nonagonTargetSharesMap = customNonagon,
      subRegionTargetSharesMap = customSubRegions,
      lastCatchupLocalDate = LocalDate.of(2026, 4, 18),
      unviewedRewindSeasonId = SeasonId.of(2026, 1),
      pendingInjuryCheckinIds = setOf("inj-shoulder", "inj-knee"),
      lastExportAtUtc = 1_776_500_000_000L,
      effectiveStreakRaw = 12.75,
      consecutiveMissedDays = 2,
      layoffReentryStartLocalDate = LocalDate.of(2026, 4, 1),
    )

    store.observePreferences().test {
      assertEquals(UserPreferences(), awaitItem())

      store.updatePreferences { expected }
      assertEquals(expected, awaitItem())
      assertEquals(expected, store.getPreferences())

      // Clear all nullable fields and empty set
      val cleared = expected.copy(
        activeBranchId = null,
        lastCatchupLocalDate = null,
        unviewedRewindSeasonId = null,
        pendingInjuryCheckinIds = emptySet(),
        lastExportAtUtc = null,
        layoffReentryStartLocalDate = null,
      )
      store.updatePreferences { cleared }
      assertEquals(cleared, awaitItem())
      assertEquals(cleared, store.getPreferences())
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun updatePreferences_rejectsInvalidNonagonTargetShares() = runTest {
    val initial = store.getPreferences()

    // Sum != 1.0
    val badSum = initial.nonagonTargetSharesMap.toMutableMap().apply {
      put(MajorMuscleGroup.LEGS, 0.50)
    }
    assertThrowsIAE {
      store.updatePreferences { it.copy(nonagonTargetSharesMap = badSum) }
    }

    // Negative share
    val negativeShare = initial.nonagonTargetSharesMap.toMutableMap().apply {
      put(MajorMuscleGroup.FOREARMS, -0.05)
      put(MajorMuscleGroup.CHEST, 0.22)
    }
    assertThrowsIAE {
      store.updatePreferences { it.copy(nonagonTargetSharesMap = negativeShare) }
    }

    // Missing muscle group
    val missingGroup = initial.nonagonTargetSharesMap.toMutableMap().apply {
      remove(MajorMuscleGroup.FOREARMS)
      put(MajorMuscleGroup.CHEST, 0.17)
    }
    assertThrowsIAE {
      store.updatePreferences { it.copy(nonagonTargetSharesMap = missingGroup) }
    }

    // NaN share
    val nanShare = initial.nonagonTargetSharesMap.toMutableMap().apply {
      put(MajorMuscleGroup.CORE, Double.NaN)
    }
    assertThrowsIAE {
      store.updatePreferences { it.copy(nonagonTargetSharesMap = nanShare) }
    }

    assertEquals(initial, store.getPreferences())
  }

  @Test
  fun updatePreferences_rejectsInvalidSubRegionTargetShares() = runTest {
    val initial = store.getPreferences()

    // Group sum != 1.0
    val badGroupSum = initial.subRegionTargetSharesMap.toMutableMap().apply {
      put(MuscleSubRegion.MID_CHEST, 0.70)
    }
    assertThrowsIAE {
      store.updatePreferences { it.copy(subRegionTargetSharesMap = badGroupSum) }
    }

    // Negative sub-region share
    val negativeShare = initial.subRegionTargetSharesMap.toMutableMap().apply {
      put(MuscleSubRegion.LOWER_CHEST, -0.10)
      put(MuscleSubRegion.MID_CHEST, 0.70)
    }
    assertThrowsIAE {
      store.updatePreferences { it.copy(subRegionTargetSharesMap = negativeShare) }
    }

    // Infinite share
    val infiniteShare = initial.subRegionTargetSharesMap.toMutableMap().apply {
      put(MuscleSubRegion.LATS, Double.POSITIVE_INFINITY)
    }
    assertThrowsIAE {
      store.updatePreferences { it.copy(subRegionTargetSharesMap = infiniteShare) }
    }

    assertEquals(initial, store.getPreferences())
  }

  @Test
  fun updatePreferences_acceptsSharesWithinEpsilonTolerance() = runTest {
    val almostOne = MajorMuscleGroup.defaultNonagonTargetShares().toMutableMap().apply {
      put(MajorMuscleGroup.LEGS, getValue(MajorMuscleGroup.LEGS) + 5e-5)
    }

    store.updatePreferences { it.copy(nonagonTargetSharesMap = almostOne) }

    assertEquals(almostOne, store.getPreferences().nonagonTargetSharesMap)
  }

  @Test
  fun legacyDataStoreKeys_migrateOneWayAndCleanUpOnNextWrite() = runTest {
    dataStore.edit { out ->
      out[booleanPreferencesKey("vibrate_enabled")] = false
      out[stringPreferencesKey("vibrate_pattern")] = VibratePattern.DOUBLE.name
      out[booleanPreferencesKey("stick_figure_mode")] = true
      out[intPreferencesKey("default_rest_seconds")] = 90
      out[intPreferencesKey("age")] = 32
      out[stringPreferencesKey("sex")] = "FEMALE"
    }

    val migrated = store.getPreferences()
    assertEquals(VibratePattern.NONE, migrated.vibratePattern)
    assertEquals(PlayerVisualMode.STICK, migrated.playerVisualMode)

    // Subsequent update cleans legacy keys so re-enabling vibration works cleanly.
    store.updatePreferences {
      it.copy(vibratePattern = VibratePattern.SINGLE, playerVisualMode = PlayerVisualMode.FEMALE)
    }
    val updated = store.getPreferences()
    assertEquals(VibratePattern.SINGLE, updated.vibratePattern)
    assertEquals(PlayerVisualMode.FEMALE, updated.playerVisualMode)
  }

  private suspend fun assertThrowsIAE(block: suspend () -> Unit) {
    var threw = false
    try {
      block()
    } catch (_: IllegalArgumentException) {
      threw = true
    }
    assertTrue("Expected IllegalArgumentException to be thrown", threw)
  }
}
