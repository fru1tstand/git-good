package me.fru1t.gitgood.core.model

import java.time.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainModelsAndDraftStateTest {

  @Test
  fun seasonIdDateBoundariesAndNavigation() {
    val q1 = SeasonId.fromLocalDate(LocalDate.of(2026, 2, 15))
    assertEquals("2026-Q1", q1.value)
    assertEquals(LocalDate.of(2026, 1, 1), q1.startLocalDate)
    assertEquals(LocalDate.of(2026, 3, 31), q1.endLocalDate)
    assertEquals(SeasonId.parse("2025-Q4"), q1.previous())
    assertEquals(SeasonId.parse("2026-Q2"), q1.next())

    val q4 = SeasonId.fromLocalDate(LocalDate.of(2026, 11, 29))
    assertEquals("2026-Q4", q4.value)
    assertEquals(LocalDate.of(2026, 10, 1), q4.startLocalDate)
    assertEquals(LocalDate.of(2026, 12, 31), q4.endLocalDate)
    assertEquals(SeasonId.parse("2027-Q1"), q4.next())
    assertTrue(q1 < q4)

    assertThrows(IllegalArgumentException::class.java) { SeasonId.parse("2026-Q5") }
    assertThrows(IllegalArgumentException::class.java) { SeasonId.parse("26-Q1") }
  }

  @Test
  fun deriveDraftStateRespectsIdlePersistedAndStaleBoundary() {
    assertEquals(DerivedDraftState.IDLE, deriveDraftState(null, nowUtcMillis = 1_000_000L))

    val baseDraft = Draft(
      id = "d1",
      state = DraftState.ACTIVE,
      originType = OriginType.TEMPLATE,
      originLocalDate = LocalDate.of(2026, 11, 29),
      startedAtUtc = 1_000_000L,
      lastActivityAtUtc = 1_000_000L,
    )
    assertEquals(
      DerivedDraftState.ACTIVE,
      deriveDraftState(baseDraft, nowUtcMillis = 1_000_000L + DEFAULT_STALE_DRAFT_THRESHOLD_MS),
    )
    assertEquals(
      DerivedDraftState.STALE,
      deriveDraftState(baseDraft, nowUtcMillis = 1_000_000L + DEFAULT_STALE_DRAFT_THRESHOLD_MS + 1L),
    )
    assertEquals(
      DerivedDraftState.PAUSED,
      deriveDraftState(baseDraft.copy(state = DraftState.PAUSED), nowUtcMillis = 1_000_000L),
    )
  }

  @Test
  fun setAttributesFollowSetTagMatrixRules() {
    val working = SetAttributes()
    assertTrue(working.isWorkingSet)
    assertTrue(working.isEligibleForStimulus)
    assertTrue(working.isEligibleForXp)
    assertTrue(working.isEligibleForTopSetCalibration)
    assertTrue(working.isEligibleForPr)
    assertTrue(working.isEligibleForFailureInference)
    assertTrue(working.isEligibleForStreakCredit)
    assertEquals(1.0, working.fatigueMultiplier, 1e-9)

    val warmup = SetAttributes(warmup = true)
    assertFalse(warmup.isWorkingSet)
    assertFalse(warmup.isEligibleForStimulus)
    assertFalse(warmup.isEligibleForXp)
    assertFalse(warmup.isEligibleForStreakCredit)
    assertEquals(0.0, warmup.fatigueMultiplier, 1e-9)

    val dropSet = SetAttributes(dropSet = true)
    assertTrue(dropSet.isEligibleForStimulus)
    assertEquals(0.75, dropSet.fatigueMultiplier, 1e-9)
    assertFalse(dropSet.isEligibleForTopSetCalibration)
    assertFalse(dropSet.isEligibleForPr)
    assertFalse(dropSet.isEligibleForFailureInference)

    val restPause = SetAttributes(restPause = true)
    assertTrue(restPause.isEligibleForXp)
    assertFalse(restPause.isEligibleForPr)

    val finisher = SetAttributes(finisher = true)
    assertTrue(finisher.isEligibleForStreakCredit)
    assertFalse(finisher.isEligibleForTopSetCalibration)
  }

  @Test
  fun recoveryPrecedenceOrdersStrictly() {
    assertEquals(
      EffectiveRecoveryMode.NONE,
      EffectiveRecoveryMode.resolvePrecedence(emptyList()),
    )
    assertEquals(
      EffectiveRecoveryMode.INJURY,
      EffectiveRecoveryMode.resolvePrecedence(
        listOf(EffectiveRecoveryMode.DELOAD, EffectiveRecoveryMode.INJURY),
      ),
    )
    assertEquals(
      EffectiveRecoveryMode.VACATION,
      EffectiveRecoveryMode.resolvePrecedence(
        listOf(
          EffectiveRecoveryMode.DELOAD,
          EffectiveRecoveryMode.INJURY,
          EffectiveRecoveryMode.VACATION,
        ),
      ),
    )
    assertEquals(
      EffectiveRecoveryMode.LAYOFF_REENTRY,
      EffectiveRecoveryMode.resolvePrecedence(EffectiveRecoveryMode.entries),
    )

    val window = RecoveryWindow(
      id = "rw1",
      type = RecoveryWindowType.DELOAD,
      startLocalDate = LocalDate.of(2026, 11, 10),
      endLocalDate = LocalDate.of(2026, 11, 16),
    )
    assertTrue(window.isActiveOn(LocalDate.of(2026, 11, 10)))
    assertTrue(window.isActiveOn(LocalDate.of(2026, 11, 16)))
    assertFalse(window.isActiveOn(LocalDate.of(2026, 11, 9)))
    assertFalse(window.isActiveOn(LocalDate.of(2026, 11, 17)))
  }

  @Test
  fun achievementCatalogContainsAllElevenSiEntries() {
    assertEquals(11, AchievementCatalog.all.size)
    assertEquals(
      6,
      AchievementCatalog.all.count { it.cadence == AchievementCadence.ONE_OFF },
    )
    assertEquals(
      5,
      AchievementCatalog.all.count { it.cadence == AchievementCadence.RECURRING },
    )
    assertEquals(
      804_672.0,
      AchievementCatalog.byId(AchievementId.IM_GONNA_BE).targetSi,
      1e-9,
    )
    assertEquals(
      45_359.0,
      AchievementCatalog.byId(AchievementId.HEAVY_HAULER).targetSi,
      1e-9,
    )
  }

  @Test
  fun serializationRoundTripPreservesModels() {
    val json = Json { encodeDefaults = true }
    val prefs = UserPreferences(
      vibratePattern = VibratePattern.NONE,
      playerVisualMode = PlayerVisualMode.FEMALE,
      unviewedRewindSeasonId = SeasonId.parse("2026-Q3"),
      lastCatchupLocalDate = LocalDate.of(2026, 11, 29),
    )
    val encodedPrefs = json.encodeToString(prefs)
    assertEquals(prefs, json.decodeFromString<UserPreferences>(encodedPrefs))

    val commit = Commit(
      id = "c1",
      localDate = LocalDate.of(2026, 11, 29),
      timestampUtc = 1_700_000_000_000L,
      createdAtUtc = 1_700_000_000_000L,
      utcOffsetMinutes = -480,
      ianaZoneId = "America/Los_Angeles",
      seasonId = SeasonId.parse("2026-Q4"),
    )
    val encodedCommit = json.encodeToString(commit)
    assertEquals(commit, json.decodeFromString<Commit>(encodedCommit))

    val draft = Draft(
      id = "d_mode",
      state = DraftState.DRAFT,
      originType = OriginType.BLANK,
      originLocalDate = LocalDate.of(2026, 11, 29),
      startedAtUtc = 1_700_000_000_000L,
      lastActivityAtUtc = 1_700_000_000_000L,
    )
    assertEquals(DraftSetCountMode.FIXED_3, draft.setCountMode)
    assertEquals(3, prefs.defaultWorkingSets)
    val autoDraft = draft.copy(setCountMode = DraftSetCountMode.AUTO)
    assertEquals(autoDraft, json.decodeFromString<Draft>(json.encodeToString(autoDraft)))

    val slot = DraftMuscleSlot(id = "ms_1", majorMuscleId = MajorMuscleGroup.CHEST, targetWorkingSets = 4, sortOrder = 1)
    assertEquals(slot, json.decodeFromString<DraftMuscleSlot>(json.encodeToString(slot)))

    val pinnedSet = DraftSet(
      id = "s_pin",
      draftExerciseId = "dex_1",
      sequenceIndex = 0,
      exerciseVersionId = "ev_1",
      plannedAnchor = 135.0,
      plannedReactive = 8,
      stationSnapshot = StationSnapshot(),
      isAnchorPinned = true,
      isReactivePinned = false,
      basePlannedAnchor = 130.0,
      basePlannedReactive = 10,
      plannedReactiveLeft = 8,
      plannedReactiveRight = 9,
    )
    assertEquals(pinnedSet, json.decodeFromString<DraftSet>(json.encodeToString(pinnedSet)))
  }
}
