package me.fru1t.gitgood.core.contracts.debrief

import java.time.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.ExerciseCalibrationDelta
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.FrozenCalibrationDiff
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleScaleDelta
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.model.XpBucket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DebriefContractsSerializationTest {

  private val json = Json

  @Test
  fun debriefSnapshotAndPatchRoundTrip() {
    val patch = DebriefInputPatch(
      exerciseRirUpdates = mapOf("ce-1" to RirFeedback.MODERATE, "ce-2" to null),
      overallSentiment = WorkoutSentiment.GOOD,
      debriefNote = "Solid synthetic session.",
      updateDebriefNote = true,
      updateTemplateRequested = true,
    )
    assertEquals(patch, json.decodeFromString<DebriefInputPatch>(json.encodeToString(patch)))

    val snapshot = DebriefSnapshot(
      commitId = "c-100",
      segmentId = "seg-100",
      segmentIndex = 2,
      totalSegmentsInCommit = 2,
      availableSegmentIds = listOf("seg-099", "seg-100"),
      localDate = LocalDate.of(2026, 11, 29),
      originType = OriginType.TEMPLATE,
      finalizationStatus = FinalizationStatus.FINALIZED,
      lootboxOpened = false,
      unansweredRirExercises = listOf(
        UnansweredRirItem(
          commitExerciseId = "ce-1",
          exerciseId = "ex-bench",
          canonicalName = "Barbell Bench Press",
          workingSetsCount = 4,
          selectedRir = RirFeedback.MODERATE,
        ),
      ),
      overallSentiment = WorkoutSentiment.GOOD,
      debriefNote = "Solid synthetic session.",
      updateTemplateRequested = true,
      canUpdateTemplate = true,
      workoutTemplateId = "tpl-push-a",
      workoutTemplateName = "Push A",
      elapsedDurationMs = 2_400_000L,
      workingSetsCount = 8,
      totalCompletedReps = 72,
      workoutDiff = WorkoutDiffSummary(
        exerciseDiffs = listOf(
          ExerciseDiffItem(
            exerciseId = "ex-bench",
            canonicalName = "Barbell Bench Press",
            currentVolumeSi = 2400.0,
            baselineVolumeSi = 2200.0,
            volumeDeltaPct = 9.09,
            bestSetSummary = "100 kg x 8",
            prTypes = setOf(PrType.ESTIMATED_MAX),
          ),
        ),
        muscleDiffs = listOf(
          MuscleDiffItem(
            muscleId = MajorMuscleGroup.CHEST,
            currentLoad = 1.45,
            baselineLoad = 1.20,
            deltaPct = 20.8,
          ),
        ),
        totalEffectiveTonnageSi = 3200.0,
        totalWorkingSets = 8,
      ),
      muscleLoadPercents = listOf(
        MuscleLoadPercentItem(
          muscleId = MajorMuscleGroup.CHEST,
          sessionLoad = 1.45,
          expectedLoad = 1.20,
          percentOfExpected = 120.8,
          isCapacityHigh = true,
        ),
      ),
      systemicRatio = 1.15,
      capacityHighMuscles = listOf(MajorMuscleGroup.CHEST),
      templateCompletionResult = TemplateCompletionResult(
        templateId = "tpl-push-a",
        templateName = "Push A",
        status = TemplateCompletionStatus.COMPLETE,
        branchId = "br-ppl",
        cycleId = "cyc-1",
        cycleSequenceIntact = true,
        cycleClosed = false,
      ),
      subRegionShift = SubRegionShiftSummary(
        window = SubRegionWindow.DAYS_42,
        beforeL1Error = 0.14,
        afterL1Error = 0.11,
        items = listOf(
          SubRegionShiftItem(
            subRegion = MuscleSubRegion.MID_CHEST,
            beforeShare = 0.42,
            afterShare = 0.45,
            targetShare = 0.45,
          ),
        ),
      ),
      lootChestItems = LootChestSummary(
        totalXpDelta = 310,
        bucketA = listOf(
          LootLineItem(
            label = "Chest Base Stimulus",
            xpAmount = 180,
            bucket = XpBucket.A,
            muscleId = MajorMuscleGroup.CHEST,
            category = LootItemCategory.BASE_STIMULUS,
          ),
        ),
        bucketB = listOf(
          LootLineItem(
            label = "Streak Consistency",
            xpAmount = 50,
            bucket = XpBucket.B,
            category = LootItemCategory.STREAK,
          ),
        ),
        deltaNote = "Same-day segment #2 delta applied.",
        levelUps = listOf(
          LevelUpEvent(
            track = LevelTrack.SEASONAL_MUSCLE,
            muscleId = MajorMuscleGroup.CHEST,
            previousLevel = 3,
            newLevel = 4,
          ),
        ),
        unlockedAchievements = listOf(AchievementId.FIRST_PR),
      ),
      calibrationDiff = FrozenCalibrationDiff(
        exerciseDeltas = listOf(
          ExerciseCalibrationDelta(
            exerciseId = "ex-bench",
            previousKe = 0.045,
            newKe = 0.047,
            muscleScaleDeltas = listOf(
              MuscleScaleDelta(
                muscleId = MajorMuscleGroup.CHEST,
                previousSem = 1.0,
                newSem = 1.05,
              ),
            ),
          ),
        ),
      ),
    )

    val encoded = json.encodeToString(snapshot)
    assertEquals(snapshot, json.decodeFromString<DebriefSnapshot>(encoded))
  }

  @Test
  fun finalizedReceiptRoundTripAndLevelUpInvariant() {
    val receipt = FinalizedReceipt(
      commitId = "c-100",
      segmentId = "seg-100",
      localDate = LocalDate.of(2026, 11, 29),
      seasonId = SeasonId.parse("2026-Q4"),
      isClosedSeason = false,
      xpDeltaTotal = 250,
      lootboxOpened = true,
      templateCompletionStatus = TemplateCompletionStatus.COMPLETE,
      levelUps = listOf(
        LevelUpEvent(
          track = LevelTrack.LIFETIME_ATHLETE,
          previousLevel = 8,
          newLevel = 9,
        ),
      ),
      prCount = 1,
      capacityHighMuscles = listOf(MajorMuscleGroup.CHEST),
    )
    assertEquals(receipt, json.decodeFromString<FinalizedReceipt>(json.encodeToString(receipt)))

    assertThrows(IllegalArgumentException::class.java) {
      LevelUpEvent(
        track = LevelTrack.SEASONAL_ATHLETE,
        previousLevel = 5,
        newLevel = 5,
      )
    }
  }
}
