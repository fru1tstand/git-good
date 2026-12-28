package me.fru1t.gitgood.feature.workout.selector

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.toRoute
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.library.ExerciseListItem
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleCreditTier
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.deriveVariantChipLabel
import me.fru1t.gitgood.core.ui.displayLabel

internal data class ExerciseSelectorRouteArgs(
  val mode: ExerciseSelectorMode,
  val initialMuscleFilter: MajorMuscleGroup?,
  val lockedMuscle: MajorMuscleGroup?,
)

internal object ExerciseSelectorUiMapper {

  fun parseRouteArgs(savedStateHandle: SavedStateHandle): ExerciseSelectorRouteArgs {
    val navRoute = runCatching { savedStateHandle.toRoute<NavRoute.ExerciseSelector>() }.getOrNull()
    val mode = savedStateHandle.get<ExerciseSelectorMode>("mode")
      ?: savedStateHandle.get<String>("mode")?.let { raw ->
        runCatching { ExerciseSelectorMode.valueOf(raw) }.getOrNull()
      }
      ?: navRoute?.mode
      ?: ExerciseSelectorMode.ACTIVE_WORKOUT
    val initialMuscle = savedStateHandle.get<MajorMuscleGroup>("initialMuscleFilter")
      ?: savedStateHandle.get<String>("initialMuscleFilter")?.let { raw ->
        runCatching { MajorMuscleGroup.valueOf(raw) }.getOrNull()
      }
      ?: navRoute?.initialMuscleFilter
    val lockMuscle = savedStateHandle.get<Boolean>("lockMuscleFilter")
      ?: navRoute?.lockMuscleFilter
      ?: false
    val lockedMuscle = if (lockMuscle) initialMuscle else null
    return ExerciseSelectorRouteArgs(
      mode = mode,
      initialMuscleFilter = initialMuscle,
      lockedMuscle = lockedMuscle,
    )
  }

  fun buildCatalogLoadState(
    visibleItems: List<ExerciseListItem>,
    allMatches: List<ExerciseListItem>,
    windows: List<RecoveryWindow>,
    today: LocalDate,
    query: String,
    showHidden: Boolean,
    selectedMuscle: MajorMuscleGroup? = null,
  ): Pair<Int, UiLoadState<ExerciseSelectorCatalogContent>> {
    val activeInjuries = windows.filter {
      it.type == RecoveryWindowType.INJURY && it.isActiveOn(today)
    }
    val injuredMuscles: Set<MajorMuscleGroup> =
      activeInjuries.flatMapTo(LinkedHashSet()) { it.targetMuscleIds }
    val injuredExercises: Set<String> =
      activeInjuries.flatMapTo(LinkedHashSet()) { it.targetExerciseIds }

    val hiddenMatchCount = if (showHidden) {
      0
    } else {
      allMatches.count { it.exercise.isHidden }
    }
    val rows = mapAndSort(
      items = visibleItems,
      query = query,
      injuredMuscles = injuredMuscles,
      injuredExercises = injuredExercises,
      selectedMuscle = selectedMuscle,
    )
    if (rows.isEmpty()) {
      val emptyMessage = if (hiddenMatchCount > 0) {
        "No visible exercises match ($hiddenMatchCount hidden match${if (hiddenMatchCount == 1) "" else "es"})."
      } else {
        "No matching exercises found."
      }
      return hiddenMatchCount to UiLoadState.Empty(
        message = emptyMessage,
        actionLabel = if (hiddenMatchCount > 0) "Show Hidden ($hiddenMatchCount)" else null,
      )
    }
    val hiddenRowsByFamily = if (showHidden) {
      emptyMap()
    } else {
      mapAndSort(
        items = allMatches.filter { it.exercise.isHidden },
        query = query,
        injuredMuscles = injuredMuscles,
        injuredExercises = injuredExercises,
        selectedMuscle = selectedMuscle,
      ).groupBy { it.familyId.ifBlank { "fam_${it.familyName.lowercase().replace(' ', '_')}" } }
    }
    val families = groupRowsIntoFamilies(
      rows = rows,
      selectedMuscle = selectedMuscle,
      hiddenRowsByFamily = hiddenRowsByFamily,
    )
    val muscleSections = groupFamiliesByMuscle(families)
    val focusSections = if (selectedMuscle != null) {
      groupFamiliesByFocusTier(families)
    } else {
      emptyList()
    }
    return hiddenMatchCount to UiLoadState.Success(
      ExerciseSelectorCatalogContent(
        items = rows,
        families = families,
        muscleSections = muscleSections,
        focusSections = focusSections,
        hiddenMatchCount = hiddenMatchCount,
      ),
    )
  }

  fun mapAndSort(
    items: List<ExerciseListItem>,
    query: String,
    injuredMuscles: Set<MajorMuscleGroup>,
    injuredExercises: Set<String>,
    selectedMuscle: MajorMuscleGroup? = null,
  ): List<ExerciseSelectorRowUi> {
    val needle = query.trim().lowercase()
    return items
      .sortedWith(relevanceComparator(needle))
      .map { item ->
        val primaryMuscles = item.activeVersion.majorSubregionRatios.primaryMuscles()
        val primarySorted = primaryMuscles.sortedBy { it.ordinal }
        val hasActiveInjury = item.exercise.uuid in injuredExercises ||
          primaryMuscles.any { it in injuredMuscles }
        val baseChip = deriveVariantChipLabel(item.exercise.canonicalName, item.familyName)
        val chipLabel = if (item.exercise.defaultLoadMode == LoadMode.INDEPENDENT_PER_SIDE &&
          !baseChip.contains("1-", ignoreCase = true) &&
          !baseChip.contains("L/R", ignoreCase = true)
        ) {
          "$baseChip (L/R)"
        } else {
          baseChip
        }
        val focusTier = selectedMuscle?.let { muscle ->
          item.activeVersion.majorSubregionRatios.majorWeights[muscle]?.let { weight ->
            MuscleCreditTier.fromWeight(weight)
          }
        }
        ExerciseSelectorRowUi(
          exerciseId = item.exercise.uuid,
          canonicalName = item.exercise.canonicalName,
          variantChipLabel = chipLabel,
          familyId = item.activeVersion.familyId,
          familyName = item.familyName,
          primaryMusclesLabel = primarySorted
            .joinToString(", ") { it.displayName }
            .ifEmpty { "Unassigned" },
          movementVerbLabel = formatEnumLabel(item.exercise.movementVerb.name),
          equipmentLabel = item.exercise.equipmentType.displayLabel(),
          isHidden = item.exercise.isHidden,
          hasActiveInjury = hasActiveInjury,
          totalCommitsCount = item.totalCommitsCount,
          primaryMuscle = primarySorted.firstOrNull(),
          matchedMuscles = primaryMuscles,
          focusTierForSelectedMuscle = focusTier,
        )
      }
  }

  /** Groups relevance-sorted variant rows by family while preserving top-match family order. */
  fun groupRowsIntoFamilies(
    rows: List<ExerciseSelectorRowUi>,
    selectedMuscle: MajorMuscleGroup?,
    hiddenRowsByFamily: Map<String, List<ExerciseSelectorRowUi>> = emptyMap(),
  ): List<ExerciseFamilyGroupUi> {
    val grouped = LinkedHashMap<String, MutableList<ExerciseSelectorRowUi>>()
    for (row in rows) {
      val key = row.familyId.ifBlank { "fam_${row.familyName.lowercase().replace(' ', '_')}" }
      grouped.getOrPut(key) { mutableListOf() }.add(row)
    }
    return grouped.map { (familyId, variants) ->
      val primaryMuscle = variants.firstNotNullOfOrNull { it.primaryMuscle }
      val hidden = hiddenRowsByFamily[familyId].orEmpty()
      val focusTier = if (selectedMuscle != null) {
        (variants + hidden).mapNotNull { it.focusTierForSelectedMuscle }.minByOrNull { it.ordinal }
      } else {
        null
      }
      ExerciseFamilyGroupUi(
        familyId = familyId,
        familyName = variants.first().familyName,
        primaryMuscle = primaryMuscle,
        variants = variants,
        hiddenVariants = hidden,
        equipmentLabels = variants.map { it.equipmentLabel }.distinct(),
        totalCommitsCount = variants.sumOf { it.totalCommitsCount } + hidden.sumOf { it.totalCommitsCount },
        isMuscleMatch = selectedMuscle != null && variants.any {
          selectedMuscle in it.matchedMuscles || it.primaryMuscle == selectedMuscle
        },
        focusTier = focusTier,
        hasActiveInjury = variants.any { it.hasActiveInjury },
      )
    }
  }

  fun groupFamiliesByFocusTier(
    families: List<ExerciseFamilyGroupUi>,
  ): List<ExerciseFocusSectionUi> = MuscleCreditTier.entries.mapNotNull { tier ->
    val matching = families.filter { fam ->
      val resolvedTier = fam.focusTier
        ?: if (fam.isMuscleMatch) MuscleCreditTier.PRIMARY else MuscleCreditTier.STABILIZER
      resolvedTier == tier
    }
    if (matching.isEmpty()) {
      null
    } else {
      ExerciseFocusSectionUi(
        tier = tier,
        label = tier.displayName,
        families = matching,
      )
    }
  }

  fun groupFamiliesByMuscle(families: List<ExerciseFamilyGroupUi>): List<ExerciseMuscleSectionUi> {
    val byMuscle = LinkedHashMap<MajorMuscleGroup?, MutableList<ExerciseFamilyGroupUi>>()
    for (fam in families) {
      byMuscle.getOrPut(fam.primaryMuscle) { mutableListOf() }.add(fam)
    }
    return byMuscle.entries
      .sortedBy { it.key?.ordinal ?: Int.MAX_VALUE }
      .map { (muscle, list) ->
        ExerciseMuscleSectionUi(
          muscle = muscle,
          label = muscle?.displayName ?: "Other",
          families = list,
        )
      }
  }

  fun formatEnumLabel(raw: String): String =
    raw.lowercase()
      .split('_')
      .joinToString(" ") { part ->
        part.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
      }

  fun formatError(error: AppError): String = when (error) {
    is AppError.ValidationError -> "${error.field}: ${error.reason}"
    is AppError.InvariantBlocked -> error.reason
    is AppError.NotFound -> "${error.entity} not found"
    else -> "Unable to add exercise."
  }

  private fun relevanceComparator(needle: String): Comparator<ExerciseListItem> =
    Comparator { a, b ->
      if (needle.isNotEmpty()) {
        val rankCmp = matchRank(a, needle).compareTo(matchRank(b, needle))
        if (rankCmp != 0) return@Comparator rankCmp
      }
      val usageCmp = b.totalCommitsCount.compareTo(a.totalCommitsCount)
      if (usageCmp != 0) return@Comparator usageCmp
      a.exercise.canonicalName.lowercase().compareTo(b.exercise.canonicalName.lowercase())
    }

  private fun matchRank(item: ExerciseListItem, needle: String): Int {
    val name = item.exercise.canonicalName.lowercase()
    return when {
      name == needle -> 0
      name.startsWith(needle) -> 1
      name.contains(needle) -> 2
      else -> 3
    }
  }
}
