/**
 * Minimal zero-dependency RFC 6455 WebSocket server connection helper.
 */

import crypto from 'node:crypto';

const WS_GUID = '258EAFA5-E914-47DA-95CA-C5AB0DC85B11';
const MAX_INCOMING_FRAME_BYTES = 1 * 1024 * 1024;
const MAX_BACKPRESSURE_BYTES = 2 * 1024 * 1024;

export function encodeWsFrame(opcode, payload) {
  const body = Buffer.isBuffer(payload) ? payload : Buffer.from(payload || '');
  const len = body.length;
  let header;
  if (len < 126) {
    header = Buffer.allocUnsafe(2);
    header[0] = 0x80 | (opcode & 0x0f);
    header[1] = len;
  } else if (len < 65536) {
    header = Buffer.allocUnsafe(4);
    header[0] = 0x80 | (opcode & 0x0f);
    header[1] = 126;
    header.writeUInt16BE(len, 2);
  } else {
    header = Buffer.allocUnsafe(10);
    header[0] = 0x80 | (opcode & 0x0f);
    header[1] = 127;
    header.writeBigUInt64BE(BigInt(len), 2);
  }
  return Buffer.concat([header, body]);
}

export function rejectUpgrade(socket, statusCode = 403, message = 'Forbidden') {
  try {
    socket.write(
      `HTTP/1.1 ${statusCode} ${message}\r\nConnection: close\r\nContent-Type: text/plain\r\nContent-Length: ${Buffer.byteLength(message)}\r\n\r\n${message}`,
    );
  } catch { /* ignore */ }
  socket.destroy();
}

export function acceptWebSocketUpgrade(req, socket, head) {
  const key = req.headers['sec-websocket-key'];
  if (!key || typeof key !== 'string') {
    rejectUpgrade(socket, 400, 'Bad Request');
    return null;
  }
  const accept = crypto.createHash('sha1').update(`${key.trim()}${WS_GUID}`).digest('base64');
  socket.write(
    [
      'HTTP/1.1 101 Switching Protocols',
      'Upgrade: websocket',
      'Connection: Upgrade',
      `Sec-WebSocket-Accept: ${accept}`,
      '\r\n',
    ].join('\r\n'),
  );
  socket.setNoDelay?.(true);

  let closed = false;
  let recvBuf = head && head.length > 0 ? Buffer.from(head) : Buffer.alloc(0);
  let fragOpcode = 0;
  let fragChunks = [];
  const messageHandlers = new Set();
  const closeHandlers = new Set();
  let lastPongAt = Date.now();

  const emitClose = () => {
    if (closed) return;
    closed = true;
    clearInterval(pingTimer);
    for (const fn of closeHandlers) {
      try { fn(); } catch { /* ignore */ }
    }
  };

  const writeRaw = (buf) => {
    if (closed || socket.destroyed || !socket.writable) return false;
    try {
      socket.write(buf);
      return true;
    } catch {
      emitClose();
      return false;
    }
  };

  const conn = {
    isOpen: () => !closed && !socket.destroyed && socket.writable,
    isBackpressured: () => socket.writableLength > MAX_BACKPRESSURE_BYTES,
    sendText: (text) => writeRaw(encodeWsFrame(0x1, Buffer.from(String(text), 'utf8'))),
    sendJson: (obj) => writeRaw(encodeWsFrame(0x1, Buffer.from(JSON.stringify(obj), 'utf8'))),
    sendBinary: (buf) => writeRaw(encodeWsFrame(0x2, buf)),
    close: (code = 1000) => {
      if (closed) return;
      const payload = Buffer.allocUnsafe(2);
      payload.writeUInt16BE(code, 0);
      writeRaw(encodeWsFrame(0x8, payload));
      try { socket.end(); } catch { /* ignore */ }
      emitClose();
    },
    onMessage: (fn) => { messageHandlers.add(fn); },
    onClose: (fn) => { closeHandlers.add(fn); },
  };

  const pingTimer = setInterval(() => {
    if (closed) return;
    if (Date.now() - lastPongAt > 45_000) {
      conn.close(1001);
      return;
    }
    writeRaw(encodeWsFrame(0x9, Buffer.alloc(0)));
  }, 15_000);
  pingTimer.unref?.();

  function parseFrames() {
    while (recvBuf.length >= 2 && !closed) {
      const b0 = recvBuf[0];
      const b1 = recvBuf[1];
      const fin = (b0 & 0x80) !== 0;
      const opcode = b0 & 0x0f;
      const masked = (b1 & 0x80) !== 0;
      let payloadLen = b1 & 0x7f;
      let offset = 2;

      if (payloadLen === 126) {
        if (recvBuf.length < 4) return;
        payloadLen = recvBuf.readUInt16BE(2);
        offset = 4;
      } else if (payloadLen === 127) {
        if (recvBuf.length < 10) return;
        const bigLen = recvBuf.readBigUInt64BE(2);
        if (bigLen > BigInt(MAX_INCOMING_FRAME_BYTES)) {
          conn.close(1009);
          return;
        }
        payloadLen = Number(bigLen);
        offset = 10;
      }

      if (payloadLen > MAX_INCOMING_FRAME_BYTES) {
        conn.close(1009);
        return;
      }

      const maskLen = masked ? 4 : 0;
      const frameLen = offset + maskLen + payloadLen;
      if (recvBuf.length < frameLen) return;

      let payload = Buffer.from(recvBuf.subarray(offset + maskLen, frameLen));
      if (masked) {
        const mask = recvBuf.subarray(offset, offset + 4);
        for (let i = 0; i < payload.length; i += 1) {
          payload[i] ^= mask[i & 3];
        }
      }
      recvBuf = recvBuf.subarray(frameLen);

      if (opcode === 0x8) {
        conn.close(1000);
        return;
      }
      if (opcode === 0x9) {
        writeRaw(encodeWsFrame(0xA, payload));
        continue;
      }
      if (opcode === 0xA) {
        lastPongAt = Date.now();
        continue;
      }

      if (opcode !== 0x0) {
        fragOpcode = opcode;
        fragChunks = [payload];
      } else if (fragOpcode !== 0) {
        fragChunks.push(payload);
      }

      if (fin && fragOpcode !== 0) {
        const full = fragChunks.length === 1 ? fragChunks[0] : Buffer.concat(fragChunks);
        const finalOpcode = fragOpcode;
        fragOpcode = 0;
        fragChunks = [];
        lastPongAt = Date.now();
        for (const fn of messageHandlers) {
          try { fn({ opcode: finalOpcode, data: full }); } catch { /* ignore */ }
        }
      }
    }
  }

  socket.on('data', (chunk) => {
    recvBuf = recvBuf.length > 0 ? Buffer.concat([recvBuf, chunk]) : chunk;
    parseFrames();
  });
  socket.on('close', emitClose);
  socket.on('end', emitClose);
  socket.on('error', emitClose);

  if (recvBuf.length > 0) parseFrames();
  return conn;
}
