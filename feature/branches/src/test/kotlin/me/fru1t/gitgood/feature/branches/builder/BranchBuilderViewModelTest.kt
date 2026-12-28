package me.fru1t.gitgood.feature.branches.builder

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.branches.BranchDraft
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.NavRoute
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
class BranchBuilderViewModelTest {

  private fun seedTemplates(count: Int): List<WorkoutTemplateWithItems> =
    (1..count).map { idx ->
      SyntheticFixtures.workoutTemplate(
        id = "tpl_$idx",
        name = "Day $idx",
      )
    }

  private fun createFakeExerciseStore(): FakeExerciseStore {
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion()
    return FakeExerciseStore(
      initialExercises = listOf(ex),
      initialVersions = listOf(ver),
      initialFamilies = listOf(SyntheticFixtures.exerciseFamily()),
    )
  }

  @Test
  fun enforces2To7TemplateBoundsAndComputesBalancePreviewOnChanges() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val templates = seedTemplates(8)
    val store = FakeBranchTemplateStore(initialTemplates = templates)
    val baseFake = FakeManageBranchCycleUseCase().apply {
      nextIdResult = AppResult.Ok("branch_saved_1")
    }
    var capturedDraft: BranchDraft? = null
    val manage = object : ManageBranchCycleUseCase by baseFake {
      override suspend fun saveBranch(draft: BranchDraft, setActive: Boolean): AppResult<String> {
        capturedDraft = draft
        return baseFake.saveBranch(draft, setActive)
      }
    }
    val vm = BranchBuilderViewModel(
      branchTemplateStore = store,
      exerciseStore = createFakeExerciseStore(),
      preferencesStore = FakePreferencesStore(),
      manageBranchCycleUseCase = manage,
      savedStateHandle = SavedStateHandle(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      vm.onEvent(BranchBuilderUiEvent.NameChanged("7 Day Split"))

      // 0 templates -> save disabled
      var content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertFalse(content.isSaveEnabled)
      assertNotNull(content.templateCountError)

      // 1 template -> still < 2, save disabled
      vm.onEvent(BranchBuilderUiEvent.AttachTemplateSelected("tpl_1"))
      advanceUntilIdle()
      content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(1, content.attachedTemplates.size)
      assertFalse(content.isSaveEnabled)
      assertNotNull(content.templateCountError)

      vm.onEvent(BranchBuilderUiEvent.SaveClicked(setActive = false))
      assertFalse(baseFake.recordedCalls.any { it.startsWith("saveBranch") })

      // 2 templates -> valid!
      vm.onEvent(BranchBuilderUiEvent.AttachTemplateSelected("tpl_2"))
      advanceUntilIdle()
      content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(2, content.attachedTemplates.size)
      assertNull(content.templateCountError)
      assertTrue(content.isSaveEnabled)
      assertTrue(baseFake.recordedCalls.any { it.startsWith("computeBalancePreview(2)") })

      // Attach up to 7 templates; 8th template must be blocked by max 7 cap
      for (i in 3..7) {
        vm.onEvent(BranchBuilderUiEvent.AttachTemplateSelected("tpl_$i"))
      }
      advanceUntilIdle()
      content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(7, content.attachedTemplates.size)
      assertFalse(content.canAddMoreTemplates)

      vm.onEvent(BranchBuilderUiEvent.AttachTemplateSelected("tpl_8"))
      advanceUntilIdle()
      content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(7, content.attachedTemplates.size)

      vm.onEvent(BranchBuilderUiEvent.SaveClicked(setActive = false))
      advanceUntilIdle()
      assertTrue(baseFake.recordedCalls.contains("saveBranch(7 Day Split, setActive=false)"))
      assertEquals(emptyMap<Any, Any>(), capturedDraft?.perMuscleFocusOverrides)
      assertEquals(
        BranchBuilderUiEffect.BranchSaved("branch_saved_1", setActive = false),
        awaitItem(),
      )
    }
  }

  @Test
  fun editBranch_reordersAndRemovesTemplatesAndShowsActiveCycleNote() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val templates = seedTemplates(3)
    val existing = SyntheticFixtures.branchWithTemplates(
      branchId = "branch_edit",
      name = "PPL",
      templates = templates,
    )
    val store = FakeBranchTemplateStore(
      initialTemplates = templates,
      initialBranches = listOf(existing.branch to templates.map { it.template.id }),
    )
    val prefs = FakePreferencesStore()
    prefs.updatePreferences { it.copy(activeBranchId = "branch_edit") }

    val vm = BranchBuilderViewModel(
      branchTemplateStore = store,
      exerciseStore = createFakeExerciseStore(),
      preferencesStore = prefs,
      manageBranchCycleUseCase = FakeManageBranchCycleUseCase(),
      savedStateHandle = SavedStateHandle(mapOf("branchId" to "branch_edit")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    var content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(content.isEditingActiveBranchCycleNote)
    assertEquals(listOf("tpl_1", "tpl_2", "tpl_3"), content.attachedTemplates.map { it.templateId })

    vm.onEvent(BranchBuilderUiEvent.MoveTemplateDown("tpl_1"))
    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(listOf("tpl_2", "tpl_1", "tpl_3"), content.attachedTemplates.map { it.templateId })

    vm.onEvent(BranchBuilderUiEvent.RemoveTemplate("tpl_3"))
    advanceUntilIdle()
    content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(2, content.attachedTemplates.size)
    assertTrue(content.isSaveEnabled)
  }

  @Test
  fun createAndEditTemplatePassContextRoute_andSavedTemplateResultAutoAttaches() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val templates = seedTemplates(2)
    val existing = SyntheticFixtures.branchWithTemplates(
      branchId = "branch_ctx",
      name = "Upper / Lower",
      templates = templates,
    )
    val store = FakeBranchTemplateStore(
      initialTemplates = templates,
      initialBranches = listOf(existing.branch to listOf("tpl_1", "tpl_2")),
    )
    val savedStateHandle = SavedStateHandle(mapOf("branchId" to "branch_ctx"))
    val vm = BranchBuilderViewModel(
      branchTemplateStore = store,
      exerciseStore = createFakeExerciseStore(),
      preferencesStore = FakePreferencesStore(),
      manageBranchCycleUseCase = FakeManageBranchCycleUseCase(),
      savedStateHandle = savedStateHandle,
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()

      vm.onEvent(BranchBuilderUiEvent.CreateNewTemplateClicked)
      assertEquals(
        BranchBuilderUiEffect.Navigate(
          NavRoute.ManualTemplateBuilder(
            templateId = null,
            branchId = "branch_ctx",
            contextTemplateIdsCsv = "tpl_1,tpl_2",
            fromRotationBuilder = true,
            contextRotationName = "Upper / Lower",
          ),
        ),
        awaitItem(),
      )

      vm.onEvent(BranchBuilderUiEvent.EditTemplateClicked("tpl_1"))
      assertEquals(
        BranchBuilderUiEffect.Navigate(
          NavRoute.ManualTemplateBuilder(
            templateId = "tpl_1",
            branchId = "branch_ctx",
            contextTemplateIdsCsv = "tpl_1,tpl_2",
            fromRotationBuilder = true,
            contextRotationName = "Upper / Lower",
          ),
        ),
        awaitItem(),
      )

      // Result event from backStackEntry.savedStateHandle queues attach until store emits new template
      vm.onEvent(BranchBuilderUiEvent.SavedTemplateReturned("tpl_new_3"))
      advanceUntilIdle()

      val newTpl = SyntheticFixtures.workoutTemplate(id = "tpl_new_3", name = "New Day")
      store.upsertTemplate(newTpl)
      advanceUntilIdle()

      val content = (vm.uiState.value.loadState as UiLoadState.Success).data
      assertEquals(listOf("tpl_1", "tpl_2", "tpl_new_3"), content.attachedTemplates.map { it.templateId })
    }
  }
}
