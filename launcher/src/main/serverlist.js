// One multiplayer server list for every version and modpack (2.22.9).
// Minecraft keeps the list per game folder (servers.dat, uncompressed NBT). Slime Client keeps a shared copy
// (<root>/servers.dat): before a launch it goes into that instance, after the game closes the instance's list
// (servers added, renamed, moved or deleted in game) becomes the shared one.
const fs = require('fs');
const path = require('path');
const { paths } = require('./store');

// ---------------------------------------------------------------- tiny NBT reader / writer (keeps every tag as it is)
// NBT strings are Java's "modified UTF-8": emoji and other characters outside the BMP are two 3-byte surrogates and
// \0 is two bytes. Plain utf8 would turn a server name like "🔥 Fire" into garbage, so both ways are done by hand.
function decodeMutf8(buf, start, end) {
  let s = '';
  for (let i = start; i < end;) {
    const a = buf[i];
    if (a < 0x80) { s += String.fromCharCode(a); i += 1; }
    else if ((a & 0xe0) === 0xc0 && i + 1 < end) { s += String.fromCharCode(((a & 0x1f) << 6) | (buf[i + 1] & 0x3f)); i += 2; }
    else if ((a & 0xf0) === 0xe0 && i + 2 < end) { s += String.fromCharCode(((a & 0x0f) << 12) | ((buf[i + 1] & 0x3f) << 6) | (buf[i + 2] & 0x3f)); i += 3; }
    else if ((a & 0xf8) === 0xf0 && i + 3 < end) { s += String.fromCodePoint(((a & 7) << 18) | ((buf[i + 1] & 0x3f) << 12) | ((buf[i + 2] & 0x3f) << 6) | (buf[i + 3] & 0x3f)); i += 4; } // (real UTF-8, never written by Java)
    else { s += '�'; i += 1; }
  }
  return s;
}
function encodeMutf8(s) {
  const out = [];
  for (let i = 0; i < s.length; i++) {
    const c = s.charCodeAt(i);
    if (c >= 1 && c < 0x80) out.push(c);
    else if (c < 0x800) out.push(0xc0 | (c >> 6), 0x80 | (c & 0x3f));
    else out.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 0x3f), 0x80 | (c & 0x3f));
  }
  return Buffer.from(out);
}

function readNbt(buf) {
  let o = 0;
  const u8 = () => buf.readUInt8(o++);
  const i16 = () => { const v = buf.readInt16BE(o); o += 2; return v; };
  const i32 = () => { const v = buf.readInt32BE(o); o += 4; return v; };
  const str = () => { const n = buf.readUInt16BE(o); o += 2; const s = decodeMutf8(buf, o, o + n); o += n; return s; };
  const payload = (t) => {
    switch (t) {
      case 1: { const v = buf.readInt8(o); o += 1; return v; }
      case 2: return i16();
      case 3: return i32();
      case 4: { const v = buf.readBigInt64BE(o); o += 8; return v; }
      case 5: { const v = buf.readFloatBE(o); o += 4; return v; }
      case 6: { const v = buf.readDoubleBE(o); o += 8; return v; }
      case 7: { const n = i32(); const v = buf.subarray(o, o + n); o += n; return Buffer.from(v); }
      case 8: return str();
      case 9: { const et = u8(), n = i32(); const items = []; for (let i = 0; i < n; i++) items.push(payload(et)); return { et, items }; }
      case 10: { const out = []; for (;;) { const tt = u8(); if (tt === 0) break; const name = str(); out.push({ t: tt, name, v: payload(tt) }); } return out; }
      case 11: { const n = i32(); const a = []; for (let i = 0; i < n; i++) a.push(i32()); return a; }
      case 12: { const n = i32(); const a = []; for (let i = 0; i < n; i++) { a.push(buf.readBigInt64BE(o)); o += 8; } return a; }
      default: throw new Error(`Unknown NBT tag ${t}`);
    }
  };
  const t = u8();
  if (t !== 10) throw new Error('Not an NBT compound');
  const name = str();
  return { name, v: payload(10) };
}

function writeNbt(root) {
  const parts = [];
  const b = (n, fn) => { const x = Buffer.alloc(n); fn(x); parts.push(x); };
  const str = (s) => { const d = encodeMutf8(s); b(2, (x) => x.writeUInt16BE(d.length)); parts.push(d); };
  const payload = (t, v) => {
    switch (t) {
      case 1: return b(1, (x) => x.writeInt8(v));
      case 2: return b(2, (x) => x.writeInt16BE(v));
      case 3: return b(4, (x) => x.writeInt32BE(v));
      case 4: return b(8, (x) => x.writeBigInt64BE(BigInt(v)));
      case 5: return b(4, (x) => x.writeFloatBE(v));
      case 6: return b(8, (x) => x.writeDoubleBE(v));
      case 7: b(4, (x) => x.writeInt32BE(v.length)); return parts.push(Buffer.from(v));
      case 8: return str(v);
      case 9: b(1, (x) => x.writeUInt8(v.items.length ? v.et : (v.et || 0))); b(4, (x) => x.writeInt32BE(v.items.length)); for (const it of v.items) payload(v.et, it); return;
      case 10: for (const e of v) { b(1, (x) => x.writeUInt8(e.t)); str(e.name); payload(e.t, e.v); } return b(1, (x) => x.writeUInt8(0));
      case 11: b(4, (x) => x.writeInt32BE(v.length)); for (const n of v) b(4, (x) => x.writeInt32BE(n)); return;
      case 12: b(4, (x) => x.writeInt32BE(v.length)); for (const n of v) b(8, (x) => x.writeBigInt64BE(BigInt(n))); return;
      default: throw new Error(`Unknown NBT tag ${t}`);
    }
  };
  b(1, (x) => x.writeUInt8(10)); str(root.name || ''); payload(10, root.v);
  return Buffer.concat(parts);
}

// ---------------------------------------------------------------- servers.dat
const field = (entry, name) => { const f = entry.find((e) => e.name === name); return f ? f.v : undefined; };
const keyOf = (entry) => String(field(entry, 'ip') || '').trim().toLowerCase();

/** The server entries of a servers.dat (each a list of NBT fields), or null when there is none / it is broken. */
function read(file) {
  try {
    const root = readNbt(fs.readFileSync(file));
    const list = root.v.find((e) => e.name === 'servers' && e.t === 9);
    return list && list.v.et === 10 ? list.v.items.filter((s) => keyOf(s)) : [];
  } catch {
    return null;
  }
}
function write(file, servers) {
  const buf = writeNbt({ name: '', v: [{ t: 9, name: 'servers', v: { et: 10, items: servers } }] });
  fs.mkdirSync(path.dirname(file), { recursive: true });
  // the first time Slime Client touches a folder's list, the original is kept next to it (servers.dat.slime-backup)
  const backup = file + '.slime-backup';
  try { if (fs.existsSync(file) && !fs.existsSync(backup)) fs.copyFileSync(file, backup); } catch {}
  const tmp = file + '.slime-tmp';
  fs.writeFileSync(tmp, buf);
  fs.renameSync(tmp, file);
}
const dedupe = (list) => { const seen = new Set(); return list.filter((s) => { const k = keyOf(s); if (!k || seen.has(k)) return false; seen.add(k); return true; }); };

const sharedFile = () => path.join(paths.root, 'servers.dat');
const markFile = (key) => path.join(paths.instance(key), '.slime-servers.json');
const readMark = (key) => { try { return new Set(JSON.parse(fs.readFileSync(markFile(key), 'utf8'))); } catch { return null; } };
const writeMark = (key, servers) => { try { fs.writeFileSync(markFile(key), JSON.stringify(servers.map(keyOf))); } catch {} };

/** Every game folder Slime Client has: versions and modpacks. */
function allInstances() {
  const out = [];
  for (const [dir, prefix] of [['instances', ''], ['packs', 'pack:']]) {
    try { for (const d of fs.readdirSync(path.join(paths.root, dir), { withFileTypes: true })) if (d.isDirectory()) out.push(prefix + d.name); } catch {}
  }
  return out;
}

/** The shared list; made once from every folder's own servers (newest folder first) the first time. */
function shared() {
  const have = read(sharedFile());
  if (have) return have;
  const lists = allInstances().map((k) => {
    const f = path.join(paths.instance(k), 'servers.dat');
    let t = 0; try { t = fs.statSync(f).mtimeMs; } catch {}
    return { k, t, list: read(f) || [] };
  }).sort((a, b) => b.t - a.t);
  const merged = dedupe(lists.flatMap((l) => l.list));
  write(sharedFile(), merged);
  for (const l of lists) writeMark(l.k, l.list); // everything they had is in the shared list now
  return merged;
}

/** Before a launch: the shared servers go into this instance (plus servers only it has that are new there). */
function beforeLaunch(key) {
  try {
    const list = shared();
    const ownFile = path.join(paths.instance(key), 'servers.dat');
    const own = read(ownFile);
    // a list that exists but can't be read (a newer format, a broken file) is never overwritten
    if (own === null && fs.existsSync(ownFile)) return -1;
    const known = readMark(key) || new Set();
    const have = new Set(list.map(keyOf));
    // servers this folder got on its own since the last sync (a modpack's list, an older launcher) – not ones deleted elsewhere
    const extra = (own || []).filter((s) => !have.has(keyOf(s)) && !known.has(keyOf(s)));
    const next = dedupe([...list, ...extra]);
    if (extra.length) write(sharedFile(), next);
    write(path.join(paths.instance(key), 'servers.dat'), next);
    writeMark(key, next);
    return next.length;
  } catch (e) {
    console.error('server list sync (before launch) failed', e);
    return -1;
  }
}

/** After the game closed: its list (with whatever was added, edited, sorted or deleted in game) is the shared one now. */
function afterExit(key) {
  try {
    const own = read(path.join(paths.instance(key), 'servers.dat'));
    if (!own) return -1;
    write(sharedFile(), dedupe(own));
    writeMark(key, own);
    return own.length;
  } catch (e) {
    console.error('server list sync (after exit) failed', e);
    return -1;
  }
}

// 2.28: the server browser
/** The addresses in the shared list (lower case), to mark servers you already have. */
function addresses() {
  try { return shared().map(keyOf); } catch { return []; }
}
/** Puts a server at the top of the shared list (every version and modpack gets it on its next start). */
function add(address, name) {
  const ip = String(address || '').trim();
  if (!/^[\w.-]+(:\d{1,5})?$/.test(ip)) throw new Error('That server address is not valid.');
  const list = shared();
  if (list.some((s) => keyOf(s) === ip.toLowerCase())) return { added: false };
  const entry = [{ t: 8, name: 'ip', v: ip }, { t: 8, name: 'name', v: String(name || ip).slice(0, 40) }];
  write(sharedFile(), [entry, ...list]);
  return { added: true };
}

module.exports = { beforeLaunch, afterExit, read, write, readNbt, writeNbt, shared, addresses, add };
