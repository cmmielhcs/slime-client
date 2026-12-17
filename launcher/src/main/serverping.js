// 2.28: the server browser's live info – Minecraft's own status ping (Server List Ping): players online, the message
// of the day, the server's version and its icon, and how long the answer took. SRV records (_minecraft._tcp) are
// followed like the game does.
const net = require('net');
const dns = require('dns').promises;

function varint(n) {
  const out = [];
  do {
    let b = n & 0x7f;
    n >>>= 7;
    if (n) b |= 0x80;
    out.push(b);
  } while (n);
  return Buffer.from(out);
}
function readVarint(buf, at) {
  let n = 0, shift = 0;
  for (let i = 0; i < 5; i++) {
    if (at + i >= buf.length) return null;
    const b = buf[at + i];
    n |= (b & 0x7f) << shift;
    if (!(b & 0x80)) return { value: n >>> 0, size: i + 1 };
    shift += 7;
  }
  throw new Error('bad varint');
}
const packet = (id, ...parts) => {
  const body = Buffer.concat([varint(id), ...parts]);
  return Buffer.concat([varint(body.length), body]);
};
const str = (s) => { const b = Buffer.from(s, 'utf8'); return Buffer.concat([varint(b.length), b]); };

/** A chat component (or old § text) as plain text, colour codes taken out. */
function plain(c) {
  if (c == null) return '';
  if (typeof c === 'string') return c.replace(/§./g, '');
  if (Array.isArray(c)) return c.map(plain).join('');
  return plain(c.text || c.translate || '') + (c.extra || []).map(plain).join('');
}

async function resolve(host, port) {
  if (port !== 25565 || /^\d+\.\d+\.\d+\.\d+$/.test(host)) return { host, port };
  try {
    const [r] = await dns.resolveSrv(`_minecraft._tcp.${host}`);
    if (r) return { host: r.name, port: r.port };
  } catch {}
  return { host, port };
}

/** { online, max, motd, version, icon, ping, sample } – or throws when the server does not answer in time. */
async function ping(address, timeoutMs = 4500) {
  const m = /^([\w.-]+)(?::(\d{1,5}))?$/.exec(String(address || '').trim());
  if (!m) throw new Error('That server address is not valid.');
  const shown = { host: m[1], port: Number(m[2] || 25565) };
  const { host, port } = await resolve(shown.host, shown.port);
  return new Promise((ok, fail) => {
    const sock = net.connect({ host, port });
    let data = Buffer.alloc(0), started = 0, status = null, done = false;
    const end = (err, val) => {
      if (done) return;
      done = true;
      clearTimeout(timer);
      sock.destroy();
      if (err) fail(err); else ok(val);
    };
    const timer = setTimeout(() => end(new Error('The server did not answer.')), timeoutMs);
    sock.on('error', () => end(new Error('Could not reach the server.')));
    sock.on('connect', () => {
      const p = Buffer.alloc(2);
      p.writeUInt16BE(shown.port);
      // handshake (any protocol number works for a status ping), next state 1 = status
      sock.write(packet(0x00, varint(767), str(shown.host), p, varint(1)));
      sock.write(packet(0x00));
    });
    sock.on('data', (chunk) => {
      data = Buffer.concat([data, chunk]);
      try {
        while (true) {
          const len = readVarint(data, 0);
          if (!len || data.length < len.size + len.value) return;
          const body = data.subarray(len.size, len.size + len.value);
          data = data.subarray(len.size + len.value);
          const id = readVarint(body, 0);
          if (id.value === 0x00 && !status) {
            const sl = readVarint(body, id.size);
            status = JSON.parse(body.subarray(id.size + sl.size, id.size + sl.size + sl.value).toString('utf8'));
            const t = Buffer.alloc(8);
            t.writeBigInt64BE(BigInt(Date.now()));
            started = Date.now();
            sock.write(packet(0x01, t));
          } else if (id.value === 0x01 && status) {
            end(null, view(status, Date.now() - started));
          }
        }
      } catch (e) { end(new Error('The server sent something odd.')); }
    });
    sock.on('close', () => { if (status) end(null, view(status, null)); else end(new Error('The server closed the connection.')); });
  });
}

function view(s, ms) {
  const icon = typeof s.favicon === 'string' && /^data:image\/png;base64,[A-Za-z0-9+/=]+$/.test(s.favicon) && s.favicon.length < 200000 ? s.favicon : null;
  return {
    online: (s.players && Number(s.players.online)) || 0,
    max: (s.players && Number(s.players.max)) || 0,
    motd: plain(s.description).replace(/\s+\n/g, '\n').trim().slice(0, 300),
    version: plain(s.version && s.version.name).slice(0, 60),
    protocol: (s.version && Number(s.version.protocol)) || 0,
    icon,
    ping: ms,
  };
}

module.exports = { ping };
