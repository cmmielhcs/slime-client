// Discord Rich Presence over Discord's local IPC pipe – no dependencies.
// Shows "Slime Client" in the user's Discord profile: in the launcher, in the main menu,
// in singleplayer or on a server.
//
// Discord shows the *name of the Discord application* whose ID is used here. Create one at
// https://discord.com/developers/applications named "Slime Client", upload
// launcher/assets/discord-logo.png under Rich Presence → Art Assets with the key "logo",
// and paste its Application ID into Settings → Discord status (or set DISCORD_CLIENT_ID below).
const net = require('net');
const store = require('./store');

const DISCORD_CLIENT_ID = '1566163069787185242'; // the Slime Client app – built in, so everyone's status works

let socket = null, ready = false, activity = null, retry = null, clientId = '', lastError = null, connecting = false;
const started = Date.now();

const id = () => (store.load().discordClientId || DISCORD_CLIENT_ID || '').trim();

function frame(op, data) {
  const json = Buffer.from(JSON.stringify(data), 'utf8');
  const head = Buffer.alloc(8);
  head.writeInt32LE(op, 0);
  head.writeInt32LE(json.length, 4);
  return Buffer.concat([head, json]);
}

function tryPipe(n) {
  return new Promise((resolve) => {
    const s = net.createConnection(`\\\\?\\pipe\\discord-ipc-${n}`);
    s.once('connect', () => resolve(s));
    s.once('error', () => resolve(null));
  });
}

async function connect() {
  clearTimeout(retry);
  // two connects at once (start-up and a settings change) would say hello twice on one socket, and Discord hangs up
  if (connecting || socket) return;
  connecting = true;
  let found = null;
  for (let n = 0; n < 10 && !found; n++) found = await tryPipe(n);
  connecting = false;
  clientId = id();
  if (!clientId || !store.load().discordRpc) {
    if (found) found.destroy();
    return;
  }
  socket = found;
  if (!socket) {
    retry = setTimeout(connect, 20000); // Discord not running yet
    return;
  }
  let buf = Buffer.alloc(0);
  socket.on('data', (chunk) => {
    buf = Buffer.concat([buf, chunk]);
    while (buf.length >= 8) {
      const len = buf.readInt32LE(4);
      if (buf.length < 8 + len) break;
      let msg = {};
      try { msg = JSON.parse(buf.subarray(8, 8 + len).toString('utf8')); } catch {}
      const op = buf.readInt32LE(0);
      buf = buf.subarray(8 + len);
      if (msg.evt === 'READY') {
        ready = true;
        lastError = null;
        push();
      } else if (op === 2 && msg.code === 4000) {
        lastError = 'Discord does not know this Application ID.';
      } else if (msg.evt === 'ERROR') {
        console.error('Discord refused the status:', msg.data && msg.data.message);
      }
    }
  });
  const drop = () => {
    socket = null;
    ready = false;
    if (!lastError) retry = setTimeout(connect, 20000); // a wrong ID won't fix itself
  };
  socket.on('close', drop);
  socket.on('error', () => {});
  socket.write(frame(0, { v: 1, client_id: clientId }));
}

function push() {
  if (!socket || !ready) return;
  socket.write(frame(1, {
    cmd: 'SET_ACTIVITY',
    nonce: String(Date.now()),
    args: {
      // the game's own process while it runs: Discord then shows this status instead of the plain "Minecraft" it detects
      pid: (activity && activity.pid) || process.pid,
      activity: activity && {
        details: activity.details,
        state: activity.state,
        timestamps: { start: activity.start || started },
        assets: { large_image: 'logo', large_text: 'Slime Client', ...(activity.small ? { small_image: 'logo', small_text: activity.small } : {}) },
        instance: false,
      },
    },
  }));
}

/** { details, state, start?, pid? } – kept and re-sent after reconnects. */
function setActivity(a) {
  activity = a;
  push();
}

/** Re-reads the settings (toggle or Application ID changed). */
function restart() {
  lastError = null;
  clearTimeout(retry);
  if (socket) {
    socket.removeAllListeners('close');
    socket.destroy();
    socket = null;
    ready = false;
  }
  connect();
}

function status() {
  return { enabled: Boolean(store.load().discordRpc), configured: Boolean(id()), connected: ready, error: lastError };
}

module.exports = { connect, setActivity, restart, status };
