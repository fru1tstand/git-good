package me.fru1t.gitgood.core.database.seedloader

import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.StationPreset

@Serializable
data class SeedCatalogPayload(
  val catalogVersion: Int = 1,
  val stationPresets: List<StationPreset> = emptyList(),
  val families: List<ExerciseFamily>,
  val exercises: List<SeedExerciseEntry>,
)

@Serializable
data class SeedExerciseEntry(
  val uuid: String,
  val canonicalName: String,
  val synonyms: List<String> = emptyList(),
  val familyId: String,
  val movementVerb: MovementVerb,
  val equipmentType: EquipmentType,
  val isHidden: Boolean = false,
  val isBodyweightRelative: Boolean = false,
  val setupNotes: String? = null,
  val defaultRestSeconds: Int? = null,
  val defaultStationPresetId: String? = null,
  val systemicCostFactor: Double,
  val measurementProfile: MeasurementProfile,
  val majorSubregionRatios: MajorSubregionRatios,
)
