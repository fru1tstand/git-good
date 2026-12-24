import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { refreshDocsIndexIfStale } from '../../tools/scripts/docs-index.mjs';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const DEFAULT_REPO_ROOT = path.resolve(__dirname, '../..');

function resolveRepoRoot(payload) {
  const candidate = payload?.cwd ? path.resolve(String(payload.cwd)) : '';
  if (candidate && fs.existsSync(path.join(candidate, 'docs'))) {
    return candidate;
  }
  return DEFAULT_REPO_ROOT;
}

function refreshPrototypeIndexIfStale(repoRoot) {
  const htmlPath = path.join(repoRoot, 'design-prototype', 'index.html');
  const idxPath = path.join(repoRoot, 'design-prototype', 'INDEX.md');
  const scriptPath = path.join(repoRoot, 'tools', 'scripts', 'generate-prototype-index.mjs');
  if (!fs.existsSync(htmlPath) || !fs.existsSync(scriptPath)) return false;

  const needRefresh =
    !fs.existsSync(idxPath) || fs.statSync(idxPath).mtimeMs < fs.statSync(htmlPath).mtimeMs;
  if (!needRefresh) return false;

  execFileSync(process.execPath, [scriptPath], { cwd: repoRoot, stdio: 'ignore', timeout: 5000 });
  return true;
}

function collectFilesRecursive(dir, predicate) {
  if (!fs.existsSync(dir)) return [];
  const results = [];
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      if (entry.name === 'build' || entry.name === '.gradle' || entry.name === '.git') continue;
      results.push(...collectFilesRecursive(full, predicate));
    } else if (entry.isFile() && predicate(full, entry.name)) {
      results.push(full);
    }
  }
  return results;
}

function escapeRegExp(str) {
  return str.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

export function checkCodebaseMapDrift(repoRoot) {
  const mapPath = path.join(repoRoot, 'docs', 'CODEBASE_MAP.md');
  const navRoutePath = path.join(
    repoRoot,
    'core',
    'contracts',
    'src',
    'main',
    'kotlin',
    'me',
    'fru1t',
    'gitgood',
    'core',
    'contracts',
    'nav',
    'NavRoute.kt',
  );
  if (!fs.existsSync(mapPath)) return [];

  const mapText = fs.readFileSync(mapPath, 'utf8');
  const warnings = [];

  // 1. Every NavRoute appears in CODEBASE_MAP.md
  if (fs.existsSync(navRoutePath)) {
    const navText = fs.readFileSync(navRoutePath, 'utf8');
    const routeRe = /\bdata\s+(?:object|class)\s+(\w+)/g;
    let m;
    while ((m = routeRe.exec(navText)) !== null) {
      const routeName = m[1];
      if (!new RegExp(`\\b${escapeRegExp(routeName)}\\b`).test(mapText)) {
        warnings.push(`CODEBASE_MAP.md missing NavRoute '${routeName}'.`);
      }
    }
  }

  // 2. Every *Screen.kt under feature/*/src/main appears in CODEBASE_MAP.md
  const featureDir = path.join(repoRoot, 'feature');
  const screens = collectFilesRecursive(
    featureDir,
    (full, name) => name.endsWith('Screen.kt') && /[\\/]src[\\/]main[\\/]/.test(full),
  );
  for (const screenPath of screens) {
    const base = path.basename(screenPath);
    if (!new RegExp(`\\b${escapeRegExp(base)}\\b`).test(mapText)) {
      warnings.push(`CODEBASE_MAP.md missing Screen '${base}'.`);
    }
  }

  // 3. Concrete backtick file paths in CODEBASE_MAP.md exist on disk
  const refRe = /`((?:app|core|engine|infra|feature|tools|docs|design-prototype|\.agents)\/[^`\s]+?\.(?:kt|json|md|mjs|ps1))`/g;
  let pm;
  while ((pm = refRe.exec(mapText)) !== null) {
    const ref = pm[1];
    if (/[*{}]|\.\.\./.test(ref)) continue;
    if (!fs.existsSync(path.join(repoRoot, ref))) {
      warnings.push(`CODEBASE_MAP.md broken file reference: '${ref}'.`);
    }
  }

  return warnings;
}

export function handleHookPayload(raw) {
  let payload = {};
  if (raw && raw.trim()) {
    try {
      payload = JSON.parse(raw);
    } catch {
      payload = {};
    }
  }

  const eventName = String(payload?.hookEventName ?? '');
  const repoRoot = resolveRepoRoot(payload);

  // Always auto-refresh mechanical indexes silently (zero LLM cost, deterministic)
  try {
    const docsDir = path.join(repoRoot, 'docs');
    const indexPath = path.join(docsDir, 'INDEX.md');
    if (fs.existsSync(docsDir)) {
      refreshDocsIndexIfStale(docsDir, indexPath);
    }
    refreshPrototypeIndexIfStale(repoRoot);
  } catch {
    // Fail open — never block the agent loop on index refresh errors
  }

  if (eventName === 'Stop') {
    const normalStop = payload?.terminationReason === 'NO_TOOL_CALL';
    const alreadyContinued = Boolean(payload?.continuationActive);
    if (normalStop && !alreadyContinued) {
      try {
        const drift = checkCodebaseMapDrift(repoRoot);
        if (drift.length > 0) {
          return {
            decision: 'continue',
            reason:
              'Auto-doc freshness check detected structural drift in docs/CODEBASE_MAP.md:\n' +
              drift.map((w) => `- ${w}`).join('\n') +
              '\nPlease update docs/CODEBASE_MAP.md following .agents/skills/maintain-codebase-map/SKILL.md before finishing.',
          };
        }
      } catch {
        // Fail open
      }
    }
    return { decision: 'allow' };
  }

  // SessionStart (and any other non-Stop event): empty valid JSON object
  return {};
}

const isMain =
  process.argv[1] &&
  path.resolve(process.argv[1]).toLowerCase() === __filename.toLowerCase();

if (isMain) {
  try {
    const raw = fs.readFileSync(0, 'utf8');
    process.stdout.write(JSON.stringify(handleHookPayload(raw)) + '\n');
  } catch {
    process.stdout.write('{}\n');
  }
}
