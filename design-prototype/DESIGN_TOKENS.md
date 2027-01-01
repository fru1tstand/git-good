# Git Good — Living Design Tokens Specification (`DESIGN_TOKENS`)

> **Aesthetic Direction:** Obsidian Forge & Commit Grid — dark-mode-first, Git + RPG + lighthearted nerd aesthetic engineered for high signal-to-noise legibility in dim gyms with sweaty hands.
> **Sources of Truth:** `docs/UI_CONTRACTS.md`, `docs/DECISIONS.md`, `core/ui-common/src/main/kotlin/me/fru1t/gitgood/core/ui/theme/`.

---

## 1. Semantic Surfaces (Dark-Mode-First)

Layered obsidian-slate luminance hierarchy avoids pure `#000000` OLED smearing while maintaining crisp separation without muddy drop shadows.

| Token | Hex / Value | Role |
| :--- | :--- | :--- |
| `surface.canvas` | `#0B0E14` | Root viewport background |
| `surface.card` | `#121721` | Primary cards, active set rows, skill panels |
| `surface.elevated` | `#1A2130` | Floating Footer, Bottom Scrim, drawers, popovers |
| `surface.interactive` | `#222B3E` | Input wells, `[6]` completion box, secondary buttons |
| `surface.completed` | `#0E131B` | Dimmed, locked completed set rows (receded luminance) |
| `surface.scrim` | `rgba(5, 8, 13, 0.74)` | Modal / bottom-sheet backdrop |
| `border` | `#232C3D` | Default 1dp card and row borders |
| `borderStrong` | `#334158` | Elevated borders, secondary button strokes, active dividers |

---

## 2. Ink / Foreground Hierarchy

| Token | Hex | Contrast (on `surface.card`) | Role |
| :--- | :--- | :--- | :--- |
| `ink.primary` | `#F1F5F9` | ~15.4:1 | Weights, reps, exercise headers, Seasonal Lv |
| `ink.secondary` | `#94A3B8` | ~6.2:1 | Lifetime Lv sub-number, setup notes, timers, captions |
| `ink.muted` | `#64748B` | ~3.6:1 | Inactive `[W][D][F]` tags, completed-row text, dividers |
| `ink.inverse` | `#090D14` | ~12.8:1 (on accents) | Text/icons on bright primary CTAs (`DONE!`, Start, PR burst) |

---

## 3. Primary & Secondary RPG Accents

| Token | Hex | Soft Surface / Border | Role |
| :--- | :--- | :--- | :--- |
| `accent.commit` | `#22C55E` (hi `#4ADE80`) | `rgba(34,197,94,0.14)` / `0.38` | Start CTA, `DONE!` squish button, commit heatmap, positive overload |
| `accent.xp` | `#38BDF8` (hi `#7DD3FC`) | `rgba(56,189,248,0.14)` / `0.38` | Seasonal/Athlete XP bars, Live Adjustment chips, active focus ring |
| `accent.legendary` | `#F59E0B` (hi `#FBBF24`) | `rgba(245,158,11,0.15)` / `0.45` | PR anticipation & `"PR!"` burst, Pending Lootbox chest, Level-Ups |
| `accent.cardio` | `#FB7185` (`cardioDeep #F43F5E`) | `rgba(251,113,133,0.14)` / `0.38` | Cardio/Engine RPG HP & weekly stamina gauge |
| `accent.resume` | `#F97316` (hi `#FB923C`) | `rgba(249,115,22,0.16)` / `0.45` | Non-collapsing "in-your-face" Resume button, active Rest countdown |
| `status.destructive` | `#EF4444` | `destructiveSoftFill/Border` (`0.15` / `0.42`) | Destructive guardrails & Effort=6 `"To Failure"` exception |

Helper tokens in `GitGoodColors.kt` also expose `softFill(accent, alpha = 0.15f)` and `softBorder(accent, alpha = 0.40f)` for consistent tinted pills and buttons.

---

## 4. Merged Superset Ledger Palette

Vertical 3dp left-edge ledger rails + subtle 6% row tint linking interleaved same-exercise rows (`A1 · B1 · A2 · B2`):

| Token | Hex | Usage |
| :--- | :--- | :--- |
| `superset.slotA` | `#38BDF8` | Exercise A vertical ledger line & pinned header chip |
| `superset.slotB` | `#A78BFA` | Exercise B vertical ledger line & pinned header chip |
| `superset.slotC` | `#2DD4BF` | Exercise C vertical ledger line (tri-set) |
| `superset.slotD` | `#F472B6` | Exercise D vertical ledger line (giant set) |

---

## 5. Status, Attributes & Recovery Band Colors

### Set Attributes (`[W][D][F]` / `RP` / `Finisher`)
* **`status.warmup` (`[W]`):** `#60A5FA` — Cool sky blue (0 Stimulus, 0 XP, no Rest Timer)
* **`status.dropset` (`[D]`):** `#F59E0B` — Amber gold (excluded from top-set anchor)
* **`status.failure` (`[F]`):** `#C084FC` — Electric orchid (**intentionally non-red**: muscular failure is neutral training telemetry, never an error)
* **`status.modifier` (`RP` / `Finisher`):** `#2DD4BF` — Mint teal

### Rough-Day Framing & Destructive Guardrails
* **`status.roughDay`:** Surface `#171E2E`, border `#818CF8`, ink `#CBD5E1`, paired with `:core:ui-common` `GitGoodIconType` VectorDrawables (ADR-019: zero pictorial emojis in production UI; **zero harsh punitive red** for negative session diffs).
* **`status.destructive`:** `#EF4444` — Strictly reserved for irreversible destructive actions (`Delete Set`, `Discard Workout`, `Delete Commit`); the sole red UI-feedback exception is the View 5/6 `CompactEffortStrip` Effort=6 `"To Failure"` intensity band & summary readout (ADR-016, ADR-023).

### Recovery Windows (Contribution Graph & Banners)
* **`recovery.deload`:** `#38BDF8` — Calm cyan striped band (`-40%` sets / `-10%` anchor)
* **`recovery.injury`:** `#F59E0B` — Caution amber hatched band (protective exclusion)
* **`recovery.vacation`:** `#A78BFA` — Restful lavender band (frozen EWMA & streak decay)
* **`recovery.layoff`:** `#64748B` — Neutral slate ramp-in band (`>= 42d` idle re-entry)

### Body Map / Stick Figure Readiness Gradient & Neglect
* **Continuous Readiness % Scale (`100% → 0%`):** Smooth dark-mode-calibrated gradient from cool blue (fully refreshed) to hot crimson (smoked):
  * `75% – 100%` **`Fresh`**: `#38BDF8` (Arcane Blue)
  * `45% – 74%` **`Recovering`**: `#6366F1` (Electric Indigo)
  * `20% – 44%` **`Fatigued`**: `#EC4899` (Magenta-Rose)
  * `0% – 19%` **`Gone`**: `#EF4444` (Ember Crimson)
* **`muscle.neglected`:** Fill `#131720` / Stroke `#334155` / Ink `#64748B` (Pure dark obsidian grey/black — dormant/unworked)
* **Commit Graph Day Status Colors (Single-Status, No Intensity Scale):**
  * `Commit`: `#22C55E` · `Deload`: `#38BDF8` · `Injury`: `#F59E0B` · `Vacation`: `#A78BFA` · `Nothing`: `#161C28`
* **Season Naming Convention:** `S{YYYY}Q{1-4}` (e.g., `S2026Q4`).

---

## 6. Typography Scale & Button Hierarchy

* **UI Sans (`GitGoodTypography`):** `FontFamily.SansSerif` for headings, plain-English active workout copy, and standard action labels.
* **Monospace / Numeric (`mono*`):** `FontFamily.Monospace` with `fontFeatureSettings = "tnum"` (`monoDisplayLg`, `monoTitleLg`, `monoTitleMd`, `monoBodyMd`, `monoLabelSm`, `monoMicro`) enforced on **all** weights, reps, timers, levels, XP counters, numeric button offsets, and `[W][D][F]` tags.

| Role | Size / Line | Weight | Tracking | Usage |
| :--- | :--- | :--- | :--- | :--- |
| `displayLg` / `monoDisplayLg` | `28sp / 32sp` | `700` | `-0.56sp` | Hero Seasonal Level, PR burst, large timers |
| `titleLg` / `monoTitleLg` | `20sp / 26sp` | `700` | `-0.30sp` | Exercise section headers, card titles |
| `titleMd` / `monoTitleMd` | `16sp / 22sp` | `600` | `-0.16sp` | Primary metric (`185 lb`), `[6]` completion box, `FULL` hero buttons |
| `bodyMd` / `monoBodyMd` | `14sp / 20sp` | `500` | `0sp` | Row titles, notes, `CARD` buttons (`SemiBold` override) |
| `labelSm` / `monoLabelSm` | `12sp / 16sp` | `600` | `+0.24sp` | `COMPACT` pills/strips, sub-numbers, chips, footer stats |
| `micro` / `monoMicro` | `10sp / 14sp` | `700` | `+0.60sp` | Uppercase overlines, `[W][D][F]` inline pills, unit suffixes |

### 3-Tier Obsidian Forge Button Standard (`ObsidianActionButton`)
* **`FULL` (`48–56dp` hero / full-width primary CTA):** `titleMd` (`16sp SemiBold`), `GitGoodRadii.md`.
* **`CARD` (`40–44dp` in-card action button, full-width or 2-up):** `bodyMd` w/ `FontWeight.SemiBold` (`14sp SemiBold`, or `monoBodyMd` `SemiBold` for numeric offsets), `GitGoodRadii.md` / `GitGoodRadii.sm`.
* **`COMPACT` (`<= 36dp` inline pills, footer strips, dense controls like `CompactEffortStrip`):** `labelSm` (`12sp SemiBold`), `GitGoodRadii.sm` / `GitGoodRadii.full`.

---

## 7. Spacing Grid, Touch Targets, Radii & Elevation

* **4 / 8dp Grid:** `4, 8, 12, 16, 20, 24, 32dp`.
  * Canonical near edge-to-edge screen horizontal padding (`GitGoodSpacing.screenHorizontal`): `8dp` (`xs`), maximizing card width on folded/phone displays.
  * Z Fold Folded (`<= 360dp`): tighter metric spacing, `responsiveSquareStepperSize = 38dp`.
  * Standard Phone (`361–579dp`): single-column flow, `responsiveSquareStepperSize = 44dp`.
  * Z Fold Unfolded (`>= 580dp`): adaptive 2-column grid for cards & sandbox groups, `responsiveSquareStepperSize = 44dp`.
* **Gym-Proof Touch Targets:**
  * Right-edge achieved-value completion box (`[6]`): `48×44dp` minimum, clearly separated by `8–12dp` from reactive metric cell and `⋮` menu.
  * Primary CTAs & Floating Footer: `48–56dp` height.
  * Inline pills (`[W][D][F]`): visually compact `24×24dp` chips inside a `>= 40dp` hit zone.
* **Border Radii:** `xs: 6dp` (inline tags), `sm: 10dp` (inputs, completion box, chips), `md: 14dp` (set rows, cards), `lg: 20dp` (floating footer, hero card, sheets), `full: 9999dp` (pills).
* **Borders & Elevation:**
  * Level 0 (`surface.canvas`): no border, no shadow.
  * Level 1 (`surface.card`): `1px solid #232C3D`, no shadow.
  * Level 2 (`surface.elevated` — Floating Footer, Drawer, Popovers): `1px solid #334158` + `0 12px 32px rgba(0,0,0,0.52)`.
