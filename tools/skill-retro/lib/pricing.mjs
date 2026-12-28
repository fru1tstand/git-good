/**
 * Editable pricing table (${PLUGIN_DATA}/pricing.json) and weighted cost calculator.
 */

import fs from 'node:fs';
import { writeFileAtomic } from './paths.mjs';

export const PRICING_SCHEMA = 'skill-retro-pricing/v1';

export const DEFAULT_PRICING = {
  schema: PRICING_SCHEMA,
  isEstimate: true,
  unitLabel: 'est. cost units',
  currencySymbol: '$',
  note: 'Editable relative/estimated rates per 1M tokens — edit pricing.json to match your plan',
  models: {
    'gemini-4-neon-high': {
      uncachedPer1M: 2.5,
      cacheReadPer1M: 0.25,
      outputPer1M: 15.0,
    },
    'gemini-4-hydrogen-high': {
      uncachedPer1M: 1.25,
      cacheReadPer1M: 0.125,
      outputPer1M: 10.0,
    },
    'gemini-4-carbon-high': {
      uncachedPer1M: 2.5,
      cacheReadPer1M: 0.25,
      outputPer1M: 15.0,
    },
    'gemini-helium-tiered-xhigh': {
      uncachedPer1M: 2.5,
      cacheReadPer1M: 0.25,
      outputPer1M: 15.0,
    },
    'claude-opus-5-5-high': {
      uncachedPer1M: 15.0,
      cacheReadPer1M: 1.5,
      outputPer1M: 75.0,
    },
  },
};

const FAMILY_DEFAULTS = [
  [/^gemini-4-hydrogen-/i, 'gemini-4-hydrogen-high'],
  [/^gemini-4-neon-/i, 'gemini-4-neon-high'],
  [/^gemini-4-carbon-/i, 'gemini-4-carbon-high'],
  [/^gemini-helium-/i, 'gemini-helium-tiered-xhigh'],
  [/^claude-opus-5-5-/i, 'claude-opus-5-5-high'],
];

export function resolveModelRate(modelName, rateTable = {}) {
  if (!modelName || modelName === 'unknown') return null;
  const exact = rateTable?.[modelName];
  if (exact && typeof exact === 'object') return exact;
  for (const [re, fallbackKey] of FAMILY_DEFAULTS) {
    if (re.test(modelName)) {
      const candidate = rateTable?.[fallbackKey] || DEFAULT_PRICING.models[fallbackKey];
      if (candidate && typeof candidate === 'object') return candidate;
    }
  }
  return null;
}

export function loadOrInitPricing(pricingPath) {
  if (pricingPath && fs.existsSync(pricingPath)) {
    try {
      const parsed = JSON.parse(fs.readFileSync(pricingPath, 'utf8'));
      if (parsed && typeof parsed === 'object' && parsed.models && typeof parsed.models === 'object') {
        return {
          schema: parsed.schema || PRICING_SCHEMA,
          isEstimate: parsed.isEstimate !== false,
          unitLabel: String(parsed.unitLabel || DEFAULT_PRICING.unitLabel),
          currencySymbol: String(parsed.currencySymbol || DEFAULT_PRICING.currencySymbol),
          note: String(parsed.note || DEFAULT_PRICING.note),
          models: parsed.models,
          path: pricingPath,
        };
      }
    } catch {
      return { ...DEFAULT_PRICING, models: { ...DEFAULT_PRICING.models }, path: pricingPath };
    }
  }

  const initial = { ...DEFAULT_PRICING, models: { ...DEFAULT_PRICING.models } };
  if (pricingPath) {
    try {
      writeFileAtomic(pricingPath, `${JSON.stringify(initial, null, 2)}\n`);
    } catch {
      /* ignore read-only dir */
    }
  }
  return { ...initial, path: pricingPath || '' };
}

const toFiniteNumber = (val) => {
  const n = Number(val);
  return Number.isFinite(n) ? n : 0;
};

/**
 * Computes estimated cost from a model usage map.
 * Guards strictly against retro-metrics/v1 integer agent-count maps
 * (e.g. { "gemini-4-neon-high": 3 }) so they never feed into token math.
 */
export function computeCostFromModels(modelsObj, pricing) {
  const rateTable = pricing?.models || {};
  let total = 0;
  let totalTokens = 0;
  let unpricedTokens = 0;
  const unpricedSet = new Set();

  if (!modelsObj || typeof modelsObj !== 'object') {
    return { estimatedCost: 0, unpricedModels: [], unpricedTokenPct: 0 };
  }

  for (const [modelName, bucket] of Object.entries(modelsObj)) {
    if (typeof bucket !== 'object' || bucket === null || Array.isArray(bucket)) {
      if (!resolveModelRate(modelName, rateTable) && modelName && modelName !== 'unknown') unpricedSet.add(modelName);
      continue;
    }
    const uIn = toFiniteNumber(bucket.uncachedInput);
    const cRd = toFiniteNumber(bucket.cacheRead);
    const out = toFiniteNumber(bucket.output);
    const bucketTok = uIn + cRd + out;
    totalTokens += bucketTok;

    const rate = resolveModelRate(modelName, rateTable);
    if (!rate) {
      if (modelName && modelName !== 'unknown') unpricedSet.add(modelName);
      unpricedTokens += bucketTok;
      continue;
    }
    total +=
      (uIn / 1_000_000) * toFiniteNumber(rate.uncachedPer1M) +
      (cRd / 1_000_000) * toFiniteNumber(rate.cacheReadPer1M) +
      (out / 1_000_000) * toFiniteNumber(rate.outputPer1M);
  }

  return {
    estimatedCost: Math.round(total * 100) / 100,
    unpricedModels: Array.from(unpricedSet).sort(),
    unpricedTokenPct: totalTokens > 0 ? Math.round((unpricedTokens / totalTokens) * 1000) / 10 : 0,
  };
}

export function mergeModelMaps(maps) {
  const out = {};
  for (const m of maps) {
    if (!m || typeof m !== 'object') continue;
    for (const [name, b] of Object.entries(m)) {
      if (!b || typeof b !== 'object' || Array.isArray(b)) continue;
      if (!out[name]) out[name] = { turns: 0, uncachedInput: 0, cacheRead: 0, output: 0 };
      out[name].turns += Number(b.turns || 0);
      out[name].uncachedInput += Number(b.uncachedInput || 0);
      out[name].cacheRead += Number(b.cacheRead || 0);
      out[name].output += Number(b.output || 0);
    }
  }
  return out;
}

export function primaryModel(modelsObj) {
  let best = 'unknown';
  let bestTurns = -1;
  for (const [name, b] of Object.entries(modelsObj || {})) {
    const t = typeof b === 'object' && b ? Number(b.turns || 0) : 0;
    if (t > bestTurns) {
      bestTurns = t;
      best = name;
    }
  }
  return best;
}
