package me.fru1t.gitgood.feature.workout.scrim

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.ExerciseScrimContext
import me.fru1t.gitgood.core.contracts.workout.GhostOverloadPreview
import me.fru1t.gitgood.core.contracts.workout.PredictedSetTarget
import me.fru1t.gitgood.core.contracts.workout.QuickAddPill
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.contracts.workout.ScrimCalibrationCard
import me.fru1t.gitgood.core.contracts.workout.ScrimHistoryDay
import me.fru1t.gitgood.core.contracts.workout.ScrimHistorySetItem
import me.fru1t.gitgood.core.contracts.workout.ScrimProjectionPoint
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeCompleteSetUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeMutateDraftUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveExerciseScrimUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.workout.entry.SetEntryOverlayState
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseScrimViewModelTest {

  private fun sampleContext(
    draftExerciseId: String = "dex_1",
    isBodyweightRelative: Boolean = false,
    bwEffKg: Double? = 80.0,
    setupNotes: String? = "Keep elbows tucked",
  ): ExerciseScrimContext {
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion(
      bodyweightFraction = if (isBodyweightRelative) 1.0 else 0.0,
    )
    val station = SyntheticFixtures.stationSnapshot()
    return ExerciseScrimContext(
      draftExerciseId = draftExerciseId,
      exerciseId = ex.uuid,
      canonicalName = ex.canonicalName,
      setupNotes = setupNotes,
      draftRestSeconds = 90,
      activeVersion = ver,
      stationSnapshot = station,
      bodyweightFraction = if (isBodyweightRelative) 1.0 else 0.0,
      bwEffKg = bwEffKg,
      isEffortLocked = true,
      todaySets = listOf(
        ActiveDraftSetItem(
          setId = "set_1",
          draftExerciseId = draftExerciseId,
          exerciseId = ex.uuid,
          exerciseCanonicalName = ex.canonicalName,
          exerciseVersionId = ver.id,
          sequenceIndex = 0,
          isCompleted = false,
          plannedAnchor = 135.0,
          plannedReactive = 8,
          stationSnapshot = station,
          effectiveLoadPreviewSi = 61.2,
        ),
      ),
      quickAddPills = listOf(
        QuickAddPill(QuickAddPillType.WARMUP_SINGLE, "Warmup", emptyList(), enabled = true),
        QuickAddPill(QuickAddPillType.STRENGTH, "Strength", emptyList(), enabled = true),
        QuickAddPill(QuickAddPillType.LAST_SET, "Last Set", emptyList(), enabled = false),
      ),
      availablePinnedTuples = listOf("", "tempo_s=3"),
      selectedPinnedTupleKey = "",
      projectionCurvePoints = listOf(ScrimProjectionPoint(1, 185.0), ScrimProjectionPoint(8, 145.0)),
      multiDayHistory = listOf(
        ScrimHistoryDay(
          commitId = "commit_hist_1",
          localDate = LocalDate.of(2026, 1, 10),
          sets = listOf(
            ScrimHistorySetItem(
              rawAnchor = 140.0,
              rawReactive = 6,
              effectiveLoadSi = 63.5,
              attributes = SetAttributes(),
              stationSnapshot = station,
            ),
          ),
        ),
      ),
      prTable = emptyList(),
      est1RmTrend = emptyList(),
      volumeTrend = emptyList(),
      calibrationCard = ScrimCalibrationCard(predictionTier = 2, sessionCount = 5),
      versionHistory = emptyList(),
    )
  }

  @Test
  fun ghostOverload_debounces250msOnVirtualTimeAndDisplaysInfinityWhenSuggestedRgt30() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val scrimUseCase = FakeObserveExerciseScrimUseCase(
      initialContext = sampleContext(),
      ghostPreviewResponse = GhostOverloadPreview(
        ghostAnchor = 135.0,
        ghostReactive = 30,
        isReactiveInfinity = true,
        overloadDeltaPct = 4.25,
        intraSessionFatigue = 0.96,
        predictionTier = 2,
      ),
    )
    val vm = ExerciseScrimViewModel(
      observeExerciseScrimUseCase = scrimUseCase,
      mutateDraftUseCase = FakeMutateDraftUseCase(),
      completeSetUseCase = FakeCompleteSetUseCase(),
      exerciseStore = FakeExerciseStore(),
      preferencesStore = FakePreferencesStore(),
      timerServiceController = FakeTimerServiceController(),
      savedStateHandle = SavedStateHandle(mapOf("draftExerciseId" to "dex_1")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    assertEquals(0, scrimUseCase.recordedGhostCalls.size)

    vm.onEvent(ExerciseScrimUiEvent.ManualAnchorChanged("135"))
    advanceTimeBy(150)
    runCurrent()
    assertEquals(0, scrimUseCase.recordedGhostCalls.size)

    // Rapid second edit resets the 250ms debounce window
    vm.onEvent(ExerciseScrimUiEvent.ManualReactiveChanged("35"))
    advanceTimeBy(249)
    runCurrent()
    assertEquals(0, scrimUseCase.recordedGhostCalls.size)

    advanceTimeBy(1)
    runCurrent()
    assertEquals(1, scrimUseCase.recordedGhostCalls.size)
    assertEquals(135.0, scrimUseCase.recordedGhostCalls.single().second.candidateAnchor)
    assertEquals(35, scrimUseCase.recordedGhostCalls.single().second.candidateReactive)

    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(content.ghostPreview.isReactiveInfinity)
    assertTrue(content.ghostPreview.suggestedTargetLabel.contains("∞"))
    assertEquals("+4.3%", content.ghostPreview.overloadDeltaLabel)
  }

  @Test
  fun headerControls_draftRestOverrideAndSetupNotesAndNavigationEffects() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion()
    val exStore = FakeExerciseStore(
      initialExercises = listOf(ex),
      initialVersions = listOf(ver),
      initialFamilies = listOf(SyntheticFixtures.exerciseFamily()),
    )
    val mutateDraft = FakeMutateDraftUseCase()
    val vm = ExerciseScrimViewModel(
      observeExerciseScrimUseCase = FakeObserveExerciseScrimUseCase(sampleContext(setupNotes = "Old notes")),
      mutateDraftUseCase = mutateDraft,
      completeSetUseCase = FakeCompleteSetUseCase(),
      exerciseStore = exStore,
      preferencesStore = FakePreferencesStore(),
      timerServiceController = FakeTimerServiceController(),
      savedStateHandle = SavedStateHandle(mapOf("draftExerciseId" to "dex_1")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()
      vm.onEvent(ExerciseScrimUiEvent.ConfirmDraftRestOverride(75))
      advanceUntilIdle()
      assertTrue(mutateDraft.recordedCalls.contains("setDraftRestOverride(dex_1, 75)"))
      assertEquals(ExerciseScrimUiEffect.ShowToast("Draft rest timer set to 75s"), awaitItem())
      // Canonical Exercise rest remained 120 (was NOT mutated to 75)
      assertEquals(120, exStore.getExerciseWithVersions(ex.uuid)?.exercise?.defaultRestSeconds)

      vm.onEvent(ExerciseScrimUiEvent.SetupNotesChanged("Retract scapula"))
      vm.onEvent(ExerciseScrimUiEvent.SaveSetupNotes)
      advanceUntilIdle()
      val updatedDetail = exStore.getExerciseWithVersions(ex.uuid)!!
      assertEquals("Retract scapula", updatedDetail.exercise.setupNotes)
      assertEquals(1, updatedDetail.versions.size) // non-version-triggering

      vm.onEvent(ExerciseScrimUiEvent.OpenStationSheet)
      assertEquals(ExerciseScrimUiEffect.OpenStationPresetSheet(StationSheetMode.DRAFT_APPLY, "dex_1"), awaitItem())

      vm.onEvent(ExerciseScrimUiEvent.OpenEditExercise)
      assertEquals(ExerciseScrimUiEffect.OpenExerciseEditor(ex.uuid, isMidWorkout = true), awaitItem())

      vm.onEvent(ExerciseScrimUiEvent.OpenQuickBodyweight)
      assertEquals(ExerciseScrimUiEffect.OpenBodyweightModal(BodyweightCallerContext.ACTIVE_WORKOUT), awaitItem())
    }
  }

  @Test
  fun historyCopyAndSetDeleteUndoAndValidationGuardrails() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val scrimUseCase = FakeObserveExerciseScrimUseCase(sampleContext())
    val mutateDraft = FakeMutateDraftUseCase()
    val completeSet = FakeCompleteSetUseCase()
    val timer = FakeTimerServiceController()
    val vm = ExerciseScrimViewModel(
      observeExerciseScrimUseCase = scrimUseCase,
      mutateDraftUseCase = mutateDraft,
      completeSetUseCase = completeSet,
      exerciseStore = FakeExerciseStore(),
      preferencesStore = FakePreferencesStore(),
      timerServiceController = timer,
      savedStateHandle = SavedStateHandle(mapOf("draftExerciseId" to "dex_1")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    // Invalid manual negative anchor disables Add Set
    vm.onEvent(ExerciseScrimUiEvent.ManualAnchorChanged("-10"))
    vm.onEvent(ExerciseScrimUiEvent.ManualReactiveChanged("8"))
    val invalidContent = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertFalse(invalidContent.isAddSetEnabled)

    // Tap-to-copy historical set
    vm.onEvent(ExerciseScrimUiEvent.CopyHistorySet("commit_hist_1", 0))
    advanceUntilIdle()
    assertTrue(mutateDraft.recordedCalls.any { it.contains("CopyFromHistory") && it.contains("rawAnchor=140.0") })

    // Complete set starts rest timer; delete + undo restores
    vm.onEvent(ExerciseScrimUiEvent.ToggleSetComplete("set_1"))
    advanceUntilIdle()
    assertEquals(listOf("set_1"), completeSet.recordedAsPlanned)
    assertEquals(120_000L, timer.timerState.value.restDurationMs)

    vm.onEvent(ExerciseScrimUiEvent.DeleteSet("set_1"))
    advanceUntilIdle()
    val afterDelete = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals("undo_2", afterDelete.pendingUndoToken?.id)

    vm.onEvent(ExerciseScrimUiEvent.UndoDeleteSet)
    advanceUntilIdle()
    assertTrue(mutateDraft.recordedCalls.contains("restoreDeletedSet(undo_2)"))
  }

  @Test
  fun dismissAndReplace_flushPendingNotesAndRestInput_andEmitSmartSwapSameFamily() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion()
    val exStore = FakeExerciseStore(
      initialExercises = listOf(ex),
      initialVersions = listOf(ver),
      initialFamilies = listOf(SyntheticFixtures.exerciseFamily()),
    )
    val mutateDraft = FakeMutateDraftUseCase()
    val vm = ExerciseScrimViewModel(
      observeExerciseScrimUseCase = FakeObserveExerciseScrimUseCase(sampleContext(setupNotes = "Old notes")),
      mutateDraftUseCase = mutateDraft,
      completeSetUseCase = FakeCompleteSetUseCase(),
      exerciseStore = exStore,
      preferencesStore = FakePreferencesStore(),
      timerServiceController = FakeTimerServiceController(),
      savedStateHandle = SavedStateHandle(mapOf("draftExerciseId" to "dex_1")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()

      // Edit notes and rest input WITHOUT clicking Save/Done, then dismiss
      vm.onEvent(ExerciseScrimUiEvent.SetupNotesChanged("Pin 4"))
      vm.onEvent(ExerciseScrimUiEvent.RestInputChanged("105"))
      vm.onEvent(ExerciseScrimUiEvent.DismissScrimClicked)
      advanceUntilIdle()

      assertEquals(ExerciseScrimUiEffect.Dismissed, awaitItem())
      assertEquals("Pin 4", exStore.getExerciseWithVersions(ex.uuid)?.exercise?.setupNotes)
      assertTrue(mutateDraft.recordedCalls.contains("setDraftRestOverride(dex_1, 105)"))

      // Step rest seconds and replace exercise via SmartSwap(defaultSameFamilyOnly = true)
      vm.onEvent(ExerciseScrimUiEvent.StepRestSeconds(-30))
      advanceUntilIdle()
      assertTrue(mutateDraft.recordedCalls.contains("setDraftRestOverride(dex_1, 75)"))

      vm.onEvent(ExerciseScrimUiEvent.ReplaceExerciseClicked)
      advanceUntilIdle()
      assertEquals(
        ExerciseScrimUiEffect.OpenSmartSwap(draftSetId = "set_1", defaultSameFamilyOnly = true),
        awaitItem(),
      )
    }
  }

  @Test
  fun setEntryOverlays_openAttributesAndMetricsCleanly() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val mutateDraft = FakeMutateDraftUseCase()
    val vm = ExerciseScrimViewModel(
      observeExerciseScrimUseCase = FakeObserveExerciseScrimUseCase(sampleContext()),
      mutateDraftUseCase = mutateDraft,
      completeSetUseCase = FakeCompleteSetUseCase(),
      exerciseStore = FakeExerciseStore(),
      preferencesStore = FakePreferencesStore(),
      timerServiceController = FakeTimerServiceController(),
      savedStateHandle = SavedStateHandle(mapOf("draftExerciseId" to "dex_1")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(ExerciseScrimUiEvent.OpenAttributesPopover("set_1"))
    val attrContent = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(attrContent.activeSetOverlay is SetEntryOverlayState.AttributesPopover)

    vm.onEvent(ExerciseScrimUiEvent.SetEntry(SetEntryUiEvent.ToggleAttribute("set_1", SetAttribute.FAILURE)))
    advanceUntilIdle()
    assertTrue(mutateDraft.recordedCalls.contains("toggleSetAttribute(set_1, FAILURE)"))

    vm.onEvent(ExerciseScrimUiEvent.OpenMetricEditor("set_1", focusAnchor = true, isCustomAchievedCompletion = false))
    val metricContent = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(metricContent.activeSetOverlay is SetEntryOverlayState.MetricEditor)

    vm.onEvent(
      ExerciseScrimUiEvent.SetEntry(
        SetEntryUiEvent.SaveMetrics("set_1", false, 145.0, 8, null, null, null),
      ),
    )
    advanceUntilIdle()
    assertEquals(SetEntryOverlayState.None, (vm.uiState.value.loadState as UiLoadState.Success).data.activeSetOverlay)
  }

  @Test
  fun quickAddClicked_forwardsSelectedPinnedTupleKeyAndFormatsBwAndTier0Pills() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val mutateDraft = FakeMutateDraftUseCase()
    val ctx = sampleContext().copy(selectedPinnedTupleKey = "tempo_s=3")
    val vm = ExerciseScrimViewModel(
      observeExerciseScrimUseCase = FakeObserveExerciseScrimUseCase(ctx),
      mutateDraftUseCase = mutateDraft,
      completeSetUseCase = FakeCompleteSetUseCase(),
      exerciseStore = FakeExerciseStore(),
      preferencesStore = FakePreferencesStore(),
      timerServiceController = FakeTimerServiceController(),
      savedStateHandle = SavedStateHandle(mapOf("draftExerciseId" to "dex_1")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(ExerciseScrimUiEvent.QuickAddClicked(QuickAddPillType.WARMUP_SINGLE))
    advanceUntilIdle()
    assertTrue(
      mutateDraft.recordedCalls.contains("addPlannedSets(dex_1, QuickAdd(pillType=WARMUP_SINGLE, pinnedTupleKey=tempo_s=3))"),
    )

    val bwPill = ScrimInputAndPreviewMapper.mapQuickAddPill(
      pill = QuickAddPill(
        type = QuickAddPillType.WARMUP_SINGLE,
        label = "Warmup (1×8)",
        previewSets = listOf(PredictedSetTarget(predictedAnchor = 0.0, predictedReactive = 8)),
        enabled = true,
      ),
      profile = MeasurementProfile.P01,
      inputUnit = InputUnit.LB,
      unitSystem = UnitSystem.IMPERIAL,
      bodyweightFraction = 1.0,
    )
    assertEquals("BW × 8r", bwPill.previewSummary)

    val tier0Pill = ScrimInputAndPreviewMapper.mapQuickAddPill(
      pill = QuickAddPill(
        type = QuickAddPillType.STRENGTH,
        label = "Strength (1×5)",
        previewSets = listOf(PredictedSetTarget(predictedAnchor = null, predictedReactive = 5)),
        enabled = true,
      ),
      profile = MeasurementProfile.P01,
      inputUnit = InputUnit.LB,
      unitSystem = UnitSystem.IMPERIAL,
      bodyweightFraction = 0.0,
    )
    assertEquals("0 lb × 5r", tier0Pill.previewSummary)
    assertEquals("0", tier0Pill.anchorValue)
    assertEquals("lb", tier0Pill.anchorUnit)
    assertEquals("5", tier0Pill.reactiveValue)
    assertEquals("reps", tier0Pill.reactiveUnit)
  }

  @Test
  fun setupNotesOverride_updatesDraftOverrideWithoutMutatingGlobalExercise_andTargetPropagationWorks() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion()
    val exStore = FakeExerciseStore(
      initialExercises = listOf(ex),
      initialVersions = listOf(ver),
      initialFamilies = listOf(SyntheticFixtures.exerciseFamily()),
    )
    val mutateDraft = FakeMutateDraftUseCase()
    val baseCtx = sampleContext(setupNotes = "Template specific cue")
    val overrideCtx = baseCtx.copy(
      hasSetupNotesOverride = true,
      todaySets = baseCtx.todaySets + baseCtx.todaySets.first().copy(setId = "set_2", sequenceIndex = 1),
    )
    val vm = ExerciseScrimViewModel(
      observeExerciseScrimUseCase = FakeObserveExerciseScrimUseCase(overrideCtx),
      mutateDraftUseCase = mutateDraft,
      completeSetUseCase = FakeCompleteSetUseCase(),
      exerciseStore = exStore,
      preferencesStore = FakePreferencesStore(),
      timerServiceController = FakeTimerServiceController(),
      savedStateHandle = SavedStateHandle(mapOf("draftExerciseId" to "dex_1")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(ExerciseScrimUiEvent.SetupNotesChanged("Updated template cue"))
    vm.onEvent(ExerciseScrimUiEvent.SaveSetupNotes)
    advanceUntilIdle()
    assertTrue(mutateDraft.recordedCalls.contains("setExerciseSetupNotesOverride(dex_1, Updated template cue)"))
    assertEquals(ex.setupNotes, exStore.getExerciseWithVersions(ex.uuid)?.exercise?.setupNotes)

    // Saving planned target on set_1 when set_2 remains triggers propagation prompt in Scrim
    vm.onEvent(
      ExerciseScrimUiEvent.SetEntry(
        SetEntryUiEvent.SavePlannedTarget(
          setId = "set_1", anchorValue = 145.0, reactiveValue = 8,
          leftReactive = null, rightReactive = null, pinAnchor = true, pinReactive = false,
        ),
      ),
    )
    advanceUntilIdle()
    val prompt = (vm.uiState.value.loadState as UiLoadState.Success).data.targetPropagationPrompt
    assertEquals("Apply 145 lb to 1 remaining set?", prompt?.summaryLabel)

    vm.onEvent(ExerciseScrimUiEvent.ApplyTargetPropagation)
    advanceUntilIdle()
    assertTrue(mutateDraft.recordedCalls.any { it.startsWith("propagatePlannedTargetToRemainingSets(set_1") })
  }

  @Test
  fun timedCardioProfile_doesNotShowInfinityAbove30AndFormatsPaceAndDuration() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_run",
      canonicalName = "Treadmill Run",
      profile = me.fru1t.gitgood.core.model.MeasurementProfile.P06,
    )
    val station = SyntheticFixtures.stationSnapshot()
    val ctx = ExerciseScrimContext(
      draftExerciseId = "dex_run",
      exerciseId = ex.uuid,
      canonicalName = ex.canonicalName,
      draftRestSeconds = 60,
      activeVersion = ver,
      stationSnapshot = station,
      targetZone = me.fru1t.gitgood.core.model.CardioZone.ZONE_2,
      todaySets = listOf(
        ActiveDraftSetItem(
          setId = "set_run_1",
          draftExerciseId = "dex_run",
          exerciseId = ex.uuid,
          exerciseCanonicalName = ex.canonicalName,
          exerciseVersionId = ver.id,
          sequenceIndex = 0,
          isCompleted = false,
          plannedAnchor = 3.218688, // 8:20 /mi
          plannedReactive = 720, // 12:00
          stationSnapshot = station,
          effectiveLoadPreviewSi = 0.0,
        ),
      ),
      quickAddPills = emptyList(),
      availablePinnedTuples = listOf(""),
      selectedPinnedTupleKey = "",
      projectionCurvePoints = emptyList(),
      multiDayHistory = emptyList(),
      prTable = emptyList(),
      est1RmTrend = emptyList(),
      volumeTrend = emptyList(),
      calibrationCard = ScrimCalibrationCard(predictionTier = 1, sessionCount = 2),
      versionHistory = emptyList(),
    )
    val vm = ExerciseScrimViewModel(
      observeExerciseScrimUseCase = FakeObserveExerciseScrimUseCase(ctx),
      mutateDraftUseCase = FakeMutateDraftUseCase(),
      completeSetUseCase = FakeCompleteSetUseCase(),
      exerciseStore = FakeExerciseStore(),
      preferencesStore = FakePreferencesStore(),
      timerServiceController = FakeTimerServiceController(),
      savedStateHandle = SavedStateHandle(mapOf("draftExerciseId" to "dex_run")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    val setUi = content.todaySets.single()
    assertFalse(setUi.isTooLightReactive)
    assertEquals("12:00", setUi.reactiveValueText)
    assertEquals("8:20", setUi.anchorValueText)
    assertEquals("/mi", setUi.anchorUnitText)
  }
}
