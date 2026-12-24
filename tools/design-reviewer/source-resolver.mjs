/**
 * Zero-maintenance source & documentation resolver for Android Design Reviewer.
 *
 * Dynamically derives all route -> file -> prototype -> doc pointers from
 * existing repo single-sources-of-truth (zero hand-maintained registries):
 *   1. `docs/CODEBASE_MAP.md` Section 2 (NavRoute -> module, *Screen.kt, *ViewModel.kt)
 *   2. Live `.kt` scan in `<module>/src/main` + `core/ui-common/src/main` (`testTag` -> file:line)
 *   3. `design-prototype/INDEX.md` Section 2 (exact prototype component line ranges)
 *   4. `tools/scripts/docs-index.mjs` (`parseMarkdownSections` + tightly scoped `queryDocs`)
 */

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { parseMarkdownSections, queryDocs } from '../scripts/docs-index.mjs';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const DEFAULT_REPO_ROOT = path.resolve(__dirname, '../..');

const ROUTE_PREFIX = 'gg_route:';
const UI_SPEC_ALLOWLIST = new Set(['v1 INTERACTION_SPEC.md', 'v1 VISUAL_DESIGN.md']);
const MIN_DOC_QUERY_SCORE = 6.5;
const CACHE_TTL_MS = 5000;

const ROUTE_TO_PROTOTYPE_COMPONENT = {
  TodayHub: 'TodayHubView',
  StaleDraftModal: 'FastForwardView',
  TemplatePicker: 'TemplatePickerView',
  QuickBodyweightModal: 'QuickBodyweightModal',
  ActiveWorkout: 'ActiveWorkoutView',
  Debrief: 'PostWorkoutDebriefView',
  SubRegionOverlay: 'SubRegionOverlay',
};

const WORKOUT_SUBDIR_TO_PROTOTYPE_COMPONENT = {
  '/footer/': 'PinnedFloatingFooter',
  '/entry/': 'CustomEntryModal',
  '/scrim/': 'ExerciseBottomScrim',
};

function toPosix(p) {
  return p.replace(/\\/g, '/');
}

function stripRoutePrefix(route) {
  const raw = String(route || '').trim();
  return raw.startsWith(ROUTE_PREFIX) ? raw.slice(ROUTE_PREFIX.length).trim() : raw;
}

function moduleToDir(moduleName) {
  const cleaned = String(moduleName || '').replace(/^:/, '').trim();
  return cleaned ? cleaned.replace(/:/g, '/') : '';
}

function featurePackageBase(moduleName) {
  // :feature:today -> feature/today/src/main/kotlin/me/fru1t/gitgood/feature/today
  const match = /^:feature:([a-z0-9_-]+)$/i.exec(String(moduleName || '').trim());
  if (!match) return '';
  const mod = match[1];
  return `feature/${mod}/src/main/kotlin/me/fru1t/gitgood/feature/${mod}`;
}

function extractBackticks(text) {
  const matches = [];
  const re = /`([^`]+)`/g;
  let m;
  while ((m = re.exec(text)) !== null) {
    matches.push(m[1].trim());
  }
  return matches;
}

/**
 * Parse Section 2 table of `docs/CODEBASE_MAP.md` into route -> metadata map.
 */
export function parseCodebaseMap(repoRoot = DEFAULT_REPO_ROOT) {
  const mapPath = path.join(repoRoot, 'docs', 'CODEBASE_MAP.md');
  const routeMap = new Map();
  if (!fs.existsSync(mapPath)) return routeMap;

  const lines = fs.readFileSync(mapPath, 'utf8').split(/\r?\n/);
  for (const line of lines) {
    if (!line.startsWith('|')) continue;
    const cols = line
      .split('|')
      .slice(1, -1)
      .map((c) => c.trim());
    if (cols.length < 5) continue;

    const viewNum = Number.parseInt(cols[0], 10);
    if (!Number.isInteger(viewNum)) continue;

    const title = cols[1];
    const routeCol = cols[2];
    const moduleCol = cols[3];
    const filesCol = cols[4];

    const routes = extractBackticks(routeCol);
    const modules = extractBackticks(moduleCol);
    const mod = modules[0] || '';
    if (!mod || routes.length === 0) continue;

    const pkgBase = featurePackageBase(mod);
    const modDir = moduleToDir(mod);
    const fileGroups = filesCol.split(';').map((part) => extractBackticks(part));

    routes.forEach((routeName, idx) => {
      const relFiles =
        fileGroups.length === routes.length ? fileGroups[idx] : fileGroups.flat();
      const screenFiles = [];
      const previewDirs = new Set();

      for (const rel of relFiles) {
        const candidate = pkgBase ? `${pkgBase}/${rel}` : rel;
        const abs = path.join(repoRoot, candidate);
        if (fs.existsSync(abs)) {
          screenFiles.push(candidate);
          previewDirs.add(path.dirname(abs));
        }
      }

      // Auto-discover sibling *Previews.kt files in the same package directory
      const previewsFiles = [];
      for (const dir of previewDirs) {
        if (!fs.existsSync(dir)) continue;
        for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
          if (entry.isFile() && entry.name.endsWith('Previews.kt')) {
            previewsFiles.push(toPosix(path.relative(repoRoot, path.join(dir, entry.name))));
          }
        }
      }

      routeMap.set(routeName, {
        route: routeName,
        viewNumber: viewNum,
        title,
        module: mod,
        moduleDir: modDir,
        screenFiles,
        previewsFiles: previewsFiles.sort(),
      });
    });
  }

  return routeMap;
}

/**
 * Parse Section 2 (`Component | Lines`) of `design-prototype/INDEX.md`.
 */
export function parsePrototypeIndex(repoRoot = DEFAULT_REPO_ROOT) {
  const indexPath = path.join(repoRoot, 'design-prototype', 'INDEX.md');
  const components = new Map();
  if (!fs.existsSync(indexPath)) return components;

  const lines = fs.readFileSync(indexPath, 'utf8').split(/\r?\n/);
  for (const line of lines) {
    const match = /^\|\s*`([A-Za-z0-9_]+)`\s*\|\s*L(\d+)[–-]L(\d+)\s*\|/.exec(line.trim());
    if (!match) continue;
    const [, name, start, end] = match;
    components.set(name, {
      component: name,
      startLine: Number(start),
      endLine: Number(end),
      ref: `design-prototype/index.html#L${start}-L${end} (${name})`,
    });
  }
  return components;
}

function walkKotlinFiles(dir) {
  const results = [];
  if (!fs.existsSync(dir)) return results;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      if (entry.name === 'build' || entry.name === '.gradle') continue;
      results.push(...walkKotlinFiles(full));
    } else if (entry.isFile() && entry.name.endsWith('.kt')) {
      results.push(full);
    }
  }
  return results.sort();
}

const TEST_TAG_LITERAL_RE = /\btestTag\s*\(\s*"([^"]+)"\s*\)/g;

/**
 * Scan Kotlin source files under a directory (e.g. `feature/today/src/main`)
 * and build exact + dynamic-prefix lookup tables for `Modifier.testTag(...)`.
 */
export function indexTestTagsInDir(repoRoot, relBaseDir) {
  const absDir = path.join(repoRoot, relBaseDir);
  const exact = new Map();
  const prefixes = [];

  for (const filePath of walkKotlinFiles(absDir)) {
    const relPath = toPosix(path.relative(repoRoot, filePath));
    const lines = fs.readFileSync(filePath, 'utf8').split(/\r?\n/);

    for (let i = 0; i < lines.length; i++) {
      const line = lines[i];
      if (!line.includes('testTag')) continue;

      TEST_TAG_LITERAL_RE.lastIndex = 0;
      let m;
      while ((m = TEST_TAG_LITERAL_RE.exec(line)) !== null) {
        const rawArg = m[1];
        const loc = `${relPath}:${i + 1}`;
        const dollarIdx = rawArg.indexOf('$');
        if (dollarIdx === -1) {
          if (!exact.has(rawArg)) exact.set(rawArg, loc);
        } else {
          const staticPrefix = rawArg.slice(0, dollarIdx);
          if (staticPrefix.length >= 4) {
            prefixes.push({ prefix: staticPrefix, location: loc, pattern: rawArg });
          }
        }
      }
    }
  }

  // Sort prefixes longest-first for greedy specificity matching
  prefixes.sort((a, b) => b.prefix.length - a.prefix.length || a.location.localeCompare(b.location));
  return { exact, prefixes };
}

function lookupTagInIndex(tag, index) {
  if (!tag || !index) return null;
  const exactHit = index.exact.get(tag);
  if (exactHit) {
    return { sourceLocation: exactHit, sourceMatchKind: 'exact', matchedTag: tag };
  }
  for (const entry of index.prefixes) {
    if (tag.startsWith(entry.prefix) && tag.length > entry.prefix.length) {
      return { sourceLocation: entry.location, sourceMatchKind: 'prefix', matchedTag: tag };
    }
  }
  return null;
}

function findUiHandoffRefs(repoRoot, routeInfo) {
  const handoffPath = path.join(repoRoot, 'docs', 'v1 UI_DESIGN_HANDOFF.md');
  if (!fs.existsSync(handoffPath) || !routeInfo?.module) return [];

  try {
    const parsed = parseMarkdownSections(handoffPath, 'v1 UI_DESIGN_HANDOFF.md');
    const refs = [];
    for (const sec of parsed.sections) {
      if (sec.level === 3 && sec.title.includes(routeInfo.module)) {
        const cleanTitle = sec.title.replace(/`/g, '');
        refs.push(`docs/v1 UI_DESIGN_HANDOFF.md#L${sec.startLine}-L${sec.endLine} (${cleanTitle})`);
      }
    }
    return refs;
  } catch {
    return [];
  }
}

function findScopedUiDocRefs(repoRoot, routeInfo) {
  const docsDir = path.join(repoRoot, 'docs');
  if (!fs.existsSync(docsDir) || !routeInfo?.title) return [];

  const refs = [...findUiHandoffRefs(repoRoot, routeInfo)];
  try {
    const hits = queryDocs(`${routeInfo.title} ${routeInfo.route}`, {
      docsDir,
      limit: 6,
    });
    for (const hit of hits) {
      if (!UI_SPEC_ALLOWLIST.has(hit.relPath)) continue;
      if (hit.score < MIN_DOC_QUERY_SCORE) continue;
      const leafTitle = hit.breadcrumb.split(' > ').pop() || hit.relPath;
      const formatted = `docs/${hit.relPath}#L${hit.startLine}-L${hit.endLine} (${leafTitle})`;
      if (!refs.includes(formatted)) {
        refs.push(formatted);
        if (refs.length >= 2) break;
      }
    }
  } catch {
    // Non-fatal if docs-index fails
  }

  return refs.slice(0, 2);
}

/**
 * Create a cached, auto-refreshing resolver bound to a repository root.
 */
export function createSourceResolver({ repoRoot = DEFAULT_REPO_ROOT, ttlMs = CACHE_TTL_MS } = {}) {
  let cacheTimestamp = 0;
  let routeMap = null;
  let prototypeMap = null;
  let routeDocsCache = new Map();
  let tagIndexCache = new Map();

  function ensureFresh() {
    const now = Date.now();
    if (routeMap && now - cacheTimestamp < ttlMs) return;
    cacheTimestamp = now;
    routeMap = parseCodebaseMap(repoRoot);
    prototypeMap = parsePrototypeIndex(repoRoot);
    routeDocsCache = new Map();
    tagIndexCache = new Map();
  }

  function getTagIndex(relBaseDir) {
    if (!relBaseDir) return null;
    if (!tagIndexCache.has(relBaseDir)) {
      tagIndexCache.set(relBaseDir, indexTestTagsInDir(repoRoot, relBaseDir));
    }
    return tagIndexCache.get(relBaseDir);
  }

  function resolvePrototypeRef(routeName, sourceLocation) {
    if (!prototypeMap || prototypeMap.size === 0) return null;
    if (sourceLocation) {
      for (const [sub, compName] of Object.entries(WORKOUT_SUBDIR_TO_PROTOTYPE_COMPONENT)) {
        if (sourceLocation.includes(sub) && prototypeMap.has(compName)) {
          return prototypeMap.get(compName).ref;
        }
      }
    }
    const compName = ROUTE_TO_PROTOTYPE_COMPONENT[routeName] || `${routeName}View`;
    return prototypeMap.get(compName)?.ref || null;
  }

  function resolveRoute(rawRoute) {
    ensureFresh();
    const route = stripRoutePrefix(rawRoute);
    const info = routeMap.get(route) || null;

    if (!info) {
      return {
        route: route || 'UnknownScreen',
        viewNumber: null,
        title: null,
        module: null,
        moduleDir: null,
        screenFiles: [],
        previewsFiles: [],
        prototypeRef: resolvePrototypeRef(route, null),
        docRefs: [],
      };
    }

    if (!routeDocsCache.has(route)) {
      routeDocsCache.set(route, findScopedUiDocRefs(repoRoot, info));
    }

    return {
      ...info,
      prototypeRef: resolvePrototypeRef(route, null),
      docRefs: routeDocsCache.get(route) || [],
    };
  }

  function resolveTarget({ routeName, testTag, ancestorTags = [] } = {}) {
    ensureFresh();
    const routeCtx = resolveRoute(routeName);
    const searchDirs = [];
    if (routeCtx.moduleDir) searchDirs.push(`${routeCtx.moduleDir}/src/main`);
    searchDirs.push('core/ui-common/src/main');

    const findAcrossDirs = (tag) => {
      if (!tag || tag.startsWith('debug_overlay_')) return null;
      for (const dir of searchDirs) {
        const hit = lookupTagInIndex(tag, getTagIndex(dir));
        if (hit) return hit;
      }
      return null;
    };

    let tagMatch = findAcrossDirs(testTag);
    if (!tagMatch && Array.isArray(ancestorTags)) {
      for (const anc of ancestorTags) {
        const ancHit = findAcrossDirs(anc);
        if (ancHit) {
          tagMatch = {
            sourceLocation: ancHit.sourceLocation,
            sourceMatchKind: 'ancestor',
            matchedTag: anc,
          };
          break;
        }
      }
    }

    const sourceLocation = tagMatch?.sourceLocation || null;
    const prototypeRef = resolvePrototypeRef(routeCtx.route, sourceLocation) || routeCtx.prototypeRef;

    return {
      ...routeCtx,
      prototypeRef,
      sourceLocation,
      sourceMatchKind: tagMatch?.sourceMatchKind || null,
      matchedTag: tagMatch?.matchedTag || null,
    };
  }

  function invalidateCache() {
    cacheTimestamp = 0;
    routeMap = null;
    prototypeMap = null;
    routeDocsCache.clear();
    tagIndexCache.clear();
  }

  return {
    resolveRoute,
    resolveTarget,
    invalidateCache,
  };
}
