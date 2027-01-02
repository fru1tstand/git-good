package me.fru1t.gitgood.core.database.store.planning

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.core.contracts.branches.BranchCycleWithStates
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper
import me.fru1t.gitgood.core.model.Branch
import me.fru1t.gitgood.core.model.BranchCycle
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.CycleStatus
import me.fru1t.gitgood.core.model.CycleTemplateState
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.TemplateMuscleBaseline
import me.fru1t.gitgood.core.model.WorkoutTemplate
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BranchTemplateStoreImplTest {
  private lateinit var db: GitGoodDatabase
  private lateinit var store: BranchTemplateStoreImpl

  @Before
  fun setUp() {
    db = GitGoodDatabaseTestHelper.createInMemoryDb()
    store = BranchTemplateStoreImpl(db.planningDao(), FakeDispatcherProvider())
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun orderedTemplatesAndItemsAndStandaloneQueriesRoundTrip() = runBlocking {
    val tplA = WorkoutTemplateWithItems(
      template = WorkoutTemplate("tpl_a", "Push A", 100L, 100L),
      items = listOf(
        TemplateItem(
          id = "item_2",
          templateId = "tpl_a",
          sortOrder = 1,
          itemType = TemplateItemType.MUSCLE_SLOT,
          slotMajorMuscleId = MajorMuscleGroup.SHOULDERS,
          slotMovementVerb = MovementVerb.RAISE,
          targetSetCount = 3,
          reactiveGoalMin = 10,
          reactiveGoalMax = 15,
        ),
        TemplateItem(
          id = "item_3",
          templateId = "tpl_a",
          sortOrder = 2,
          itemType = TemplateItemType.FAMILY_SLOT,
          slotFamilyId = "fam_rowing",
          targetSetCount = 1,
          reactiveGoalMin = 720,
          reactiveGoalMax = 720,
          targetZone = CardioZone.ZONE_2,
        ),
        TemplateItem(
          id = "item_1",
          templateId = "tpl_a",
          sortOrder = 0,
          itemType = TemplateItemType.EXACT_EXERCISE,
          exerciseId = "ex_1",
          targetSetCount = 4,
          reactiveGoalMin = 6,
          reactiveGoalMax = 8,
          warmupSetCount = 2,
          warmupFlags = listOf(true, true, false, false, false, false),
          restSecondsOverride = 180,
          supersetGroupId = "ss_1",
        ),
      ),
    )
    val tplB = WorkoutTemplateWithItems(
      template = WorkoutTemplate("tpl_b", "Pull B", 200L, 200L),
      items = emptyList(),
    )
    val tplStandalone = WorkoutTemplateWithItems(
      template = WorkoutTemplate("tpl_free", "Conditioning Day", 300L, 300L),
      items = emptyList(),
    )

    store.upsertTemplate(tplA)
    store.upsertTemplate(tplB)
    store.upsertTemplate(tplStandalone)

    // Verify items are returned ordered by sortOrder
    val loadedA = store.getTemplate("tpl_a")!!
    assertEquals(listOf("item_1", "item_2", "item_3"), loadedA.items.map { it.id })
    assertEquals("fam_rowing", loadedA.items[2].slotFamilyId)
    assertEquals(CardioZone.ZONE_2, loadedA.items[2].targetZone)
    assertEquals(listOf(true, true, false, false, false, false), loadedA.items.first().warmupFlags)
    assertEquals("ss_1", loadedA.items.first().supersetGroupId)

    // Upsert branch with reversed order: [tpl_b, tpl_a]
    val branch = Branch(
      id = "br_1",
      name = "Hypertrophy Block",
      perMuscleFocusOverrides = mapOf(MajorMuscleGroup.CHEST to FocusPriority.FOCUS),
      createdAtUtc = 100L,
      updatedAtUtc = 200L,
    )
    store.upsertBranch(branch, orderedTemplateIds = listOf("tpl_b", "tpl_a"))

    val loadedBranch = store.getBranch("br_1")!!
    assertEquals(listOf("tpl_b", "tpl_a"), loadedBranch.templates.map { it.template.id })
    assertEquals(FocusPriority.FOCUS, loadedBranch.branch.perMuscleFocusOverrides[MajorMuscleGroup.CHEST])
    assertEquals(listOf("tpl_free"), store.observeStandaloneTemplates().first().map { it.template.id })

    // Reorder branch to [tpl_a, tpl_b] and confirm observeBranches emits updated order
    store.upsertBranch(branch, orderedTemplateIds = listOf("tpl_a", "tpl_b"))
    val observedBranches = store.observeBranches().first()
    assertEquals(1, observedBranches.size)
    assertEquals(listOf("tpl_a", "tpl_b"), observedBranches.single().templates.map { it.template.id })

    // Deleting branch unlinks templates so they become standalone again
    store.deleteBranch("br_1")
    assertNull(store.getBranch("br_1"))
    assertEquals(
      listOf("tpl_free", "tpl_b", "tpl_a"),
      store.observeStandaloneTemplates().first().map { it.template.id },
    )

    // Deleting template removes it
    store.deleteTemplate("tpl_free")
    assertNull(store.getTemplate("tpl_free"))
  }

  @Test
  fun openCycleStatesAndCompletedCycleCountAndBaselinesRoundTrip() = runBlocking {
    val tpl1 = WorkoutTemplateWithItems(WorkoutTemplate("tpl_1", "Day 1", 100L, 100L), emptyList())
    val tpl2 = WorkoutTemplateWithItems(WorkoutTemplate("tpl_2", "Day 2", 100L, 100L), emptyList())
    store.upsertTemplate(tpl1)
    store.upsertTemplate(tpl2)
    val branch = Branch("br_cycle", "Upper Lower", emptyMap(), 100L, 100L)
    store.upsertBranch(branch, listOf("tpl_1", "tpl_2"))

    assertNull(store.getOpenCycle("br_cycle"))
    assertNull(store.observeOpenCycle("br_cycle").first())

    val openCycle = BranchCycleWithStates(
      cycle = BranchCycle(
        id = "cyc_1",
        branchId = "br_cycle",
        status = CycleStatus.OPEN,
        startedLocalDate = LocalDate.of(2026, 3, 1),
        sequenceIntact = true,
      ),
      templateStates = listOf(
        CycleTemplateState("cyc_1", "tpl_1", CycleTemplateStatus.COMPLETE, completedSegmentId = "seg_1"),
        CycleTemplateState("cyc_1", "tpl_2", CycleTemplateStatus.PENDING, completedSegmentId = null),
      ),
    )
    store.upsertCycle(openCycle)

    val observedOpen = store.observeOpenCycle("br_cycle").first()!!
    assertEquals("cyc_1", observedOpen.cycle.id)
    assertEquals(2, observedOpen.templateStates.size)
    assertEquals(0, store.getBranch("br_cycle")!!.completedCyclesCount)

    // Close cycle -> observeOpenCycle becomes null and completedCyclesCount becomes 1
    store.upsertCycle(
      openCycle.copy(
        cycle = openCycle.cycle.copy(
          status = CycleStatus.CLOSED,
          closedLocalDate = LocalDate.of(2026, 3, 7),
        ),
        templateStates = listOf(
          CycleTemplateState("cyc_1", "tpl_1", CycleTemplateStatus.COMPLETE, "seg_1"),
          CycleTemplateState("cyc_1", "tpl_2", CycleTemplateStatus.SKIPPED, null),
        ),
      ),
    )

    assertNull(store.getOpenCycle("br_cycle"))
    assertNull(store.observeOpenCycle("br_cycle").first())
    assertEquals(1, store.getBranch("br_cycle")!!.completedCyclesCount)

    // TemplateMuscleBaselines round-trip and replacement
    val baselines = listOf(
      TemplateMuscleBaseline("tpl_1", MajorMuscleGroup.CHEST, expectedLoad = 420.0, qualifyingSessionCount = 3, updatedAtUtc = 500L),
      TemplateMuscleBaseline("tpl_1", MajorMuscleGroup.TRICEPS, expectedLoad = 180.0, qualifyingSessionCount = 3, updatedAtUtc = 500L),
    )
    store.upsertTemplateMuscleBaselines("tpl_1", baselines)
    val loadedBaselines = store.getTemplateMuscleBaselines("tpl_1").sortedBy { it.muscleId.name }
    assertEquals(2, loadedBaselines.size)
    assertEquals(420.0, loadedBaselines.first { it.muscleId == MajorMuscleGroup.CHEST }.expectedLoad, 1e-6)

    // Replace with single baseline
    store.upsertTemplateMuscleBaselines("tpl_1", listOf(baselines.first()))
    val replaced = store.getTemplateMuscleBaselines("tpl_1")
    assertEquals(1, replaced.size)

    store.deleteTemplate("tpl_1")
    assertTrue(store.getTemplateMuscleBaselines("tpl_1").isEmpty())
  }

  @Test
  fun deleteCycleDoesNotIncrementCompletedCountAndClearPromptUpdatesItem() = runBlocking {
    val tpl1 = WorkoutTemplateWithItems(
      template = WorkoutTemplate("tpl_1", "Day 1", 100L, 100L),
      items = listOf(
        TemplateItem(
          id = "ti_1",
          templateId = "tpl_1",
          sortOrder = 0,
          itemType = TemplateItemType.EXACT_EXERCISE,
          exerciseId = "ex_1",
          targetSetCount = 3,
          reactiveGoalMin = 8,
          reactiveGoalMax = 10,
          stationPresetOverrideId = null,
          needsStationDefaultPrompt = true,
        ),
      ),
    )
    store.upsertTemplate(tpl1)
    store.upsertBranch(Branch("br_del", "Split", emptyMap(), 100L, 100L), listOf("tpl_1"))

    val openCycle = BranchCycleWithStates(
      cycle = BranchCycle("cyc_open", "br_del", CycleStatus.OPEN, LocalDate.of(2026, 4, 1)),
      templateStates = listOf(CycleTemplateState("cyc_open", "tpl_1", CycleTemplateStatus.COMPLETE, "seg_1")),
    )
    store.upsertCycle(openCycle)

    store.deleteCycle("cyc_open")
    assertNull(store.getOpenCycle("br_del"))
    assertNull(store.observeOpenCycle("br_del").first())
    assertEquals(0, store.getBranch("br_del")!!.completedCyclesCount)

    store.clearTemplateItemStationPrompt("ti_1", "preset_barbell_standard")
    val updatedItem = store.getTemplate("tpl_1")!!.items.single()
    assertEquals("preset_barbell_standard", updatedItem.stationPresetOverrideId)
    assertFalse(updatedItem.needsStationDefaultPrompt)
  }
}
