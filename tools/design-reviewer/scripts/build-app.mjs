import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import * as esbuild from 'esbuild';
import { computeUiSnapshot } from '../lib/plugin-status.mjs';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const rootDir = path.resolve(__dirname, '..');
const uiDir = path.join(rootDir, 'ui');
const distDir = path.join(rootDir, 'dist');
const outHtmlPath = path.join(distDir, 'app.html');

const MAX_BYTES = 10 * 1024 * 1024;

async function buildApp() {
  const entryJs = path.join(uiDir, 'main.js');
  const stylesPath = path.join(uiDir, 'styles.css');
  const templatePath = path.join(uiDir, 'template.html');

  const jsResult = await esbuild.build({
    entryPoints: [entryJs],
    bundle: true,
    format: 'iife',
    target: ['es2022'],
    platform: 'browser',
    minify: true,
    write: false,
    sourcemap: false,
    logLevel: 'silent',
  });

  if (jsResult.errors.length > 0) {
    throw new Error(`esbuild JS errors: ${jsResult.errors.map((e) => e.text).join('; ')}`);
  }

  const rawJs = jsResult.outputFiles[0].text;
  const safeJs = rawJs.replace(/<\/script/gi, '<\\/script');

  const rawCss = fs.readFileSync(stylesPath, 'utf8');
  const cssResult = await esbuild.transform(rawCss, {
    loader: 'css',
    minify: true,
  });
  const safeCss = cssResult.code.replace(/<\/style/gi, '<\\/style');

  const template = fs.readFileSync(templatePath, 'utf8');
  if (!template.includes('/*__INLINE_CSS__*/') || !template.includes('/*__INLINE_JS__*/')) {
    throw new Error('ui/template.html must contain /*__INLINE_CSS__*/ and /*__INLINE_JS__*/ placeholders');
  }
  if (!template.includes('/*__UI_BUILD_FINGERPRINT__*/')) {
    throw new Error('ui/template.html must contain /*__UI_BUILD_FINGERPRINT__*/ placeholder');
  }

  const uiFingerprint = computeUiSnapshot(path.resolve(rootDir, '../..')).hash;
  const html = template
    .replaceAll('/*__UI_BUILD_FINGERPRINT__*/', uiFingerprint)
    .replace('/*__INLINE_CSS__*/', () => safeCss)
    .replace('/*__INLINE_JS__*/', () => safeJs);

  const byteLen = Buffer.byteLength(html, 'utf8');
  if (byteLen >= MAX_BYTES) {
    throw new Error(`Built app.html is ${byteLen} bytes, exceeding 10 MiB MCP App cap`);
  }

  if (/<script\s+[^>]*src\s*=/i.test(html)) {
    throw new Error('Built app.html contains an external <script src=...> reference (violates MCP App CSP)');
  }
  if (/<link\s+[^>]*rel\s*=\s*["']?stylesheet/i.test(html)) {
    throw new Error('Built app.html contains an external <link rel="stylesheet"> reference (violates MCP App CSP)');
  }

  fs.mkdirSync(distDir, { recursive: true });
  fs.writeFileSync(outHtmlPath, html, 'utf8');
  const kb = (byteLen / 1024).toFixed(1);
  console.log(`Built ${path.relative(rootDir, outHtmlPath)} (${kb} KB, self-contained)`);
}

buildApp().catch((err) => {
  console.error(err?.stack || err?.message || String(err));
  process.exit(1);
});
