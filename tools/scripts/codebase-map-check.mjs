/**
 * Shared SSoT drift checker for `docs/CODEBASE_MAP.md`.
 * Consumed by `tools/scripts/audit-hygiene.mjs` and `.agents/scripts/auto-refresh-docs.mjs`.
 */

import fs from 'node:fs';
import path from 'node:path';

export const IGNORED_DIRS = new Set([
  'build',
  '.gradle',
  '.git',
  'node_modules',
  'dist',
  '.idea',
  '.design-review',
  'training_data',
]);

function toPosix(p) {
  return p.replace(/\\/g, '/');
}

function escapeRegExp(s) {
  return s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function walkFiles(dir, predicate, out = []) {
  if (!fs.existsSync(dir)) return out;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (entry.isDirectory()) {
      if (IGNORED_DIRS.has(entry.name)) continue;
      walkFiles(path.join(dir, entry.name), predicate, out);
    } else if (entry.isFile()) {
      const full = path.join(dir, entry.name);
      if (predicate(full, entry.name)) out.push(full);
    }
  }
  return out;
}

function checkNavRoutes(repoRoot, mapText, warnings) {
  const navRoutePath = path.join(
    repoRoot,
    'core/contracts/src/main/kotlin/me/fru1t/gitgood/core/contracts/nav/NavRoute.kt',
  );
  if (!fs.existsSync(navRoutePath)) return;
  const navText = fs.readFileSync(navRoutePath, 'utf8');
  for (const m of navText.matchAll(/\bdata\s+(?:object|class)\s+(\w+)/g)) {
    const routeName = m[1];
    if (!new RegExp(`\\b${escapeRegExp(routeName)}\\b`).test(mapText)) {
      warnings.push(`CODEBASE_MAP.md missing NavRoute '${routeName}' (run maintain-codebase-map).`);
    }
  }
}

function checkFeatureFiles(repoRoot, mapText, warnings) {
  const featureDir = path.join(repoRoot, 'feature');
  const mainFiles = walkFiles(featureDir, (full, name) => {
    const posix = toPosix(full);
    return posix.includes('/src/main/') && (name.endsWith('Screen.kt') || name.endsWith('ViewModel.kt'));
  });
  for (const filePath of mainFiles) {
    const base = path.basename(filePath);
    if (!new RegExp(`\\b${escapeRegExp(base)}\\b`).test(mapText)) {
      const kind = base.endsWith('Screen.kt') ? 'Screen' : 'ViewModel';
      warnings.push(`CODEBASE_MAP.md missing ${kind} '${base}' (run maintain-codebase-map).`);
    }
  }
}

function checkUseCases(repoRoot, mapText, warnings) {
  const contractsMain = path.join(repoRoot, 'core', 'contracts', 'src', 'main');
  const ktFiles = walkFiles(contractsMain, (_full, name) => name.endsWith('.kt'));
  for (const filePath of ktFiles) {
    const text = fs.readFileSync(filePath, 'utf8');
    for (const m of text.matchAll(/\b(?:fun\s+)?interface\s+(\w+UseCase)\b/g)) {
      const name = m[1];
      if (!new RegExp(`\\b${escapeRegExp(name)}\\b`).test(mapText)) {
        warnings.push(`CODEBASE_MAP.md missing UseCase '${name}' (run maintain-codebase-map).`);
      }
    }
  }
}

function checkBacktickPaths(repoRoot, mapText, warnings) {
  const pathRe =
    /`((?:app|core|engine|infra|feature|tools|docs|design-prototype|\.agents)\/[^`\s]+?\.(?:kt|kts|json|md|mjs|js|html|xml|yml|yaml))`/g;
  for (const pm of mapText.matchAll(pathRe)) {
    const ref = pm[1];
    if (/[*{}]/.test(ref) || ref.includes('...')) continue;
    if (!fs.existsSync(path.join(repoRoot, ref))) {
      warnings.push(`CODEBASE_MAP.md broken file reference: '${ref}'.`);
    }
  }
}

function checkViewsTablePaths(repoRoot, mapText, warnings) {
  const rowRe = /\|\s*\d+\s*\|[^|\r\n]+\|[^|\r\n]+\|\s*\`:feature:(\w+)\`\s*\|\s*([^|\r\n]+)\|/g;
  for (const row of mapText.matchAll(rowRe)) {
    const mod = row[1];
    const col5 = row[2];
    for (const tok of col5.matchAll(/`([^`\s]+\.kt)`/g)) {
      const rel = tok[1];
      if (/[*{}]/.test(rel) || rel.includes('...')) continue;
      const full = path.join(repoRoot, 'feature', mod, 'src', 'main', 'kotlin', 'me', 'fru1t', 'gitgood', 'feature', mod, rel);
      if (!fs.existsSync(full)) {
        warnings.push(`CODEBASE_MAP.md broken Views table path for :feature:${mod}: '${rel}'.`);
      }
    }
  }
}

function checkRelativeMarkdownLinks(repoRoot, mapText, warnings) {
  const docsDir = path.join(repoRoot, 'docs');
  const linkRe = /\[[^\]]+\]\(([^)\s]+)\)/g;
  for (const m of mapText.matchAll(linkRe)) {
    const rawTarget = m[1];
    if (/^(?:https?:|mailto:)/i.test(rawTarget) || rawTarget.startsWith('#')) continue;
    const rawPath = rawTarget.split('#')[0];
    if (!rawPath) continue;
    let decoded = rawPath;
    try {
      decoded = decodeURIComponent(rawPath);
    } catch {
      // Keep rawPath if percent-encoding is malformed
    }
    const targetPath = path.resolve(docsDir, decoded);
    if (!fs.existsSync(targetPath)) {
      warnings.push(`CODEBASE_MAP.md broken markdown link: '${rawTarget}'.`);
    }
  }
}

/**
 * Checks `docs/CODEBASE_MAP.md` for missing routes, screens, ViewModels, UseCases,
 * or broken paths and relative links.
 */
export function checkCodebaseMapDrift(repoRoot) {
  const mapPath = path.join(repoRoot, 'docs', 'CODEBASE_MAP.md');
  if (!fs.existsSync(mapPath)) return [];

  const mapText = fs.readFileSync(mapPath, 'utf8');
  const warnings = [];

  checkNavRoutes(repoRoot, mapText, warnings);
  checkFeatureFiles(repoRoot, mapText, warnings);
  checkUseCases(repoRoot, mapText, warnings);
  checkBacktickPaths(repoRoot, mapText, warnings);
  checkViewsTablePaths(repoRoot, mapText, warnings);
  checkRelativeMarkdownLinks(repoRoot, mapText, warnings);

  return warnings;
}
