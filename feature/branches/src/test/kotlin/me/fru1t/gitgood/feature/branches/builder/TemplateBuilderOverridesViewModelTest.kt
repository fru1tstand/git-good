package me.fru1t.gitgood.feature.branches.builder

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeBranchTemplateStore
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeManageBranchCycleUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TemplateBuilderOverridesViewModelTest {

  private class CapturingManageUseCase(
    private val delegate: FakeManageBranchCycleUseCase = FakeManageBranchCycleUseCase(),
  ) : ManageBranchCycleUseCase by delegate {
    val savedDrafts = mutableListOf<TemplateDraft>()
    override suspend fun saveTemplate(draft: TemplateDraft): AppResult<String> {
      savedDrafts += draft
      return delegate.saveTemplate(draft)
    }
  }

  @Test
  fun identicalExercisesInSameTemplate_maintainIndependentStationAndSetupNotesOverrides() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val fam = SyntheticFixtures.exerciseFamily("fam_1", "Row", MajorMuscleGroup.BACK, ReactiveDimension.REPS)
    val (baseEx, ver) = SyntheticFixtures.exerciseWithVersion("ex_row_1", canonicalName = "Cable Row", familyId = "fam_1")
    val ex = baseEx.copy(
      defaultStationPresetId = "st_default",
      setupNotes = "Chest pad hole 3",
    )
    val stDefault = SyntheticFixtures.stationPreset(id = "st_default", name = "Default 1:1 Stack")
    val stOverride = SyntheticFixtures.stationPreset(id = "st_override", name = "Dual Pulley 2:1")
    val tpl = SyntheticFixtures.workoutTemplate(
      id = "tpl_dup",
      name = "Back Volume",
      items = listOf(
        TemplateItem(
          id = "ti_1",
          templateId = "tpl_dup",
          sortOrder = 0,
          itemType = TemplateItemType.EXACT_EXERCISE,
          exerciseId = "ex_row_1",
          targetSetCount = 3,
          reactiveGoalMin = 8,
          reactiveGoalMax = 12,
        ),
        TemplateItem(
          id = "ti_2",
          templateId = "tpl_dup",
          sortOrder = 1,
          itemType = TemplateItemType.EXACT_EXERCISE,
          exerciseId = "ex_row_1",
          targetSetCount = 3,
          reactiveGoalMin = 10,
          reactiveGoalMax = 15,
          stationPresetOverrideId = "st_override",
          setupNotesOverride = "Wide neutral bar",
        ),
      ),
    )
    val savedStateHandle = SavedStateHandle(mapOf("templateId" to "tpl_dup"))
    val manage = CapturingManageUseCase()
    val vm = TemplateBuilderViewModel(
      branchTemplateStore = FakeBranchTemplateStore(initialTemplates = listOf(tpl)),
      exerciseStore = FakeExerciseStore(
        initialExercises = listOf(ex),
        initialVersions = listOf(ver),
        initialFamilies = listOf(fam),
        initialPresets = listOf(stDefault, stOverride),
      ),
      preferencesStore = FakePreferencesStore(),
      manageBranchCycleUseCase = manage,
      savedStateHandle = savedStateHandle,
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      var items = (vm.uiState.value.loadState as UiLoadState.Success).data.items
      assertEquals(2, items.size)

      // Item 0 inherits exercise defaults
      assertEquals("Default 1:1 Stack (Default)", items[0].stationLabel)
      assertFalse(items[0].isStationOverridden)
      assertEquals("", items[0].setupNotesText)
      assertEquals("Chest pad hole 3", items[0].inheritedSetupNotesHint)
      assertFalse(items[0].isSetupNotesOverridden)

      // Item 1 has persisted overrides
      assertEquals("Dual Pulley 2:1", items[1].stationLabel)
      assertTrue(items[1].isStationOverridden)
      assertEquals("Wide neutral bar", items[1].setupNotesText)
      assertTrue(items[1].isSetupNotesOverridden)

      // Pick a new station ONLY for Item 0 via NavResultKeys.RESULT_SELECTED_STATION_SNAPSHOT
      val firstId = items[0].localId
      val secondId = items[1].localId
      vm.onEvent(TemplateBuilderUiEvent.ItemPickStationClicked(firstId))
      assertEquals(
        TemplateBuilderUiEffect.Navigate(
          NavRoute.StationPresetSheet(
            mode = StationSheetMode.DEFAULT_PICK,
            exerciseId = "ex_row_1",
            equipmentType = ex.equipmentType,
            initialPresetId = "st_default",
            exerciseName = "Cable Row",
            loadMode = ex.defaultLoadMode,
            implementCount = ex.defaultImplementCount,
          ),
        ),
        awaitItem(),
      )
      savedStateHandle[NavResultKeys.RESULT_SELECTED_STATION_SNAPSHOT] = Json.encodeToString(
        StationSnapshot.serializer(),
        SyntheticFixtures.stationSnapshot(presetId = "st_custom_99", presetName = "Seated Cable Tower"),
      )
      advanceUntilIdle()
      assertNull(savedStateHandle.get<String>(NavResultKeys.RESULT_SELECTED_STATION_SNAPSHOT))

      // Edit setup notes ONLY on Item 0
      vm.onEvent(TemplateBuilderUiEvent.ItemSetupNotesChanged(firstId, "Pin 5, close V-bar"))
      advanceUntilIdle()

      items = (vm.uiState.value.loadState as UiLoadState.Success).data.items
      assertEquals("Seated Cable Tower", items[0].stationLabel)
      assertTrue(items[0].isStationOverridden)
      assertEquals("Pin 5, close V-bar", items[0].setupNotesText)
      // Item 1 stays untouched
      assertEquals("Dual Pulley 2:1", items[1].stationLabel)
      assertEquals("Wide neutral bar", items[1].setupNotesText)

      // Clear station + setup notes override on Item 1
      vm.onEvent(TemplateBuilderUiEvent.ItemClearStationOverride(secondId))
      vm.onEvent(TemplateBuilderUiEvent.ItemSetupNotesChanged(secondId, ""))
      advanceUntilIdle()

      items = (vm.uiState.value.loadState as UiLoadState.Success).data.items
      assertEquals("Default 1:1 Stack (Default)", items[1].stationLabel)
      assertFalse(items[1].isStationOverridden)
      assertFalse(items[1].isSetupNotesOverridden)

      // Save and verify TemplateDraft carries independent per-item overrides
      vm.onEvent(TemplateBuilderUiEvent.SaveClicked)
      advanceUntilIdle()
      assertEquals(TemplateBuilderUiEffect.TemplateSaved("tpl_or_branch_1"), awaitItem())
      val saved = manage.savedDrafts.single()
      assertEquals("st_custom_99", saved.items[0].stationPresetOverrideId)
      assertEquals("Pin 5, close V-bar", saved.items[0].setupNotesOverride)
      assertNull(saved.items[1].stationPresetOverrideId)
      assertNull(saved.items[1].setupNotesOverride)
    }
  }

  @Test
  fun deletedDefaultStationPrompt_showsForExerciseOrItemAndClearsAfterPicking() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val fam = SyntheticFixtures.exerciseFamily("fam_1", "Row", MajorMuscleGroup.BACK, ReactiveDimension.REPS)
    val (baseEx, ver) = SyntheticFixtures.exerciseWithVersion("ex_row_1", canonicalName = "Cable Row", familyId = "fam_1")
    val exFlagged = baseEx.copy(defaultStationPresetId = null, needsStationDefaultPrompt = true)
    val tpl = SyntheticFixtures.workoutTemplate(
      id = "tpl_prompt",
      name = "Back Prompt",
      items = listOf(
        TemplateItem(
          id = "ti_ex_flagged",
          templateId = "tpl_prompt",
          sortOrder = 0,
          itemType = TemplateItemType.EXACT_EXERCISE,
          exerciseId = "ex_row_1",
          targetSetCount = 3,
          reactiveGoalMin = 8,
          reactiveGoalMax = 12,
        ),
        TemplateItem(
          id = "ti_item_flagged",
          templateId = "tpl_prompt",
          sortOrder = 1,
          itemType = TemplateItemType.EXACT_EXERCISE,
          exerciseId = "ex_row_1",
          targetSetCount = 3,
          reactiveGoalMin = 8,
          reactiveGoalMax = 12,
          needsStationDefaultPrompt = true,
        ),
      ),
    )
    val savedStateHandle = SavedStateHandle(mapOf("templateId" to "tpl_prompt"))
    val manage = CapturingManageUseCase()
    val vm = TemplateBuilderViewModel(
      branchTemplateStore = FakeBranchTemplateStore(initialTemplates = listOf(tpl)),
      exerciseStore = FakeExerciseStore(
        initialExercises = listOf(exFlagged),
        initialVersions = listOf(ver),
        initialFamilies = listOf(fam),
      ),
      preferencesStore = FakePreferencesStore(),
      manageBranchCycleUseCase = manage,
      savedStateHandle = savedStateHandle,
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      var items = (vm.uiState.value.loadState as UiLoadState.Success).data.items
      assertTrue(items[0].needsStationDefaultPrompt)
      assertTrue(items[1].needsStationDefaultPrompt)

      vm.onEvent(TemplateBuilderUiEvent.ItemPickStationClicked(items[1].localId))
      awaitItem()
      savedStateHandle[NavResultKeys.RESULT_SELECTED_STATION_SNAPSHOT] = Json.encodeToString(
        StationSnapshot.serializer(),
        SyntheticFixtures.stationSnapshot(presetId = "st_picked", presetName = "Picked Stack"),
      )
      advanceUntilIdle()

      items = (vm.uiState.value.loadState as UiLoadState.Success).data.items
      assertFalse(items[1].needsStationDefaultPrompt)
      assertEquals("Picked Stack", items[1].stationLabel)

      vm.onEvent(TemplateBuilderUiEvent.SaveClicked)
      advanceUntilIdle()
      awaitItem()
      val saved = manage.savedDrafts.single()
      assertFalse(saved.items[1].needsStationDefaultPrompt)
    }
  }
}
