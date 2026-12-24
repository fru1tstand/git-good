/**
 * Canonical NavRoute, DebugScenario, and ADB keycode catalog.
 * Mirrors `app/src/debug/java/me/fru1t/gitgood/debug/DebugLaunchExtras.kt`.
 */

import { createCodedError } from './paths.mjs';

export const PRIMARY_ROUTES = [
  { id: 'TodayHub', label: 'Today Hub', group: 'primary' },
  { id: 'ActiveWorkout', label: 'Active Workout', group: 'primary' },
  { id: 'TemplatePicker', label: 'Template Picker', group: 'primary' },
  { id: 'Debrief', label: 'Post-Workout Debrief', group: 'primary' },
  { id: 'BranchesHub', label: 'Branches Hub', group: 'primary' },
  { id: 'DataLabOverview', label: 'Data Lab Overview', group: 'primary' },
  { id: 'WorkoutHistory', label: 'Workout History', group: 'primary' },
  { id: 'CharacterSheet', label: 'Character Sheet', group: 'primary' },
  { id: 'ExerciseLibrary', label: 'Exercise Library', group: 'primary' },
  { id: 'Settings', label: 'Settings', group: 'primary' },
];

export const SECONDARY_ROUTES = [
  { id: 'StaleDraftModal', label: 'Stale Draft Modal', group: 'secondary' },
  { id: 'QuickBodyweightModal', label: 'Quick Bodyweight Modal', group: 'secondary' },
  { id: 'ManualTemplateBuilder', label: 'Manual Template Builder', group: 'secondary' },
  { id: 'ManualBranchBuilder', label: 'Manual Branch Builder', group: 'secondary' },
  { id: 'CompetingPlanner', label: 'Competing Planner', group: 'secondary' },
  { id: 'AiBranchArchitect', label: 'AI Branch Architect', group: 'secondary' },
  { id: 'MuscleDeepDive', label: 'Muscle Deep Dive', group: 'secondary' },
  { id: 'CustomChartBuilder', label: 'Custom Chart Builder', group: 'secondary' },
  { id: 'RecoveryWindowManager', label: 'Recovery Window Manager', group: 'secondary' },
  { id: 'CommitDetail', label: 'Commit Detail', group: 'secondary' },
  { id: 'RetroactiveLogger', label: 'Retroactive Logger', group: 'secondary' },
  { id: 'FitNotesImportWizard', label: 'FitNotes Import Wizard', group: 'secondary' },
  { id: 'SubRegionOverlay', label: 'Sub-Region Overlay', group: 'secondary' },
  { id: 'QuarterlyRewind', label: 'Quarterly Rewind', group: 'secondary' },
  { id: 'ExerciseEditor', label: 'Exercise Editor', group: 'secondary' },
  { id: 'StationPresetSheet', label: 'Station Preset Sheet', group: 'secondary' },
  { id: 'ExerciseSelector', label: 'Exercise Selector', group: 'secondary' },
  { id: 'SmartSwap', label: 'Smart Swap', group: 'secondary' },
  { id: 'SettingsUnits', label: 'Settings: Units', group: 'secondary' },
  { id: 'SettingsAudio', label: 'Settings: Audio & Haptics', group: 'secondary' },
  { id: 'SettingsProfile', label: 'Settings: Athlete Profile', group: 'secondary' },
  { id: 'SettingsData', label: 'Settings: Data Portability', group: 'secondary' },
  { id: 'SettingsGemini', label: 'Settings: Gemini API Key', group: 'secondary' },
];

export const ALL_ROUTES = [...PRIMARY_ROUTES, ...SECONDARY_ROUTES];
export const VALID_ROUTE_IDS = new Set(ALL_ROUTES.map((r) => r.id));

export const SCENARIOS = [
  {
    id: 'empty',
    label: 'Empty Catalog',
    description: 'Clean Room database seeded with curated exercise catalog only.',
    recommendedRoute: 'TodayHub',
    wipesDatabase: true,
  },
  {
    id: 'mid_workout_pr',
    label: 'Mid-Workout PR',
    description: 'Active workout draft with Set 1 completed heavier to surface live PR badge.',
    recommendedRoute: 'ActiveWorkout',
    wipesDatabase: true,
  },
  {
    id: 'stale_draft',
    label: 'Stale Draft',
    description: 'Active workout draft aged past the stale threshold.',
    recommendedRoute: 'StaleDraftModal',
    wipesDatabase: true,
  },
  {
    id: 'pending_debrief',
    label: 'Pending Debrief',
    description: 'Completed workout awaiting Post-Workout Debrief and XP lootbox.',
    recommendedRoute: 'Debrief',
    wipesDatabase: true,
  },
];

export const VALID_SCENARIO_IDS = new Set(SCENARIOS.map((s) => s.id));

export const ALLOWED_KEYCODES = new Set([
  'KEYCODE_BACK',
  'KEYCODE_HOME',
  'KEYCODE_APP_SWITCH',
  'KEYCODE_ENTER',
  'KEYCODE_DEL',
  'KEYCODE_TAB',
  'KEYCODE_ESCAPE',
  'KEYCODE_VOLUME_UP',
  'KEYCODE_VOLUME_DOWN',
]);

export function assertValidRoute(route) {
  if (typeof route !== 'string' || !VALID_ROUTE_IDS.has(route)) {
    throw createCodedError(
      `Unknown route '${route}'. Must be one of the ${VALID_ROUTE_IDS.size} DebugLaunchExtras routes.`,
      'INVALID_ROUTE',
    );
  }
  return route;
}

export function assertValidScenario(scenario) {
  if (typeof scenario !== 'string' || !VALID_SCENARIO_IDS.has(scenario)) {
    throw createCodedError(
      `Unknown debug scenario '${scenario}'. Expected one of: ${[...VALID_SCENARIO_IDS].join(', ')}`,
      'INVALID_SCENARIO',
    );
  }
  return scenario;
}

export function assertAllowedKeycode(keycode) {
  if (typeof keycode !== 'string' || !ALLOWED_KEYCODES.has(keycode)) {
    throw createCodedError(
      `Disallowed keycode '${keycode}'. Allowed: ${[...ALLOWED_KEYCODES].join(', ')}`,
      'INVALID_KEYCODE',
    );
  }
  return keycode;
}
