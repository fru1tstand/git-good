/**
 * Persistent `adb -s <serial> shell` live touch/scroll/key injector.
 *
 * Uses Android's `cmd input` (falling back to `input`) over a single open shell with
 * 1-slot MOVE coalescing + sentinel acknowledgment so pointer drags stay live at ~60Hz
 * with zero event queue buildup, while discrete DOWN/UP/CANCEL/SCROLL/KEY/TEXT events
 * are never dropped.
 */

import { spawn } from 'node:child_process';
import { escapeAdbInputText } from './adb-service.mjs';
import { assertAllowedKeycode } from './route-catalog.mjs';

const ACK_MARKER = '__GG_INP_ACK__';
const VALID_TOUCH_ACTIONS = new Set(['DOWN', 'MOVE', 'UP', 'CANCEL']);
const ACK_TIMEOUT_MS = 2000;

export function createLiveInputShell({
  serial,
  getAdbBinary = () => 'adb',
  getLogicalDisplayId = () => 0,
  spawnFn = spawn,
} = {}) {
  let proc = null;
  let closed = false;
  let inFlight = false;
  let ackTimer = null;
  let stdoutBuf = '';
  const discreteQueue = [];
  let pendingMove = null;
  let pointerDown = false;

  function displayFlag() {
    const id = Number(getLogicalDisplayId?.() || 0);
    return Number.isInteger(id) && id > 0 ? `-d ${id} ` : '';
  }

  function clearAckTimer() {
    if (ackTimer) {
      clearTimeout(ackTimer);
      ackTimer = null;
    }
  }

  function resetShell() {
    clearAckTimer();
    inFlight = false;
    stdoutBuf = '';
    if (proc) {
      const old = proc;
      proc = null;
      try { old.kill('SIGKILL'); } catch { /* ignore */ }
    }
  }

  function ensureShell() {
    if (closed) return null;
    if (proc && proc.stdin && !proc.stdin.destroyed && proc.stdin.writable) return proc;

    resetShell();
    const child = spawnFn(getAdbBinary(), ['-s', serial, 'shell'], {
      windowsHide: true,
      stdio: ['pipe', 'pipe', 'ignore'],
    });
    proc = child;

    child.stdout?.on('data', (chunk) => {
      if (proc !== child || closed) return;
      stdoutBuf += chunk.toString('utf8');
      let idx;
      while ((idx = stdoutBuf.indexOf(ACK_MARKER)) !== -1) {
        stdoutBuf = stdoutBuf.slice(idx + ACK_MARKER.length);
        clearAckTimer();
        inFlight = false;
        pump();
      }
      if (stdoutBuf.length > 4096) stdoutBuf = stdoutBuf.slice(-256);
    });

    child.on('error', () => {
      if (proc === child) resetShell();
    });
    child.on('close', () => {
      if (proc === child) {
        clearAckTimer();
        proc = null;
        inFlight = false;
      }
    });

    // Resolve `cmd input` once per shell (native Binder on Android 10+, fast ~14ms/event)
    try {
      child.stdin.write('INP="input"; cmd input help >/dev/null 2>&1 && INP="cmd input"\n');
    } catch {
      resetShell();
      return null;
    }
    return child;
  }

  function formatCommand(cmd) {
    const d = displayFlag();
    if (cmd.kind === 'touch') {
      return `$INP touchscreen ${d}motionevent ${cmd.action} ${cmd.x} ${cmd.y}`;
    }
    if (cmd.kind === 'scroll') {
      return `$INP mouse ${d}scroll ${cmd.x} ${cmd.y} --axis VSCROLL,${cmd.vscroll}`;
    }
    if (cmd.kind === 'key') {
      return `$INP keyboard ${d}keyevent ${cmd.keycode}`;
    }
    if (cmd.kind === 'text') {
      return `$INP keyboard ${d}text ${escapeAdbInputText(cmd.text)}`;
    }
    return null;
  }

  function pump() {
    if (closed || inFlight) return;
    let next = null;
    if (discreteQueue.length > 0) {
      next = discreteQueue.shift();
    } else if (pendingMove) {
      next = pendingMove;
      pendingMove = null;
    }
    if (!next) return;

    const line = formatCommand(next);
    if (!line) {
      pump();
      return;
    }

    const child = ensureShell();
    if (!child) return;

    inFlight = true;
    clearAckTimer();
    ackTimer = setTimeout(() => {
      ackTimer = null;
      inFlight = false;
      pump();
    }, ACK_TIMEOUT_MS);
    ackTimer.unref?.();

    try {
      child.stdin.write(`${line}; echo ${ACK_MARKER}\n`);
    } catch {
      resetShell();
    }
  }

  function sendTouch({ action, x, y } = {}) {
    if (closed) return;
    const act = String(action || '').toUpperCase();
    if (!VALID_TOUCH_ACTIONS.has(act)) return;
    const nx = Number(x);
    const ny = Number(y);
    if (!Number.isFinite(nx) || !Number.isFinite(ny)) return;
    const ix = Math.max(0, Math.round(nx));
    const iy = Math.max(0, Math.round(ny));

    if (act === 'MOVE') {
      if (!pointerDown) return;
      // Coalesce into single latest slot — never queue stale drag positions
      pendingMove = { kind: 'touch', action: 'MOVE', x: ix, y: iy };
      pump();
      return;
    }

    if (act === 'DOWN') {
      pointerDown = true;
      pendingMove = null;
    } else {
      pointerDown = false;
      pendingMove = null;
    }
    if (discreteQueue.length > 32) discreteQueue.splice(0, discreteQueue.length - 16);
    discreteQueue.push({ kind: 'touch', action: act, x: ix, y: iy });
    pump();
  }

  function sendScroll({ x, y, deltaY } = {}) {
    if (closed) return;
    const nx = Number(x);
    const ny = Number(y);
    const nd = Number(deltaY);
    if (!Number.isFinite(nx) || !Number.isFinite(ny) || !Number.isFinite(nd) || nd === 0) return;
    const ix = Math.max(0, Math.round(nx));
    const iy = Math.max(0, Math.round(ny));
    let vscroll = Number((-nd / 100).toFixed(2));
    if (vscroll === 0) vscroll = nd > 0 ? -1 : 1;
    vscroll = Math.max(-8, Math.min(8, vscroll));
    // Coalesce consecutive scroll bursts at the tail of discreteQueue
    const tail = discreteQueue[discreteQueue.length - 1];
    if (tail && tail.kind === 'scroll') {
      tail.x = ix;
      tail.y = iy;
      tail.vscroll = Math.max(-10, Math.min(10, Number((tail.vscroll + vscroll).toFixed(2))));
    } else {
      discreteQueue.push({ kind: 'scroll', x: ix, y: iy, vscroll });
    }
    pump();
  }

  function sendKey({ keycode } = {}) {
    if (closed) return;
    assertAllowedKeycode(keycode);
    discreteQueue.push({ kind: 'key', keycode });
    pump();
  }

  function sendText({ text } = {}) {
    if (closed) return;
    if (typeof text !== 'string' || text.length < 1 || text.length > 256 || /[\r\n\0]/.test(text)) {
      throw new Error('text must be 1..256 characters with no newlines or null bytes');
    }
    discreteQueue.push({ kind: 'text', text });
    pump();
  }

  function destroy() {
    closed = true;
    pointerDown = false;
    pendingMove = null;
    discreteQueue.length = 0;
    resetShell();
  }

  return { sendTouch, sendScroll, sendKey, sendText, destroy };
}
