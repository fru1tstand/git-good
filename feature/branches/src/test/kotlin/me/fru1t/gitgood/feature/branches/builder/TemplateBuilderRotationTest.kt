package me.fru1t.gitgood.feature.branches.builder

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.branches.BalancePreview
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeBranchTemplateStore
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeManageBranchCycleUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TemplateBuilderRotationTest {

  @Test
  fun rotationContextResolution_supportsExplicitContextOwningBranchAndActiveFallback() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val tpl1 = SyntheticFixtures.workoutTemplate(id = "tpl_1", name = "Push")
    val tpl2 = SyntheticFixtures.workoutTemplate(id = "tpl_2", name = "Pull")
    val brActive = SyntheticFixtures.branchWithTemplates(
      branchId = "br_active",
      name = "Active PPL",
      templates = listOf(tpl1, tpl2),
    )
    val brOther = SyntheticFixtures.branchWithTemplates(
      branchId = "br_other",
      name = "Other Split",
      templates = listOf(tpl1),
    )
    val store = FakeBranchTemplateStore(
      initialTemplates = listOf(tpl1, tpl2),
      initialBranches = listOf(
        brOther.branch to listOf("tpl_1"),
        brActive.branch to listOf("tpl_1", "tpl_2"),
      ),
    )
    val prefs = FakePreferencesStore()
    prefs.updatePreferences { it.copy(activeBranchId = "br_active") }

    val recordedBatchSizes = mutableListOf<Int>()
    val baseFake = FakeManageBranchCycleUseCase()
    val spyManage = object : ManageBranchCycleUseCase by baseFake {
      override suspend fun computeBalancePreview(
        templates: List<TemplateDraft>,
        focusOverrides: Map<MajorMuscleGroup, FocusPriority>,
      ): BalancePreview {
        recordedBatchSizes.add(templates.size)
        return baseFake.computeBalancePreview(templates, focusOverrides)
      }
    }

    val (ex, ver) = SyntheticFixtures.exerciseWithVersion()
    val exerciseStore = FakeExerciseStore(
      initialExercises = listOf(ex),
      initialVersions = listOf(ver),
      initialFamilies = listOf(SyntheticFixtures.exerciseFamily()),
    )

    val vmExplicit = TemplateBuilderViewModel(
      branchTemplateStore = store,
      exerciseStore = exerciseStore,
      preferencesStore = prefs,
      manageBranchCycleUseCase = spyManage,
      savedStateHandle = SavedStateHandle(mapOf("branchId" to "br_other", "contextTemplateIdsCsv" to "tpl_1,tpl_2")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()
    val explicitContent = (vmExplicit.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(explicitContent.hasRotationContext)
    assertEquals("Other Split", explicitContent.rotationContextName)
    assertNotNull(explicitContent.rotationBalancePreview)
    assertTrue(recordedBatchSizes.contains(2))

    val vmOwning = TemplateBuilderViewModel(
      branchTemplateStore = store,
      exerciseStore = exerciseStore,
      preferencesStore = prefs,
      manageBranchCycleUseCase = spyManage,
      savedStateHandle = SavedStateHandle(mapOf("templateId" to "tpl_1")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()
    val owningContent = (vmOwning.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(owningContent.hasRotationContext)
    assertEquals("Active PPL", owningContent.rotationContextName)

    val vmFallback = TemplateBuilderViewModel(
      branchTemplateStore = store,
      exerciseStore = exerciseStore,
      preferencesStore = prefs,
      manageBranchCycleUseCase = spyManage,
      savedStateHandle = SavedStateHandle(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()
    val fallbackContent = (vmFallback.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(fallbackContent.hasRotationContext)
    assertEquals("Active PPL", fallbackContent.rotationContextName)

    vmFallback.onEvent(TemplateBuilderUiEvent.OpenSettingsDrawer)
    assertTrue(vmFallback.uiState.value.isSettingsDrawerOpen)
    vmFallback.onEvent(TemplateBuilderUiEvent.SelectBalanceTab(TemplateBalanceTab.ROTATION))
    assertEquals(TemplateBalanceTab.ROTATION, vmFallback.uiState.value.activeBalanceTab)
    vmFallback.onEvent(TemplateBuilderUiEvent.CloseSettingsDrawer)
    assertFalse(vmFallback.uiState.value.isSettingsDrawerOpen)
  }

  @Test
  fun supersetPairingReorderWarmupsAndHiddenBadge_behaveDeterministically() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val famChest = SyntheticFixtures.exerciseFamily(
      id = "fam_press_1",
      name = "Bench Press",
      primaryMuscle = MajorMuscleGroup.CHEST,
      reactiveDimension = ReactiveDimension.REPS,
    )
    val (ex1, ver1) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_press_1",
      canonicalName = "Synthetic Barbell Bench Press",
      familyId = "fam_press_1",
      isHidden = false,
    )
    val (ex2, ver2) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_hidden_2",
      canonicalName = "Synthetic Hidden Fly",
      familyId = "fam_press_1",
      isHidden = true,
    )
    val vm = TemplateBuilderViewModel(
      branchTemplateStore = FakeBranchTemplateStore(),
      exerciseStore = FakeExerciseStore(
        initialExercises = listOf(ex1, ex2),
        initialVersions = listOf(ver1, ver2),
        initialFamilies = listOf(famChest),
      ),
      preferencesStore = FakePreferencesStore(),
      manageBranchCycleUseCase = FakeManageBranchCycleUseCase(),
      savedStateHandle = SavedStateHandle(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    vm.onEvent(TemplateBuilderUiEvent.NameChanged("Superset Test"))
    vm.onEvent(TemplateBuilderUiEvent.ExercisePicked("ex_hidden_2"))
    vm.onEvent(TemplateBuilderUiEvent.ExercisePicked("ex_press_1"))
    advanceUntilIdle()

    var content = (vm.uiState.value.loadState as UiLoadState.Success).data
    val firstId = content.items[0].localId
    val secondId = content.items[1].localId
    assertTrue(content.items[0].isHiddenExercise)
    val unpairedDuration = content.estimatedDurationMinutes

    vm.onEvent(TemplateBuilderUiEvent.ItemToggleSupersetWithNext(firstId))
    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertNotNull(content.items[0].supersetGroupId)
    assertEquals(content.items[0].supersetGroupId, content.items[1].supersetGroupId)
    assertTrue(content.estimatedDurationMinutes < unpairedDuration)

    vm.onEvent(TemplateBuilderUiEvent.ItemMoveDown(firstId))
    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(secondId, content.items[0].localId)
    assertEquals(firstId, content.items[1].localId)

    vm.onEvent(TemplateBuilderUiEvent.ItemUngroupSuperset(firstId))
    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertNull(content.items[0].supersetGroupId)
    assertNull(content.items[1].supersetGroupId)

    vm.onEvent(TemplateBuilderUiEvent.ItemWarmupCountChanged(firstId, 1))
    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    val itemWithWarmup = content.items.first { it.localId == firstId }
    assertEquals(1, itemWithWarmup.warmupSetCount)
    assertEquals(4, itemWithWarmup.plannedSetRows.size)
  }

  @Test
  fun fromRotationBuilderWithZeroTemplates_usesContextRotationNameInsteadOfActiveFallback() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val tpl = SyntheticFixtures.workoutTemplate(id = "tpl_active", name = "Active Day")
    val activeBranch = SyntheticFixtures.branchWithTemplates("br_active", "Active PPL", listOf(tpl))
    val store = FakeBranchTemplateStore(
      initialTemplates = listOf(tpl),
      initialBranches = listOf(activeBranch.branch to listOf("tpl_active")),
    )
    val prefs = FakePreferencesStore().apply { updatePreferences { it.copy(activeBranchId = "br_active") } }
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion()
    val vm = TemplateBuilderViewModel(
      branchTemplateStore = store,
      exerciseStore = FakeExerciseStore(listOf(ex), listOf(ver), listOf(SyntheticFixtures.exerciseFamily())),
      preferencesStore = prefs,
      manageBranchCycleUseCase = FakeManageBranchCycleUseCase(),
      savedStateHandle = SavedStateHandle(mapOf("fromRotationBuilder" to true, "contextRotationName" to "New Push Pull")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(content.hasRotationContext)
    assertEquals("New Push Pull", content.rotationContextName)
    assertNotNull(content.rotationBalancePreview)
  }

  @Test
  fun directSetWarmupRestEvents_andHeaderFocusDrawerEvent_updateStateCleanly() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion(id = "ex_press_1", canonicalName = "Bench")
    val fam = SyntheticFixtures.exerciseFamily()
    val vm = TemplateBuilderViewModel(
      branchTemplateStore = FakeBranchTemplateStore(),
      exerciseStore = FakeExerciseStore(listOf(ex), listOf(ver), listOf(fam)),
      preferencesStore = FakePreferencesStore(),
      manageBranchCycleUseCase = FakeManageBranchCycleUseCase(),
      savedStateHandle = SavedStateHandle(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(TemplateBuilderUiEvent.ExercisePicked("ex_press_1"))
    advanceUntilIdle()
    var content = (vm.uiState.value.loadState as UiLoadState.Success).data
    val itemId = content.items.single().localId

    vm.onEvent(TemplateBuilderUiEvent.OpenSettingsDrawerFocusName)
    assertTrue(vm.uiState.value.isSettingsDrawerOpen)
    assertTrue(vm.uiState.value.focusNameOnDrawerOpen)
    vm.onEvent(TemplateBuilderUiEvent.CloseSettingsDrawer)
    assertFalse(vm.uiState.value.isSettingsDrawerOpen)
    assertFalse(vm.uiState.value.focusNameOnDrawerOpen)

    vm.onEvent(TemplateBuilderUiEvent.ItemSetCountSet(itemId, 5))
    vm.onEvent(TemplateBuilderUiEvent.ItemWarmupCountSet(itemId, 2))
    vm.onEvent(TemplateBuilderUiEvent.ItemRestOverrideSet(itemId, 95))
    advanceUntilIdle()

    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(5, content.items.single().targetSetCount)
    assertEquals(2, content.items.single().warmupSetCount)
    assertEquals(95, content.items.single().restSecondsOverride)
    assertEquals(95, content.items.single().effectiveRestSeconds)

    vm.onEvent(TemplateBuilderUiEvent.ItemRestOverrideCleared(itemId))
    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertNull(content.items.single().restSecondsOverride)
  }
}
