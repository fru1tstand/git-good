/**
 * Browser & Node-testable H.264 Annex-B -> ISO/IEC 14496-15 AVCC converter,
 * `avcC` DecoderConfigurationRecord builder, and DisplayOrientation transforms.
 */

function toUint8Array(bytes) {
  if (bytes instanceof Uint8Array) return bytes;
  if (bytes instanceof ArrayBuffer) return new Uint8Array(bytes);
  if (ArrayBuffer.isView(bytes)) return new Uint8Array(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  return new Uint8Array(0);
}

function hexByte(n) {
  return (n & 0xff).toString(16).padStart(2, '0');
}

function findNextStartCode(buf, fromIndex = 0) {
  const len = buf.length;
  for (let i = Math.max(0, fromIndex); i < len - 2; i += 1) {
    if (buf[i] === 0 && buf[i + 1] === 0) {
      if (buf[i + 2] === 1) return { index: i, length: 3 };
      if (i + 3 < len && buf[i + 2] === 0 && buf[i + 3] === 1) return { index: i, length: 4 };
    }
  }
  return null;
}

export function extractNalUnits(annexBBytes) {
  const buf = toUint8Array(annexBBytes);
  const nals = [];
  let pos = findNextStartCode(buf, 0);
  while (pos) {
    const nalStart = pos.index + pos.length;
    const next = findNextStartCode(buf, nalStart);
    const nalEnd = next ? next.index : buf.length;
    if (nalStart < nalEnd) {
      const data = buf.subarray(nalStart, nalEnd);
      nals.push({ type: data[0] & 0x1f, data });
    }
    pos = next;
  }
  return nals;
}

export function buildAvcDecoderConfigurationRecord(sps, pps) {
  const spsBytes = toUint8Array(sps);
  const ppsBytes = toUint8Array(pps);
  if (spsBytes.length < 4 || ppsBytes.length < 1) return null;

  const codec = `avc1.${hexByte(spsBytes[1])}${hexByte(spsBytes[2])}${hexByte(spsBytes[3])}`;
  const description = new Uint8Array(11 + spsBytes.length + ppsBytes.length);
  description[0] = 1;
  description[1] = spsBytes[1];
  description[2] = spsBytes[2];
  description[3] = spsBytes[3];
  description[4] = 0xff;
  description[5] = 0xe1;
  description[6] = (spsBytes.length >> 8) & 0xff;
  description[7] = spsBytes.length & 0xff;
  description.set(spsBytes, 8);
  const ppsOffset = 8 + spsBytes.length;
  description[ppsOffset] = 1;
  description[ppsOffset + 1] = (ppsBytes.length >> 8) & 0xff;
  description[ppsOffset + 2] = ppsBytes.length & 0xff;
  description.set(ppsBytes, ppsOffset + 3);

  const key = `${Array.from(spsBytes, hexByte).join('')}:${Array.from(ppsBytes, hexByte).join('')}`;
  return { codec, description, key };
}

export function convertAnnexBToAvcc(annexBBytes) {
  const nals = extractNalUnits(annexBBytes);
  let sps = null;
  let pps = null;
  let isKey = false;
  const videoNals = [];
  let totalBytes = 0;

  for (const { type, data } of nals) {
    if (type === 7) {
      sps = data;
      continue;
    }
    if (type === 8) {
      pps = data;
      continue;
    }
    if (type === 5) isKey = true;
    videoNals.push(data);
    totalBytes += 4 + data.length;
  }

  const avccData = new Uint8Array(totalBytes);
  let offset = 0;
  for (const nal of videoNals) {
    const len = nal.length;
    avccData[offset] = (len >>> 24) & 0xff;
    avccData[offset + 1] = (len >>> 16) & 0xff;
    avccData[offset + 2] = (len >>> 8) & 0xff;
    avccData[offset + 3] = len & 0xff;
    avccData.set(nal, offset + 4);
    offset += 4 + len;
  }

  return { avccData, isKey, sps, pps };
}

export function computeOrientedDimensions(width, height, correction = 0) {
  const quadrant = ((Math.trunc(correction || 0) % 4) + 4) % 4;
  const w = Math.max(0, Math.trunc(width || 0));
  const h = Math.max(0, Math.trunc(height || 0));
  return quadrant % 2 !== 0 ? { width: h, height: w, quadrant } : { width: w, height: h, quadrant };
}

export function drawOrientedFrame(ctx2d, frame, frameW, frameH, correction = 0) {
  const { width: canvasW, height: canvasH, quadrant } = computeOrientedDimensions(frameW, frameH, correction);
  if (quadrant === 0) {
    ctx2d.drawImage(frame, 0, 0, frameW, frameH);
    return;
  }
  ctx2d.save();
  if (quadrant === 1) {
    ctx2d.translate(canvasW, 0);
    ctx2d.rotate(Math.PI / 2);
  } else if (quadrant === 2) {
    ctx2d.translate(canvasW, canvasH);
    ctx2d.rotate(Math.PI);
  } else {
    ctx2d.translate(0, canvasH);
    ctx2d.rotate(-Math.PI / 2);
  }
  ctx2d.drawImage(frame, 0, 0, frameW, frameH);
  ctx2d.restore();
}
