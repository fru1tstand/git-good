#!/usr/bin/env node
/**
 * Zero-dependency headless PNG annotation and cross-view stitching CLI.
 *
 * Usage:
 *   node tools/scripts/annotate-snap.mjs --in <png> --out <png> [--tree <json>]
 *     [--box "<x,y,w,h>[|<label>][|<color>]"] [--tag "<testTag>[|<label>][|<color>]"]
 *     [--arrow "<x1,y1,x2,y2>[|<label>][|<color>]"] [--title "<text>"]
 *   node tools/scripts/annotate-snap.mjs --side-by-side --in <png1> [--label <t1>]
 *     --in <png2> [--label <t2>] ... --out <png> [--title "<text>"]
 *   node tools/scripts/annotate-snap.mjs --copy --in <png1> [--in <png2> ...] --out-dir <dir>
 */

import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { fileURLToPath } from 'node:url';

const PNG_SIG = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);

export const COLORS = {
  amber: [245, 158, 11],
  cyan: [56, 189, 248],
  violet: [192, 132, 252],
  emerald: [16, 185, 129],
  coral: [248, 113, 113],
};

const BG_CANVAS = [11, 14, 20, 255];      // #0B0E14
const BG_HEADER = [19, 24, 34, 255];      // #131822
const BORDER_HEADER = [31, 41, 55, 255];  // #1F2937
const INK_LIGHT = [248, 250, 252, 255];   // #F8FAFC
const INK_DARK = [11, 14, 20, 255];       // #0B0E14

// 5x7 bitmap glyphs (5 bits wide, 7 rows; bit 4 = leftmost pixel)
const FONT_5X7 = {
  ' ': [0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00],
  'A': [0x0e, 0x11, 0x11, 0x1f, 0x11, 0x11, 0x11],
  'B': [0x1e, 0x11, 0x11, 0x1e, 0x11, 0x11, 0x1e],
  'C': [0x0e, 0x11, 0x10, 0x10, 0x10, 0x11, 0x0e],
  'D': [0x1c, 0x12, 0x11, 0x11, 0x11, 0x12, 0x1c],
  'E': [0x1f, 0x10, 0x10, 0x1e, 0x10, 0x10, 0x1f],
  'F': [0x1f, 0x10, 0x10, 0x1e, 0x10, 0x10, 0x10],
  'G': [0x0e, 0x11, 0x10, 0x17, 0x11, 0x11, 0x0f],
  'H': [0x11, 0x11, 0x11, 0x1f, 0x11, 0x11, 0x11],
  'I': [0x0e, 0x04, 0x04, 0x04, 0x04, 0x04, 0x0e],
  'J': [0x07, 0x02, 0x02, 0x02, 0x02, 0x12, 0x0c],
  'K': [0x11, 0x12, 0x14, 0x18, 0x14, 0x12, 0x11],
  'L': [0x10, 0x10, 0x10, 0x10, 0x10, 0x10, 0x1f],
  'M': [0x11, 0x1b, 0x15, 0x15, 0x11, 0x11, 0x11],
  'N': [0x11, 0x19, 0x15, 0x13, 0x11, 0x11, 0x11],
  'O': [0x0e, 0x11, 0x11, 0x11, 0x11, 0x11, 0x0e],
  'P': [0x1e, 0x11, 0x11, 0x1e, 0x10, 0x10, 0x10],
  'Q': [0x0e, 0x11, 0x11, 0x11, 0x15, 0x12, 0x0d],
  'R': [0x1e, 0x11, 0x11, 0x1e, 0x14, 0x12, 0x11],
  'S': [0x0f, 0x10, 0x10, 0x0e, 0x01, 0x01, 0x1e],
  'T': [0x1f, 0x04, 0x04, 0x04, 0x04, 0x04, 0x04],
  'U': [0x11, 0x11, 0x11, 0x11, 0x11, 0x11, 0x0e],
  'V': [0x11, 0x11, 0x11, 0x11, 0x11, 0x0a, 0x04],
  'W': [0x11, 0x11, 0x11, 0x15, 0x15, 0x1b, 0x11],
  'X': [0x11, 0x11, 0x0a, 0x04, 0x0a, 0x11, 0x11],
  'Y': [0x11, 0x11, 0x0a, 0x04, 0x04, 0x04, 0x04],
  'Z': [0x1f, 0x01, 0x02, 0x04, 0x08, 0x10, 0x1f],
  '0': [0x0e, 0x11, 0x13, 0x15, 0x19, 0x11, 0x0e],
  '1': [0x04, 0x0c, 0x04, 0x04, 0x04, 0x04, 0x0e],
  '2': [0x0e, 0x11, 0x01, 0x02, 0x04, 0x08, 0x1f],
  '3': [0x1e, 0x01, 0x01, 0x0e, 0x01, 0x01, 0x1e],
  '4': [0x02, 0x06, 0x0a, 0x12, 0x1f, 0x02, 0x02],
  '5': [0x1f, 0x10, 0x1e, 0x01, 0x01, 0x11, 0x0e],
  '6': [0x06, 0x08, 0x10, 0x1e, 0x11, 0x11, 0x0e],
  '7': [0x1f, 0x01, 0x02, 0x04, 0x08, 0x08, 0x08],
  '8': [0x0e, 0x11, 0x11, 0x0e, 0x11, 0x11, 0x0e],
  '9': [0x0e, 0x11, 0x11, 0x0f, 0x01, 0x02, 0x0c],
  '#': [0x0a, 0x0a, 0x1f, 0x0a, 0x1f, 0x0a, 0x0a],
  ':': [0x00, 0x04, 0x04, 0x00, 0x04, 0x04, 0x00],
  '+': [0x00, 0x04, 0x04, 0x1f, 0x04, 0x04, 0x00],
  '-': [0x00, 0x00, 0x00, 0x1f, 0x00, 0x00, 0x00],
  '.': [0x00, 0x00, 0x00, 0x00, 0x00, 0x0c, 0x0c],
  '/': [0x01, 0x02, 0x02, 0x04, 0x08, 0x08, 0x10],
  '(': [0x02, 0x04, 0x08, 0x08, 0x08, 0x04, 0x02],
  ')': [0x08, 0x04, 0x02, 0x02, 0x02, 0x04, 0x08],
  '%': [0x19, 0x19, 0x02, 0x04, 0x08, 0x13, 0x13],
  '_': [0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x1f],
};

const CRC_TABLE = (() => {
  const table = new Uint32Array(256);
  for (let n = 0; n < 256; n += 1) {
    let c = n;
    for (let k = 0; k < 8; k += 1) {
      c = (c & 1) ? (0xedb88320 ^ (c >>> 1)) : (c >>> 1);
    }
    table[n] = c >>> 0;
  }
  return table;
})();

function crc32(buf) {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i += 1) {
    c = CRC_TABLE[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  }
  return (c ^ 0xffffffff) >>> 0;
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

function parseColor(raw) {
  const key = String(raw || 'amber').trim().toLowerCase();
  if (COLORS[key]) return COLORS[key];
  const hex = /^#([0-9a-f]{6})$/i.exec(key);
  if (hex) {
    const n = Number.parseInt(hex[1], 16);
    return [(n >> 16) & 0xff, (n >> 8) & 0xff, n & 0xff];
  }
  throw new Error(`Unknown color '${raw}'. Expected one of: ${Object.keys(COLORS).join(', ')} or #RRGGBB.`);
}

function parseBoxSpec(raw) {
  const parts = String(raw).split('|');
  const coords = parts[0].split(',').map((s) => Number.parseInt(s.trim(), 10));
  if (coords.length !== 4 || coords.some((n) => !Number.isFinite(n))) {
    throw new Error(`Invalid --box spec '${raw}'. Expected "<x,y,w,h>[|<label>][|<color>]".`);
  }
  return { x: coords[0], y: coords[1], w: coords[2], h: coords[3], label: (parts[1] || '').trim(), color: (parts[2] || 'amber').trim() };
}

function parseTagSpec(raw) {
  const parts = String(raw).split('|');
  const tag = (parts[0] || '').trim();
  if (!tag) throw new Error(`Invalid --tag spec '${raw}'. Expected "<testTag>[|<label>][|<color>]".`);
  return { tag, label: (parts[1] || '').trim(), color: (parts[2] || 'amber').trim() };
}

function parseArrowSpec(raw) {
  const parts = String(raw).split('|');
  const coords = parts[0].split(',').map((s) => Number.parseInt(s.trim(), 10));
  if (coords.length !== 4 || coords.some((n) => !Number.isFinite(n))) {
    throw new Error(`Invalid --arrow spec '${raw}'. Expected "<x1,y1,x2,y2>[|<label>][|<color>]".`);
  }
  return { x1: coords[0], y1: coords[1], x2: coords[2], y2: coords[3], label: (parts[1] || '').trim(), color: (parts[2] || 'amber').trim() };
}

export function parseArgs(argv) {
  const opts = {
    inputs: [],
    labels: [],
    out: '',
    outDir: '',
    tree: '',
    boxes: [],
    tags: [],
    arrows: [],
    title: '',
    sideBySide: false,
    copy: false,
    help: false,
  };
  for (let i = 0; i < argv.length; i += 1) {
    const a = argv[i];
    if (a === '--help' || a === '-h') opts.help = true;
    else if (a === '--side-by-side') opts.sideBySide = true;
    else if (a === '--copy') opts.copy = true;
    else if (a === '--in') opts.inputs.push(argv[++i] || '');
    else if (a.startsWith('--in=')) opts.inputs.push(a.slice('--in='.length));
    else if (a === '--label') opts.labels.push(argv[++i] ?? '');
    else if (a.startsWith('--label=')) opts.labels.push(a.slice('--label='.length));
    else if (a === '--out') opts.out = argv[++i] || '';
    else if (a.startsWith('--out=')) opts.out = a.slice('--out='.length);
    else if (a === '--out-dir') opts.outDir = argv[++i] || '';
    else if (a.startsWith('--out-dir=')) opts.outDir = a.slice('--out-dir='.length);
    else if (a === '--tree') opts.tree = argv[++i] || '';
    else if (a.startsWith('--tree=')) opts.tree = a.slice('--tree='.length);
    else if (a === '--box') opts.boxes.push(parseBoxSpec(argv[++i] || ''));
    else if (a.startsWith('--box=')) opts.boxes.push(parseBoxSpec(a.slice('--box='.length)));
    else if (a === '--tag') opts.tags.push(parseTagSpec(argv[++i] || ''));
    else if (a.startsWith('--tag=')) opts.tags.push(parseTagSpec(a.slice('--tag='.length)));
    else if (a === '--arrow') opts.arrows.push(parseArrowSpec(argv[++i] || ''));
    else if (a.startsWith('--arrow=')) opts.arrows.push(parseArrowSpec(a.slice('--arrow='.length)));
    else if (a === '--title') opts.title = argv[++i] ?? '';
    else if (a.startsWith('--title=')) opts.title = a.slice('--title='.length);
    else throw new Error(`Unknown option: ${a}`);
  }
  return opts;
}

function paethPredictor(a, b, c) {
  const p = a + b - c;
  const pa = Math.abs(p - a);
  const pb = Math.abs(p - b);
  const pc = Math.abs(p - c);
  if (pa <= pb && pa <= pc) return a;
  if (pb <= pc) return b;
  return c;
}

export function decodePng(buffer) {
  const buf = Buffer.isBuffer(buffer) ? buffer : Buffer.from(buffer);
  if (buf.length < 8 || !buf.subarray(0, 8).equals(PNG_SIG)) {
    throw new Error('Invalid PNG signature.');
  }
  let offset = 8;
  let ihdr = null;
  const idatChunks = [];
  let sawIend = false;

  while (offset + 12 <= buf.length) {
    const length = buf.readUInt32BE(offset);
    const type = buf.subarray(offset + 4, offset + 8).toString('ascii');
    const dataStart = offset + 8;
    const dataEnd = dataStart + length;
    if (dataEnd + 4 > buf.length) {
      throw new Error(`Truncated PNG chunk '${type}'.`);
    }
    const chunkData = buf.subarray(dataStart, dataEnd);
    if (type === 'IHDR') {
      if (length !== 13) throw new Error('Invalid IHDR length.');
      ihdr = {
        width: chunkData.readUInt32BE(0),
        height: chunkData.readUInt32BE(4),
        bitDepth: chunkData[8],
        colorType: chunkData[9],
        compression: chunkData[10],
        filter: chunkData[11],
        interlace: chunkData[12],
      };
    } else if (type === 'IDAT') {
      idatChunks.push(chunkData);
    } else if (type === 'IEND') {
      sawIend = true;
      break;
    }
    offset = dataEnd + 4;
  }

  if (!ihdr || !sawIend || idatChunks.length === 0) {
    throw new Error('Malformed PNG: missing IHDR, IDAT, or IEND chunk.');
  }
  if (ihdr.bitDepth !== 8 || (ihdr.colorType !== 2 && ihdr.colorType !== 6)) {
    throw new Error(`Unsupported PNG format (bitDepth=${ihdr.bitDepth}, colorType=${ihdr.colorType}); expected 8-bit RGB or RGBA.`);
  }
  if (ihdr.compression !== 0 || ihdr.filter !== 0 || ihdr.interlace !== 0) {
    throw new Error('Unsupported PNG compression, filter method, or interlacing.');
  }

  const { width, height, colorType } = ihdr;
  const bpp = colorType === 6 ? 4 : 3;
  const stride = width * bpp;
  const inflated = zlib.inflateSync(Buffer.concat(idatChunks));
  const expectedBytes = (stride + 1) * height;
  if (inflated.length < expectedBytes) {
    throw new Error(`Decompressed PNG data truncated (${inflated.length} < ${expectedBytes}).`);
  }

  const rawPixels = new Uint8Array(width * height * bpp);
  for (let y = 0; y < height; y += 1) {
    const rowStart = y * (stride + 1);
    const filterType = inflated[rowStart];
    const dstRow = y * stride;
    const prevRow = (y - 1) * stride;
    for (let x = 0; x < stride; x += 1) {
      const rawByte = inflated[rowStart + 1 + x];
      const a = x >= bpp ? rawPixels[dstRow + x - bpp] : 0;
      const b = y > 0 ? rawPixels[prevRow + x] : 0;
      const c = (x >= bpp && y > 0) ? rawPixels[prevRow + x - bpp] : 0;
      let val;
      if (filterType === 0) val = rawByte;
      else if (filterType === 1) val = (rawByte + a) & 0xff;
      else if (filterType === 2) val = (rawByte + b) & 0xff;
      else if (filterType === 3) val = (rawByte + ((a + b) >> 1)) & 0xff;
      else if (filterType === 4) val = (rawByte + paethPredictor(a, b, c)) & 0xff;
      else throw new Error(`Unsupported PNG scanline filter type: ${filterType}`);
      rawPixels[dstRow + x] = val;
    }
  }

  if (bpp === 4) return { width, height, data: rawPixels };
  const rgba = new Uint8Array(width * height * 4);
  for (let i = 0, j = 0; i < rawPixels.length; i += 3, j += 4) {
    rgba[j] = rawPixels[i];
    rgba[j + 1] = rawPixels[i + 1];
    rgba[j + 2] = rawPixels[i + 2];
    rgba[j + 3] = 255;
  }
  return { width, height, data: rgba };
}

function makeChunk(type, payload) {
  const typeBuf = Buffer.from(type, 'ascii');
  const lenBuf = Buffer.allocUnsafe(4);
  lenBuf.writeUInt32BE(payload.length, 0);
  const crcInput = Buffer.concat([typeBuf, payload]);
  const crcBuf = Buffer.allocUnsafe(4);
  crcBuf.writeUInt32BE(crc32(crcInput) >>> 0, 0);
  return Buffer.concat([lenBuf, typeBuf, payload, crcBuf]);
}

export function encodePng({ width, height, data }) {
  if (!Number.isInteger(width) || width <= 0 || !Number.isInteger(height) || height <= 0) {
    throw new Error(`Invalid image dimensions: ${width}x${height}`);
  }
  const stride = width * 4;
  if (!data || data.length < stride * height) {
    throw new Error('RGBA buffer length smaller than width * height * 4.');
  }
  const ihdr = Buffer.allocUnsafe(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8;  // bit depth
  ihdr[9] = 6;  // RGBA
  ihdr[10] = 0; // compression
  ihdr[11] = 0; // filter
  ihdr[12] = 0; // interlace

  const scanlines = Buffer.allocUnsafe((stride + 1) * height);
  for (let y = 0; y < height; y += 1) {
    const dst = y * (stride + 1);
    const src = y * stride;
    scanlines[dst] = 0; // Filter None
    Buffer.from(data.buffer, data.byteOffset + src, stride).copy(scanlines, dst + 1);
  }
  const compressed = zlib.deflateSync(scanlines);
  return Buffer.concat([
    PNG_SIG,
    makeChunk('IHDR', ihdr),
    makeChunk('IDAT', compressed),
    makeChunk('IEND', Buffer.alloc(0)),
  ]);
}

function extractBounds(node) {
  const candidates = [node.bounds, node.rect, node.frame, node.boundsInRoot, node.boundsInWindow];
  for (const b of candidates) {
    if (!b) continue;
    if (typeof b === 'string') {
      const m = /^\[\s*(-?\d+)\s*,\s*(-?\d+)\s*\]\[\s*(-?\d+)\s*,\s*(-?\d+)\s*\]$/.exec(b.trim());
      if (m) {
        const l = Number(m[1]);
        const t = Number(m[2]);
        const r = Number(m[3]);
        const bot = Number(m[4]);
        return { x: l, y: t, w: r - l, h: bot - t };
      }
    } else if (typeof b === 'object') {
      if (Number.isFinite(b.left) && Number.isFinite(b.top) && Number.isFinite(b.right) && Number.isFinite(b.bottom)) {
        return { x: Math.round(b.left), y: Math.round(b.top), w: Math.round(b.right - b.left), h: Math.round(b.bottom - b.top) };
      }
      const wVal = Number.isFinite(b.width) ? b.width : b.w;
      const hVal = Number.isFinite(b.height) ? b.height : b.h;
      if (Number.isFinite(b.x) && Number.isFinite(b.y) && Number.isFinite(wVal) && Number.isFinite(hVal)) {
        return { x: Math.round(b.x), y: Math.round(b.y), w: Math.round(wVal), h: Math.round(hVal) };
      }
    }
  }
  return null;
}

function nodeMatchesTag(node, target) {
  const rawTags = [
    node.testTag,
    node.tag,
    node.semantics?.testTag,
    node.properties?.TestTag,
    node.properties?.testTag,
    node.resourceId,
    node['resource-id'],
  ];
  for (const raw of rawTags) {
    if (typeof raw !== 'string' || !raw) continue;
    const stripped = raw.replace(/^me\.fru1t\.gitgood:id\//, '');
    if (raw === target || stripped === target) return true;
  }
  return false;
}

export function findTagBoundsInTree(treeObj, testTag) {
  if (!treeObj || !testTag) return null;
  const target = String(testTag).replace(/^me\.fru1t\.gitgood:id\//, '');

  function visit(node) {
    if (!node || typeof node !== 'object') return null;
    if (Array.isArray(node)) {
      for (const item of node) {
        const hit = visit(item);
        if (hit) return hit;
      }
      return null;
    }
    if (nodeMatchesTag(node, target)) {
      const b = extractBounds(node);
      if (b && b.w > 0 && b.h > 0) return b;
    }
    for (const key of ['children', 'nodes', 'components', 'roots']) {
      if (Array.isArray(node[key])) {
        const hit = visit(node[key]);
        if (hit) return hit;
      }
    }
    if (node.root && typeof node.root === 'object') {
      const hit = visit(node.root);
      if (hit) return hit;
    }
    return null;
  }

  return visit(treeObj);
}

function createCanvas(width, height, fill = BG_CANVAS) {
  const data = new Uint8Array(width * height * 4);
  for (let i = 0; i < data.length; i += 4) {
    data[i] = fill[0];
    data[i + 1] = fill[1];
    data[i + 2] = fill[2];
    data[i + 3] = fill[3] ?? 255;
  }
  return { width, height, data };
}

function blendPixel(canvas, x, y, r, g, b, alpha = 1) {
  if (x < 0 || y < 0 || x >= canvas.width || y >= canvas.height) return;
  const idx = (y * canvas.width + x) * 4;
  if (alpha >= 1) {
    canvas.data[idx] = r;
    canvas.data[idx + 1] = g;
    canvas.data[idx + 2] = b;
    canvas.data[idx + 3] = 255;
    return;
  }
  const inv = 1 - alpha;
  canvas.data[idx] = Math.round(canvas.data[idx] * inv + r * alpha);
  canvas.data[idx + 1] = Math.round(canvas.data[idx + 1] * inv + g * alpha);
  canvas.data[idx + 2] = Math.round(canvas.data[idx + 2] * inv + b * alpha);
  canvas.data[idx + 3] = 255;
}

function fillRect(canvas, x, y, w, h, rgb, alpha = 1) {
  const x0 = Math.max(0, Math.floor(x));
  const y0 = Math.max(0, Math.floor(y));
  const x1 = Math.min(canvas.width, Math.ceil(x + w));
  const y1 = Math.min(canvas.height, Math.ceil(y + h));
  for (let py = y0; py < y1; py += 1) {
    for (let px = x0; px < x1; px += 1) {
      blendPixel(canvas, px, py, rgb[0], rgb[1], rgb[2], alpha);
    }
  }
}

function strokeRect(canvas, x, y, w, h, rgb, thickness = 3) {
  if (w <= 0 || h <= 0) return;
  fillRect(canvas, x, y, w, thickness, rgb, 1);
  fillRect(canvas, x, y + h - thickness, w, thickness, rgb, 1);
  fillRect(canvas, x, y, thickness, h, rgb, 1);
  fillRect(canvas, x + w - thickness, y, thickness, h, rgb, 1);
}

function drawText(canvas, text, x, y, scale, rgb) {
  const str = String(text || '').toUpperCase();
  const s = Math.max(1, Math.floor(scale));
  let cursorX = Math.floor(x);
  const startY = Math.floor(y);
  for (let i = 0; i < str.length; i += 1) {
    const glyph = FONT_5X7[str[i]] || FONT_5X7[' '];
    for (let row = 0; row < 7; row += 1) {
      const bits = glyph[row];
      for (let col = 0; col < 5; col += 1) {
        if ((bits & (1 << (4 - col))) !== 0) {
          fillRect(canvas, cursorX + col * s, startY + row * s, s, s, rgb, 1);
        }
      }
    }
    cursorX += 6 * s;
  }
}

function measureText(text, scale) {
  const str = String(text || '');
  if (!str.length) return { w: 0, h: 0 };
  const s = Math.max(1, Math.floor(scale));
  return { w: (str.length * 6 - 1) * s, h: 7 * s };
}

function drawPill(canvas, text, desiredX, desiredY, scale, bgRgb, fgRgb = INK_DARK) {
  if (!text) return;
  const s = Math.max(1, Math.floor(scale));
  const padX = Math.max(4, s * 3);
  const padY = Math.max(3, s * 2);
  const { w: textW, h: textH } = measureText(text, s);
  const pillW = textW + padX * 2;
  const pillH = textH + padY * 2;
  const maxPx = Math.max(0, canvas.width - pillW);
  const maxPy = Math.max(0, canvas.height - pillH);
  const px = Math.max(0, Math.min(maxPx, Math.round(desiredX)));
  const py = Math.max(0, Math.min(maxPy, Math.round(desiredY)));
  fillRect(canvas, px, py, pillW, pillH, bgRgb, 0.94);
  drawText(canvas, text, px + padX, py + padY, s, fgRgb);
}

function drawThickLine(canvas, x1, y1, x2, y2, rgb, radius = 1) {
  let x = Math.round(x1);
  let y = Math.round(y1);
  const tx = Math.round(x2);
  const ty = Math.round(y2);
  const dx = Math.abs(tx - x);
  const sx = x < tx ? 1 : -1;
  const dy = -Math.abs(ty - y);
  const sy = y < ty ? 1 : -1;
  let err = dx + dy;
  for (;;) {
    fillRect(canvas, x - radius, y - radius, radius * 2 + 1, radius * 2 + 1, rgb, 1);
    if (x === tx && y === ty) break;
    const e2 = 2 * err;
    if (e2 >= dy) { err += dy; x += sx; }
    if (e2 <= dx) { err += dx; y += sy; }
  }
}

function drawArrow(canvas, arrow, rgb, scale) {
  const { x1, y1, x2, y2, label } = arrow;
  drawThickLine(canvas, x1, y1, x2, y2, rgb, Math.max(1, Math.floor(scale / 2)));
  const angle = Math.atan2(y2 - y1, x2 - x1);
  const headLen = Math.max(10, 6 * scale);
  const spread = Math.PI / 6;
  const lx = x2 - headLen * Math.cos(angle - spread);
  const ly = y2 - headLen * Math.sin(angle - spread);
  const rx = x2 - headLen * Math.cos(angle + spread);
  const ry = y2 - headLen * Math.sin(angle + spread);
  // Rasterize filled arrowhead triangle by bounding box barycentric test
  const minX = Math.max(0, Math.floor(Math.min(x2, lx, rx)));
  const maxX = Math.min(canvas.width - 1, Math.ceil(Math.max(x2, lx, rx)));
  const minY = Math.max(0, Math.floor(Math.min(y2, ly, ry)));
  const maxY = Math.min(canvas.height - 1, Math.ceil(Math.max(y2, ly, ry)));
  const area = (lx - x2) * (ry - y2) - (rx - x2) * (ly - y2);
  if (Math.abs(area) > 0.01) {
    for (let py = minY; py <= maxY; py += 1) {
      for (let px = minX; px <= maxX; px += 1) {
        const w1 = ((lx - px) * (ry - py) - (rx - px) * (ly - py)) / area;
        const w2 = ((rx - px) * (y2 - py) - (x2 - px) * (ry - py)) / area;
        const w3 = 1 - w1 - w2;
        if (w1 >= 0 && w2 >= 0 && w3 >= 0) {
          blendPixel(canvas, px, py, rgb[0], rgb[1], rgb[2], 1);
        }
      }
    }
  }
  if (label) {
    drawPill(canvas, label, (x1 + x2) / 2, (y1 + y2) / 2 - 12, scale, rgb, INK_DARK);
  }
}

function copyImageInto(dst, src, offsetX, offsetY) {
  for (let y = 0; y < src.height; y += 1) {
    const dy = offsetY + y;
    if (dy < 0 || dy >= dst.height) continue;
    for (let x = 0; x < src.width; x += 1) {
      const dx = offsetX + x;
      if (dx < 0 || dx >= dst.width) continue;
      const si = (y * src.width + x) * 4;
      const di = (dy * dst.width + dx) * 4;
      dst.data[di] = src.data[si];
      dst.data[di + 1] = src.data[si + 1];
      dst.data[di + 2] = src.data[si + 2];
      dst.data[di + 3] = src.data[si + 3];
    }
  }
}

function drawTitleBanner(canvas, title, titleBarHeight, scale) {
  fillRect(canvas, 0, 0, canvas.width, titleBarHeight, BG_HEADER, 1);
  fillRect(canvas, 0, titleBarHeight - 2, canvas.width, 2, BORDER_HEADER, 1);
  const titleScale = Math.max(1, Math.min(scale, Math.floor((titleBarHeight - 12) / 7)));
  const { h } = measureText(title, titleScale);
  drawText(canvas, title, 12, Math.max(4, Math.floor((titleBarHeight - h) / 2)), titleScale, INK_LIGHT);
}

export function annotateImage(img, { boxes = [], arrows = [], title = '', fontScale } = {}) {
  const titleBarHeight = title ? 44 : 0;
  const outWidth = img.width;
  const outHeight = img.height + titleBarHeight;
  const canvas = createCanvas(outWidth, outHeight, BG_CANVAS);
  copyImageInto(canvas, img, 0, titleBarHeight);

  const scale = fontScale ?? Math.max(1, Math.min(4, Math.round(outWidth / 360)));
  if (title) {
    drawTitleBanner(canvas, title, titleBarHeight, scale);
  }

  for (const rawBox of boxes) {
    const rgb = parseColor(rawBox.color);
    const x0 = Math.max(0, Math.min(outWidth - 1, Math.round(rawBox.x)));
    const y0 = Math.max(0, Math.min(outHeight - 1, Math.round(rawBox.y + titleBarHeight)));
    const x1 = Math.max(x0, Math.min(outWidth, Math.round(rawBox.x + rawBox.w)));
    const y1 = Math.max(y0, Math.min(outHeight, Math.round(rawBox.y + titleBarHeight + rawBox.h)));
    const w = x1 - x0;
    const h = y1 - y0;
    if (w > 0 && h > 0) {
      fillRect(canvas, x0, y0, w, h, rgb, 0.12);
      strokeRect(canvas, x0, y0, w, h, rgb, 3);
    }
    if (rawBox.label) {
      const pillScale = Math.max(1, Math.min(scale, Math.floor(Math.max(16, outWidth - 16) / (rawBox.label.length * 6 + 6))));
      const pillY = y0 - (7 * pillScale + Math.max(3, pillScale * 2) * 2 + 2) >= titleBarHeight
        ? y0 - (7 * pillScale + Math.max(3, pillScale * 2) * 2 + 2)
        : y0 + 2;
      drawPill(canvas, rawBox.label, x0, pillY, pillScale, rgb, INK_DARK);
    }
  }

  for (const rawArrow of arrows) {
    const rgb = parseColor(rawArrow.color);
    drawArrow(
      canvas,
      {
        x1: Math.max(0, Math.min(outWidth - 1, Math.round(rawArrow.x1))),
        y1: Math.max(0, Math.min(outHeight - 1, Math.round(rawArrow.y1 + titleBarHeight))),
        x2: Math.max(0, Math.min(outWidth - 1, Math.round(rawArrow.x2))),
        y2: Math.max(0, Math.min(outHeight - 1, Math.round(rawArrow.y2 + titleBarHeight))),
        label: rawArrow.label,
      },
      rgb,
      scale,
    );
  }

  return canvas;
}

export function stitchSideBySide(images, labels = [], { gap = 16, headerHeight = 36, title = '', fontScale } = {}) {
  if (!Array.isArray(images) || images.length < 2) {
    throw new Error(`stitchSideBySide requires at least 2 images (got ${images?.length ?? 0}).`);
  }
  if (images.length > 5) {
    throw new Error(`stitchSideBySide supports at most 5 images (got ${images.length}).`);
  }

  const titleBarHeight = title ? 44 : 0;
  const totalWidth = images.reduce((acc, im) => acc + im.width, 0) + gap * (images.length - 1);
  const maxImgHeight = Math.max(...images.map((im) => im.height));
  const totalHeight = titleBarHeight + headerHeight + maxImgHeight;
  const canvas = createCanvas(totalWidth, totalHeight, BG_CANVAS);

  const avgWidth = Math.round(totalWidth / images.length);
  const scale = fontScale ?? Math.max(1, Math.min(3, Math.round(avgWidth / 280)));
  if (title) {
    drawTitleBanner(canvas, title, titleBarHeight, scale);
  }

  let cursorX = 0;
  for (let i = 0; i < images.length; i += 1) {
    const im = images[i];
    fillRect(canvas, cursorX, titleBarHeight, im.width, headerHeight, BG_HEADER, 1);
    fillRect(canvas, cursorX, titleBarHeight + headerHeight - 2, im.width, 2, BORDER_HEADER, 1);
    const lbl = labels[i] || '';
    if (lbl) {
      const labelScale = Math.max(1, Math.min(scale, Math.floor((headerHeight - 10) / 7)));
      const { h } = measureText(lbl, labelScale);
      drawText(canvas, lbl, cursorX + 10, titleBarHeight + Math.max(4, Math.floor((headerHeight - h) / 2)), labelScale, INK_LIGHT);
    }
    copyImageInto(canvas, im, cursorX, titleBarHeight + headerHeight);
    cursorX += im.width + gap;
  }

  return canvas;
}

export function copyFilesToDir(inputs, outDir) {
  if (!Array.isArray(inputs) || inputs.length === 0) {
    throw new Error('At least one --in <path> is required for --copy.');
  }
  if (!outDir || !String(outDir).trim()) {
    throw new Error('Missing required --out-dir <dir> for --copy.');
  }
  const resolvedInputs = inputs.map((p) => {
    if (!p || !String(p).trim()) throw new Error('Empty --in path.');
    const full = path.resolve(p);
    if (!fs.existsSync(full)) throw new Error(`Input file not found: ${full}`);
    return full;
  });
  const outFullDir = path.resolve(outDir);
  fs.mkdirSync(outFullDir, { recursive: true });
  const used = new Set();
  const norm = (name) => (process.platform === 'win32' ? name.toLowerCase() : name);
  const copied = [];
  for (const src of resolvedInputs) {
    const { name, ext } = path.parse(src);
    let candidate = `${name}${ext}`;
    let suffix = 2;
    while (used.has(norm(candidate))) {
      candidate = `${name}_${suffix}${ext}`;
      suffix += 1;
    }
    used.add(norm(candidate));
    const dest = path.join(outFullDir, candidate);
    fs.copyFileSync(src, dest);
    copied.push(dest);
  }
  return copied;
}

function main() {
  const opts = parseArgs(process.argv.slice(2));
  if (opts.help) {
    console.log(
      'Usage:\n' +
      '  node tools/scripts/annotate-snap.mjs --in <png> --out <png> [--tree <json>]\n' +
      '    [--box "<x,y,w,h>[|<label>][|<color>]"] [--tag "<testTag>[|<label>][|<color>]"]\n' +
      '    [--arrow "<x1,y1,x2,y2>[|<label>][|<color>]"] [--title "<text>"]\n' +
      '  node tools/scripts/annotate-snap.mjs --side-by-side --in <png1> [--label <t1>]\n' +
      '    --in <png2> [--label <t2>] ... --out <png> [--title "<text>"]\n' +
      '  node tools/scripts/annotate-snap.mjs --copy --in <png1> [--in <png2> ...] --out-dir <dir>',
    );
    return;
  }
  if (opts.copy) {
    if (opts.inputs.length === 0) throw new Error('Missing required --in <path> for --copy.');
    if (!opts.outDir) throw new Error('Missing required --out-dir <dir> for --copy.');
    let copied;
    try {
      copied = copyFilesToDir(opts.inputs, opts.outDir);
    } catch (err) {
      if (err?.code === 'EPERM' || err?.code === 'EACCES') {
        process.stderr.write(
          '[annotate-snap] Hint: Output path failed inside the terminal sandbox; retry the exact same command with BypassSandbox: true.\n',
        );
      }
      throw err;
    }
    console.log(`[annotate-snap] Copied ${copied.length} file(s): ${copied.join(', ')}`);
    return;
  }
  if (!opts.out) throw new Error('Missing required --out <pngPath>.');
  if (opts.inputs.length === 0) throw new Error('Missing required --in <pngPath>.');

  const resolvedInputs = opts.inputs.map((p) => path.resolve(p));
  const images = resolvedInputs.map((p) => decodePng(fs.readFileSync(p)));

  const resolvedBoxes = [...opts.boxes];
  if (opts.tags.length > 0) {
    if (!opts.tree) throw new Error('--tree <component-tree.json> is required when using --tag.');
    const treeObj = JSON.parse(fs.readFileSync(path.resolve(opts.tree), 'utf8'));
    for (const tagSpec of opts.tags) {
      const bounds = findTagBoundsInTree(treeObj, tagSpec.tag);
      if (!bounds) throw new Error(`testTag '${tagSpec.tag}' not found (or zero-size) in ${opts.tree}.`);
      resolvedBoxes.push({ ...bounds, label: tagSpec.label || tagSpec.tag, color: tagSpec.color });
    }
  }

  let outputImg;
  if (opts.sideBySide) {
    outputImg = stitchSideBySide(images, opts.labels, { title: opts.title });
    if (resolvedBoxes.length > 0 || opts.arrows.length > 0) {
      outputImg = annotateImage(outputImg, { boxes: resolvedBoxes, arrows: opts.arrows, title: '' });
    }
  } else {
    if (images.length !== 1) {
      throw new Error(`Expected exactly 1 --in PNG without --side-by-side (got ${images.length}).`);
    }
    outputImg = annotateImage(images[0], { boxes: resolvedBoxes, arrows: opts.arrows, title: opts.title });
  }

  const outFull = path.resolve(opts.out);
  const pngBuffer = encodePng(outputImg);
  try {
    fs.mkdirSync(path.dirname(outFull), { recursive: true });
    fs.writeFileSync(outFull, pngBuffer);
  } catch (err) {
    if (err?.code === 'EPERM' || err?.code === 'EACCES') {
      process.stderr.write(
        '[annotate-snap] Hint: Output path failed inside the terminal sandbox; retry the exact same command with BypassSandbox: true.\n',
      );
    }
    throw err;
  }
  console.log(`[annotate-snap] Wrote ${outFull} (${outputImg.width}x${outputImg.height})`);
}

if (isEntrypoint(import.meta.url)) {
  try {
    main();
  } catch (err) {
    process.stderr.write(`[annotate-snap] Error: ${err?.message || err}\n`);
    process.exit(1);
  }
}
