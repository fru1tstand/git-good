> [!WARNING]
> **HISTORICAL / ARCHIVED v1 SPEC — DO NOT USE AS CURRENT SOURCE OF TRUTH.**
> Superseded by live code and active docs: [CODEBASE_MAP.md](../CODEBASE_MAP.md) · [DECISIONS.md](../DECISIONS.md) · [UI_CONTRACTS.md](../UI_CONTRACTS.md) · [DESIGN_TOKENS.md](../../design-prototype/DESIGN_TOKENS.md).

# Git Good — Visual Design & Aesthetic Specification (`v1 VISUAL_DESIGN.md`)

> **Status:** v1.0 (MVP — Final)  
> **Companion to:** [v1 PRD.md](./v1%20PRD.md) · [v1 INTERACTION_SPEC.md](./v1%20INTERACTION_SPEC.md) · [v1 STRUCTURAL_UI_SPEC.md](./v1%20STRUCTURAL_UI_SPEC.md)  
> **Purpose:** Captures look-and-feel, RPG/developer theming, layouts, visual widgets, and celebratory animations—kept cleanly separate from `v1 PRD.md` so backend and data-state planning stay unencumbered by styling details.

---

## 1. Tone, Theme & Aesthetic Direction
* **Git + RPG + Nerd Aesthetic (Lighthearted):**
  * Dark-mode-first palette with high signal-to-noise typography, crisp vector/pixel RPG accents, and clean data visualizations that stay legible in dim gyms with sweaty hands.
  * Playful, self-aware humor rather than sterile clinical fitness copy (e.g., tongue-in-cheek **`∞ — go heavier!`** when an entered weight is way too light, cheeky 😢 crying-face framing on low-output days alongside neutral context like *"−4% vs. baseline"*, and humorous recurring badges like *"I'm Gonna Be"* every 500 miles).
  * **Jargon Hygiene:** Active workout cards use clean, plain-English labels; mathematical symbols (`φ(F)`, `A₁`, `s_e`, `k`) stay strictly inside the Calibration Inspector.
* **Stick Figure Mode (Settings Easter Egg):**
  * An optional toggle in Settings replaces the detailed anatomical Body Map across Today, Character, and Data Lab with an expressive, color-coded **Stick Figure** highlighting worked, fatigued, and neglected limbs and torso.

---

## 2. Signature Visual Components

### 2.1 Dual-Layer Body Map & RuneScape-Style Skill Badges
* **Full-Body Overview:** Renders the anatomical figure (or Stick Figure) filled by **Major Muscle Group** intensity/neglect color, with compact **sub-region gap dots** so 25+ micro-regions never turn into visual confetti on a phone screen.
* **RuneScape-Style Skill Badges:** Flank the Body Map connected via crisp **callout leader lines** to their anatomical regions. Each badge displays:
  * A representative muscle icon
  * A **large bold Seasonal Level** (headline number, infinite scaling)
  * A **smaller Lifetime Level** sub-number tucked neatly alongside/below it
* **Cardio / Engine HP Bar:** Rendered as an RPG **HP / Stamina Bar** showing Seasonal Cardio Level paired with a vibrant weekly stamina fill gauge (`7d Acute Load / Weekly Capacity`).
* **Sub-Region Target-vs-Actual Overlay Bars:** Shown on drill-down (`7d` / `42d` / `Season` windows)—renders the non-uniform anatomical target bar with actual training distribution overlaid directly on top plus a directional **Trend Arrow** (improving vs. drifting).

### 2.2 9-Muscle Nonagon Skill Graph
* An RPG-style **9-sided polygon radar** overlaying each muscle's actual 42-day Muscle Capacity share normalized relative to its target share $T_m$ ($N_m = \min((C_m / \sum C) / T_m,\; 2.0)$, styled like a character stat polygon).
* Surfaced on Today / Whole-Body views, Data Lab Muscles overview, and as a live projected preview inside the **Branch Builder**.

### 2.3 Exercise Contribution Graph & Recovery Bands
* Grid of daily workout activity cells colored by **`daily_systemic_load`** (sum of Session Systemic Load across that day's commit(s)/segment(s), with daily XP metadata surfaced on inspection; styled as a developer contribution graph without third-party brand references).
* **Deload**, **Injury / Tweak**, and **Vacation** recovery windows render directly on the grid as distinct highlighted or muted visual bands so recovery periods are obvious in hindsight.
* A direct **Past Quarterly Rewinds** link sits immediately beside the graph.

---

## 3. Today Landing Hub Layout (Hub-and-Spoke, Zero Bottom Tabs)
* **Bleed-Through Top Controls (No Header Bar Divider):**
  * **Top-Right Start / Resume Button:** When idle, a prominent **fat icon button** that **squishes vertically** as page content scrolls beneath it while staying pinned. When a workout is active/paused, transforms into a high-contrast, **"in-your-face" Resume button** (Resume icon + live/paused workout timer) that **never collapses on scroll**.
  * **Settings (`⚙️`):** Non-highlighted outline icon button positioned immediately to the left of the Start/Resume button.
* **First Scrolling Content Row:** Compact text pill buttons for **`Branches & Templates`** and **`Exercise Library`** scrolling naturally with the page.
* **Unified Character Card (Hero Hub Widget):**
  * **Top Corners:** Latest **Bodyweight (`+` quick-log)** in one corner + **Cardio/Engine HP Bar** in the opposite corner.
  * **Center:** Interactive Body Map *(or Stick Figure)* + RuneScape Skill Badges / Nonagon toggle (tapping a muscle opens the Canonical Sub-Region Overlay and returns to Today Hub, with drill-down to Muscle Deep-Dive).
  * **Pending Lootbox Entry Point:** When any finalized workout segment has an unviewed lootbox reveal (`finalization_status == FINALIZED && lootbox_opened == false`, e.g., after an accidental crash during Debrief or early dismissal), surfaces a prominent **`Pending Lootbox`** trigger on Today Hub to play the Loot Chest reveal (`lootbox_opened` tracks only whether the reveal was viewed).
  * **Bottom Strip:** Overall Athlete Level & XP progress bar.
* **Data Lab Preview (Below Fold):** Pinned Custom Charts + Exercise Contribution Graph + Past Quarterly Rewinds link.

---

## 4. In-Workout Visual Accents & Celebrations
* **Merged Superset Visual Clarity:** Exercises inside a merged Superset Group are visually differentiated via subtle **color coding / vertical ledger lines** connecting same-exercise rows, plus an active highlight accenting all rows belonging to the current set's exercise.
* **Completed Rows:** Slightly dimmed and visually locked into place above remaining planned sets.
* **Set Attribute Tags (`[W][D][F]`):** Single-letter inline pills rendered muted/disabled when inactive and bright/highlighted when active.
* **PR Anticipation & Mini-Celebration:**
  * When a staged set represents a PR, the row displays a **"Get ready — PR!"** accent with a subtle **anticipatory shake/pulse animation**.
  * Completing the PR row triggers a crisp **crack / transform animation** with flying **`"PR!"`** burst text and haptic feedback.

---

## 5. Post-Commit & Seasonal Animations
* **Animated XP Loot Chest:** Tactile, skippable cascading unboxing sequence rolling through Effort XP → Exercise Success & Failure Outcomes → Overload & Capacity High Crits → Nominal Bonuses & Multipliers, smoothly animating Seasonal & Lifetime skill bars.
* **Playful Level-Up Popups:** Festive bursts (**fireworks, floating balloons, confetti, and quirky RPG banners** such as *"Biceps reached Q4 Lv. 14! Sleeve integrity compromised."*) whenever any Muscle or Athlete Level increments.
* **Spilled-XP Animation:** Skipping a Workout Template or resetting an incomplete **Branch Cycle** plays a playful animation of **bonus XP being spilled / tossed away**.
* **Quarterly Rewind (Spotify/YouTube-Rewind Style):** Swipeable full-screen story cards triggered on Quarter Day 1 celebrating top muscle, total tonnage + quirky comparisons, PRs broken, longest streak, balance wins, and archived season badge.
* **Rough-Day Framing:** Negative session diffs use honest, lighthearted neutral or cheeky sad framing (e.g., 😢 emoji + fatigue context) rather than harsh punitive red styling.
