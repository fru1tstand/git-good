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
import { isPrototypeIndexStale } from './generate-prototype-index.mjs';

const __filename = fileURLToPath(import.meta.url);
const repoRoot = path.resolve(path.dirname(__filename), '../..');
const IGNORED_DIRS = new Set(['build', '.gradle', '.git', 'node_modules', 'dist', '.idea', '.design-review', 'training_data']);
const SKILL_REF_RE = /`((?:app|core|engine|infra|feature|tools|docs|design-prototype|\.agents)\/[^`\s<>:*?{}|"]+?\.(?:kt|kts|json|md|mjs|js|ps1|html))`/g;
const SKILL_IGNORED_REF_RE = /(^|\/)(dist|build|node_modules|\.design-review|training_data)\//;
const DEPRECATED_SANDBOX_ALLOW_RE = /command\(\s*(?:node\s+tools\/scripts\/(?:gradle|preview-snap|annotate-snap|restart-mcp)\.mjs|git\s+(?:add|commit))\b/i;

const UI_PURE_BLACK_RE = /0x(?:FF)?000000\b|#000000\b/i;
const UI_RAW_CROSS_RE = /["']✕["']|"[^"]*✕[^"]*"/;
const UI_STRING_LITERAL_RE = /"(?:[^"\\]|\\.)*"/g;
const UI_PICTORIAL_EMOJI_RE = /[\u{1F300}-\u{1FAFF}\u{2600}-\u{26FF}\u{2705}\u{2728}\u{274C}\u{274E}\u{2753}-\u{2755}\u{2757}\u{2764}\u{2795}-\u{2797}\u{27B0}\u{27BF}]/u;

function stripKotlinCommentsPreserveLines(source) {
  let out = '';
  let state = 'NORMAL';
  let blockDepth = 0;
  for (let i = 0; i < source.length; i += 1) {
    const ch = source[i];
    const next = source[i + 1];
    if (state === 'NORMAL') {
      if (ch === '/' && next === '*') {
        state = 'BLOCK_COMMENT';
        blockDepth = 1;
        out += '  ';
        i += 1;
      } else if (ch === '/' && next === '/') {
        state = 'LINE_COMMENT';
        out += '  ';
        i += 1;
      } else if (ch === '"' && next === '"' && source[i + 2] === '"') {
        state = 'RAW_STRING';
        out += '"""';
        i += 2;
      } else if (ch === '"') {
        state = 'STRING';
        out += ch;
      } else if (ch === "'") {
        state = 'CHAR';
        out += ch;
      } else {
        out += ch;
      }
    } else if (state === 'LINE_COMMENT') {
      if (ch === '\n' || ch === '\r') {
        if (ch === '\n') state = 'NORMAL';
        out += ch;
      } else {
        out += ' ';
      }
    } else if (state === 'BLOCK_COMMENT') {
      if (ch === '/' && next === '*') {
        blockDepth += 1;
        out += '  ';
        i += 1;
      } else if (ch === '*' && next === '/') {
        blockDepth -= 1;
        out += '  ';
        i += 1;
        if (blockDepth === 0) state = 'NORMAL';
      } else if (ch === '\n' || ch === '\r') {
        out += ch;
      } else {
        out += ' ';
      }
    } else if (state === 'STRING') {
      if (ch === '\\' && i + 1 < source.length) {
        out += ch + next;
        i += 1;
      } else {
        if (ch === '"') state = 'NORMAL';
        out += ch;
      }
    } else if (state === 'RAW_STRING') {
      if (ch === '"' && next === '"' && source[i + 2] === '"') {
        state = 'NORMAL';
        out += '"""';
        i += 2;
      } else {
        out += ch;
      }
    } else if (state === 'CHAR') {
      if (ch === '\\' && i + 1 < source.length) {
        out += ch + next;
        i += 1;
      } else {
        if (ch === "'") state = 'NORMAL';
        out += ch;
      }
    }
  }
  return out;
}

export function auditUiKotlinStaticLints(rootDir) {
  const uiRoots = [
    path.join(rootDir, 'feature'),
    path.join(rootDir, 'core', 'ui-common', 'src', 'main'),
    path.join(rootDir, 'app', 'src', 'main'),
  ];
  const uiIgnored = new Set([...IGNORED_DIRS, 'test', 'androidTest']);
  const files = [];

  function walkUi(dir) {
    if (!fs.existsSync(dir)) return;
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      if (entry.isDirectory()) {
        if (uiIgnored.has(entry.name)) continue;
        walkUi(path.join(dir, entry.name));
      } else if (entry.isFile() && entry.name.endsWith('.kt')) {
        const full = path.join(dir, entry.name);
        const rel = toPosix(path.relative(rootDir, full));
        if (rel.includes('/src/test/') || rel.includes('/src/androidTest/')) continue;
        files.push({ full, rel });
      }
    }
  }

  for (const r of uiRoots) walkUi(r);
  const violations = [];

  for (const { full, rel } of files) {
    const raw = fs.readFileSync(full, 'utf8');
    const stripped = stripKotlinCommentsPreserveLines(raw);
    const lines = stripped.split(/\r?\n/);
    for (let i = 0; i < lines.length; i += 1) {
      const line = lines[i];
      if (UI_PURE_BLACK_RE.test(line)) {
        violations.push(`${rel}:${i + 1}: Pure black literal forbidden (use Obsidian Forge tokens)`);
      }
      if (UI_RAW_CROSS_RE.test(line)) {
        violations.push(`${rel}:${i + 1}: Raw "✕" literal forbidden (use GitGoodIconType)`);
      }
      UI_STRING_LITERAL_RE.lastIndex = 0;
      for (const sm of line.matchAll(UI_STRING_LITERAL_RE)) {
        if (UI_PICTORIAL_EMOJI_RE.test(sm[0])) {
          violations.push(`${rel}:${i + 1}: Pictorial emoji forbidden in production UI (use ic_gg_*.xml VectorDrawable)`);
          break;
        }
      }
    }
  }

  return { scanned: files.length, violations };
}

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
    if (DEPRECATED_SANDBOX_ALLOW_RE.test(content)) {
      warnings.push(`${rel} recommends command(...) for a Windows-unsandboxed tool; use unsandboxed(...) instead.`);
    }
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

  // 4e. Keep always-on AGENTS.md lean (<= 130 lines)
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
    console.log(`PASS: CODEBASE_MAP.md routes/screens/links, design-prototype/INDEX.md, AGENTS.md size, and ${skillAudit.scanned} SKILL.md files are fresh.`);
  } else {
    for (const w of docWarnings) console.log(`WARN: ${w}`);
    if (opts.strictDocs) hasHardFailure = true;
  }

  // 5. Static UI Contract Lint (Obsidian Forge / ADR-019)
  console.log('\n=== Static UI Contract Lint (Obsidian Forge / ADR-019) ===');
  const uiLint = auditUiKotlinStaticLints(repoRoot);
  if (uiLint.violations.length === 0) {
    console.log(`PASS: 0 static UI lint violations across ${uiLint.scanned} Kotlin UI files.`);
  } else {
    for (const v of uiLint.violations) console.log(`FAIL: ${v}`);
    hasHardFailure = true;
  }

  process.exit(hasHardFailure ? 1 : 0);
}

if (isEntrypoint(import.meta.url)) {
  main();
}
