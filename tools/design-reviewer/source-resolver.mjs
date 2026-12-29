/**
 * Zero-maintenance source & documentation resolver for Android Design Reviewer.
 *
 * Dynamically derives all route -> file -> prototype -> doc pointers from
 * existing repo single-sources-of-truth (zero hand-maintained registries):
 *   1. `docs/CODEBASE_MAP.md` Section 2 (NavRoute -> module, *Screen.kt, *ViewModel.kt)
 *   2. Live `.kt` scan in `<module>/src/main` + `core/ui-common/src/main` (`testTag` -> file:line)
 *   3. `design-prototype/INDEX.md` Section 2 (exact prototype component line ranges)
 *   4. Living docs (`docs/UI_CONTRACTS.md`, `docs/DECISIONS.md`, `design-prototype/DESIGN_TOKENS.md`)
 */

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { parseMarkdownSections } from '../scripts/docs-index.mjs';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const DEFAULT_REPO_ROOT = path.resolve(__dirname, '../..');

const ROUTE_PREFIX = 'gg_route:';
const CACHE_TTL_MS = 5000;
const ROUTE_ADR_IDS = {
  ActiveWorkout: ['ADR-016', 'ADR-017'],
  StationPresetSheet: ['ADR-018'],
  ExerciseSelector: ['ADR-018'],
  SmartSwap: ['ADR-018'],
  Debrief: ['ADR-017'],
  CommitDetail: ['ADR-017'],
  FitNotesImportWizard: ['ADR-018'],
};
const MODULE_ADR_IDS = {
  ':feature:datalab': ['ADR-018'],
  ':feature:library': ['ADR-018'],
  ':feature:branches': ['ADR-018'],
};
const PLUGIN_UTILITY_CLASSES = new Set([
  'btn',
  'btn-sm',
  'btn-lg',
  'btn-ghost',
  'btn-icon',
  'btn-block',
  'hidden',
  'active',
  'muted',
  'mono',
  'tabular',
  'tiny',
  'uppercase',
]);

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

function findUiContractRefs(repoRoot, routeInfo) {
  const contractsPath = path.join(repoRoot, 'docs', 'UI_CONTRACTS.md');
  if (!fs.existsSync(contractsPath) || !routeInfo?.module) return [];

  try {
    const parsed = parseMarkdownSections(contractsPath, 'UI_CONTRACTS.md');
    const refs = [];
    for (const sec of parsed.sections) {
      if (sec.level === 3 && sec.title.includes(routeInfo.module)) {
        const cleanTitle = sec.title.replace(/`/g, '');
        refs.push(`docs/UI_CONTRACTS.md#L${sec.startLine}-L${sec.endLine} (${cleanTitle})`);
      }
    }
    return refs;
  } catch {
    return [];
  }
}

function findActiveAdrRefs(repoRoot, routeInfo, canonicalRoute) {
  const decisionsPath = path.join(repoRoot, 'docs', 'DECISIONS.md');
  if (!fs.existsSync(decisionsPath)) return [];

  const targetIds = [
    ...new Set([
      ...(ROUTE_ADR_IDS[canonicalRoute] || []),
      ...(MODULE_ADR_IDS[routeInfo?.module] || []),
    ]),
  ];
  if (targetIds.length === 0) return [];

  try {
    const parsed = parseMarkdownSections(decisionsPath, 'DECISIONS.md');
    const refs = [];
    for (const adrId of targetIds) {
      const sec = parsed.sections.find(
        (s) => s.level === 3 && new RegExp(`^${adrId}\\b`).test(s.title),
      );
      if (sec) {
        const cleanTitle = sec.title.replace(/`/g, '');
        refs.push(`docs/DECISIONS.md#L${sec.startLine}-L${sec.endLine} (${cleanTitle})`);
      }
    }
    return refs;
  } catch {
    return [];
  }
}

function findScopedUiDocRefs(repoRoot, routeInfo, canonicalRoute) {
  const refs = [
    ...findUiContractRefs(repoRoot, routeInfo),
    ...findActiveAdrRefs(repoRoot, routeInfo, canonicalRoute),
  ];

  if (fs.existsSync(path.join(repoRoot, 'design-prototype', 'DESIGN_TOKENS.md'))) {
    refs.push('design-prototype/DESIGN_TOKENS.md (Obsidian Forge Tokens)');
  }

  return [...new Set(refs)].slice(0, 4);
}

function getOrCreateUiBucket(map, key, isId) {
  let entry = map.get(key);
  if (!entry) {
    entry = { template: isId ? null : [], css: [], js: [] };
    map.set(key, entry);
  }
  return entry;
}

function pushUniqueLoc(arr, loc, limit = 20) {
  if (!arr.includes(loc) && arr.length < limit) arr.push(loc);
}

function stripCssComments(line, state) {
  let out = '';
  let i = 0;
  while (i < line.length) {
    if (state.inComment) {
      const end = line.indexOf('*/', i);
      if (end === -1) return out;
      state.inComment = false;
      i = end + 2;
    } else {
      const start = line.indexOf('/*', i);
      if (start === -1) {
        out += line.slice(i);
        break;
      }
      out += line.slice(i, start);
      state.inComment = true;
      i = start + 2;
    }
  }
  return out;
}

/**
 * Scan Git Good Lab UI files (`ui/template.html`, `ui/styles.css`, `ui/*.js`)
 * to map DOM IDs and CSS classes to exact `file:line` source locations.
 */
export function indexPluginUiFiles(repoRoot = DEFAULT_REPO_ROOT) {
  const byId = new Map();
  const byClass = new Map();
  const uiDir = path.join(repoRoot, 'tools', 'design-reviewer', 'ui');

  const templatePath = path.join(uiDir, 'template.html');
  if (fs.existsSync(templatePath) && fs.statSync(templatePath).isFile()) {
    const rel = toPosix(path.relative(repoRoot, templatePath));
    const lines = fs.readFileSync(templatePath, 'utf8').split(/\r?\n/);
    for (let i = 0; i < lines.length; i += 1) {
      const line = lines[i];
      const loc = `${rel}:${i + 1}`;
      for (const m of line.matchAll(/\bid="([^"]+)"/g)) {
        const id = m[1].trim();
        if (!id) continue;
        const bucket = getOrCreateUiBucket(byId, id, true);
        if (!bucket.template) bucket.template = loc;
      }
      for (const m of line.matchAll(/\bclass="([^"]+)"/g)) {
        for (const cls of m[1].split(/\s+/)) {
          const clean = cls.trim();
          if (!clean) continue;
          pushUniqueLoc(getOrCreateUiBucket(byClass, clean, false).template, loc);
        }
      }
    }
  }

  const stylesPath = path.join(uiDir, 'styles.css');
  if (fs.existsSync(stylesPath) && fs.statSync(stylesPath).isFile()) {
    const rel = toPosix(path.relative(repoRoot, stylesPath));
    const lines = fs.readFileSync(stylesPath, 'utf8').split(/\r?\n/);
    const commentState = { inComment: false };
    const blockStack = [];
    for (let i = 0; i < lines.length; i += 1) {
      const cleanLine = stripCssComments(lines[i], commentState);
      const loc = `${rel}:${i + 1}`;
      let segment = '';
      for (let j = 0; j < cleanLine.length; j += 1) {
        const ch = cleanLine[j];
        if (ch === '{') {
          const trimmedSeg = segment.trim();
          const inRule = blockStack[blockStack.length - 1] === 'rule';
          if (!inRule && trimmedSeg && !trimmedSeg.startsWith('@')) {
            for (const m of trimmedSeg.matchAll(/#([A-Za-z_-][A-Za-z0-9_-]*)/g)) {
              pushUniqueLoc(getOrCreateUiBucket(byId, m[1], true).css, loc);
            }
            for (const m of trimmedSeg.matchAll(/\.([A-Za-z_-][A-Za-z0-9_-]*)/g)) {
              pushUniqueLoc(getOrCreateUiBucket(byClass, m[1], false).css, loc);
            }
          }
          blockStack.push(trimmedSeg.startsWith('@') ? 'at' : 'rule');
          segment = '';
        } else if (ch === '}') {
          blockStack.pop();
          segment = '';
        } else {
          segment += ch;
        }
      }
      const trailing = segment.trim();
      const inRule = blockStack[blockStack.length - 1] === 'rule';
      if (!inRule && trailing && !trailing.startsWith('@') && !trailing.includes(';') && !/:\s/.test(trailing)) {
        for (const m of trailing.matchAll(/#([A-Za-z_-][A-Za-z0-9_-]*)/g)) {
          pushUniqueLoc(getOrCreateUiBucket(byId, m[1], true).css, loc);
        }
        for (const m of trailing.matchAll(/\.([A-Za-z_-][A-Za-z0-9_-]*)/g)) {
          pushUniqueLoc(getOrCreateUiBucket(byClass, m[1], false).css, loc);
        }
      }
    }
  }

  if (fs.existsSync(uiDir) && fs.statSync(uiDir).isDirectory()) {
    const jsFiles = fs.readdirSync(uiDir, { withFileTypes: true })
      .filter((e) => e.isFile() && e.name.endsWith('.js'))
      .map((e) => path.join(uiDir, e.name))
      .sort();
    for (const filePath of jsFiles) {
      const rel = toPosix(path.relative(repoRoot, filePath));
      const lines = fs.readFileSync(filePath, 'utf8').split(/\r?\n/);
      for (let i = 0; i < lines.length; i += 1) {
        const line = lines[i];
        const loc = `${rel}:${i + 1}`;
        for (const m of line.matchAll(/\bel\.([A-Za-z0-9_]+)/g)) {
          pushUniqueLoc(getOrCreateUiBucket(byId, m[1], true).js, loc);
        }
        for (const m of line.matchAll(/getElementById\(\s*['"]([^'"]+)['"]/g)) {
          pushUniqueLoc(getOrCreateUiBucket(byId, m[1], true).js, loc);
        }
        for (const m of line.matchAll(/['"]#([A-Za-z0-9_-]+)['"]/g)) {
          pushUniqueLoc(getOrCreateUiBucket(byId, m[1], true).js, loc);
        }
        for (const m of line.matchAll(/['"]\.([A-Za-z0-9_-]+)['"]/g)) {
          pushUniqueLoc(getOrCreateUiBucket(byClass, m[1], false).js, loc);
        }
        for (const m of line.matchAll(/classList\.\w+\(\s*['"]([^'"]+)['"]/g)) {
          pushUniqueLoc(getOrCreateUiBucket(byClass, m[1], false).js, loc);
        }
      }
    }
  }

  return { byId, byClass };
}

const INSPECTOR_TARGET_RE = /inspector|plugin-inspector|pluginSelectedBox/i;

function formatPluginResolution(entry, matchedSelector, { panel = '' } = {}) {
  if (!entry) {
    return {
      templateLocation: null,
      jsLocations: [],
      cssLocations: [],
      matchedSelector: null,
      relatedFiles: [],
    };
  }
  const allowInspectorJs =
    INSPECTOR_TARGET_RE.test(String(panel || '')) ||
    INSPECTOR_TARGET_RE.test(String(matchedSelector || ''));
  const templateLocation = Array.isArray(entry.template)
    ? (entry.template[0] || null)
    : (entry.template || null);
  const rawJs = [...new Set(entry.js || [])];
  const filteredJs = allowInspectorJs
    ? rawJs
    : rawJs.filter((loc) => !loc.startsWith('tools/design-reviewer/ui/plugin-inspector.js:'));
  const seenJsFiles = new Set();
  const jsLocations = [];
  for (const loc of filteredJs) {
    const file = loc.replace(/:\d+$/, '');
    if (seenJsFiles.has(file)) continue;
    seenJsFiles.add(file);
    jsLocations.push(loc);
    if (jsLocations.length >= 3) break;
  }
  const cssLocations = [...new Set(entry.css || [])].slice(0, 3);
  const relatedFiles = [
    ...new Set(
      [templateLocation, ...jsLocations, ...cssLocations]
        .filter(Boolean)
        .map((loc) => loc.replace(/:\d+$/, '')),
    ),
  ];
  return {
    templateLocation,
    jsLocations,
    cssLocations,
    matchedSelector,
    relatedFiles,
  };
}

/**
 * Create a cached, auto-refreshing resolver bound to a repository root.
 */
export function createSourceResolver({ repoRoot = DEFAULT_REPO_ROOT, ttlMs = CACHE_TTL_MS } = {}) {
  let cacheTimestamp = 0;
  let routeMap = null;
  let prototypeMap = null;
  let pluginUiIndex = null;
  let routeDocsCache = new Map();
  let tagIndexCache = new Map();

  function ensureFresh() {
    const now = Date.now();
    if (routeMap && now - cacheTimestamp < ttlMs) return;
    cacheTimestamp = now;
    routeMap = parseCodebaseMap(repoRoot);
    prototypeMap = parsePrototypeIndex(repoRoot);
    pluginUiIndex = null;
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
    const canonicalRoute = /^Settings[A-Z]/.test(route) ? 'Settings' : route;
    const info = routeMap.get(canonicalRoute) || null;

    if (!info) {
      return {
        route: route || 'UnknownScreen',
        viewNumber: null,
        title: null,
        module: null,
        moduleDir: null,
        screenFiles: [],
        previewsFiles: [],
        prototypeRef: resolvePrototypeRef(canonicalRoute, null),
        docRefs: [],
      };
    }

    if (!routeDocsCache.has(canonicalRoute)) {
      routeDocsCache.set(canonicalRoute, findScopedUiDocRefs(repoRoot, info, canonicalRoute));
    }

    return {
      ...info,
      route,
      prototypeRef: resolvePrototypeRef(canonicalRoute, null),
      docRefs: routeDocsCache.get(canonicalRoute) || [],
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

  function resolvePluginTarget({ domId, selector = '', classes = [], ancestorTags = [], panel = '' } = {}) {
    ensureFresh();
    if (!pluginUiIndex) {
      pluginUiIndex = indexPluginUiFiles(repoRoot);
    }
    const { byId, byClass } = pluginUiIndex;
    const cleanDomId = typeof domId === 'string' ? domId.trim() : '';
    if (cleanDomId && byId.has(cleanDomId)) {
      return formatPluginResolution(byId.get(cleanDomId), `#${cleanDomId}`, { panel });
    }

    const idSources = [
      String(selector || ''),
      ...(Array.isArray(ancestorTags) ? ancestorTags.map(String) : []),
    ];
    for (const src of idSources) {
      for (const m of src.matchAll(/#([A-Za-z0-9_-]+)/g)) {
        const candidateId = m[1];
        if (byId.has(candidateId)) {
          return formatPluginResolution(byId.get(candidateId), `#${candidateId}`, { panel });
        }
      }
    }

    const findBestClass = (rawList) => {
      let utilityMatch = null;
      for (const rawCls of rawList) {
        const cls = String(rawCls || '').trim();
        if (!cls || !byClass.has(cls)) continue;
        if (!PLUGIN_UTILITY_CLASSES.has(cls)) {
          return formatPluginResolution(byClass.get(cls), `.${cls}`, { panel });
        }
        if (!utilityMatch) utilityMatch = cls;
      }
      return utilityMatch ? formatPluginResolution(byClass.get(utilityMatch), `.${utilityMatch}`, { panel }) : null;
    };

    const classList = Array.isArray(classes) ? classes : [];
    const directClassMatch = findBestClass(classList);
    if (directClassMatch) return directClassMatch;

    const extractedClasses = [];
    const classSources = [
      String(selector || ''),
      ...(Array.isArray(ancestorTags) ? ancestorTags.map(String) : []),
    ];
    for (const src of classSources) {
      for (const m of src.matchAll(/\.([A-Za-z_-][A-Za-z0-9_-]*)/g)) {
        extractedClasses.push(m[1]);
      }
    }
    const ancestorClassMatch = findBestClass(extractedClasses);
    if (ancestorClassMatch) return ancestorClassMatch;

    return formatPluginResolution(null, panel ? String(panel) : null, { panel });
  }

  function invalidateCache() {
    cacheTimestamp = 0;
    routeMap = null;
    prototypeMap = null;
    pluginUiIndex = null;
    routeDocsCache.clear();
    tagIndexCache.clear();
  }

  return {
    resolveRoute,
    resolveTarget,
    resolvePluginTarget,
    invalidateCache,
  };
}
