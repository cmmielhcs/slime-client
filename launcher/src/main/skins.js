// Skin changer: uploads a skin to the Minecraft account (Mojang's profile API) and keeps a small local
// library of skins the player used, so switching back is one click.
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { paths } = require('./store');

const DIR = path.join(paths.root, 'skins');
const INDEX = path.join(DIR, 'library.json');
const MAX_LIBRARY = 24;
const get = (url) => fetch(url, { signal: AbortSignal.timeout(15000) });
const PNG_SIG = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);

/** Minecraft skins are PNGs of 64×64 (or the legacy 64×32). */
function checkSkin(buf) {
  if (buf.length < 24 || !buf.subarray(0, 8).equals(PNG_SIG)) throw new Error('That file is not a PNG image.');
  if (buf.length > 1024 * 1024) throw new Error('The skin file is too large.');
  const w = buf.readUInt32BE(16), h = buf.readUInt32BE(20);
  if (w !== 64 || (h !== 64 && h !== 32)) throw new Error(`A skin must be 64×64 pixels (this one is ${w}×${h}).`);
  return buf;
}

const fromDataUrl = (url) => checkSkin(Buffer.from(String(url).replace(/^data:image\/png;base64,/, ''), 'base64'));
const toDataUrl = (buf) => `data:image/png;base64,${buf.toString('base64')}`;

function readIndex() {
  try {
    return JSON.parse(fs.readFileSync(INDEX, 'utf8'));
  } catch {
    return [];
  }
}

function library() {
  return readIndex()
    .filter((e) => fs.existsSync(path.join(DIR, e.file)))
    .map((e) => ({ ...e, image: toDataUrl(fs.readFileSync(path.join(DIR, e.file))) }));
}

/** Adds a skin to the library (or moves it to the front if it is already there). {@code keepName}: an existing entry keeps its name. */
function remember(buf, variant, name, keepName = false) {
  const id = crypto.createHash('sha1').update(buf).digest('hex').slice(0, 16);
  fs.mkdirSync(DIR, { recursive: true });
  fs.writeFileSync(path.join(DIR, `${id}.png`), buf);
  const old = readIndex().find((e) => e.id === id);
  const label = (keepName && old && old.name) || name || (old && old.name) || 'Skin';
  const list = [{ id, file: `${id}.png`, variant, name: label, added: Date.now() },
    ...readIndex().filter((e) => e.id !== id)];
  for (const e of list.slice(MAX_LIBRARY)) fs.rmSync(path.join(DIR, e.file), { force: true });
  fs.writeFileSync(INDEX, JSON.stringify(list.slice(0, MAX_LIBRARY), null, 2));
  return id;
}

function forget(id) {
  const list = readIndex();
  const e = list.find((x) => x.id === id);
  if (e) fs.rmSync(path.join(DIR, e.file), { force: true });
  fs.writeFileSync(INDEX, JSON.stringify(list.filter((x) => x.id !== id), null, 2));
}

/** Uploads to the account. Returns Mojang's updated profile. */
async function upload(mcToken, buf, variant) {
  const form = new FormData();
  form.append('variant', variant === 'slim' ? 'slim' : 'classic');
  form.append('file', new Blob([buf], { type: 'image/png' }), 'skin.png');
  const res = await fetch('https://api.minecraftservices.com/minecraft/profile/skins', {
    method: 'POST',
    headers: { Authorization: `Bearer ${mcToken}` },
    body: form,
  });
  if (res.status === 429) throw new Error('Too many skin changes – wait a minute and try again.');
  if (res.status === 401) throw new Error('Your sign-in expired. Sign out and back in, then try again.');
  if (!res.ok) throw new Error(`Mojang refused the skin (error ${res.status}).`);
  return res.json();
}

/** The current skin of any Minecraft player, by name. */
async function ofPlayer(name) {
  const n = String(name || '').trim();
  if (!/^[A-Za-z0-9_]{3,16}$/.test(n)) throw new Error('Enter a valid Minecraft name.');
  const r1 = await get(`https://api.mojang.com/users/profiles/minecraft/${n}`);
  if (r1.status === 404 || r1.status === 204) throw new Error(`There is no player called ${n}.`);
  if (!r1.ok) throw new Error('Could not reach Mojang. Are you online?');
  const { id, name: realName } = await r1.json();
  const r2 = await get(`https://sessionserver.mojang.com/session/minecraft/profile/${id}`);
  if (!r2.ok) throw new Error('Could not load that player\'s skin.');
  const prop = (await r2.json()).properties.find((p) => p.name === 'textures');
  const skin = JSON.parse(Buffer.from(prop.value, 'base64').toString('utf8')).textures.SKIN;
  if (!skin) throw new Error(`${realName} uses a default skin.`);
  const res = await get(skin.url.replace(/^http:/, 'https:'));
  if (!res.ok) throw new Error('Could not download that skin.');
  const buf = checkSkin(Buffer.from(await res.arrayBuffer()));
  return { image: toDataUrl(buf), variant: skin.metadata && skin.metadata.model === 'slim' ? 'slim' : 'classic', name: realName };
}

// ---------------------------------------------------------------- heads of other players (2.26.7)
// Friends list, cape makers, party, profile cards: many heads at once. Mojang answers too many requests with
// 429, so the skins are fetched two at a time, retried, and kept on disk for a day (an older copy is used when
// Mojang cannot be reached). A player without an own skin (or a name without a Mojang account) gets Steve –
// never the Slime Client logo.
const HEADS = path.join(paths.root, 'head-cache');
const HEAD_TTL = 24 * 3600 * 1000;
const STEVE_URL = 'https://textures.minecraft.net/texture/1a4af718455d4aab528e7a61f86fa25e6a369d1768dcb13f7df319a713eb810b';
const headMem = new Map();
let headActive = 0;
const headQueue = [];
const slot = () => new Promise((r) => { if (headActive < 2) { headActive++; r(); } else headQueue.push(r); });
const release = () => { const n = headQueue.shift(); if (n) n(); else headActive--; };
const pause = (ms) => new Promise((r) => setTimeout(r, ms));

async function getRetry(url) {
  for (let i = 0; i < 4; i++) {
    let res = null;
    try { res = await get(url); } catch {}
    if (res && (res.ok || res.status === 404 || res.status === 204)) return res;
    await pause(800 * Math.pow(2, i) + Math.random() * 300); // 429, 5xx or no answer: wait and try again
  }
  throw new Error('Mojang did not answer.');
}
let steve = null;
async function steveSkin() {
  if (!steve) {
    steve = (async () => {
      const f = path.join(HEADS, '_steve.png');
      try { return toDataUrl(fs.readFileSync(f)); } catch {}
      const res = await getRetry(STEVE_URL);
      const buf = checkSkin(Buffer.from(await res.arrayBuffer()));
      try { fs.mkdirSync(HEADS, { recursive: true }); fs.writeFileSync(f, buf); } catch {}
      return toDataUrl(buf);
    })().catch((e) => { steve = null; throw e; });
  }
  return steve;
}
async function fetchSkinOf(n) {
  const r1 = await getRetry(`https://api.mojang.com/users/profiles/minecraft/${n}`);
  if (r1.status === 404 || r1.status === 204) return null; // no Mojang account with that name
  const { id } = await r1.json();
  const r2 = await getRetry(`https://sessionserver.mojang.com/session/minecraft/profile/${id}`);
  if (!r2.ok) return null;
  const prop = ((await r2.json()).properties || []).find((p) => p.name === 'textures');
  const skin = prop && JSON.parse(Buffer.from(prop.value, 'base64').toString('utf8')).textures.SKIN;
  if (!skin) return null; // a default skin
  const res = await getRetry(skin.url.replace(/^http:/, 'https:'));
  return toDataUrl(checkSkin(Buffer.from(await res.arrayBuffer())));
}
/** The skin (data URL) to draw a player's head from: their own, or Steve. */
async function headSkin(name) {
  const n = String(name || '').trim();
  const key = n.toLowerCase();
  const hit = headMem.get(key);
  if (hit && Date.now() - hit.at < HEAD_TTL) return hit.image;
  const file = path.join(HEADS, `${key.replace(/[^a-z0-9_]/g, '_')}.json`);
  let disk = null;
  try { disk = JSON.parse(fs.readFileSync(file, 'utf8')); } catch {}
  if (disk && Date.now() - disk.at < HEAD_TTL) { headMem.set(key, disk); return disk.image; }
  if (!/^[A-Za-z0-9_]{3,16}$/.test(n)) return steveSkin();
  await slot();
  try {
    const own = await fetchSkinOf(n);
    const image = own || await steveSkin();
    const entry = { image, at: Date.now() };
    headMem.set(key, entry);
    try { fs.mkdirSync(HEADS, { recursive: true }); fs.writeFileSync(file, JSON.stringify(entry)); } catch {}
    return image;
  } catch (e) {
    if (disk) return disk.image; // Mojang unreachable: the last known skin
    return steveSkin();
  } finally {
    release();
  }
}

module.exports = { checkSkin, fromDataUrl, toDataUrl, library, remember, forget, upload, ofPlayer, headSkin };
