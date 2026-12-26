#!/usr/bin/env node
/**
 * Cross-platform workstation preflight & bootstrapper for Git Good.
 *
 * Usage:
 *   node tools/scripts/doctor.mjs         # Read-only diagnostics
 *   node tools/scripts/doctor.mjs --fix   # Safe auto-fixes (local.properties, design-reviewer deps/UI, plugin symlink)
 */

import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync, spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const repoRoot = path.resolve(path.dirname(__filename), '../..');
const IS_WIN = process.platform === 'win32';
const AUTO_FIX = process.argv.includes('--fix');

const results = [];
function record(status, name, detail, fix = '') {
  results.push({ status, name, detail, fix });
}

function unescapeJavaProp(val) {
  return String(val || '')
    .trim()
    .replace(/\\:/g, ':')
    .replace(/\\\\/g, '\\');
}

function escapeJavaPropPath(p) {
  if (!IS_WIN) return p;
  return p.replace(/\\/g, '\\\\').replace(/:/g, '\\:');
}

function readLocalPropertiesSdk() {
  const lp = path.join(repoRoot, 'local.properties');
  if (!fs.existsSync(lp)) return { exists: false, sdkDir: '' };
  const raw = fs.readFileSync(lp, 'utf8');
  for (const line of raw.split(/\r?\n/)) {
    const m = /^\s*sdk\.dir\s*=\s*(.+)\s*$/.exec(line);
    if (m) return { exists: true, sdkDir: unescapeJavaProp(m[1]) };
  }
  return { exists: true, sdkDir: '' };
}

function discoverAndroidSdk(localPropSdk) {
  const candidates = [
    localPropSdk,
    process.env.ANDROID_HOME,
    process.env.ANDROID_SDK_ROOT,
    IS_WIN ? path.join(process.env.LOCALAPPDATA || '', 'Android', 'Sdk') : null,
    path.join(os.homedir(), 'Android', 'Sdk'),
    path.join(os.homedir(), 'Library', 'Android', 'sdk'),
  ].filter(Boolean);
  for (const dir of candidates) {
    if (fs.existsSync(dir) && fs.statSync(dir).isDirectory()) return path.resolve(dir);
  }
  return '';
}

function newestMtimeMs(dir) {
  if (!fs.existsSync(dir)) return 0;
  let max = 0;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) max = Math.max(max, newestMtimeMs(full));
    else if (entry.isFile()) max = Math.max(max, fs.statSync(full).mtimeMs);
  }
  return max;
}

async function checkNode() {
  const [major, minor] = process.versions.node.split('.').map(Number);
  const versionOk = major > 22 || (major === 22 && minor >= 5);
  let sqliteOk = false;
  try {
    await import('node:sqlite');
    sqliteOk = true;
  } catch { /* unavailable */ }

  if (versionOk && sqliteOk) {
    record('PASS', 'Node.js & node:sqlite', `v${process.versions.node} (node:sqlite available)`);
  } else {
    record(
      'FAIL',
      'Node.js & node:sqlite',
      `v${process.versions.node} (sqlite=${sqliteOk}) — requires Node >= 22.5`,
      'Install Node.js 22.5+ (e.g. winget install OpenJS.NodeJS.LTS / brew install node@22).',
    );
  }
}

function checkJdk() {
  const javaBin = process.env.JAVA_HOME
    ? path.join(process.env.JAVA_HOME, 'bin', IS_WIN ? 'java.exe' : 'java')
    : 'java';
  const tryBins = fs.existsSync(javaBin) ? [javaBin, 'java'] : ['java'];
  for (const bin of tryBins) {
    const res = spawnSync(bin, ['-version'], { encoding: 'utf8', windowsHide: true, timeout: 8000 });
    const text = `${res.stdout || ''}\n${res.stderr || ''}`.trim();
    const m = /version\s+"(\d+)(?:\.(\d+))?/i.exec(text);
    if (res.status === 0 && m) {
      const major = Number(m[1]);
      const firstLine = text.split(/\r?\n/)[0];
      if (major === 21) {
        record('PASS', 'JDK 21', `${firstLine}${process.env.JAVA_HOME ? ` (JAVA_HOME=${process.env.JAVA_HOME})` : ''}`);
      } else if (major >= 17) {
        record(
          'WARN',
          'JDK 21',
          `Found JDK ${major} (${firstLine}); recommended Gradle daemon toolchain is JDK 21`,
          'Install JDK 21 (Temurin / JetBrains Runtime) and set JAVA_HOME.',
        );
      } else {
        record(
          'FAIL',
          'JDK 21',
          `Found JDK ${major} (${firstLine}) — Gradle 9 / AGP 9 requires JDK 17+ (JDK 21 recommended)`,
          'Install JDK 21 and point JAVA_HOME to it.',
        );
      }
      return;
    }
  }
  record('FAIL', 'JDK 21', 'java executable not found on PATH or JAVA_HOME', 'Install JDK 21 (e.g. Temurin 21) and set JAVA_HOME.');
}

function checkAndroidSdkAndLocalProps() {
  const lp = readLocalPropertiesSdk();
  const sdkDir = discoverAndroidSdk(lp.sdkDir);

  if (!sdkDir) {
    record(
      'FAIL',
      'Android SDK',
      'Could not locate Android SDK (checked local.properties, ANDROID_HOME, ANDROID_SDK_ROOT, default paths)',
      'Install Android Studio / Android SDK, set ANDROID_HOME, then run `node tools/scripts/doctor.mjs --fix`.',
    );
    record('FAIL', 'local.properties', lp.exists ? 'Present but sdk.dir is missing or invalid' : 'Missing', 'Set ANDROID_HOME and run `node tools/scripts/doctor.mjs --fix`.');
    return { sdkDir: '', adbBin: '' };
  }

  const platformsDir = path.join(sdkDir, 'platforms');
  let matchedPlatform36 = '';
  if (fs.existsSync(platformsDir)) {
    const entries = fs.readdirSync(platformsDir, { withFileTypes: true });
    const hit = entries.find((e) => e.isDirectory() && /^android-36([.-]|$)/.test(e.name));
    if (hit) matchedPlatform36 = hit.name;
  }
  if (matchedPlatform36) {
    record('PASS', 'Android SDK (compileSdk 36)', `${sdkDir} (${matchedPlatform36})`);
  } else {
    record(
      'FAIL',
      'Android SDK (compileSdk 36)',
      `SDK found at ${sdkDir}, but platforms/android-36* is missing`,
      'Install Android SDK Platform 36 via Android Studio SDK Manager or `sdkmanager "platforms;android-36"`.',
    );
  }

  const adbExe = path.join(sdkDir, 'platform-tools', IS_WIN ? 'adb.exe' : 'adb');
  let adbBin = '';
  if (fs.existsSync(adbExe)) {
    adbBin = adbExe;
    record('PASS', 'ADB (platform-tools)', adbExe);
  } else {
    try {
      execFileSync('adb', ['version'], { stdio: 'ignore', windowsHide: true, timeout: 5000 });
      adbBin = 'adb';
      record('PASS', 'ADB (platform-tools)', 'adb on PATH');
    } catch {
      record('FAIL', 'ADB (platform-tools)', 'adb not found in SDK platform-tools or PATH', 'Install Android SDK Platform-Tools via SDK Manager.');
    }
  }

  const lpValid = lp.exists && lp.sdkDir && fs.existsSync(lp.sdkDir);
  if (lpValid) {
    record('PASS', 'local.properties', `sdk.dir=${lp.sdkDir}`);
  } else if (AUTO_FIX) {
    const lpPath = path.join(repoRoot, 'local.properties');
    fs.writeFileSync(lpPath, `sdk.dir=${escapeJavaPropPath(sdkDir)}\n`, 'utf8');
    record('PASS', 'local.properties', `Generated sdk.dir=${sdkDir} (--fix)`);
  } else {
    record(
      'FAIL',
      'local.properties',
      lp.exists ? `sdk.dir='${lp.sdkDir}' does not exist` : 'Missing local.properties',
      'Run `node tools/scripts/doctor.mjs --fix` to generate local.properties from your Android SDK.',
    );
  }

  return { sdkDir, adbBin };
}

function checkAndroidCli() {
  const candidates = [
    IS_WIN ? 'android.exe' : 'android',
    ...(IS_WIN
      ? [
          path.join(os.homedir(), 'AppData', 'AndroidCLI', 'android.exe'),
          path.join(process.env.LOCALAPPDATA || '', 'Android', 'Sdk', 'platform-tools', 'android.exe'),
        ]
      : [path.join(os.homedir(), '.local', 'bin', 'android')]),
  ].filter(Boolean);

  const installFix = IS_WIN
    ? 'Install Android CLI (`https://goo.gle/android-cli` -> `install.cmd`) and run `android init`.'
    : 'Install Android CLI (`https://goo.gle/android-cli` -> `install.sh`) and run `android init`.';

  let sawSandboxBlock = '';
  for (const bin of candidates) {
    const res = spawnSync(bin, ['--version'], { encoding: 'utf8', windowsHide: true, timeout: 8000 });
    if (res.error?.code === 'EACCES' || res.error?.code === 'EPERM') {
      if (path.isAbsolute(bin) && fs.existsSync(bin)) sawSandboxBlock = bin;
      continue;
    }
    if (res.status === 0) {
      const versionLine = `${res.stdout || ''}\n${res.stderr || ''}`.trim().split(/\r?\n/)[0] || 'installed';
      const sidecarRes = spawnSync(bin, ['sidecar', '--help'], { encoding: 'utf8', windowsHide: true, timeout: 8000 });
      if (sidecarRes.error?.code === 'EACCES' || sidecarRes.error?.code === 'EPERM') {
        record(
          'WARN',
          'Android CLI (android)',
          `${versionLine} (${bin}) — \`android sidecar --help\` blocked in sandbox`,
          'Rerun `node tools/scripts/doctor.mjs` outside the terminal sandbox to verify Device Hub sidecar support.',
        );
        return;
      }
      if (sidecarRes.status === 0) {
        record('PASS', 'Android CLI (android)', `${versionLine} (${bin})`);
      } else {
        record(
          'FAIL',
          'Android CLI (android)',
          `Found outdated Android CLI (${versionLine}) lacking \`sidecar\` support`,
          'Run `android update` to upgrade Android CLI for Git Good Lab Device Hub mirroring.',
        );
      }
      return;
    }
  }

  const diskHit = sawSandboxBlock || candidates.slice(1).find((p) => fs.existsSync(p));
  if (diskHit) {
    record(
      'WARN',
      'Android CLI (android)',
      `Found at ${diskHit}, but execution was blocked (may be inside terminal sandbox)`,
      'Rerun `node tools/scripts/doctor.mjs` outside the terminal sandbox.',
    );
    return;
  }

  record(
    'FAIL',
    'Android CLI (android)',
    'Required for Git Good Lab 60fps live mirroring (device-hub) and Compose testTag inspection (android layout)',
    installFix,
  );
}

function checkMcpAppPackage({ label, toolRelDir }) {
  const toolDir = path.join(repoRoot, ...toolRelDir);
  const sdkMarker = path.join(toolDir, 'node_modules', '@modelcontextprotocol', 'sdk', 'package.json');
  const distHtml = path.join(toolDir, 'dist', 'app.html');
  const uiDir = path.join(toolDir, 'ui');
  const buildScript = path.join(toolDir, 'scripts', 'build-app.mjs');
  const relPath = toolRelDir.join('/');

  let depsOk = fs.existsSync(sdkMarker);
  if (!depsOk && AUTO_FIX) {
    const hasLock = fs.existsSync(path.join(toolDir, 'package-lock.json'));
    const npmArgs = [hasLock ? 'ci' : 'install', '--no-audit', '--no-fund'];
    const spawnCmd = IS_WIN ? (process.env.ComSpec || 'cmd.exe') : 'npm';
    const spawnArgs = IS_WIN ? ['/d', '/s', '/c', 'npm.cmd', ...npmArgs] : npmArgs;
    const res = spawnSync(spawnCmd, spawnArgs, {
      cwd: toolDir,
      stdio: 'inherit',
      windowsHide: true,
    });
    depsOk = res.status === 0 && fs.existsSync(sdkMarker);
  }

  const distExists = fs.existsSync(distHtml);
  const uiMtime = Math.max(newestMtimeMs(uiDir), fs.existsSync(buildScript) ? fs.statSync(buildScript).mtimeMs : 0);
  let bundleFresh = distExists && fs.statSync(distHtml).mtimeMs >= uiMtime;

  if (depsOk && !bundleFresh && AUTO_FIX) {
    const res = spawnSync(process.execPath, [buildScript], { cwd: toolDir, stdio: 'inherit', windowsHide: true });
    bundleFresh = res.status === 0 && fs.existsSync(distHtml);
  }

  if (depsOk && bundleFresh) {
    const kb = (fs.statSync(distHtml).size / 1024).toFixed(1);
    record('PASS', `${label} (${relPath})`, `deps installed & dist/app.html fresh (${kb} KB)`);
  } else if (!depsOk) {
    record(
      'WARN',
      `${label} (${relPath})`,
      'node_modules not installed yet (auto-bootstraps on first MCP launch)',
      `Run \`node tools/scripts/doctor.mjs --fix\` or \`npm ci\` inside \`${relPath}\`.`,
    );
  } else {
    record(
      'WARN',
      `${label} (${relPath})`,
      distExists ? 'dist/app.html is older than ui/*' : 'dist/app.html not built yet',
      `Run \`node tools/scripts/doctor.mjs --fix\` or \`npm run build:ui\` inside \`${relPath}\`.`,
    );
  }
}

function checkPluginJunction({ label, pluginName }) {
  const workspacePlugin = path.join(repoRoot, '.agents', 'plugins', pluginName);
  const globalPluginsDir = path.join(os.homedir(), '.gemini', 'config', 'plugins');
  const globalLink = path.join(globalPluginsDir, pluginName);
  if (!fs.existsSync(path.join(workspacePlugin, 'plugin.json'))) {
    record('FAIL', `${label} plugin bundle`, `Missing .agents/plugins/${pluginName}/plugin.json`);
    return;
  }

  let linked = false;
  try {
    if (fs.existsSync(globalLink)) {
      const realGlobal = fs.realpathSync(globalLink);
      const realWorkspace = fs.realpathSync(workspacePlugin);
      linked = IS_WIN ? realGlobal.toLowerCase() === realWorkspace.toLowerCase() : realGlobal === realWorkspace;
    }
  } catch { /* ignore */ }

  if (linked) {
    record('PASS', `Antigravity MCP plugin link (${pluginName})`, `${globalLink} -> .agents/plugins/${pluginName}`);
    return;
  }

  if (!fs.existsSync(globalLink) && AUTO_FIX) {
    try {
      fs.mkdirSync(globalPluginsDir, { recursive: true });
      fs.symlinkSync(workspacePlugin, globalLink, IS_WIN ? 'junction' : 'dir');
      record('PASS', `Antigravity MCP plugin link (${pluginName})`, `Linked ${globalLink} -> .agents/plugins/${pluginName} (--fix)`);
      return;
    } catch (err) {
      record(
        'WARN',
        `Antigravity MCP plugin link (${pluginName})`,
        `Could not auto-link ${globalLink}: ${err?.message || err}`,
        IS_WIN
          ? `New-Item -ItemType Junction -Path "${globalLink}" -Target "${workspacePlugin}"`
          : `ln -s "${workspacePlugin}" "${globalLink}"`,
      );
      return;
    }
  }

  const fixCmd = IS_WIN
    ? `New-Item -ItemType Junction -Path "${globalLink}" -Target "${workspacePlugin}"`
    : `ln -s "${workspacePlugin}" "${globalLink}"`;
  record(
    'WARN',
    `Antigravity MCP plugin link (${pluginName})`,
    fs.existsSync(globalLink)
      ? `${globalLink} exists but does not point to this repo's .agents/plugins/${pluginName}`
      : `Not linked in ~/.gemini/config/plugins/${pluginName} (needed for Antigravity MCP auto-start)`,
    `Run \`node tools/scripts/doctor.mjs --fix\` or: ${fixCmd}`,
  );
}

function checkOptionalSecrets() {
  const sp = path.join(repoRoot, 'secrets.properties');
  if (fs.existsSync(sp)) {
    record('PASS', 'secrets.properties (optional)', 'Present (gitignored)');
  } else {
    record(
      'WARN',
      'secrets.properties (optional)',
      'Absent — only needed if testing Gemini AI Coach locally',
      'Copy `secrets.properties.example` to `secrets.properties` and add your Gemini API key if needed.',
    );
  }
}

function checkAdbDevices(adbBin) {
  if (!adbBin) {
    record('WARN', 'Connected ADB devices', 'Skipped (adb unavailable)');
    return;
  }
  try {
    const out = execFileSync(adbBin, ['devices', '-l'], { encoding: 'utf8', windowsHide: true, timeout: 6000 });
    const online = out
      .split(/\r?\n/)
      .slice(1)
      .map((l) => l.trim())
      .filter((l) => l && /\sdevice(\s|$)/.test(l));
    if (online.length > 0) {
      record('PASS', 'Connected ADB devices', `${online.length} online (${online.map((l) => l.split(/\s+/)[0]).join(', ')})`);
    } else {
      record(
        'WARN',
        'Connected ADB devices',
        'No online device/emulator attached (fine for pure-JVM/unit work)',
        'Connect an Android phone with USB debugging enabled or start an AVD to run `:app:installDebug` / Git Good Lab.',
      );
    }
  } catch {
    record(
      'WARN',
      'Connected ADB devices',
      'Could not query adb daemon (may be blocked inside terminal sandbox)',
      'Run `adb devices` outside sandbox or connect a USB/AVD device when ready to deploy.',
    );
  }
}

async function main() {
  console.log(`Git Good Workstation Doctor${AUTO_FIX ? ' (--fix)' : ''}\n`);
  await checkNode();
  checkJdk();
  const { adbBin } = checkAndroidSdkAndLocalProps();
  checkAndroidCli();
  checkMcpAppPackage({ label: 'Git Good Lab', toolRelDir: ['tools', 'design-reviewer'] });
  checkPluginJunction({ label: 'Git Good Lab', pluginName: 'gitgood-lab' });
  checkMcpAppPackage({ label: 'Skill Retro', toolRelDir: ['tools', 'skill-retro'] });
  checkPluginJunction({ label: 'Skill Retro', pluginName: 'skill-retro' });
  checkOptionalSecrets();
  checkAdbDevices(adbBin);

  let pass = 0;
  let warn = 0;
  let fail = 0;
  for (const r of results) {
    if (r.status === 'PASS') pass += 1;
    else if (r.status === 'WARN') warn += 1;
    else fail += 1;
    console.log(`[${r.status}] ${r.name}: ${r.detail}`);
    if (r.fix) console.log(`       Fix: ${r.fix}`);
  }

  console.log(`\nSummary: ${pass} PASS, ${warn} WARN, ${fail} FAIL`);
  process.exit(fail > 0 ? 1 : 0);
}

main();
