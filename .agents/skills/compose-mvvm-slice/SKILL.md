---
name: compose-mvvm-slice
description: >-
  Repeatable workflow and checklist for implementing and testing a Jetpack Compose
  MVVM feature screen slice in Git Good. Use when creating or modifying any screen,
  modal, bottom sheet, ViewModel, or UI test inside a `:feature:*` module.
---

# Compose MVVM Feature Slice Runbook

Use this checklist whenever building or updating a UI slice inside `:feature:<name>`.

## 1. Check Active Constraints First
- Read `docs/UI_CONTRACTS.md`, `design-prototype/DESIGN_TOKENS.md`, and `docs/DECISIONS.md` to confirm Obsidian Forge tokens, breakpoint rules, and active ADRs.
- **App-Wide Visual Consistency Default:** Check sibling views/shared primitives via `git grep` and apply visual/token/padding/badge and systemic interaction/focus/touch-target bug fixes consistently across siblings and parallel copies unless an explicit ADR or semantic divergence requires otherwise.
- Verify the assigned package boundary so you do not edit another sub-task's sub-package, `FeatureNavGraph.kt` (unless explicitly assigned), or `build.gradle.kts`.

## 2. Standard Per-View File Decomposition
Keep each `.kt` file under `~250–300` lines by splitting by responsibility inside `feature/<module>/src/main/kotlin/me/fru1t/gitgood/feature/<module>/<slice>/`:
1. **`*Contract.kt`**
   - `@Immutable data class <Name>UiState(...)` with explicit `Loading`, `Empty`, `Error`, and `Success` representation.
   - `sealed interface <Name>UiEvent` for every user action and lifecycle trigger.
   - `sealed interface <Name>UiEffect` for one-shot navigation, snackbars/toasts, and modal result returns.
2. **`*ViewModel.kt`**
   - `@HiltViewModel` injecting **only** `:core:contracts` interfaces (`*UseCase`, `*Store`, `ClockProvider`, `DispatcherProvider`, `SavedStateHandle`).
   - Exposes `val uiState: StateFlow<UiState>` and `val effects: SharedFlow<UiEffect>`.
   - Single entry point `fun onEvent(event: UiEvent)`. No Android `Context` references and no direct business math.
3. **`*Screen.kt`**
   - Stateful route wrapper collecting `uiState` via `collectAsStateWithLifecycle()` and handling `effects` in `LaunchedEffect`.
   - Stateless `<Name>Content(state, onEvent, modifier)` composable for previewability and deterministic UI testing.
4. **`*Components.kt`** *(split proactively when approaching ~250 lines)*
   - Reusable rows, dialogs, sheets, and slot sub-composables.
5. **`*UiMapper.kt`** *(when domain-to-display formatting is non-trivial)*
   - Pure unit-localized formatting (`UnitSystem`) and view-model mapping functions.

## 3. UI & Accessibility Checklist
- [ ] All four states handled cleanly (`Loading`, `Empty`, `Error`, `Success`) via `:core:ui-common` primitives (`StateHost`, etc.).
- [ ] Stable `Modifier.testTag("<feature>_<element>")` attached to interactive controls, state containers, and error banners.
- [ ] Every swipe or press-and-hold row action is also reachable via a visible `⋮` overflow menu (`RowOverflowFallbackMenu`), except on View 5 (`ActiveWorkout`, ADR-016), View 8 (`ExerciseScrim` today-set cards, ADR-017), and View 14 (`ManualTemplateBuilder` drag-only reordering, ADR-020 — keeps compact superset-only `⋮`), which use TalkBack `semantics { customActions }` instead of Move/row `⋮` menus.
- [ ] Cross-feature navigation emits typed `@Serializable NavRoute`s from `:core:contracts` through hoisted callbacks or `AppNavigator`—zero imports from sibling `:feature:*` modules.
- [ ] Shared modals accept all documented caller modes/arguments and return results via declared `SavedStateHandle` keys in `:core:contracts`; clear consumed `getStateFlow` NavResult keys via `savedStateHandle[key] = null` (never `savedStateHandle.remove(key)`, which detaches the live flow after its first emission).
- [ ] Debounced inputs (search, preview, ghost calculations) run on injected `DispatcherProvider` so tests control virtual time cleanly.

## 4. Testing Checklist (`src/test/`)
Write both unit and Robolectric Compose UI tests backed strictly by `:core:testing` fakes (zero Room, zero emulator):
- **Pre-flight contract read:** Always read target theme tokens (`GitGoodTypography.kt`, `GitGoodColors.kt`) and domain/UI models before generating large Compose files so you don't invent missing tokens or constructor params.
- **ViewModel & Mapper tests (`*ViewModelTest.kt`, `*UiMapperTest.kt`):** Use pure-JVM unit tests (`runTest`, `StandardTestDispatcher`, Turbine) for initial load, `UiEvent` transitions, formatting/mapping, validation, debounces, and `UiEffect`s — never `createComposeRule()`.
- **Test-Pyramid Trim Rule (`*ScreenTest.kt`):** Never write Robolectric `assertIsDisplayed()` smoke tests for static icons, props, or literal text (rely on Tier 1 `@Preview` + `audit-hygiene.mjs`). Keep Robolectric focused on real interactions (`click`, focus clear, `⋮` / `customActions` parity, IME, `NavResult`) and `344dp`/`320dp` tight-width layout bounds (plus keyboard inset checks when modals/sheets/drawers contain text inputs).
- **Cross-screen / `NavResult` integration tests:** Whenever a change wires or modifies cross-screen `NavRoute` arguments or `SavedStateHandle` / `NavResultKeys` round-trips, add or update a real-stack nav/result delivery test (verifying the destination receives the argument and the caller receives and applies the returned result) in addition to isolated `*ViewModelTest`s.

### Compose Robolectric Animation Testing Playbook (Avoid Known Traps)
1. **Never read `rememberInfiniteTransition` values in composition scope:** Always defer reads into `graphicsLayer {}`, `drawBehind {}`, or `drawWithContent {}` so Robolectric `waitForIdle()` never hangs indefinitely.
2. **Use `tween(delayMillis = ...)` over `delay()`** for visual choreography so animations advance cleanly on Compose's `MonotonicFrameClock`.
3. **Order `mainClock.autoAdvance = false` carefully:** Call `setContent` + `waitForIdle()` *before* pausing `mainClock` (unless explicitly testing an auto-advancing intro `LaunchedEffect`). Never call `performScrollToNode` while `autoAdvance = false` or on a zero-scroll container.
4. **Merged semantics on clickable cards:** Material 3 `Surface(onClick)` / `ObsidianCard(onClick)` merges child semantics — assert child `testTag`s with `useUnmergedTree = true`.
5. **Preserve synchronous dismiss contracts:** On shared modals/scrims (`ModalScrimScaffold`), keep `onDismiss` synchronous or explicitly test-compatible so existing UI tests do not stall waiting on exit animations.
6. **Avoid Robolectric `Magnifier` NPE on multi-field focus:** Use `performSemanticsAction(SemanticsActions.RequestFocus)` when programmatically focusing a 2nd `BasicTextField` rather than tapping text directly.
7. **Bypass Robolectric's narrow `320x470dp` default viewport when needed:** Add `@Config(qualifiers = "w411dp-h891dp")` on tests where the default viewport clips or blocks focus/tap gestures under `detectTapGestures`.
8. **Prevent stale parameter captures across suspending `LaunchedEffect` animations:** Wrap props/callbacks read *after* suspending `animateTo`/`delay` with `rememberUpdatedState`, and assert transient overlay unmount (`assertDoesNotExist()`) after completion in Robolectric tests.

## 5. Final Verification
Follow the `verify-module` skill before handing off.
