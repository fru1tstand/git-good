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
import { checkCodebaseMapDrift } from './codebase-map-check.mjs';
import { isDocsIndexStale } from './docs-index.mjs';
import { isPrototypeIndexStale } from './generate-prototype-index.mjs';

const __filename = fileURLToPath(import.meta.url);
const repoRoot = path.resolve(path.dirname(__filename), '../..');
const IGNORED_DIRS = new Set(['build', '.gradle', '.git', 'node_modules', 'dist', '.idea', '.design-review', 'training_data']);
const SKILL_REF_RE = /`((?:app|core|engine|infra|feature|tools|docs|design-prototype|\.agents)\/[^`\s<>:*?{}|"]+?\.(?:kt|kts|json|md|mjs|js|ps1|html))`/g;
const SKILL_IGNORED_REF_RE = /(^|\/)(dist|build|node_modules|\.design-review|training_data)\//;

function toPosix(p) {
  return p.replace(/\\/g, '/');
}

function isEntrypoint(importMetaUrl) {
  if (!process.argv[1]) return false;
  try {
    const entry = fs.realpathSync(path.resolve(process.argv[1]));
    const self = fs.realpathSync(fileURLToPath(importMetaUrl));
    return process.platform === 'win32' ? entry.toLowerCase() === self.toLowerCase() : entry === self;
  } catch {
    return false;
  }
}

export function auditSkillsDir(rootDir, { standardCap = 120, orchestratorCap = 250 } = {}) {
  const agentsDir = path.join(rootDir, '.agents');
  const skillFiles = walkFiles(agentsDir, (f) => path.basename(f) === 'SKILL.md');
  const warnings = [];

  for (const skillFile of skillFiles) {
    const rel = toPosix(path.relative(rootDir, skillFile));
    const lines = countLines(skillFile);
    const cap = rel === '.agents/skills/swarm-harder/SKILL.md' ? orchestratorCap : standardCap;
    if (lines > cap) {
      warnings.push(`${rel} is ${lines} lines (> ${cap} cap); prune or graduate deterministic checks into scripts.`);
    }

    const content = fs.readFileSync(skillFile, 'utf8');
    SKILL_REF_RE.lastIndex = 0;
    for (const pm of content.matchAll(SKILL_REF_RE)) {
      const ref = pm[1];
      if (ref.includes('...') || ref.includes('$') || SKILL_IGNORED_REF_RE.test(ref)) continue;
      if (!fs.existsSync(path.join(rootDir, ref))) {
        warnings.push(`${rel} broken repo reference: '${ref}'.`);
      }
    }
  }

  return { scanned: skillFiles.length, warnings };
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
  const protectedRe = /(training_data\/|secrets\.properties|local\.properties|\.design-review\/|build\/sim-reports\/|\.fitnotes$)/i;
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
  docWarnings.push(...checkCodebaseMapDrift(repoRoot));

  // 4d. design-prototype/INDEX.md freshness vs index.html
  if (isPrototypeIndexStale(repoRoot)) {
    docWarnings.push('design-prototype/INDEX.md is missing or out of date (run node tools/scripts/generate-prototype-index.mjs).');
  }

  // 4e. docs/INDEX.md freshness vs docs/**/*.md
  if (isDocsIndexStale(path.join(repoRoot, 'docs'), path.join(repoRoot, 'docs', 'INDEX.md'))) {
    docWarnings.push('docs/INDEX.md is missing or out of date (run node tools/scripts/docs-index.mjs).');
  }

  // 4f. Keep always-on AGENTS.md lean (<= 130 lines)
  const agentsPath = path.join(repoRoot, 'AGENTS.md');
  if (fs.existsSync(agentsPath)) {
    const agentsLines = countLines(agentsPath);
    if (agentsLines > 130) {
      docWarnings.push(`AGENTS.md is ${agentsLines} lines (> 130 cap); push verbose runbooks into .agents/skills/.`);
    }
  }

  // 4g & 4h. Skill line budgets & stale concrete path checks across .agents/**/SKILL.md
  const skillAudit = auditSkillsDir(repoRoot);
  docWarnings.push(...skillAudit.warnings);

  if (docWarnings.length === 0) {
    console.log(`PASS: CODEBASE_MAP.md routes/screens/links, docs/INDEX.md, design-prototype/INDEX.md, AGENTS.md size, and ${skillAudit.scanned} SKILL.md files are fresh.`);
  } else {
    for (const w of docWarnings) console.log(`WARN: ${w}`);
    if (opts.strictDocs) hasHardFailure = true;
  }

  process.exit(hasHardFailure ? 1 : 0);
}

if (isEntrypoint(import.meta.url)) {
  main();
}
