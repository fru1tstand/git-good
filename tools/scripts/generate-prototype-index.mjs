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
const REPO_ROOT = path.resolve(__dirname, '../..');
const HTML_PATH = path.join(REPO_ROOT, 'design-prototype', 'index.html');
const OUT_PATH = path.join(REPO_ROOT, 'design-prototype', 'INDEX.md');

const lines = fs.readFileSync(HTML_PATH, 'utf8').split(/\r?\n/);

const sections = [];
const functions = [];
const keyframes = [];
const rafLines = [];

for (let i = 0; i < lines.length; i++) {
  const line = lines[i];
  const lineNum = i + 1;

  // Banner section comments (/* === ... === */)
  if (/^\s*\*\s+([A-Z0-9][A-Za-z0-9 &/:()\-—–.,+]{4,})\s*$/.test(line) && i > 0 && /={8,}/.test(lines[i - 1])) {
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

fs.writeFileSync(OUT_PATH, out.join('\n'), 'utf8');
console.log(`Wrote design-prototype/INDEX.md (${out.length} lines, ${functions.length} components, ${keyframes.length} keyframes).`);
