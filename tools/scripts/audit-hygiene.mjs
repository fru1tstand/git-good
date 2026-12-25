#!/usr/bin/env node
/**
 * Cross-platform repository hygiene & doc-drift audit for Git Good.
 *
 * Usage:
 *   node tools/scripts/audit-hygiene.mjs [--path <dir>] [--max-lines 300] [--strict-line-cap] [--strict-docs]
 */

import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const repoRoot = path.resolve(path.dirname(__filename), '../..');
const IGNORED_DIRS = new Set(['build', '.gradle', '.git', 'node_modules', 'dist', '.idea', '.design-review', '.retros', 'training_data']);

function toPosix(p) {
  return p.replace(/\\/g, '/');
}

function parseArgs(argv) {
  const opts = { targetPath: '.', maxLines: 300, strictLineCap: false, strictDocs: false };
  for (let i = 0; i < argv.length; i += 1) {
    const a = argv[i];
    if (a === '--path' || a === '-Path') {
      opts.targetPath = argv[++i] || '.';
    } else if (a === '--max-lines' || a === '-MaxLines') {
      opts.maxLines = Number.parseInt(argv[++i], 10) || 300;
    } else if (a === '--strict-line-cap' || a === '-StrictLineCap') {
      opts.strictLineCap = true;
    } else if (a === '--strict-docs' || a === '-StrictDocs') {
      opts.strictDocs = true;
    }
  }
  return opts;
}

function walkFiles(dir, predicate, out = []) {
  if (!fs.existsSync(dir)) return out;
  const stat = fs.statSync(dir);
  if (stat.isFile()) {
    if (predicate(dir)) out.push(dir);
    return out;
  }
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (entry.isDirectory()) {
      if (IGNORED_DIRS.has(entry.name)) continue;
      walkFiles(path.join(dir, entry.name), predicate, out);
    } else if (entry.isFile()) {
      const full = path.join(dir, entry.name);
      if (predicate(full)) out.push(full);
    }
  }
  return out;
}

function countLines(filePath) {
  const raw = fs.readFileSync(filePath, 'utf8');
  if (!raw) return 0;
  const lines = raw.split(/\r?\n/);
  return lines[lines.length - 1] === '' ? lines.length - 1 : lines.length;
}

function escapeRegExp(s) {
  return s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function main() {
  const opts = parseArgs(process.argv.slice(2));
  let hasHardFailure = false;

  // 1. Kotlin file size soft-cap audit
  const targetRoot = path.resolve(repoRoot, opts.targetPath);
  const ktFiles = walkFiles(targetRoot, (f) => f.endsWith('.kt'));
  const oversized = [];
  for (const f of ktFiles) {
    const lines = countLines(f);
    if (lines > opts.maxLines) {
      oversized.push({ lines, rel: toPosix(path.relative(repoRoot, f)) });
    }
  }

  console.log(`=== Kotlin File Size Audit (> ${opts.maxLines} lines, scanned ${ktFiles.length} files) ===`);
  if (oversized.length === 0) {
    console.log(`PASS: 0 files exceed ${opts.maxLines} lines.`);
  } else {
    oversized.sort((a, b) => b.lines - a.lines);
    for (const item of oversized) {
      console.log(`${String(item.lines).padStart(4, ' ')}  ${item.rel}`);
    }
    if (opts.strictLineCap) hasHardFailure = true;
  }

  // 2. Pure-JVM zero android.* import check
  const pureJvmRoots = ['core/model', 'core/contracts', 'core/domain', 'core/testing', 'engine', 'tools/sim'];
  const androidImports = [];
  for (const relRoot of pureJvmRoots) {
    const fullRoot = path.join(repoRoot, relRoot);
    if (!fs.existsSync(fullRoot)) continue;
    for (const f of walkFiles(fullRoot, (p) => p.endsWith('.kt'))) {
      const rel = toPosix(path.relative(repoRoot, f));
      const lines = fs.readFileSync(f, 'utf8').split(/\r?\n/);
      lines.forEach((line, idx) => {
        if (/^\s*import\s+android\./.test(line)) {
          androidImports.push(`${rel}:${idx + 1}: ${line.trim()}`);
        }
      });
    }
  }

  console.log('\n=== Pure-JVM Zero android.* Audit ===');
  if (androidImports.length === 0) {
    console.log('PASS: 0 android.* imports in pure-JVM modules.');
  } else {
    for (const hit of androidImports) console.log(`FAIL: ${hit}`);
    hasHardFailure = true;
  }

  // 3. Git PII / secrets / local-artifact hygiene check
  console.log('\n=== Git PII & Secrets Hygiene ===');
  const protectedRe = /(training_data\/|secrets\.properties|local\.properties|\.design-review\/|\.retros\/|build\/sim-reports\/|\.fitnotes$)/i;
  let statusLines = [];
  try {
    const out = execFileSync('git', ['status', '--short'], { cwd: repoRoot, encoding: 'utf8', windowsHide: true });
    statusLines = out.split(/\r?\n/).filter(Boolean);
  } catch (err) {
    console.log(`WARN: git status unavailable (${err?.message || err})`);
  }
  const protectedMatches = statusLines.filter((line) => protectedRe.test(line));
  if (protectedMatches.length === 0) {
    console.log('PASS: No protected PII, secrets, or local artifact paths in git status.');
  } else {
    for (const m of protectedMatches) console.log(`FAIL: ${m}`);
    hasHardFailure = true;
  }

  // 4. Deterministic Doc & Prototype Index Freshness Audit
  console.log('\n=== Doc & Prototype Index Freshness Audit ===');
  const docWarnings = [];
  const mapPath = path.join(repoRoot, 'docs', 'CODEBASE_MAP.md');
  const navRoutePath = path.join(repoRoot, 'core/contracts/src/main/kotlin/me/fru1t/gitgood/core/contracts/nav/NavRoute.kt');

  if (fs.existsSync(mapPath) && fs.existsSync(navRoutePath)) {
    const mapText = fs.readFileSync(mapPath, 'utf8');
    const navText = fs.readFileSync(navRoutePath, 'utf8');

    // 4a. Every NavRoute appears in CODEBASE_MAP.md
    for (const m of navText.matchAll(/\bdata\s+(?:object|class)\s+(\w+)/g)) {
      const routeName = m[1];
      if (!new RegExp(`\\b${escapeRegExp(routeName)}\\b`).test(mapText)) {
        docWarnings.push(`CODEBASE_MAP.md missing NavRoute '${routeName}' (run maintain-codebase-map).`);
      }
    }

    // 4b. Every *Screen.kt under feature/*/src/main appears in CODEBASE_MAP.md
    const screens = walkFiles(path.join(repoRoot, 'feature'), (f) => {
      const posix = toPosix(f);
      return posix.endsWith('Screen.kt') && posix.includes('/src/main/');
    });
    for (const s of screens) {
      const name = path.basename(s);
      if (!new RegExp(`\\b${escapeRegExp(name)}\\b`).test(mapText)) {
        docWarnings.push(`CODEBASE_MAP.md missing Screen '${name}' (run maintain-codebase-map).`);
      }
    }

    // 4c. Concrete backtick file paths in CODEBASE_MAP.md exist on disk
    const pathRe = /`((?:app|core|engine|infra|feature|tools|docs|design-prototype|\.agents)\/[^`\s]+?\.(?:kt|json|md|mjs|ps1))`/g;
    for (const pm of mapText.matchAll(pathRe)) {
      const ref = pm[1];
      if (/[*{}]/.test(ref) || ref.includes('...')) continue;
      if (!fs.existsSync(path.join(repoRoot, ref))) {
        docWarnings.push(`CODEBASE_MAP.md broken file reference: '${ref}'.`);
      }
    }
  }

  // 4d. design-prototype/INDEX.md freshness vs index.html
  const protoHtml = path.join(repoRoot, 'design-prototype', 'index.html');
  const protoIdx = path.join(repoRoot, 'design-prototype', 'INDEX.md');
  if (fs.existsSync(protoHtml)) {
    if (!fs.existsSync(protoIdx)) {
      docWarnings.push('design-prototype/INDEX.md missing (run node tools/scripts/generate-prototype-index.mjs).');
    } else if (fs.statSync(protoIdx).mtimeMs < fs.statSync(protoHtml).mtimeMs) {
      docWarnings.push('design-prototype/INDEX.md is older than index.html (run node tools/scripts/generate-prototype-index.mjs).');
    }
  }

  // 4e. docs/INDEX.md freshness vs docs/**/*.md
  const docsIdxScript = path.join(repoRoot, 'tools', 'scripts', 'docs-index.mjs');
  const docsIdxFile = path.join(repoRoot, 'docs', 'INDEX.md');
  if (fs.existsSync(docsIdxScript)) {
    if (!fs.existsSync(docsIdxFile)) {
      docWarnings.push('docs/INDEX.md missing (run node tools/scripts/docs-index.mjs).');
    } else {
      try {
        execFileSync(process.execPath, [docsIdxScript, '--check'], { cwd: repoRoot, stdio: 'pipe', windowsHide: true });
      } catch {
        docWarnings.push('docs/INDEX.md is out of date (run node tools/scripts/docs-index.mjs).');
      }
    }
  }

  // 4f. Keep always-on AGENTS.md lean (<= 130 lines)
  const agentsPath = path.join(repoRoot, 'AGENTS.md');
  if (fs.existsSync(agentsPath)) {
    const agentsLines = countLines(agentsPath);
    if (agentsLines > 130) {
      docWarnings.push(`AGENTS.md is ${agentsLines} lines (> 130 cap); push verbose runbooks into .agents/skills/.`);
    }
  }

  if (docWarnings.length === 0) {
    console.log('PASS: CODEBASE_MAP.md routes/screens/links, docs/INDEX.md, design-prototype/INDEX.md, and AGENTS.md size are fresh.');
  } else {
    for (const w of docWarnings) console.log(`WARN: ${w}`);
    if (opts.strictDocs) hasHardFailure = true;
  }

  process.exit(hasHardFailure ? 1 : 0);
}

main();
