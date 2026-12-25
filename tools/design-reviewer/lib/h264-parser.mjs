/**
 * Streaming Annex-B H.264 NAL unit & Access Unit framer for `adb exec-out screenrecord`.
 *
 * Groups SPS/PPS + IDR into self-contained WebCodecs-ready keyframe Access Units and
 * flushes the trailing slice after a short idle window so static frames never stall.
 */

const START_CODE_4 = Buffer.from([0x00, 0x00, 0x00, 0x01]);

function hexByte(n) {
  return (n & 0xff).toString(16).padStart(2, '0');
}

export function extractAvcCodecFromSps(spsBody) {
  if (!Buffer.isBuffer(spsBody) || spsBody.length < 4) return 'avc1.42e01e';
  return `avc1.${hexByte(spsBody[1])}${hexByte(spsBody[2])}${hexByte(spsBody[3])}`;
}

export function findStartCode(buf, fromIndex = 0) {
  const len = buf.length;
  for (let i = Math.max(0, fromIndex); i < len - 2; i += 1) {
    if (buf[i] === 0 && buf[i + 1] === 0) {
      if (buf[i + 2] === 1) return { index: i, length: 3 };
      if (i + 3 < len && buf[i + 2] === 0 && buf[i + 3] === 1) return { index: i, length: 4 };
    }
  }
  return null;
}

export class AnnexBParser {
  constructor({ onFrame, onCodec, onConfig, idleFlushMs = 18 } = {}) {
    this.onFrame = onFrame || (() => {});
    this.onCodec = onCodec || (() => {});
    this.onConfig = onConfig || (() => {});
    this.idleFlushMs = idleFlushMs;
    this.buffer = Buffer.alloc(0);
    this.sps = null;
    this.pps = null;
    this.codec = null;
    this.configData = null;
    this.lastKeyframe = null;
    this.hasKeyframe = false;
    this.idleTimer = null;
  }

  push(chunk) {
    if (!chunk || chunk.length === 0) return;
    const nextBuf = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
    this.buffer = this.buffer.length > 0 ? Buffer.concat([this.buffer, nextBuf]) : nextBuf;
    this._clearIdleTimer();
    this._drainCompleteNals();
    this._scheduleIdleFlush();
  }

  flush() {
    this._clearIdleTimer();
    if (this.buffer.length === 0) return;
    const first = findStartCode(this.buffer, 0);
    if (!first) {
      this.buffer = Buffer.alloc(0);
      return;
    }
    const nalStart = first.index + first.length;
    if (nalStart < this.buffer.length) {
      const body = this.buffer.subarray(nalStart);
      this.buffer = Buffer.alloc(0);
      this._handleNal(body);
    }
  }

  reset() {
    this._clearIdleTimer();
    this.buffer = Buffer.alloc(0);
    this.sps = null;
    this.pps = null;
    this.codec = null;
    this.configData = null;
    this.lastKeyframe = null;
    this.hasKeyframe = false;
  }

  destroy() {
    this._clearIdleTimer();
    this.buffer = Buffer.alloc(0);
  }

  _clearIdleTimer() {
    if (this.idleTimer) {
      clearTimeout(this.idleTimer);
      this.idleTimer = null;
    }
  }

  _scheduleIdleFlush() {
    if (this.idleFlushMs <= 0 || this.buffer.length < 5) return;
    const first = findStartCode(this.buffer, 0);
    if (!first) return;
    const nalStart = first.index + first.length;
    if (nalStart >= this.buffer.length) return;
    const nalType = this.buffer[nalStart] & 0x1f;
    if (nalType !== 1 && nalType !== 5) return;
    this.idleTimer = setTimeout(() => {
      this.idleTimer = null;
      this.flush();
    }, this.idleFlushMs);
    this.idleTimer.unref?.();
  }

  _drainCompleteNals() {
    let first = findStartCode(this.buffer, 0);
    if (!first) {
      // Keep at most last 3 bytes in case a start code spans chunks
      if (this.buffer.length > 3) this.buffer = this.buffer.subarray(this.buffer.length - 3);
      return;
    }
    if (first.index > 0) {
      this.buffer = this.buffer.subarray(first.index);
      first = { index: 0, length: first.length };
    }

    while (first) {
      const nalStart = first.index + first.length;
      const next = findStartCode(this.buffer, nalStart);
      if (!next) break;
      const body = this.buffer.subarray(nalStart, next.index);
      this.buffer = this.buffer.subarray(next.index);
      if (body.length > 0) this._handleNal(body);
      first = { index: 0, length: next.length };
    }
  }

  _maybeEmitConfig() {
    if (!this.sps || !this.pps) return;
    const nextConfig = Buffer.concat([START_CODE_4, this.sps, START_CODE_4, this.pps]);
    if (this.configData && this.configData.equals(nextConfig)) return;
    this.configData = nextConfig;
    this.onConfig({ data: nextConfig, sps: this.sps, pps: this.pps, codec: this.codec });
  }

  _handleNal(nalBody) {
    if (!nalBody || nalBody.length === 0) return;
    const nalType = nalBody[0] & 0x1f;

    if (nalType === 7) {
      const nextSps = Buffer.from(nalBody);
      const changed = !this.sps || !this.sps.equals(nextSps);
      this.sps = nextSps;
      const nextCodec = extractAvcCodecFromSps(this.sps);
      if (nextCodec !== this.codec) {
        this.codec = nextCodec;
        this.onCodec(nextCodec);
      }
      if (changed) this._maybeEmitConfig();
      return;
    }

    if (nalType === 8) {
      const nextPps = Buffer.from(nalBody);
      const changed = !this.pps || !this.pps.equals(nextPps);
      this.pps = nextPps;
      if (changed) this._maybeEmitConfig();
      return;
    }

    if (nalType === 5) {
      if (!this.sps || !this.pps) return;
      const data = Buffer.concat([
        START_CODE_4,
        this.sps,
        START_CODE_4,
        this.pps,
        START_CODE_4,
        nalBody,
      ]);
      this.hasKeyframe = true;
      this.lastKeyframe = data;
      this.onFrame({ isKeyframe: true, data, codec: this.codec });
      return;
    }

    if (nalType === 1) {
      if (!this.hasKeyframe) return;
      const data = Buffer.concat([START_CODE_4, nalBody]);
      this.onFrame({ isKeyframe: false, data, codec: this.codec });
    }
  }
}
