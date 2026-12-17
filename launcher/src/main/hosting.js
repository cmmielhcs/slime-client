// World hosting through the Slime server (see the server's hosting.js).
//   host:  the game opens its world on a local port and logs "[SlimeHost] open <port> <world>"; we connect to the
//          server's /ws/host and, for every friend who joins, open a /ws/pipe that carries that friend's connection
//          to the local port.
//   join:  a local port on this PC stands in for the friend's world; every connection the game makes to it goes
//          through /ws/join to the host. The game joins "127.0.0.1:<port>" like any server.
const net = require('net');
const { connect } = require('./wsmini');
const slime = require('./slimeapi');

let host = null; // { conn, port, world, ping }
let joiner = null; // { server, port, host }

const wsBase = (api) => api.replace(/^http/, 'ws').replace(/\/+$/, '');

/** Pipes a TCP socket and a tunnel connection into each other; closes both when either ends. */
function bridge(sock, ws, early = []) {
  for (const d of early) ws.send(d);
  sock.on('data', (d) => ws.send(d));
  ws.on('message', (d) => { if (!sock.destroyed) sock.write(d); });
  const end = () => { try { sock.destroy(); } catch {} ws.close(); };
  sock.on('close', end);
  sock.on('error', end);
  ws.on('close', end);
}

async function startHosting(port, world) {
  stopHosting();
  const g = slime.gameArgs();
  if (!g) throw new Error('Connect to the Slime server to host a world.');
  const base = wsBase(g.api), q = `token=${encodeURIComponent(g.token)}`;
  const conn = await connect(`${base}/ws/host?${q}&world=${encodeURIComponent(world || 'World')}`);
  const h = { conn, port, world, ping: setInterval(() => conn.ping(), 20000) };
  host = h;
  conn.on('message', async (data, binary) => {
    if (binary) return;
    let m;
    try { m = JSON.parse(data.toString('utf8')); } catch { return; }
    if (m.type !== 'open') return;
    try {
      const ws = await connect(`${base}/ws/pipe?${q}&id=${encodeURIComponent(m.id)}`);
      const sock = net.connect(port, '127.0.0.1');
      bridge(sock, ws);
    } catch {
      // that friend's connection failed; the next try opens a new pipe
    }
  });
  conn.on('close', () => {
    clearInterval(h.ping);
    if (host === h) host = null;
  });
  return { world };
}

function stopHosting() {
  if (!host) return;
  clearInterval(host.ping);
  host.conn.close();
  host = null;
}

/** A local port that leads into a friend's hosted world. */
async function joinWorld(hostUuid) {
  const g = slime.gameArgs();
  if (!g) throw new Error('Connect to the Slime server to join worlds.');
  if (joiner && joiner.host === hostUuid) return joiner.port;
  if (joiner) joiner.server.close();
  const url = `${wsBase(g.api)}/ws/join?token=${encodeURIComponent(g.token)}&host=${encodeURIComponent(hostUuid)}`;
  // check once that the world is open and we may join, so the button can say why not
  const probe = await connect(url);
  probe.close();
  const server = net.createServer((sock) => {
    const early = [];
    const hold = (d) => early.push(d);
    sock.on('data', hold);
    connect(url).then((ws) => {
      sock.off('data', hold);
      bridge(sock, ws, early);
    }).catch(() => sock.destroy());
  });
  await new Promise((resolve, reject) => server.listen(0, '127.0.0.1', resolve).on('error', reject));
  joiner = { server, port: server.address().port, host: hostUuid };
  return joiner.port;
}

// only the mod's own log lines: "[12:00:00] [Render thread/INFO]: [SlimeHost] ..." or "... [Render thread/INFO] (SlimeClient) [SlimeHost] ...",
// never chat, which the game logs as "[CHAT] ..." and which anyone on a server can write
const logLine = (body) => new RegExp(String.raw`^\[[^\]]*\] \[[^\]]*\]:? (?:\([^)]*\):? )?\[SlimeHost\] ${body}$`, 'm');
const HOST_LINE = logLine(String.raw`(open (\d+) (.*)|close)`), JOIN_LINE = logLine(String.raw`join ([0-9a-fA-F-]{32,36}) (\d+)`);

/** The mod's log lines: "[SlimeHost] open <port> <world name>" and "[SlimeHost] close". */
function onGameLog(line) {
  const m = HOST_LINE.exec(line);
  if (!m) return null;
  if (m[1] === 'close') {
    stopHosting();
    return { hosting: false };
  }
  const port = Number(m[2]), world = m[3].trim();
  return startHosting(port, world).then(() => ({ hosting: true, world })).catch((e) => ({ hosting: false, error: e.message }));
}

/** The mod asks to join a friend's world from inside the game: "[SlimeHost] join <host uuid> <request id>". */
function joinRequest(line) {
  const m = JOIN_LINE.exec(line);
  return m ? { host: m[1], id: Number(m[2]) } : null;
}

module.exports = { startHosting, stopHosting, joinWorld, onGameLog, joinRequest, isHosting: () => Boolean(host) };
