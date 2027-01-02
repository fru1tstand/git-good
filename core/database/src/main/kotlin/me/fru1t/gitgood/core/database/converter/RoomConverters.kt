package me.fru1t.gitgood.core.database.converter

import androidx.room.TypeConverter
import java.time.LocalDate
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.ChartAxisMode
import me.fru1t.gitgood.core.model.ChartSeriesSpec
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.CycleStatus
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.DraftMuscleSlot
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.FixtureTag
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.FrozenCalibrationDiff
import me.fru1t.gitgood.core.model.FrozenLoads
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.RewindHighlights
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.UnitIncrementSteps
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.model.XpBucket

/** Shared kotlinx.serialization configuration used for Room JSON column conversions. */
object RoomJsonCodec {
  val json: Json = Json {
    ignoreUnknownKeys = true
    allowStructuredMapKeys = true
    encodeDefaults = true
  }
}

/** Room type converters for `java.time`, [SeasonId], domain enums, and JSON-serialized columns. */
class RoomConverters {
  private val json: Json get() = RoomJsonCodec.json

  @TypeConverter fun fromLocalDate(value: LocalDate?): String? = value?.toString()
  @TypeConverter fun toLocalDate(raw: String?): LocalDate? = raw?.let(LocalDate::parse)

  @TypeConverter fun fromSeasonId(value: SeasonId?): String? = value?.value
  @TypeConverter fun toSeasonId(raw: String?): SeasonId? = raw?.let(SeasonId::parse)

  @TypeConverter fun fromReactiveDimension(v: ReactiveDimension?): String? = v?.name
  @TypeConverter fun toReactiveDimension(r: String?): ReactiveDimension? = r?.let(ReactiveDimension::valueOf)

  @TypeConverter fun fromMovementVerb(v: MovementVerb?): String? = v?.name
  @TypeConverter fun toMovementVerb(r: String?): MovementVerb? = r?.let(MovementVerb::valueOf)

  @TypeConverter fun fromEquipmentType(v: EquipmentType?): String? = v?.name
  @TypeConverter fun toEquipmentType(r: String?): EquipmentType? = r?.let(EquipmentType::valueOf)

  @TypeConverter fun fromStationEquipmentCategory(v: StationEquipmentCategory?): String? = v?.name
  @TypeConverter fun toStationEquipmentCategory(r: String?): StationEquipmentCategory? =
    r?.let(StationEquipmentCategory::valueOf)

  @TypeConverter fun fromCardioZone(v: CardioZone?): String? = v?.name
  @TypeConverter fun toCardioZone(r: String?): CardioZone? = r?.let(CardioZone::valueOf)

  @TypeConverter fun fromLoadMode(v: LoadMode?): String? = v?.name
  @TypeConverter fun toLoadMode(r: String?): LoadMode? = r?.let(LoadMode::valueOf)

  @TypeConverter fun fromInputUnit(v: InputUnit?): String? = v?.name
  @TypeConverter fun toInputUnit(r: String?): InputUnit? = r?.let(InputUnit::valueOf)

  @TypeConverter fun fromSpeedDisplayUnit(v: SpeedDisplayUnit?): String? = v?.name
  @TypeConverter fun toSpeedDisplayUnit(r: String?): SpeedDisplayUnit? = r?.let(SpeedDisplayUnit::valueOf)

  @TypeConverter fun fromTemplateItemType(v: TemplateItemType?): String? = v?.name
  @TypeConverter fun toTemplateItemType(r: String?): TemplateItemType? = r?.let(TemplateItemType::valueOf)

  @TypeConverter fun fromCycleStatus(v: CycleStatus?): String? = v?.name
  @TypeConverter fun toCycleStatus(r: String?): CycleStatus? = r?.let(CycleStatus::valueOf)

  @TypeConverter fun fromCycleTemplateStatus(v: CycleTemplateStatus?): String? = v?.name
  @TypeConverter fun toCycleTemplateStatus(r: String?): CycleTemplateStatus? = r?.let(CycleTemplateStatus::valueOf)

  @TypeConverter fun fromDraftState(v: DraftState?): String? = v?.name
  @TypeConverter fun toDraftState(r: String?): DraftState? = r?.let(DraftState::valueOf)

  @TypeConverter fun fromDraftSetCountMode(v: DraftSetCountMode?): String? = v?.name
  @TypeConverter fun toDraftSetCountMode(r: String?): DraftSetCountMode? = r?.let(DraftSetCountMode::valueOf)

  @TypeConverter fun fromOriginType(v: OriginType?): String? = v?.name
  @TypeConverter fun toOriginType(r: String?): OriginType? = r?.let(OriginType::valueOf)

  @TypeConverter fun fromRirFeedback(v: RirFeedback?): String? = v?.name
  @TypeConverter fun toRirFeedback(r: String?): RirFeedback? = r?.let(RirFeedback::valueOf)

  @TypeConverter fun fromWorkoutSentiment(v: WorkoutSentiment?): String? = v?.name
  @TypeConverter fun toWorkoutSentiment(r: String?): WorkoutSentiment? = r?.let(WorkoutSentiment::valueOf)

  @TypeConverter fun fromTemplateCompletionStatus(v: TemplateCompletionStatus?): String? = v?.name
  @TypeConverter fun toTemplateCompletionStatus(r: String?): TemplateCompletionStatus? = r?.let(TemplateCompletionStatus::valueOf)

  @TypeConverter fun fromFinalizationStatus(v: FinalizationStatus?): String? = v?.name
  @TypeConverter fun toFinalizationStatus(r: String?): FinalizationStatus? = r?.let(FinalizationStatus::valueOf)

  @TypeConverter fun fromLedgerSourceType(v: LedgerSourceType?): String? = v?.name
  @TypeConverter fun toLedgerSourceType(r: String?): LedgerSourceType? = r?.let(LedgerSourceType::valueOf)

  @TypeConverter fun fromXpBucket(v: XpBucket?): String? = v?.name
  @TypeConverter fun toXpBucket(r: String?): XpBucket? = r?.let(XpBucket::valueOf)

  @TypeConverter fun fromMajorMuscleGroup(v: MajorMuscleGroup?): String? = v?.name
  @TypeConverter fun toMajorMuscleGroup(r: String?): MajorMuscleGroup? = r?.let(MajorMuscleGroup::valueOf)

  @TypeConverter fun fromMuscleSubRegion(v: MuscleSubRegion?): String? = v?.name
  @TypeConverter fun toMuscleSubRegion(r: String?): MuscleSubRegion? = r?.let(MuscleSubRegion::valueOf)

  @TypeConverter fun fromAchievementId(v: AchievementId?): String? = v?.name
  @TypeConverter fun toAchievementId(r: String?): AchievementId? = r?.let(AchievementId::valueOf)

  @TypeConverter fun fromWeightUnit(v: WeightUnit?): String? = v?.name
  @TypeConverter fun toWeightUnit(r: String?): WeightUnit? = r?.let(WeightUnit::valueOf)

  @TypeConverter fun fromRecoveryWindowType(v: RecoveryWindowType?): String? = v?.name
  @TypeConverter fun toRecoveryWindowType(r: String?): RecoveryWindowType? = r?.let(RecoveryWindowType::valueOf)

  @TypeConverter fun fromAnchorUnitClass(v: AnchorUnitClass?): String? = v?.name
  @TypeConverter fun toAnchorUnitClass(r: String?): AnchorUnitClass? = r?.let(AnchorUnitClass::valueOf)

  @TypeConverter fun fromChartAxisMode(v: ChartAxisMode?): String? = v?.name
  @TypeConverter fun toChartAxisMode(r: String?): ChartAxisMode? = r?.let(ChartAxisMode::valueOf)

  @TypeConverter fun fromChartTimeframe(v: ChartTimeframe?): String? = v?.name
  @TypeConverter fun toChartTimeframe(r: String?): ChartTimeframe? = r?.let(ChartTimeframe::valueOf)

  @TypeConverter fun fromStringList(v: List<String>): String = json.encodeToString(v)
  @TypeConverter fun toStringList(r: String): List<String> = json.decodeFromString(r)

  @TypeConverter fun fromBooleanList(v: List<Boolean>): String = json.encodeToString(v)
  @TypeConverter fun toBooleanList(r: String): List<Boolean> = json.decodeFromString(r)

  @TypeConverter fun fromStringSet(v: Set<String>): String = json.encodeToString(v)
  @TypeConverter fun toStringSet(r: String): Set<String> = json.decodeFromString(r)

  @TypeConverter fun fromEquipmentTypeSet(v: Set<EquipmentType>): String = json.encodeToString(v)
  @TypeConverter fun toEquipmentTypeSet(r: String): Set<EquipmentType> = json.decodeFromString(r)

  @TypeConverter fun fromMuscleSet(v: Set<MajorMuscleGroup>): String = json.encodeToString(v)
  @TypeConverter fun toMuscleSet(r: String): Set<MajorMuscleGroup> = json.decodeFromString(r)

  @TypeConverter fun fromFocusMap(v: Map<MajorMuscleGroup, FocusPriority>): String = json.encodeToString(v)
  @TypeConverter fun toFocusMap(r: String): Map<MajorMuscleGroup, FocusPriority> = json.decodeFromString(r)

  @TypeConverter fun fromPinnedValuesMap(v: Map<MetricDimension, Double>): String = json.encodeToString(v)
  @TypeConverter fun toPinnedValuesMap(r: String): Map<MetricDimension, Double> = json.decodeFromString(r)

  @TypeConverter fun fromMuscleIntMap(v: Map<MajorMuscleGroup, Int>): String = json.encodeToString(v)
  @TypeConverter fun toMuscleIntMap(r: String): Map<MajorMuscleGroup, Int> = json.decodeFromString(r)

  @TypeConverter fun fromMajorSubregionRatios(v: MajorSubregionRatios): String = json.encodeToString(v)
  @TypeConverter fun toMajorSubregionRatios(r: String): MajorSubregionRatios = json.decodeFromString(r)

  @TypeConverter fun fromMeasurementProfile(v: MeasurementProfile): String = json.encodeToString(v)
  @TypeConverter fun toMeasurementProfile(r: String): MeasurementProfile = json.decodeFromString(r)

  @TypeConverter fun fromStationSnapshot(v: StationSnapshot): String = json.encodeToString(v)
  @TypeConverter fun toStationSnapshot(r: String): StationSnapshot = json.decodeFromString(r)

  @TypeConverter fun fromSetAttributes(v: SetAttributes): String = json.encodeToString(v)
  @TypeConverter fun toSetAttributes(r: String): SetAttributes = json.decodeFromString(r)

  @TypeConverter fun fromPrFlags(v: PrFlags): String = json.encodeToString(v)
  @TypeConverter fun toPrFlags(r: String): PrFlags = json.decodeFromString(r)

  @TypeConverter fun fromFrozenLoads(v: FrozenLoads?): String? = v?.let { json.encodeToString(it) }
  @TypeConverter fun toFrozenLoads(r: String?): FrozenLoads? = r?.let { json.decodeFromString(it) }

  @TypeConverter fun fromFrozenCalibDiff(v: FrozenCalibrationDiff?): String? = v?.let { json.encodeToString(it) }
  @TypeConverter fun toFrozenCalibDiff(r: String?): FrozenCalibrationDiff? = r?.let { json.decodeFromString(it) }

  @TypeConverter fun fromRewindHighlights(v: RewindHighlights): String = json.encodeToString(v)
  @TypeConverter fun toRewindHighlights(r: String): RewindHighlights = json.decodeFromString(r)

  @TypeConverter fun fromChartSeriesSpec(v: ChartSeriesSpec?): String? = v?.let { json.encodeToString(it) }
  @TypeConverter fun toChartSeriesSpec(r: String?): ChartSeriesSpec? = r?.let { json.decodeFromString(it) }

  @TypeConverter fun fromDraftMuscleSlotList(v: List<DraftMuscleSlot>): String = json.encodeToString(v)
  @TypeConverter fun toDraftMuscleSlotList(r: String): List<DraftMuscleSlot> = json.decodeFromString(r)

  @TypeConverter fun fromFixtureTagList(v: List<FixtureTag>): String = json.encodeToString(v)
  @TypeConverter fun toFixtureTagList(r: String): List<FixtureTag> = json.decodeFromString(r)

  @TypeConverter fun fromStepsByUnitMap(v: Map<InputUnit, UnitIncrementSteps>): String = json.encodeToString(v)
  @TypeConverter fun toStepsByUnitMap(r: String): Map<InputUnit, UnitIncrementSteps> = json.decodeFromString(r)

  @TypeConverter fun fromSubRegionSharesMap(v: Map<MuscleSubRegion, Double>): String = json.encodeToString(v)
  @TypeConverter fun toSubRegionSharesMap(r: String): Map<MuscleSubRegion, Double> = json.decodeFromString(r)
}
