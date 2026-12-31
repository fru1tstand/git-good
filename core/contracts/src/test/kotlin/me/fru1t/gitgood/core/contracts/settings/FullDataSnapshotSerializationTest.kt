package me.fru1t.gitgood.core.contracts.settings

import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.Branch
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.DraftMuscleSlot
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.model.VibratePattern
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.model.WorkoutTemplate
import me.fru1t.gitgood.core.model.XpBucket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FullDataSnapshotSerializationTest {

  private val json = Json

  @Test
  fun fullDataSnapshotRoundTripAndZeroApiKeyInvariant() {
    val date = LocalDate.of(2026, 11, 29)
    val season = SeasonId.parse("2026-Q4")
    val snapshot = FullDataSnapshot(
      schemaVersion = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
      exportedAtUtc = 1_700_000_000_000L,
      appVersion = "1.0.0",
      exerciseFamilies = listOf(ExerciseFamily("fam-1", "Press", MajorMuscleGroup.CHEST, ReactiveDimension.REPS)),
      exercises = listOf(
        Exercise(
          uuid = "ex-1",
          canonicalName = "Synthetic Press",
          activeVersionId = "ev-1",
          movementVerb = MovementVerb.PRESS,
          equipmentType = EquipmentType.BARBELL,
          createdAtUtc = 1_700_000_000_000L,
        ),
      ),
      exerciseVersions = listOf(
        ExerciseVersion(
          id = "ev-1",
          exerciseId = "ex-1",
          versionNum = 1,
          majorSubregionRatios = MajorSubregionRatios(mapOf(MajorMuscleGroup.CHEST to 1.0)),
          measurementProfile = MeasurementProfile(
            anchorDimension = AnchorDimension.WEIGHT,
            anchorUnitClass = AnchorUnitClass.MASS_KG,
            reactiveDimension = ReactiveDimension.REPS,
          ),
          familyId = "fam-1",
          systemicCostFactor = 1.2,
          createdAtUtc = 1_700_000_000_000L,
        ),
      ),
      stationPresets = listOf(StationPreset("st-1", "Standard Barbell")),
      branches = listOf(Branch("br-1", "Upper Lower", createdAtUtc = 1_700_000_000_000L, updatedAtUtc = 1_700_000_000_000L)),
      workoutTemplates = listOf(WorkoutTemplate("tpl-1", "Upper A", createdAtUtc = 1_700_000_000_000L, updatedAtUtc = 1_700_000_000_000L)),
      draftMuscleSlots = listOf(DraftMuscleSlot(id = "ms-1", majorMuscleId = MajorMuscleGroup.BACK, targetWorkingSets = 3, sortOrder = 0)),
      commits = listOf(
        Commit(
          id = "c-1",
          localDate = date,
          timestampUtc = 1_700_000_000_000L,
          createdAtUtc = 1_700_000_000_000L,
          utcOffsetMinutes = -480,
          ianaZoneId = "America/Los_Angeles",
          seasonId = season,
        ),
      ),
      ledgerEntries = listOf(
        LedgerEntry(
          id = "led-1",
          localDate = date,
          createdAtUtc = 1_700_000_000_000L,
          seasonId = season,
          countsTowardSeasonal = true,
          sourceType = LedgerSourceType.COMMIT,
          bucket = XpBucket.A,
          xpDelta = 100,
          muscleId = MajorMuscleGroup.CHEST,
          commitId = "c-1",
          description = "Set XP",
        ),
      ),
      bodyweightRecords = listOf(
        BodyweightRecord(
          id = "bw-1",
          timestampUtc = 1_700_000_000_000L,
          createdAtUtc = 1_700_000_000_000L,
          utcOffsetMinutes = -480,
          ianaZoneId = "America/Los_Angeles",
          localDate = date,
          rawValue = 175.0,
          unit = WeightUnit.LB,
        ),
      ),
      recoveryWindows = listOf(
        RecoveryWindow(
          id = "rw-1",
          type = RecoveryWindowType.VACATION,
          startLocalDate = date.minusDays(2),
          endLocalDate = date,
        ),
      ),
      userPreferences = UserPreferences(
        unitSystem = UnitSystem.METRIC,
        weekStartDay = DayOfWeek.SUNDAY,
        vibratePattern = VibratePattern.NONE,
        playerVisualMode = PlayerVisualMode.FEMALE,
      ),
    )

    val encoded = json.encodeToString(snapshot)
    val decoded = json.decodeFromString<FullDataSnapshot>(encoded)
    assertEquals(snapshot, decoded)
    assertEquals(1, DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION)

    val rootKeys = json.parseToJsonElement(encoded).jsonObject.keys
    val prefKeys = json.parseToJsonElement(encoded).jsonObject["userPreferences"]?.jsonObject?.keys.orEmpty()
    val allKeysLower = (rootKeys + prefKeys).map { it.lowercase() }
    val forbiddenSecretKeyFragments = listOf("apikey", "api_key", "gemini", "secret", "credential", "password", "token")
    for (fragment in forbiddenSecretKeyFragments) {
      assertFalse(
        "FullDataSnapshot must never serialize secret/credential key containing '$fragment'",
        allKeysLower.any { it.contains(fragment) },
      )
    }
  }

  @Test
  fun portabilityReceiptsAndMetaRoundTrip() {
    val meta = DataFileMeta(
      schemaVersion = 1,
      exportedAtUtc = 1_700_000_000_000L,
      appVersion = "1.0.0",
      commitCount = 10,
      exerciseCount = 220,
      templateCount = 4,
      migrationRequired = false,
    )
    assertEquals(meta, json.decodeFromString<DataFileMeta>(json.encodeToString(meta)))

    val exportReceipt = ExportReceipt("content://saf/backup.json", 1, 1_700_000_000_000L, 10, 4096L)
    assertEquals(exportReceipt, json.decodeFromString<ExportReceipt>(json.encodeToString(exportReceipt)))

    val restoreReceipt = RestoreReceipt(1, 1, 10, 220, 1_700_000_050_000L)
    assertEquals(restoreReceipt, json.decodeFromString<RestoreReceipt>(json.encodeToString(restoreReceipt)))
  }
}
