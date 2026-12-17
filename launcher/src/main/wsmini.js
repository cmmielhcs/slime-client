// A minimal WebSocket (RFC 6455) for the world-hosting tunnel: binary and text frames, ping/pong and close, no
// extensions. Zero dependencies; the same file is used by the Slime server and the launcher.
//   server side:  const conn = accept(req, socket, head)       (inside http.Server's 'upgrade' event)
//   client side:  const conn = await connect('wss://host/path?x=y')
//   conn.send(buffer | string), conn.close(), conn.on('message', (data: Buffer, binary) => …), conn.on('close', …)
const crypto = require('crypto');
const { EventEmitter } = require('events');

const GUID = '258EAFA5-E914-47DA-95CA-C5AB0DC85B11';

class Conn extends EventEmitter {
  constructor(socket, maskOut, head) {
    super();
    this.socket = socket;
    this.maskOut = maskOut; // clients mask what they send, servers don't
    this.buf = head && head.length ? Buffer.from(head) : Buffer.alloc(0);
    this.closed = false;
    socket.setNoDelay(true);
    socket.on('data', (d) => { this.buf = Buffer.concat([this.buf, d]); this.parse(); });
    socket.on('close', () => this.end());
    socket.on('error', () => this.end());
    if (this.buf.length) setImmediate(() => this.parse());
  }

  parse() {
    for (;;) {
      if (this.buf.length < 2) return;
      const b0 = this.buf[0], b1 = this.buf[1], op = b0 & 0x0f, masked = (b1 & 0x80) !== 0;
      let len = b1 & 0x7f, off = 2;
      if (len === 126) { if (this.buf.length < 4) return; len = this.buf.readUInt16BE(2); off = 4; }
      else if (len === 127) { if (this.buf.length < 10) return; len = Number(this.buf.readBigUInt64BE(2)); off = 10; }
      const need = off + (masked ? 4 : 0) + len;
      if (this.buf.length < need) return;
      let data = this.buf.subarray(off + (masked ? 4 : 0), need);
      if (masked) {
        const key = this.buf.subarray(off, off + 4), out = Buffer.allocUnsafe(len);
        for (let i = 0; i < len; i++) out[i] = data[i] ^ key[i & 3];
        data = out;
      } else data = Buffer.from(data);
      this.buf = this.buf.subarray(need);
      if (op === 0x8) { this.end(); return; }
      if (op === 0x9) { this.frame(0xA, data); continue; }
      if (op === 0xA) continue;
      if (op === 0x1 || op === 0x2 || op === 0x0) this.emit('message', data, op !== 0x1);
    }
  }

  frame(op, payload) {
    if (this.closed) return;
    const len = payload.length, mask = this.maskOut;
    const head = Buffer.alloc(2 + (len >= 65536 ? 8 : len >= 126 ? 2 : 0) + (mask ? 4 : 0));
    head[0] = 0x80 | op;
    let off = 2;
    if (len >= 65536) { head[1] = 127; head.writeBigUInt64BE(BigInt(len), 2); off = 10; }
    else if (len >= 126) { head[1] = 126; head.writeUInt16BE(len, 2); off = 4; }
    else head[1] = len;
    let body = payload;
    if (mask) {
      head[1] |= 0x80;
      const key = crypto.randomBytes(4);
      key.copy(head, off);
      body = Buffer.allocUnsafe(len);
      for (let i = 0; i < len; i++) body[i] = payload[i] ^ key[i & 3];
    }
    this.socket.write(Buffer.concat([head, body]));
  }

  send(data) {
    if (typeof data === 'string') this.frame(0x1, Buffer.from(data, 'utf8'));
    else this.frame(0x2, data);
  }

  ping() { this.frame(0x9, Buffer.alloc(0)); }

  close() {
    if (this.closed) return;
    try { this.frame(0x8, Buffer.alloc(0)); } catch {}
    this.end();
  }

  end() {
    if (this.closed) return;
    this.closed = true;
    try { this.socket.destroy(); } catch {}
    this.emit('close');
  }
}

/** Server side: answers the upgrade request and returns the connection (or null when it isn't a WebSocket). */
function accept(req, socket, head) {
  const key = req.headers['sec-websocket-key'];
  if (!key || String(req.headers.upgrade || '').toLowerCase() !== 'websocket') {
    socket.destroy();
    return null;
  }
  const acceptKey = crypto.createHash('sha1').update(key + GUID).digest('base64');
  socket.write(`HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: ${acceptKey}\r\n\r\n`);
  return new Conn(socket, false, head);
}

/** Client side: opens ws:// or wss://. */
function connect(url, headers = {}) {
  const u = new URL(url), secure = u.protocol === 'wss:' || u.protocol === 'https:';
  const lib = require(secure ? 'https' : 'http');
  const key = crypto.randomBytes(16).toString('base64');
  return new Promise((resolve, reject) => {
    const req = lib.request({
      hostname: u.hostname, port: u.port || (secure ? 443 : 80), path: u.pathname + u.search, method: 'GET',
      headers: { Connection: 'Upgrade', Upgrade: 'websocket', 'Sec-WebSocket-Version': '13', 'Sec-WebSocket-Key': key, ...headers },
    });
    req.on('upgrade', (res, socket, head) => resolve(new Conn(socket, true, head)));
    req.on('response', (res) => {
      let body = '';
      res.on('data', (d) => { body += d; });
      res.on('end', () => {
        let msg = `Server answered ${res.statusCode}`;
        try { msg = JSON.parse(body).error || msg; } catch {}
        reject(new Error(msg));
      });
    });
    req.on('error', reject);
    req.setTimeout(15000, () => req.destroy(new Error('The Slime server did not answer.')));
    req.end();
  });
}

module.exports = { accept, connect };
