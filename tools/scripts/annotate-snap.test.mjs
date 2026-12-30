import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import zlib from 'node:zlib';
import {
  annotateImage,
  COLORS,
  copyFilesToDir,
  decodePng,
  encodePng,
  findTagBoundsInTree,
  parseArgs,
  stitchSideBySide,
} from './annotate-snap.mjs';

const PNG_SIG = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);

function makeTestChunk(type, payload) {
  const typeBuf = Buffer.from(type, 'ascii');
  const lenBuf = Buffer.allocUnsafe(4);
  lenBuf.writeUInt32BE(payload.length, 0);
  const crcBuf = Buffer.allocUnsafe(4);
  crcBuf.writeUInt32BE(0, 0); // decodePng skips non-corrupt chunk bounds cleanly
  return Buffer.concat([lenBuf, typeBuf, payload, crcBuf]);
}

function encodeSyntheticFilteredPng({ width, height, colorType, pixels }) {
  const bpp = colorType === 6 ? 4 : 3;
  const stride = width * bpp;
  const scanlines = Buffer.alloc((stride + 1) * height);

  const paeth = (a, b, c) => {
    const p = a + b - c;
    const pa = Math.abs(p - a);
    const pb = Math.abs(p - b);
    const pc = Math.abs(p - c);
    if (pa <= pb && pa <= pc) return a;
    if (pb <= pc) return b;
    return c;
  };

  for (let y = 0; y < height; y += 1) {
    const filterType = y % 5; // exercise 0=None, 1=Sub, 2=Up, 3=Avg, 4=Paeth
    const rowOut = y * (stride + 1);
    scanlines[rowOut] = filterType;
    const curRow = y * stride;
    const prevRow = (y - 1) * stride;
    for (let x = 0; x < stride; x += 1) {
      const raw = pixels[curRow + x];
      const a = x >= bpp ? pixels[curRow + x - bpp] : 0;
      const b = y > 0 ? pixels[prevRow + x] : 0;
      const c = (x >= bpp && y > 0) ? pixels[prevRow + x - bpp] : 0;
      let encoded;
      if (filterType === 0) encoded = raw;
      else if (filterType === 1) encoded = (raw - a) & 0xff;
      else if (filterType === 2) encoded = (raw - b) & 0xff;
      else if (filterType === 3) encoded = (raw - ((a + b) >> 1)) & 0xff;
      else encoded = (raw - paeth(a, b, c)) & 0xff;
      scanlines[rowOut + 1 + x] = encoded;
    }
  }

  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8;
  ihdr[9] = colorType;
  const compressed = zlib.deflateSync(scanlines);
  const mid = Math.max(1, Math.floor(compressed.length / 2));
  return Buffer.concat([
    PNG_SIG,
    makeTestChunk('IHDR', ihdr),
    makeTestChunk('IDAT', compressed.subarray(0, mid)),
    makeTestChunk('IDAT', compressed.subarray(mid)),
    makeTestChunk('IEND', Buffer.alloc(0)),
  ]);
}

function makeSolidImage(width, height, rgba = [16, 24, 40, 255]) {
  const data = new Uint8Array(width * height * 4);
  for (let i = 0; i < data.length; i += 4) {
    data[i] = rgba[0];
    data[i + 1] = rgba[1];
    data[i + 2] = rgba[2];
    data[i + 3] = rgba[3];
  }
  return { width, height, data };
}

test('encodePng -> decodePng round-trip preserves RGBA pixels and rejects invalid PNG signature', () => {
  const width = 7;
  const height = 5;
  const data = new Uint8Array(width * height * 4);
  for (let i = 0; i < width * height; i += 1) {
    data[i * 4] = (i * 19) & 0xff;
    data[i * 4 + 1] = (i * 37) & 0xff;
    data[i * 4 + 2] = (i * 73) & 0xff;
    data[i * 4 + 3] = i % 2 === 0 ? 255 : 180;
  }

  const encoded = encodePng({ width, height, data });
  const decoded = decodePng(encoded);
  assert.equal(decoded.width, width);
  assert.equal(decoded.height, height);
  assert.deepEqual(Buffer.from(decoded.data), Buffer.from(data));

  assert.throws(() => decodePng(Buffer.from('not-a-png')), /Invalid PNG signature/);
});

test('decodePng concatenates multi-IDAT chunks and unfilters all 5 filter types for RGB and RGBA', () => {
  const width = 6;
  const height = 10; // exercises filters 0..4 twice

  // ColorType 2 (RGB, bpp=3)
  const rgbPixels = new Uint8Array(width * height * 3);
  for (let i = 0; i < rgbPixels.length; i += 1) rgbPixels[i] = (i * 29 + 11) & 0xff;
  const rgbPng = encodeSyntheticFilteredPng({ width, height, colorType: 2, pixels: rgbPixels });
  const decodedRgb = decodePng(rgbPng);
  assert.equal(decodedRgb.width, width);
  assert.equal(decodedRgb.height, height);
  for (let p = 0; p < width * height; p += 1) {
    assert.equal(decodedRgb.data[p * 4], rgbPixels[p * 3]);
    assert.equal(decodedRgb.data[p * 4 + 1], rgbPixels[p * 3 + 1]);
    assert.equal(decodedRgb.data[p * 4 + 2], rgbPixels[p * 3 + 2]);
    assert.equal(decodedRgb.data[p * 4 + 3], 255);
  }

  // ColorType 6 (RGBA, bpp=4)
  const rgbaPixels = new Uint8Array(width * height * 4);
  for (let i = 0; i < rgbaPixels.length; i += 1) rgbaPixels[i] = (i * 41 + 7) & 0xff;
  const rgbaPng = encodeSyntheticFilteredPng({ width, height, colorType: 6, pixels: rgbaPixels });
  const decodedRgba = decodePng(rgbaPng);
  assert.deepEqual(Buffer.from(decodedRgba.data), Buffer.from(rgbaPixels));
});

test('findTagBoundsInTree resolves nested tags, bounds formats, resourceId prefix, and skips zero-size nodes', () => {
  const tree = [
    {
      testTag: 'zero_wrapper',
      bounds: '[0,0][0,0]',
      children: [
        {
          testTag: 'zero_wrapper',
          bounds: { left: 12, top: 24, right: 112, bottom: 84 },
        },
        {
          semantics: { testTag: 'xywh_chip' },
          rect: { x: 40, y: 90, width: 120, height: 32 },
        },
      ],
    },
    {
      properties: { TestTag: 'props_card' },
      frame: '[10,200][310,360]',
      components: [
        {
          resourceId: 'me.fru1t.gitgood:id/start_btn',
          bounds: { left: 20, top: 500, right: 220, bottom: 560 },
        },
      ],
    },
  ];

  assert.deepEqual(findTagBoundsInTree(tree, 'zero_wrapper'), { x: 12, y: 24, w: 100, h: 60 });
  assert.deepEqual(findTagBoundsInTree(tree, 'xywh_chip'), { x: 40, y: 90, w: 120, h: 32 });
  assert.deepEqual(findTagBoundsInTree(tree, 'props_card'), { x: 10, y: 200, w: 300, h: 160 });
  assert.deepEqual(findTagBoundsInTree(tree, 'start_btn'), { x: 20, y: 500, w: 200, h: 60 });
  assert.equal(findTagBoundsInTree(tree, 'nonexistent_tag'), null);
});

test('annotateImage prepends 44px title bar, shifts y coords, clamps out-of-bounds, and handles tiny images', () => {
  const img = makeSolidImage(100, 80, [20, 20, 30, 255]);
  const out = annotateImage(img, {
    title: 'Q1: Header',
    boxes: [{ x: 10, y: 5, w: 30, h: 20, label: 'Q1', color: 'amber' }],
    arrows: [{ x1: -10, y1: 10, x2: 150, y2: 40, color: 'cyan' }],
  });

  assert.equal(out.width, 100);
  assert.equal(out.height, 80 + 44);
  // Box top edge should appear shifted to y = 5 + 44 = 49 (not at y = 5)
  const shiftedIdx = (49 * out.width + 15) * 4;
  assert.equal(out.data[shiftedIdx], COLORS.amber[0]);
  assert.equal(out.data[shiftedIdx + 1], COLORS.amber[1]);
  assert.equal(out.data[shiftedIdx + 2], COLORS.amber[2]);

  // Tiny image with long label must not throw or overflow
  const tiny = makeSolidImage(24, 24);
  const tinyOut = annotateImage(tiny, {
    boxes: [{ x: 2, y: 2, w: 100, h: 100, label: 'LONG_LABEL_Q12', color: 'coral' }],
  });
  assert.equal(tinyOut.width, 24);
  assert.equal(tinyOut.height, 24);
});

test('stitchSideBySide stitches 2-5 images with exact dimensions and rejects >5 inputs', () => {
  const imgs = [
    makeSolidImage(100, 120),
    makeSolidImage(120, 180),
    makeSolidImage(90, 140),
  ];
  const stitched = stitchSideBySide(imgs, ['View A', 'View B', 'View C'], {
    gap: 16,
    headerHeight: 36,
    title: 'Compare',
  });
  assert.equal(stitched.width, 100 + 120 + 90 + 16 * 2);
  assert.equal(stitched.height, 44 + 36 + 180);

  const noTitle = stitchSideBySide(imgs.slice(0, 2), ['A', 'B'], { gap: 10, headerHeight: 30 });
  assert.equal(noTitle.width, 100 + 120 + 10);
  assert.equal(noTitle.height, 30 + 180);

  assert.throws(
    () => stitchSideBySide([imgs[0], imgs[1], imgs[2], imgs[0], imgs[1], imgs[2]], []),
    /at most 5 images/,
  );
  assert.throws(() => stitchSideBySide([imgs[0]], []), /at least 2 images/);
});

test('parseArgs handles Windows C:\\ paths and repeatable --in, --label, --box, --tag, --arrow, --side-by-side', () => {
  const opts = parseArgs([
    '--side-by-side',
    '--in', 'C:\\Users\\Kodlee\\Workspaces\\a.png',
    '--label', 'TodayHub (344dp)',
    '--in', 'C:\\Users\\Kodlee\\Workspaces\\b.png',
    '--label', 'TemplatePicker (390dp)',
    '--tree', 'C:\\temp\\tree.json',
    '--box', '10,20,100,40|Q1 Padding|cyan',
    '--tag', 'today_start_btn|Q2 CTA|emerald',
    '--arrow', '50,50,120,90|Move|violet',
    '--title', 'Q1-Q2 Sibling Check',
    '--out', 'C:\\temp\\out\\stitched.png',
  ]);

  assert.equal(opts.sideBySide, true);
  assert.deepEqual(opts.inputs, [
    'C:\\Users\\Kodlee\\Workspaces\\a.png',
    'C:\\Users\\Kodlee\\Workspaces\\b.png',
  ]);
  assert.deepEqual(opts.labels, ['TodayHub (344dp)', 'TemplatePicker (390dp)']);
  assert.equal(opts.tree, 'C:\\temp\\tree.json');
  assert.equal(opts.out, 'C:\\temp\\out\\stitched.png');
  assert.equal(opts.title, 'Q1-Q2 Sibling Check');
  assert.deepEqual(opts.boxes, [{ x: 10, y: 20, w: 100, h: 40, label: 'Q1 Padding', color: 'cyan' }]);
  assert.deepEqual(opts.tags, [{ tag: 'today_start_btn', label: 'Q2 CTA', color: 'emerald' }]);
  assert.deepEqual(opts.arrows, [{ x1: 50, y1: 50, x2: 120, y2: 90, label: 'Move', color: 'violet' }]);
});

test('parseArgs handles --copy and --out-dir options', () => {
  const opts = parseArgs(['--copy', '--in', 'a.png', '--in', 'b.png', '--out-dir', 'step1-visuals']);
  assert.equal(opts.copy, true);
  assert.deepEqual(opts.inputs, ['a.png', 'b.png']);
  assert.equal(opts.outDir, 'step1-visuals');
});

test('copyFilesToDir creates nested outDir, copies PNGs byte-for-byte, disambiguates collisions, and validates inputs', () => {
  const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-annotate-copy-'));
  try {
    const dirA = path.join(tmpRoot, 'a');
    const dirB = path.join(tmpRoot, 'b');
    fs.mkdirSync(dirA, { recursive: true });
    fs.mkdirSync(dirB, { recursive: true });
    const pngA = encodePng(makeSolidImage(4, 4, [10, 20, 30, 255]));
    const pngB = encodePng(makeSolidImage(4, 4, [40, 50, 60, 255]));
    const file1 = path.join(dirA, 'dup.png');
    const file2 = path.join(dirB, 'dup.png');
    const file3 = path.join(dirA, 'unique.png');
    fs.writeFileSync(file1, pngA);
    fs.writeFileSync(file2, pngB);
    fs.writeFileSync(file3, pngA);

    const outDir = path.join(tmpRoot, 'nested', 'step1-visuals');
    const copied = copyFilesToDir([file1, file2, file3], outDir);
    assert.deepEqual(copied, [
      path.join(outDir, 'dup.png'),
      path.join(outDir, 'dup_2.png'),
      path.join(outDir, 'unique.png'),
    ]);
    assert.deepEqual(fs.readFileSync(copied[0]), pngA);
    assert.deepEqual(fs.readFileSync(copied[1]), pngB);
    assert.deepEqual(fs.readFileSync(copied[2]), pngA);

    assert.throws(() => copyFilesToDir([path.join(dirA, 'missing.png')], outDir), /not found/i);
    assert.throws(() => copyFilesToDir([file1], ''), /--out-dir/);
  } finally {
    fs.rmSync(tmpRoot, { recursive: true, force: true });
  }
});
