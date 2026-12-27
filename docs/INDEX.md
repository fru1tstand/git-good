# Local Documentation Index (`docs/INDEX.md`)

> Auto-generated from `docs/**/*.md` — **do not edit manually**. Jump directly to the exact `Lstart–Lend` range instead of reading full specs.
> Query sections locally: `node tools/scripts/docs-index.mjs query "<terms>"` · Manual refresh: `node tools/scripts/docs-index.mjs`

## 1. Active Docs (11 files, 150.0 KB)

### `docs/CODEBASE_MAP.md` (108 lines, 15.8 KB)

| Lines | Heading |
| :---: | :--- |
| L1–L108 | Git Good — Codebase Map (`docs/CODEBASE_MAP.md`) |
| L6–L12 | 1. Navigation Shell & Cross-Feature Contracts |
| L13–L49 | 2. Views 1–30 → Feature Modules, Routes & Files |
| L50–L64 | 3. Core UseCases (`:core:contracts` → `:core:domain`) |
| L65–L75 | 4. Stateless Pure-JVM Engines (`:engine:*`) |
| L76–L87 | 5. Persistence, Secrets & Infra Adapters |
| L88–L98 | 6. Design System & Obsidian Forge Tokens |
| L99–L108 | 7. Simulation, Debug & Review Tooling |

### `docs/ITERATION_INFRA.md` (130 lines, 8.5 KB)

| Lines | Heading |
| :---: | :--- |
| L1–L130 | Git Good — Iteration Infrastructure (`docs/ITERATION_INFRA.md`) |
| L7–L79 | 1. Companion On-Device Feedback Bundle Contract (`gitgood-feedback`) |
| L11–L24 | ↳ 1.1 How `gg_route:<Route>` Maps to Source Code |
| L25–L79 | ↳ 1.2 `gitgood-feedback` JSON Schema (v1) |
| L80–L122 | 2. Offline Simulation (`:tools:sim`) ↔ Device Time-Machine Loop |
| L115–L122 | ↳ Privacy & Storage Rules |
| L123–L130 | 3. Optional Future MCP Apps (`gitgood-sim-lab`) |

### `docs/v1 impl API_CONTRACTS.md` (111 lines, 21.9 KB)

| Lines | Heading |
| :---: | :--- |
| L1–L111 | Git Good — Service, UseCase, Store & External API Contracts (`v1 impl API_CONTRACTS.md`) |
| L7–L28 | 1. Standard Envelopes, Error Taxonomy, Pagination & Transaction Boundary |
| L29–L48 | 2. Persistence Store Ports (`:core:contracts` → Implemented by `:core:database` & `:core:prefs`) |
| L49–L71 | 3. Pure Math Engines (`:engine:*`) & Domain UseCases (`:core:domain`) |
| L51–L56 | ↳ A. Pure Stateless Math Engines (`:engine:*` — Called Only by `:core:domain`) |
| L57–L71 | ↳ B. Domain UseCase Interfaces (`:core:contracts` → Implemented in `:core:domain`) |
| L72–L87 | 4. Core DTO Shapes (`:core:contracts`) |
| L88–L106 | 5. External & Platform Contracts (`:infra:*`) |
| L90–L93 | ↳ A. Gemini AI Gateway (`:infra:gemini`) — API-Key-Only, Unary Structured JSON (`20s` Timeout) |
| L94–L97 | ↳ B. Unified Data File Portability Gateway (`:infra:portability`) — Versioned Full-Data JSON via SAF |
| L98–L106 | ↳ C. Real-Time / Reactive Service Contracts |
| L107–L111 | 6. Cross-Feature `@Serializable NavRoute` & `SavedStateHandle` Result Keys (`:core:contracts`) |

### `docs/v1 impl ARCHITECTURE.md` (137 lines, 11.5 KB)

| Lines | Heading |
| :---: | :--- |
| L1–L137 | Git Good — Technical Architecture (`v1 impl ARCHITECTURE.md`) |
| L9–L69 | 1. High-Level System Architecture (Google-Recommended MVVM) |
| L62–L69 | ↳ Layer Responsibilities |
| L70–L107 | 2. Repository & Vertical Slice Layout |
| L108–L129 | 3. Strict Dependency & Import Boundaries (Mechanically Enforced) |
| L130–L137 | 4. File Size Guidelines & MVVM State Management |

### `docs/v1 impl DATA_MODEL.md` (143 lines, 17.3 KB)

| Lines | Heading |
| :---: | :--- |
| L1–L143 | Git Good — Data Model & Lifecycle Invariants (`v1 impl DATA_MODEL.md`) |
| L8–L43 | 1. Conceptual Entity-Relationship Diagram |
| L44–L120 | 2. Canonical Entity Schemas & Foreign-Key Policies |
| L46–L51 | ↳ Shared Canonical Value Rules |
| L52–L111 | ↳ Entity Field Tables |
| L112–L120 | ↳ Ledger Summation & Per-Muscle Allocation Invariant |
| L121–L133 | 3. Stored vs. Frozen vs. Derived Classification & Security Invariants |
| L134–L143 | 4. Key Data Lifecycle & Edge-Case Invariants |

### `docs/v1 impl DECISIONS.md` (107 lines, 21.2 KB)

| Lines | Heading |
| :---: | :--- |
| L1–L107 | Git Good — Architecture Decision Records (`v1 impl DECISIONS.md`) |
| L7–L107 | TL;DR — Quick Reference for Implementor Sub-Agents |
| L25–L28 | ↳ ADR-001: Google-Recommended MVVM Multi-Module Slices + `:core:domain` + `:core:testing` |
| L29–L32 | ↳ ADR-002: Pure JVM Core/Engines/Domain (Java 11, `javax.inject`) — No `:backtest` Module |
| L33–L36 | ↳ ADR-003: Single-Pass Atomic Debrief Finalization + Single-Flight `Mutex` Lazy Catch-Up |
| L37–L40 | ↳ ADR-004: Same-Day Same-Timezone `CommitSegment` Append + Per-Day XP Delta Aggregation |
| L41–L44 | ↳ ADR-005: Materialized Derived-Metrics Cache with Forward Coroutine Recomputation |
| L45–L48 | ↳ ADR-006: Immutable `local_date` + Canonical SI Storage (`0.25 kg` PR Epsilon) |
| L49–L52 | ↳ ADR-007: Centralized `XpEconomyConfig` & Append-Only Ledger (`countsTowardSeasonal`) |
| L53–L56 | ↳ ADR-008: Foreground Timer Service (`specialUse`), Monotonic Clock & `POST_NOTIFICATIONS` |
| L57–L60 | ↳ ADR-009: Gemini AI — API-Key-Only, Unary Structured JSON (`20s` Timeout, OkHttp) |
| L61–L64 | ↳ ADR-010 *(Superseded)*: Unified Versioned Full-Data JSON Export & Import via Android SAF |
| L65–L68 | ↳ ADR-011: Exercise Versioning, Calibration Carry-Over & Merge Guardrails |
| L69–L72 | ↳ ADR-012: Hard-Delete Commits with Reversing Deltas & Closed-Season / Prior-Cycle Guards |
| L73–L76 | ↳ ADR-013: Atomic FitNotes Dual-Format Import (Synthetic Checked-In Tests) & Tink Keystore |
| L77–L80 | ↳ ADR-014: Structural-First Compose UI & Mandatory `⋮` Accessibility Fallbacks |
| L81–L84 | ↳ ADR-015: HTTP Client & Automated Test Infrastructure |
| L85–L88 | ↳ ADR-016: View 5 Gesture-First Canvas & Effort=10 Failure Band *(Supersedes ADR-014 for Active Workout)* |
| L89–L95 | ↳ ADR-017: View 8 Gesture/Modal Parity, Commit XP Monotonicity & Single-Use Debrief |
| L96–L107 | ↳ ADR-018: Catalog SSoT Rev 12, Hardware-Only Stations, Dual Effective Load, Aerobic Cardio Curve & Median-Anchored Nonagon *(Supersedes v1 catalog/station/cardio/Nonagon specs; extends ADR-011 & ADR-013)* |

### `docs/v1 INTERACTION_SPEC.md` (66 lines, 8.7 KB)

| Lines | Heading |
| :---: | :--- |
| L1–L66 | Git Good — Interaction & Gesture Specification (`v1 INTERACTION_SPEC.md`) |
| L9–L20 | 1. Headerless Active Workout Chrome & Navigation Escapes |
| L21–L32 | 2. Sections, Drag-to-Merge Supersets & Completed-Row Resequencing |
| L33–L49 | 3. Set-Row Interaction Map & Accessibility Fallbacks |
| L50–L60 | 4. Unified Slide-Up Exercise Bottom Scrim |
| L61–L66 | 5. Audio & Haptic Defaults (Rest Timer & Timers) |

### `docs/v1 UI_DESIGN_HANDOFF.md` (120 lines, 16.0 KB)

| Lines | Heading |
| :---: | :--- |
| L1–L120 | Git Good — Tier-1 UI Design & UX Handoff (`v1 UI_DESIGN_HANDOFF.md`) |
| L9–L17 | 1. Guiding Principles for Implementors |
| L18–L49 | 2. Shared Design System & Building Blocks (`:core:ui-common`) |
| L22–L33 | ↳ 2.1 Theme & Tokens (`theme/`) |
| L34–L49 | ↳ 2.2 Reusable Building Blocks (`components/`) |
| L50–L70 | 3. Minimal Domain & Contract UX Deltas (`:core:model`, `:core:contracts`, `:core:domain`, `:core:testing`) |
| L71–L101 | 4. Screen-by-Screen Blueprint & Prototype Line Pointers |
| L75–L83 | ↳ Group A — `:feature:today` (Views 1–4) |
| L84–L93 | ↳ Group B — `:feature:workout` (Views 5–8, 10–11) |
| L94–L101 | ↳ Group C — `:feature:debrief` (View 12) |
| L102–L120 | 5. Swarm Execution Boundaries & Verification Gate |

### `docs/v1 VISUAL_DESIGN.md` (71 lines, 7.3 KB)

| Lines | Heading |
| :---: | :--- |
| L1–L71 | Git Good — Visual Design & Aesthetic Specification (`v1 VISUAL_DESIGN.md`) |
| L9–L18 | 1. Tone, Theme & Aesthetic Direction |
| L19–L40 | 2. Signature Visual Components |
| L21–L29 | ↳ 2.1 Dual-Layer Body Map & RuneScape-Style Skill Badges |
| L30–L33 | ↳ 2.2 9-Muscle Nonagon Skill Graph |
| L34–L40 | ↳ 2.3 Exercise Contribution Graph & Recovery Bands |
| L41–L54 | 3. Today Landing Hub Layout (Hub-and-Spoke, Zero Bottom Tabs) |
| L55–L64 | 4. In-Workout Visual Accents & Celebrations |
| L65–L71 | 5. Post-Commit & Seasonal Animations |

### `docs/v1 XP_ECONOMY.md` (149 lines, 17.4 KB)

| Lines | Heading |
| :---: | :--- |
| L1–L149 | Git Good — XP Economy & Capacity Tuning Reference (`v1 XP_ECONOMY.md`) |
| L9–L47 | 1. Capacity & Systemic Cost Constants |
| L26–L35 | ↳ Default Exercise Systemic Cost Factors *(Gemini AI-Suggested Relative to Catalog; Editable per Exercise; Version-Triggering)* |
| L36–L47 | ↳ Single-Pass Session Workout Capacity XP Curve (`M_cap` — No Double-Scaling) |
| L48–L63 | 2. Prediction, Calibration & Sentiment Constants |
| L64–L76 | 3. Level Curves & Pacing Targets |
| L77–L109 | 4. XP Reward Schedule & Buckets |
| L79–L88 | ↳ Bucket A — Workout Effort XP *(Credited to Per-Muscle XP + Overall Athlete XP)* |
| L89–L109 | ↳ Bucket B — Nominal, Consistency & Balance XP *(Credited to Overall Athlete XP Only)* |
| L110–L119 | 5. Multiplier Stacking Rules |
| L120–L129 | 6. Reference-Session Tuning Audit *(Target: ~70–75% Effort Share)* |
| L130–L149 | 7. Undefined Constants & Formulas Addendum *(Proposed Defaults — Pending Approval Before Phase 1)* |

### `docs/v1.1 PRD.md` (39 lines, 4.4 KB)

| Lines | Heading |
| :---: | :--- |
| L1–L39 | Git Good — v1.1+ Post-MVP Feature Backlog |
| L8–L26 | 1. External Activity Sync (COROS Pace 4 & Health Connect) |
| L27–L32 | 2. Automated Smart Scale & External Bodyweight Sync |
| L33–L39 | 3. Cloud Sync & Advanced Planning Follow-Ups |

## 2. Archived Reference Specs (3 files, 249.7 KB — historical only)

### `docs/archive/v1 impl IMPLEMENTATION_PLAN.md` (467 lines, 54.2 KB)

| Lines | Heading |
| :---: | :--- |
| L1–L467 | Git Good — Orchestrator Technical Implementation Plan (`v1 impl IMPLEMENTATION_PLAN.md`) |
| L13–L22 | Orchestrator Execution Rules |
| L23–L104 | Phase 0: Extend Existing Android Studio Project, Split Contracts, Testing Fakes & Walking Skeleton |
| L105–L186 | Phase 1: Room Schema, Curated Seed Asset, Preferences/Tink & Pure-JVM Math Engines |
| L187–L289 | Phase 2: Pure-JVM Domain Layer (`:core:domain`), Room Store Impls & Platform Infra |
| L290–L350 | Phase 3: Vertical UI Wave 1 (Core Logging & Hub) + Real-Stack Milestone `P3-M1` |
| L351–L435 | Phase 4: Vertical UI Wave 2 (Planning, Analytics, History, Character, Library, Settings) |
| L436–L467 | Phase 5: Final `:app` Assembly & Manual Device QA Gate |

### `docs/archive/v1 PRD.md` (348 lines, 61.0 KB)

| Lines | Heading |
| :---: | :--- |
| L1–L348 | Git Good — Product Requirements Document (`v1 PRD.md`) |
| L14–L47 | 1. Scope, Vision & Domain Glossary |
| L48–L171 | 2. Unified Capacity Model & Domain Math |
| L172–L220 | 3. Core User Journeys (Behavioral Requirements) |
| L221–L247 | 4. Gamification Rules *(All Numeric Values in [v1 XP_ECONOMY.md](./v1%20XP_ECONOMY.md))* |
| L248–L341 | 5. System Architecture Contracts, State Machines & Edge Cases |
| L342–L348 | 6. MVP Cut Line (MoSCoW) |

### `docs/archive/v1 STRUCTURAL_UI_SPEC.md` (1154 lines, 134.6 KB)

| Lines | Heading |
| :---: | :--- |
| L1–L1154 | Git Good — Structural UI Specification (`v1 STRUCTURAL_UI_SPEC.md`) |
| L11–L39 | 0. Global App Shell, Navigation Topology & Cross-Cutting State |
| L40–L171 | Group A: Today Hub & Session Launch |
| L172–L485 | Group B: Active Workout Spoke |
| L486–L650 | Group C: Branches, Templates & Planners Spoke |
| L651–L926 | Group D: Data Lab, Workout History & External Import Spoke |
| L927–L983 | Group E: Character Sheet & Quarterly Rewind Spoke |
| L984–L1062 | Group F: Exercise Library Spoke |
| L1063–L1105 | Group G: Settings & Data Portability Spoke |
| L1106–L1154 | Approved Architectural Decisions (Normative) |
