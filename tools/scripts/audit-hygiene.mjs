#!/usr/bin/env node
/**
 * Cross-platform repository hygiene & doc-drift audit for Git Good.
 *
 * Usage:
 *   node tools/scripts/audit-hygiene.mjs [--path <dir>] [--max-lines 300] [--test-max-lines 350] [--js-test-max-lines 800] [--strict-line-cap] [--strict-docs]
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
const ROBOLECTRIC_RUNWITH_RE = /@RunWith\s*\(\s*RobolectricTestRunner\s*::\s*class\s*\)/;
const ROBOLECTRIC_VM_OR_MAPPER_RE = /(?:ViewModel|UiMapper)Test\.kt$/;
const ANDROID_TEST_API_RE = /\b(?:composeRule|composeTestRule|setContent|onNode\w*|onAllNodes\w*|createComposeRule|createAndroidComposeRule|Robolectric|ApplicationProvider|RuntimeEnvironment|Context|Intent|Bundle|Activity|Service|Notification|LocalContext|LocalView|ComposeContentTestRule|Shadow\w*|WindowManager|WindowCompat|Dialog|NavHostController)\b/;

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

export function auditKotlinFileSizes(rootDir, { targetPath = '.', maxLines = 300, testMaxLines = 350 } = {}) {
  const targetRoot = path.resolve(rootDir, targetPath);
  const ktFiles = walkFiles(targetRoot, (f) => f.endsWith('.kt'));
  const mainOversized = [];
  const testOversized = [];
  for (const f of ktFiles) {
    const lines = countLines(f);
    const rel = toPosix(path.relative(rootDir, f));
    const isTest = /(?:^|\/)src\/(?:test|androidTest)\//.test(rel);
    if (isTest) {
      if (lines > testMaxLines) testOversized.push({ lines, rel });
    } else if (lines > maxLines) {
      mainOversized.push({ lines, rel });
    }
  }
  mainOversized.sort((a, b) => b.lines - a.lines);
  testOversized.sort((a, b) => b.lines - a.lines);
  return { scanned: ktFiles.length, mainOversized, testOversized };
}

export function auditJsTestSizes(rootDir, { maxLines = 800 } = {}) {
  const toolsDir = path.join(rootDir, 'tools');
  const jsTests = walkFiles(toolsDir, (f) => f.endsWith('.test.mjs'));
  const oversized = [];
  for (const f of jsTests) {
    const lines = countLines(f);
    if (lines > maxLines) {
      oversized.push({ lines, rel: toPosix(path.relative(rootDir, f)) });
    }
  }
  oversized.sort((a, b) => b.lines - a.lines);
  return { scanned: jsTests.length, oversized };
}

function escapeRegExp(s) {
  return s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function skipKotlinStringOrChar(src, idx) {
  if (src[idx] === '"' && src[idx + 1] === '"' && src[idx + 2] === '"') {
    const close = src.indexOf('"""', idx + 3);
    return close === -1 ? src.length : close + 3;
  }
  const quote = src[idx];
  let p = idx + 1;
  while (p < src.length) {
    if (src[p] === '\\') {
      p += 2;
    } else if (src[p] === quote) {
      return p + 1;
    } else {
      p += 1;
    }
  }
  return src.length;
}

function skipKotlinBalanced(src, idx, openCh, closeCh) {
  let depth = 0;
  let p = idx;
  while (p < src.length) {
    const ch = src[p];
    if (ch === '"' || ch === "'") {
      p = skipKotlinStringOrChar(src, p);
      continue;
    }
    if (ch === openCh) depth += 1;
    else if (ch === closeCh) {
      depth -= 1;
      if (depth === 0) return p + 1;
    }
    p += 1;
  }
  return src.length;
}

function readKotlinIdentOrBacktick(src, idx) {
  if (src[idx] === '`') {
    const end = src.indexOf('`', idx + 1);
    if (end === -1) return null;
    return { name: src.slice(idx + 1, end), next: end + 1 };
  }
  const m = src.slice(idx).match(/^[A-Za-z_][A-Za-z0-9_]*/);
  if (!m) return null;
  return { name: m[0], next: idx + m[0].length };
}

function skipWs(src, idx) {
  let p = idx;
  while (p < src.length && /\s/.test(src[p])) p += 1;
  return p;
}

function parseKotlinFunDeclaration(src, funIdx) {
  let p = skipWs(src, funIdx + 3);
  if (src[p] === '<') p = skipWs(src, skipKotlinBalanced(src, p, '<', '>'));
  const first = readKotlinIdentOrBacktick(src, p);
  if (!first) return null;
  let name = first.name;
  p = skipWs(src, first.next);
  if (src[p] === '<') p = skipWs(src, skipKotlinBalanced(src, p, '<', '>'));
  if (src[p] === '.') {
    p = skipWs(src, p + 1);
    const second = readKotlinIdentOrBacktick(src, p);
    if (!second) return null;
    name = second.name;
    p = skipWs(src, second.next);
  }
  if (src[p] !== '(') return null;
  p = skipKotlinBalanced(src, p, '(', ')');

  let parenDepth = 0;
  let angleDepth = 0;
  while (p < src.length) {
    const ch = src[p];
    if (ch === '"' || ch === "'") {
      p = skipKotlinStringOrChar(src, p);
      continue;
    }
    if (ch === '(') parenDepth += 1;
    else if (ch === ')' && parenDepth > 0) parenDepth -= 1;
    else if (ch === '<') angleDepth += 1;
    else if (ch === '>' && angleDepth > 0) angleDepth -= 1;
    else if (parenDepth === 0 && angleDepth === 0) {
      if (ch === '{') {
        const endPos = skipKotlinBalanced(src, p, '{', '}');
        return { name, body: src.slice(p, endPos), endPos };
      }
      if (ch === '=') {
        let ep = p + 1;
        let braceDepth = 0;
        let eParen = 0;
        let bracketDepth = 0;
        let sawBraceBlock = false;
        while (ep < src.length) {
          const ech = src[ep];
          if (ech === '"' || ech === "'") {
            ep = skipKotlinStringOrChar(src, ep);
            continue;
          }
          if (ech === '{') {
            braceDepth += 1;
            sawBraceBlock = true;
          } else if (ech === '}') {
            if (braceDepth === 0 && eParen === 0 && bracketDepth === 0) break;
            braceDepth = Math.max(0, braceDepth - 1);
            if (braceDepth === 0 && eParen === 0 && bracketDepth === 0 && sawBraceBlock) {
              const after = skipWs(src, ep + 1);
              if (src[after] !== '.' && !(src[after] === '?' && src[after + 1] === '.')) {
                ep += 1;
                break;
              }
            }
          } else if (ech === '(') {
            eParen += 1;
          } else if (ech === ')') {
            eParen = Math.max(0, eParen - 1);
          } else if (ech === '[') {
            bracketDepth += 1;
          } else if (ech === ']') {
            bracketDepth = Math.max(0, bracketDepth - 1);
          } else if (braceDepth === 0 && eParen === 0 && bracketDepth === 0) {
            if (ech === ';') break;
            if (ech === '\n') {
              const lineBefore = src.slice(p + 1, ep).trimEnd();
              const lastChar = lineBefore[lineBefore.length - 1] || '';
              const after = skipWs(src, ep + 1);
              const nextChar = src[after] || '';
              const continues = /[=+\-*/.,&|:?]/.test(lastChar)
                || nextChar === '.'
                || (nextChar === '?' && src[after + 1] === '.')
                || nextChar === '{';
              if (!continues) break;
            }
          }
          ep += 1;
        }
        return { name, body: src.slice(p, ep), endPos: ep };
      }
      if (ch === ';' || ch === '}') return null;
      if (src.startsWith('fun', p) && (p === 0 || !/[A-Za-z0-9_]/.test(src[p - 1])) && !/[A-Za-z0-9_]/.test(src[p + 3] || '')) {
        return null;
      }
    }
    p += 1;
  }
  return null;
}

const KOTLIN_FUN_MODIFIERS = new Set([
  'private', 'internal', 'public', 'protected', 'suspend', 'override',
  'open', 'final', 'inline', 'tailrec', 'operator', 'infix', 'external',
  'expect', 'actual',
]);

function extractKotlinFunctions(strippedSource) {
  const fns = [];
  let pendingTest = false;
  let i = 0;
  let line = 1;
  const advanceTo = (target) => {
    while (i < target) {
      if (strippedSource[i] === '\n') line += 1;
      i += 1;
    }
  };

  while (i < strippedSource.length) {
    const ch = strippedSource[i];
    if (ch === '"' || ch === "'") {
      advanceTo(skipKotlinStringOrChar(strippedSource, i));
      continue;
    }
    if (/\s/.test(ch)) {
      advanceTo(i + 1);
      continue;
    }
    if (ch === '@') {
      const m = strippedSource.slice(i + 1).match(/^(?:[A-Za-z_][A-Za-z0-9_]*:)?([A-Za-z_][A-Za-z0-9_]*)/);
      if (m) {
        if (m[1] === 'Test') pendingTest = true;
        let next = i + 1 + m[0].length;
        const afterWs = skipWs(strippedSource, next);
        if (strippedSource[afterWs] === '(') next = skipKotlinBalanced(strippedSource, afterWs, '(', ')');
        advanceTo(next);
        continue;
      }
      pendingTest = false;
      advanceTo(i + 1);
      continue;
    }
    if (/[A-Za-z_]/.test(ch)) {
      const m = strippedSource.slice(i).match(/^[A-Za-z_][A-Za-z0-9_]*/);
      const word = m[0];
      if (word === 'fun') {
        const startLine = line;
        const decl = parseKotlinFunDeclaration(strippedSource, i);
        if (decl) {
          fns.push({ name: decl.name, startLine, body: decl.body, isTest: pendingTest });
          pendingTest = false;
          advanceTo(decl.endPos);
          continue;
        }
        pendingTest = false;
      } else if (!KOTLIN_FUN_MODIFIERS.has(word)) {
        pendingTest = false;
      }
      advanceTo(i + word.length);
      continue;
    }
    pendingTest = false;
    advanceTo(i + 1);
  }
  return fns;
}

export function extractKotlinTestMethods(strippedSource) {
  return extractKotlinFunctions(strippedSource)
    .filter((f) => f.isTest)
    .map(({ name, startLine, body }) => ({ name, startLine, body }));
}

function findAndroidHelperNames(fns) {
  const helpers = fns.filter((f) => !f.isTest);
  const androidHelpers = new Set();
  for (const h of helpers) {
    if (ANDROID_TEST_API_RE.test(h.body)) androidHelpers.add(h.name);
  }
  for (let pass = 0; pass < 2 && androidHelpers.size > 0; pass += 1) {
    const helperRe = new RegExp(`\\b(?:${[...androidHelpers].map(escapeRegExp).join('|')})\\b`);
    let added = false;
    for (const h of helpers) {
      if (!androidHelpers.has(h.name) && helperRe.test(h.body)) {
        androidHelpers.add(h.name);
        added = true;
      }
    }
    if (!added) break;
  }
  return androidHelpers;
}

export function auditRobolectricPureJvmTests(rootDir) {
  const roots = [
    path.join(rootDir, 'feature'),
    path.join(rootDir, 'core', 'ui-common'),
  ];
  const files = [];
  for (const r of roots) {
    for (const f of walkFiles(r, (p) => p.endsWith('.kt'))) {
      const rel = toPosix(path.relative(rootDir, f));
      if (/(?:^|\/)src\/test\//.test(rel)) files.push({ full: f, rel });
    }
  }
  const warnings = [];
  for (const { full, rel } of files) {
    const stripped = stripKotlinCommentsPreserveLines(fs.readFileSync(full, 'utf8'));
    if (!ROBOLECTRIC_RUNWITH_RE.test(stripped)) continue;
    if (ROBOLECTRIC_VM_OR_MAPPER_RE.test(path.basename(full))) {
      warnings.push(`${rel}: @RunWith(RobolectricTestRunner::class) on ViewModel/UiMapper test (should be pure-JVM, never Robolectric).`);
    } else if (!ANDROID_TEST_API_RE.test(stripped)) {
      warnings.push(`${rel}: @RunWith(RobolectricTestRunner::class) has no Compose/Android API usage detected; migrate to pure-JVM.`);
    } else {
      const fns = extractKotlinFunctions(stripped);
      const androidHelpers = findAndroidHelperNames(fns);
      const helperRe = androidHelpers.size > 0
        ? new RegExp(`\\b(?:${[...androidHelpers].map(escapeRegExp).join('|')})\\b`)
        : null;
      for (const m of fns) {
        if (!m.isTest) continue;
        if (ANDROID_TEST_API_RE.test(m.body)) continue;
        if (helperRe && helperRe.test(m.body)) continue;
        warnings.push(`${rel}:${m.startLine}: @Test '${m.name}' inside Robolectric class uses no Compose/Android APIs; extract to pure-JVM test.`);
      }
    }
  }
  return { scanned: files.length, warnings };
}

function parseArgs(argv) {
  const opts = { targetPath: '.', maxLines: 300, testMaxLines: 350, jsTestMaxLines: 800, strictLineCap: false, strictDocs: false };
  for (let i = 0; i < argv.length; i += 1) {
    const a = argv[i];
    if (a === '--path' || a === '-Path') {
      opts.targetPath = argv[++i] || '.';
    } else if (a === '--max-lines' || a === '-MaxLines') {
      opts.maxLines = Number.parseInt(argv[++i], 10) || 300;
    } else if (a === '--test-max-lines' || a === '-TestMaxLines') {
      opts.testMaxLines = Number.parseInt(argv[++i], 10) || 350;
    } else if (a === '--js-test-max-lines') {
      opts.jsTestMaxLines = Number.parseInt(argv[++i], 10) || 800;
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
  const ktAudit = auditKotlinFileSizes(repoRoot, {
    targetPath: opts.targetPath,
    maxLines: opts.maxLines,
    testMaxLines: opts.testMaxLines,
  });

  console.log(`=== Kotlin File Size Audit (src/main > ${opts.maxLines} lines, src/test > ${opts.testMaxLines} lines, scanned ${ktAudit.scanned} files) ===`);
  if (ktAudit.mainOversized.length === 0 && ktAudit.testOversized.length === 0) {
    console.log(`PASS: 0 files exceed caps (src/main <= ${opts.maxLines}, src/test <= ${opts.testMaxLines}).`);
  } else {
    if (ktAudit.mainOversized.length > 0) {
      console.log(`src/main (> ${opts.maxLines} lines):`);
      for (const item of ktAudit.mainOversized) {
        console.log(`${String(item.lines).padStart(4, ' ')}  ${item.rel}`);
      }
    }
    if (ktAudit.testOversized.length > 0) {
      console.log(`src/test (> ${opts.testMaxLines} lines):`);
      for (const item of ktAudit.testOversized) {
        console.log(`${String(item.lines).padStart(4, ' ')}  ${item.rel}`);
      }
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

  // 6. Test & JS Hygiene Advisory (non-blocking)
  console.log('\n=== Test & JS Hygiene Advisory ===');
  const jsAudit = auditJsTestSizes(repoRoot, { maxLines: opts.jsTestMaxLines });
  if (jsAudit.oversized.length === 0) {
    console.log(`PASS: 0 JS test files under tools/ exceed ${opts.jsTestMaxLines} lines (scanned ${jsAudit.scanned}).`);
  } else {
    for (const item of jsAudit.oversized) {
      console.log(`WARN: ${item.rel} is ${item.lines} lines (> ${opts.jsTestMaxLines} advisory cap).`);
    }
  }
  const roboAudit = auditRobolectricPureJvmTests(repoRoot);
  if (roboAudit.warnings.length === 0) {
    console.log(`PASS: 0 Robolectric pure-JVM test warnings across ${roboAudit.scanned} UI test files.`);
  } else {
    for (const w of roboAudit.warnings) console.log(`WARN: ${w}`);
  }

  process.exit(hasHardFailure ? 1 : 0);
}

if (isEntrypoint(import.meta.url)) {
  main();
}
