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
- Read the target view's specification in `docs/` and check the active ADR log (`docs/v1 impl DECISIONS.md` or latest) to confirm whether visual styling is currently deferred (structural-only UI) or active.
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
- [ ] Every swipe or press-and-hold row action is also reachable via a visible `⋮` overflow menu (`RowOverflowFallbackMenu`).
- [ ] Cross-feature navigation emits typed `@Serializable NavRoute`s from `:core:contracts` through hoisted callbacks or `AppNavigator`—zero imports from sibling `:feature:*` modules.
- [ ] Shared modals accept all documented caller modes/arguments and return results via declared `SavedStateHandle` keys in `:core:contracts`.
- [ ] Debounced inputs (search, preview, ghost calculations) run on injected `DispatcherProvider` so tests control virtual time cleanly.

## 4. Testing Checklist (`src/test/`)
Write both unit and Robolectric Compose UI tests backed strictly by `:core:testing` fakes (zero Room, zero emulator):
- **ViewModel tests (`*ViewModelTest.kt`):** Use `kotlinx-coroutines-test` (`runTest`, `StandardTestDispatcher`) + Turbine to verify initial load, every `UiEvent` transition, validation/error branches, debounces, and emitted `UiEffect`s.
- **Compose UI tests (`*ScreenTest.kt`):** Use `createComposeRule()` under Robolectric against the stateless `*Content` composable (or fake-backed ViewModel) to assert `Loading`/`Empty`/`Error`/`Success` rendering, key click/input flows, `⋮` fallback parity, and form guardrails.

## 5. Final Verification
Follow the `verify-module` skill before handing off.
