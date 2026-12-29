#!/usr/bin/env node
/**
 * Zero-dependency local documentation indexer and BM25 section query CLI.
 *
 * Usage:
 *   node tools/scripts/docs-index.mjs                  # Generate/refresh docs/INDEX.md
 *   node tools/scripts/docs-index.mjs --check          # Exit 1 if docs/INDEX.md is stale/missing
 *   node tools/scripts/docs-index.mjs query "<terms>" [--doc <substr>] [--include-archive] [--limit <N>]
 */

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
export const REPO_ROOT = path.resolve(__dirname, '../..');
export const DOCS_DIR = path.join(REPO_ROOT, 'docs');
export const INDEX_PATH = path.join(DOCS_DIR, 'INDEX.md');

function collectMarkdownFiles(dir, baseDir = dir) {
  if (!fs.existsSync(dir)) return [];
  const results = [];
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      results.push(...collectMarkdownFiles(full, baseDir));
    } else if (entry.isFile() && entry.name.toLowerCase().endsWith('.md')) {
      const rel = path.relative(baseDir, full).replace(/\\/g, '/');
      if (rel.toLowerCase() === 'index.md') continue;
      results.push({ full, rel });
    }
  }
  return results.sort((a, b) => a.rel.localeCompare(b.rel, 'en', { sensitivity: 'base' }));
}

export function parseMarkdownSections(filePath, relPath) {
  const raw = fs.readFileSync(filePath, 'utf8');
  const normalized = raw.replace(/\r\n/g, '\n');
  const lines = normalized.split('\n');
  if (lines.length > 0 && lines[lines.length - 1] === '') lines.pop();
  const headings = [];
  let inFence = false;
  let fenceMarker = '';

  for (let i = 0; i < lines.length; i++) {
    const line = lines[i];
    const fenceMatch = /^\s*(`{3,}|~{3,})/.exec(line);
    if (fenceMatch) {
      const marker = fenceMatch[1][0];
      if (!inFence) {
        inFence = true;
        fenceMarker = marker;
      } else if (marker === fenceMarker) {
        inFence = false;
        fenceMarker = '';
      }
      continue;
    }
    if (inFence) continue;

    const hMatch = /^(#{1,3})\s+(.+?)\s*#*\s*$/.exec(line);
    if (hMatch) {
      headings.push({
        level: hMatch[1].length,
        title: hMatch[2].trim(),
        startLine: i + 1,
      });
    }
  }

  // Compute endLine for each heading (up to next heading of same or higher level)
  const stack = [];
  const sections = headings.map((h, idx) => {
    let endLine = lines.length;
    for (let j = idx + 1; j < headings.length; j++) {
      if (headings[j].level <= h.level) {
        endLine = headings[j].startLine - 1;
        break;
      }
    }
    while (stack.length > 0 && stack[stack.length - 1].level >= h.level) {
      stack.pop();
    }
    stack.push({ level: h.level, title: h.title });
    const breadcrumb = stack.map((s) => s.title).join(' > ');
    return {
      relPath,
      filePath,
      level: h.level,
      title: h.title,
      breadcrumb,
      startLine: h.startLine,
      endLine,
      lines,
    };
  });

  return {
    relPath,
    filePath,
    lineCount: lines.length,
    byteSize: Buffer.byteLength(normalized, 'utf8'),
    sections,
    lines,
  };
}

function escapePipes(text) {
  return text.replace(/\|/g, '\\|');
}

function formatDocBlock(doc, maxLevel) {
  const kb = (doc.byteSize / 1024).toFixed(1);
  const out = [
    `### \`docs/${doc.relPath}\` (${doc.lineCount} lines, ${kb} KB)`,
    '',
    '| Lines | Heading |',
    '| :---: | :--- |',
  ];
  const filtered = doc.sections.filter((s) => s.level <= maxLevel);
  if (filtered.length === 0) {
    out.push(`| L1–L${doc.lineCount} | *(No headings)* |`);
  } else {
    for (const s of filtered) {
      const indent = s.level === 1 ? '' : s.level === 2 ? '' : '↳ ';
      out.push(`| L${s.startLine}–L${s.endLine} | ${indent}${escapePipes(s.title)} |`);
    }
  }
  out.push('');
  return out;
}

export function buildDocsIndexContent(docsDir = DOCS_DIR) {
  const files = collectMarkdownFiles(docsDir);
  const parsed = files.map((f) => parseMarkdownSections(f.full, f.rel));
  const active = parsed.filter((d) => !d.relPath.startsWith('archive/'));
  const archived = parsed.filter((d) => d.relPath.startsWith('archive/'));

  const totalActiveKb = (active.reduce((sum, d) => sum + d.byteSize, 0) / 1024).toFixed(1);
  const totalArchiveKb = (archived.reduce((sum, d) => sum + d.byteSize, 0) / 1024).toFixed(1);

  const out = [
    '# Local Documentation Index (`docs/INDEX.md`)',
    '',
    '> Auto-generated from `docs/**/*.md` — **do not edit manually**. Jump directly to the exact `Lstart–Lend` range instead of reading full specs.',
    '> Query sections locally: `node tools/scripts/docs-index.mjs query "<terms>"` · Manual refresh: `node tools/scripts/docs-index.mjs`',
    '',
    `## 1. Active Docs (${active.length} files, ${totalActiveKb} KB)`,
    '',
  ];

  for (const doc of active) {
    out.push(...formatDocBlock(doc, 3));
  }

  if (archived.length > 0) {
    out.push(
      `## 2. Archived Reference Specs (${archived.length} files, ${totalArchiveKb} KB — historical only)`,
      '',
    );
    for (const doc of archived) {
      out.push(...formatDocBlock(doc, 2));
    }
  }

  return out.join('\n').trimEnd() + '\n';
}

export function refreshDocsIndexIfStale(docsDir = DOCS_DIR, indexPath = INDEX_PATH) {
  const next = buildDocsIndexContent(docsDir);
  const prev = fs.existsSync(indexPath) ? fs.readFileSync(indexPath, 'utf8').replace(/\r\n/g, '\n') : null;
  if (prev === next) {
    return { changed: false, lineCount: next.split('\n').length - 1 };
  }
  fs.writeFileSync(indexPath, next, 'utf8');
  return { changed: true, lineCount: next.split('\n').length - 1 };
}

export function isDocsIndexStale(docsDir = DOCS_DIR, indexPath = INDEX_PATH) {
  if (!fs.existsSync(indexPath)) return true;
  const next = buildDocsIndexContent(docsDir);
  const prev = fs.readFileSync(indexPath, 'utf8').replace(/\r\n/g, '\n');
  return prev !== next;
}

function tokenize(text) {
  const rawTokens = text.match(/[A-Za-z0-9]+/g) || [];
  const out = [];
  for (const tok of rawTokens) {
    const lower = tok.toLowerCase();
    if (lower.length >= 2) out.push(lower);
    // Split CamelCase identifiers (e.g. XpLedgerEngine -> xp, ledger, engine)
    const parts = tok.replace(/([a-z0-9])([A-Z])/g, '$1 $2').split(/\s+/);
    if (parts.length > 1) {
      for (const p of parts) {
        const pl = p.toLowerCase();
        if (pl.length >= 2 && pl !== lower) out.push(pl);
      }
    }
  }
  return out;
}

export function queryDocs(queryText, options = {}) {
  const {
    docsDir = DOCS_DIR,
    docFilter = '',
    includeArchive = false,
    limit = 5,
  } = options;

  const qTerms = [...new Set(tokenize(queryText))];
  if (qTerms.length === 0) return [];

  const files = collectMarkdownFiles(docsDir).filter((f) => {
    if (!includeArchive && !docFilter.toLowerCase().includes('archive') && f.rel.startsWith('archive/')) {
      return false;
    }
    if (docFilter && !f.rel.toLowerCase().includes(docFilter.toLowerCase())) {
      return false;
    }
    return true;
  });

  // Build non-overlapping leaf/section slices (each heading owns lines until the very next heading)
  const chunks = [];
  for (const f of files) {
    const doc = parseMarkdownSections(f.full, f.rel);
    if (doc.sections.length === 0) {
      const bodyText = doc.lines.join('\n');
      chunks.push({
        relPath: doc.relPath,
        breadcrumb: doc.relPath,
        startLine: 1,
        endLine: doc.lineCount,
        bodyLines: doc.lines,
        titleTokens: tokenize(doc.relPath),
        bodyTokens: tokenize(bodyText),
      });
      continue;
    }

    for (let i = 0; i < doc.sections.length; i++) {
      const s = doc.sections[i];
      const ownEnd = i + 1 < doc.sections.length ? doc.sections[i + 1].startLine - 1 : doc.lineCount;
      const bodyLines = doc.lines.slice(s.startLine - 1, Math.max(s.startLine, ownEnd));
      const titleTokens = tokenize(`${doc.relPath} ${s.breadcrumb}`);
      const bodyTokens = tokenize(bodyLines.join('\n'));
      chunks.push({
        relPath: doc.relPath,
        breadcrumb: s.breadcrumb,
        startLine: s.startLine,
        endLine: s.endLine,
        ownEndLine: ownEnd,
        bodyLines,
        titleTokens,
        bodyTokens,
      });
    }
  }

  if (chunks.length === 0) return [];

  // BM25 scoring with 3x boost for heading/path tokens
  const N = chunks.length;
  const docLens = chunks.map((c) => c.titleTokens.length * 3 + c.bodyTokens.length + 1);
  const avgDl = docLens.reduce((a, b) => a + b, 0) / N;
  const df = new Map();

  const tfMaps = chunks.map((c) => {
    const tf = new Map();
    for (const t of c.titleTokens) tf.set(t, (tf.get(t) || 0) + 3);
    for (const t of c.bodyTokens) tf.set(t, (tf.get(t) || 0) + 1);
    for (const t of tf.keys()) df.set(t, (df.get(t) || 0) + 1);
    return tf;
  });

  const k1 = 1.5;
  const b = 0.75;
  const scored = [];

  for (let i = 0; i < chunks.length; i++) {
    const tf = tfMaps[i];
    const dl = docLens[i];
    let score = 0;
    let matchedTerms = 0;

    for (const term of qTerms) {
      let freq = tf.get(term) || 0;
      let docFreq = df.get(term) || 0;

      // Prefix fallback for partial words (e.g. "calibrat" -> "calibration")
      if (freq === 0 && term.length >= 4) {
        for (const [tok, fVal] of tf.entries()) {
          if (tok.startsWith(term)) {
            freq += fVal * 0.6;
            docFreq = Math.max(docFreq, df.get(tok) || 1);
          }
        }
      }

      if (freq > 0) {
        matchedTerms++;
        const idf = Math.log(1 + (N - docFreq + 0.5) / (docFreq + 0.5));
        score += idf * ((freq * (k1 + 1)) / (freq + k1 * (1 - b + b * (dl / avgDl))));
      }
    }

    if (score > 0) {
      // Bonus when multiple query terms co-occur in the same section
      const coverage = matchedTerms / qTerms.length;
      score *= 0.6 + 0.4 * coverage;

      // Build compact snippet around first matching body line
      const c = chunks[i];
      let matchOffset = 0;
      for (let li = 0; li < c.bodyLines.length; li++) {
        const lower = c.bodyLines[li].toLowerCase();
        if (qTerms.some((t) => lower.includes(t))) {
          matchOffset = li;
          break;
        }
      }
      const snippetStart = Math.max(0, matchOffset - 1);
      const snippetLines = c.bodyLines
        .slice(snippetStart, snippetStart + 4)
        .map((l) => l.trimEnd())
        .filter((l) => l.trim().length > 0);

      scored.push({
        relPath: c.relPath,
        breadcrumb: c.breadcrumb,
        startLine: c.startLine,
        endLine: c.endLine,
        score: Number(score.toFixed(2)),
        snippet: snippetLines.join('\n'),
      });
    }
  }

  scored.sort((a, b) => b.score - a.score || a.relPath.localeCompare(b.relPath) || a.startLine - b.startLine);
  return scored.slice(0, limit);
}

function runCli() {
  const args = process.argv.slice(2);
  if (args[0] === '--check') {
    if (isDocsIndexStale()) {
      console.error('STALE: docs/INDEX.md is missing or out of date (run `node tools/scripts/docs-index.mjs`).');
      process.exit(1);
    }
    console.log('FRESH: docs/INDEX.md is up to date.');
    process.exit(0);
  }

  if (args[0] === 'query') {
    let docFilter = '';
    let includeArchive = false;
    let limit = 5;
    const termParts = [];

    for (let i = 1; i < args.length; i++) {
      if (args[i] === '--doc' && args[i + 1]) {
        docFilter = args[++i];
      } else if (args[i] === '--include-archive') {
        includeArchive = true;
      } else if (args[i] === '--limit' && args[i + 1]) {
        limit = Math.max(1, Math.min(20, Number.parseInt(args[++i], 10) || 5));
      } else {
        termParts.push(args[i]);
      }
    }

    const queryText = termParts.join(' ').trim();
    if (!queryText) {
      console.error('Usage: node tools/scripts/docs-index.mjs query "<terms>" [--doc <substr>] [--include-archive] [--limit <N>]');
      process.exit(2);
    }

    let hits = queryDocs(queryText, { docFilter, includeArchive, limit });
    if (hits.length === 0 && !includeArchive) {
      hits = queryDocs(queryText, { docFilter, includeArchive: true, limit });
      if (hits.length > 0) {
        console.log('(No active doc hits; showing archived reference matches)\n');
      }
    }

    if (hits.length === 0) {
      console.log(`No matches found in docs/ for: ${queryText}`);
      process.exit(0);
    }

    for (let i = 0; i < hits.length; i++) {
      const h = hits[i];
      console.log(`${i + 1}. docs/${h.relPath} (L${h.startLine}–L${h.endLine}) [score ${h.score}]`);
      console.log(`   Section: ${h.breadcrumb}`);
      if (h.snippet) {
        for (const line of h.snippet.split('\n')) {
          console.log(`   | ${line.slice(0, 140)}`);
        }
      }
      console.log('');
    }
    process.exit(0);
  }

  const res = refreshDocsIndexIfStale();
  console.log(
    res.changed
      ? `Wrote docs/INDEX.md (${res.lineCount} lines).`
      : `docs/INDEX.md already up to date (${res.lineCount} lines).`,
  );
}

const isMain =
  process.argv[1] &&
  path.resolve(process.argv[1]).toLowerCase() === __filename.toLowerCase();
if (isMain) {
  runCli();
}
