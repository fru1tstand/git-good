#!/usr/bin/env node
/**
 * Generates a compact `design-prototype/INDEX.md` line-pointer map from
 * `design-prototype/index.html` so agents never need to chunk-read all 12k+ lines.
 */

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
export const REPO_ROOT = path.resolve(__dirname, '../..');
export const HTML_PATH = path.join(REPO_ROOT, 'design-prototype', 'index.html');
export const OUT_PATH = path.join(REPO_ROOT, 'design-prototype', 'INDEX.md');

export function buildPrototypeIndexContent(htmlPath = HTML_PATH) {
  const normalized = fs.readFileSync(htmlPath, 'utf8').replace(/\r\n/g, '\n');
  const lines = normalized.split('\n');
  if (lines.length > 0 && lines[lines.length - 1] === '') lines.pop();

  const sections = [];
  const functions = [];
  const keyframes = [];
  const rafLines = [];

  for (let i = 0; i < lines.length; i++) {
    const line = lines[i];
    const lineNum = i + 1;

    // Banner section comments (/* === ... === */)
    if (
      /^\s*\*\s+([A-Z0-9][A-Za-z0-9 &/:()\-—–.,+]{4,})\s*$/.test(line) &&
      i > 0 &&
      /={8,}/.test(lines[i - 1])
    ) {
      sections.push({ line: lineNum, title: line.replace(/^\s*\*\s+/, '').trim() });
    }

    // Top-level / component function declarations (4-space indented inside script block)
    const fnMatch = /^ {4}function\s+([A-Z][A-Za-z0-9_]*)\s*\(/.exec(line);
    if (fnMatch) {
      functions.push({ line: lineNum, name: fnMatch[1] });
    }

    // CSS @keyframes
    const kfMatch = /@keyframes\s+([A-Za-z0-9_-]+)/.exec(line);
    if (kfMatch) {
      keyframes.push({ line: lineNum, name: kfMatch[1] });
    }

    // requestAnimationFrame loops
    if (/requestAnimationFrame\s*\(/.test(line)) {
      rafLines.push(lineNum);
    }
  }

  const out = [
    '# Design Prototype Line Index (`design-prototype/INDEX.md`)',
    '',
    `> Auto-generated from \`design-prototype/index.html\` (${lines.length} lines). **Never read the whole HTML file** — jump straight to the line range below.`,
    '> Refresh via `node tools/scripts/generate-prototype-index.mjs`.',
    '',
    '## 1. Major Sections & Views',
    '',
    '| Line | Section |',
    '| ---: | :--- |',
    ...sections.map((s) => `| L${s.line} | ${s.title.replace(/\|/g, '\\|')} |`),
    '',
    '## 2. React Components (Exact Line Ranges)',
    '',
    '| Component | Lines |',
    '| :--- | :---: |',
    ...functions.map((f, idx) => {
      const end = idx + 1 < functions.length ? functions[idx + 1].line - 1 : lines.length;
      return `| \`${f.name}\` | L${f.line}–L${end} |`;
    }),
    '',
    `## 3. CSS \`@keyframes\` (${keyframes.length} total)`,
    '',
    keyframes.map((k) => `- \`${k.name}\` (L${k.line})`).join('\n'),
    '',
    `## 4. \`requestAnimationFrame\` Loops (${rafLines.length} call sites)`,
    '',
    rafLines.map((n) => `\`L${n}\``).join(', '),
    '',
  ];

  return out.join('\n').trimEnd() + '\n';
}

export function refreshPrototypeIndexIfStale(repoRoot = REPO_ROOT) {
  const htmlPath = path.join(repoRoot, 'design-prototype', 'index.html');
  const idxPath = path.join(repoRoot, 'design-prototype', 'INDEX.md');
  if (!fs.existsSync(htmlPath)) {
    return { changed: false, skipped: true };
  }

  const next = buildPrototypeIndexContent(htmlPath);
  const lineCount = next.split('\n').length - 1;
  const prev = fs.existsSync(idxPath) ? fs.readFileSync(idxPath, 'utf8').replace(/\r\n/g, '\n') : null;
  if (prev === next) {
    return { changed: false, lineCount };
  }

  fs.writeFileSync(idxPath, next, 'utf8');
  return { changed: true, lineCount };
}

export function isPrototypeIndexStale(repoRoot = REPO_ROOT) {
  const htmlPath = path.join(repoRoot, 'design-prototype', 'index.html');
  const idxPath = path.join(repoRoot, 'design-prototype', 'INDEX.md');
  if (!fs.existsSync(htmlPath)) return false;
  if (!fs.existsSync(idxPath)) return true;

  const next = buildPrototypeIndexContent(htmlPath);
  const prev = fs.readFileSync(idxPath, 'utf8').replace(/\r\n/g, '\n');
  return prev !== next;
}

const isMain =
  process.argv[1] &&
  path.resolve(process.argv[1]).toLowerCase() === __filename.toLowerCase();

if (isMain) {
  const res = refreshPrototypeIndexIfStale(REPO_ROOT);
  if (res.skipped) {
    console.log('design-prototype/index.html not found; skipped.');
  } else {
    console.log(
      res.changed
        ? `Wrote design-prototype/INDEX.md (${res.lineCount} lines).`
        : `design-prototype/INDEX.md already up to date (${res.lineCount} lines).`,
    );
  }
}
