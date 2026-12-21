# Design Prototype Line Index (`design-prototype/INDEX.md`)

> Auto-generated from `design-prototype/index.html` (12474 lines). **Never read the whole HTML file** — jump straight to the line range below.
> Refresh via `node tools/scripts/generate-prototype-index.mjs`.

## 1. Major Sections & Views

| Line | Section |
| ---: | :--- |
| L453 | CONSTANTS, DESIGN TOKENS & REALISTIC FIXTURE DATA |
| L969 | UNIVERSAL RIGHT-CLICK ELEMENT RESOLVER & AUTO-PIN OVERLAY |
| L1214 | CONTEXT & ANNOTATABLE WRAPPER |
| L1254 | SHARED SVG ICONS |
| L1330 | 9-MUSCLE NONAGON RADAR POLYGON (Mini Preview + Expanded Iron Man HUD) |
| L1423 | CANONICAL SUB-REGION OVERLAY (Used in Phase 1 Sandbox) |
| L1516 | QUICK BODYWEIGHT ENTRY MODAL (View 4 inline from Today Hub) |
| L2184 | VIEW 3: WORKOUT TEMPLATE PICKER (SESSION LAUNCH SCREEN / MODAL) |
| L2187 | VIEW 3: START WORKOUT — 1-STEP READ-ONLY LAUNCHER |
| L3810 | SHARED BODY MAP + RUNESCAPE SKILL BADGES (Phase 1 Sandbox Reference) |
| L3901 | FUTURISTIC IRON MAN CHARACTER HUD (View 1 Today Hub Centerpiece) |
| L4392 | SHARED CARDIO HP BAR (Full & Corner Compact Mode) |
| L4480 | SHARED BOTTOM SHEETS: ATTRIBUTES SHEET & CUSTOM ACHIEVED ENTRY SHEET |
| L4857 | SHARED SET ROW COMPONENT (Hold-Anywhere Reorder + Swipe-Left Delete + Hold Complete) |
| L5408 | VIEW 6: PINNED FLOATING FOOTER + SESSION DRAWER + BACK PAUSE DIALOG |
| L5719 | VIEW 8: UNIFIED SLIDE-UP EXERCISE BOTTOM SCRIM |
| L8390 | AMBIENT DIM SCI-FI ROOM BACKDROP (Scrolling Git History, Skills, Curves, Set Rows & Particles) |
| L10346 | OVERWATCH-STYLE SCI-FI LOOTBOX UNBOXING ROOM |
| L10782 | PHASE 1 SANDBOX VIEW (Preserved for Token & Primitive Reference) |
| L10889 | RIGHT-CLICK COMMENT POPOVER & FEEDBACK PROMPT DRAWER |
| L11135 | MAIN APP SHELL |
| L11830 | OUTSIDE-FRAME STUDIO TOP BAR: VIEW SWITCHER + VIEWPORT + STATES |
| L12056 | RESIZABLE PHONE VIEWPORT STAGE |

## 2. React Components (Exact Line Ranges)

| Component | Lines |
| :--- | :---: |
| `AutoCommentPinsLayer` | L1114–L1217 |
| `DesignTarget` | L1218–L1255 |
| `MuscleIcon` | L1256–L1306 |
| `ChestIcon` | L1307–L1331 |
| `NonagonRadar` | L1332–L1424 |
| `SubRegionOverlay` | L1425–L1517 |
| `QuickBodyweightModal` | L1518–L1617 |
| `StateActionSvg` | L1618–L1648 |
| `WormholeTransitionOverlay` | L1649–L1875 |
| `FastForwardView` | L1876–L2190 |
| `TemplatePickerView` | L2191–L3749 |
| `BodyFigureSvg` | L3750–L3811 |
| `BodyMapWithSkillBadges` | L3812–L3906 |
| `FuturisticCharacterHud` | L3907–L4393 |
| `CardioHpBar` | L4394–L4507 |
| `AttributesPopover` | L4508–L4610 |
| `CustomEntryModal` | L4611–L4858 |
| `SetRow` | L4859–L5409 |
| `PinnedFloatingFooter` | L5410–L5694 |
| `BackPauseDialog` | L5695–L5725 |
| `ExerciseBottomScrim` | L5726–L6350 |
| `TodayHubView` | L6351–L7230 |
| `ActiveWorkoutView` | L7231–L8121 |
| `AnimatedNumber` | L8122–L8197 |
| `LootChest3D` | L8198–L8391 |
| `LootRoomAmbientBackdrop` | L8392–L8581 |
| `PostWorkoutDebriefView` | L8582–L10783 |
| `Phase1SandboxView` | L10784–L10890 |
| `CommentPopover` | L10891–L11022 |
| `FeedbackDrawer` | L11023–L11136 |
| `App` | L11137–L12474 |

## 3. CSS `@keyframes` (37 total)

- `prAnticipate` (L67)
- `prGlow` (L74)
- `prFlyBurst` (L83)
- `prRowCrack` (L91)
- `chestBounce` (L99)
- `chestExcitedShake` (L105)
- `chestSpitRecoil` (L115)
- `cardSlamIn` (L123)
- `coinGravitySuck` (L132)
- `skillXpZDrop` (L143)
- `skillXpSuckIn` (L150)
- `hudBarPulse` (L157)
- `matrixBeamRise` (L165)
- `cardEjectOut` (L173)
- `lvPopShake` (L182)
- `barGlowExplode` (L193)
- `barShardBurst` (L201)
- `barSlideInFresh` (L208)
- `glowShinePulse` (L215)
- `ambientScrollUp` (L223)
- `ambientScrollDown` (L227)
- `ambientFloatParticle` (L234)
- `riftEdgeVibrateTop` (L245)
- `riftEdgeVibrateBottom` (L252)
- `windFlyHorizontal` (L263)
- `windLocalSpin` (L283)
- `paperWindSmack` (L291)
- `riftSnapFlash` (L319)
- `badgeMarquee` (L326)
- `promptFadeSlide` (L332)
- `lootPopIn` (L338)
- `confettiFloat` (L344)
- `xpOrbFall` (L351)
- `scrimUp` (L360)
- `shimmerSweep` (L367)
- `hudSpinSlow` (L423)
- `hudTargetPing` (L431)

## 4. `requestAnimationFrame` Loops (25 call sites)

`L4515`, `L4634`, `L5764`, `L6470`, `L8174`, `L8176`, `L8906`, `L8913`, `L8920`, `L8970`, `L8991`, `L8996`, `L9134`, `L9137`, `L9164`, `L9166`, `L9188`, `L9189`, `L9223`, `L9224`, `L9233`, `L9261`, `L9264`, `L11364`, `L11367`
