// Modpacks: instances of their own (<root>/packs/<id>) with a Minecraft version and a mod loader.
// Made here from scratch, or imported from Modrinth (.mrpack, or straight from its search) and CurseForge
// (the .zip export, or straight from its search). The instance key "pack:<id>" is used everywhere a
// Minecraft version would be (mods, options, launch), see store.paths.instance and profile().
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const AdmZip = require('adm-zip');
const store = require('./store');

const HEADERS = { 'User-Agent': 'SlimeClient/1.17 (launcher)' };
const MODRINTH = 'https://api.modrinth.com/v2';
// CurseForge's own API needs a key; its website download links don't, and curse.tools mirrors the API
// (/v1/cf/... redirects to plain http; /v1/... is the same API over https)
const CF_PROXY = 'https://api.curse.tools/v1';
const CF_DOWNLOAD = (project, file) => `https://www.curseforge.com/api/v1/mods/${project}/files/${file}/download`;
const LOADERS = ['vanilla', 'fabric', 'quilt', 'forge', 'neoforge'];

const root = () => path.join(store.paths.root, 'packs');
const dir = (id) => path.join(root(), id);
const metaFile = (id) => path.join(dir(id), 'slime-pack.json');

function get(id) {
  try {
    return JSON.parse(fs.readFileSync(metaFile(id), 'utf8').replace(/^﻿/, '')); // (a BOM if edited by hand)
  } catch {
    return null;
  }
}

function save(pack) {
  fs.mkdirSync(dir(pack.id), { recursive: true });
  fs.writeFileSync(metaFile(pack.id), JSON.stringify(pack, null, 2));
  return pack;
}

/** Every pack, newest first, with how many mods it has. */
function list() {
  let ids = [];
  try { ids = fs.readdirSync(root()); } catch {}
  return ids.map(get).filter(Boolean).map(fixLoader).map((p) => {
    let mods = 0;
    try { mods = fs.readdirSync(path.join(dir(p.id), 'mods')).filter((f) => f.endsWith('.jar')).length; } catch {}
    return { ...p, mods };
  }).sort((a, b) => (b.played || b.created) - (a.played || a.created));
}

/**
 * Which loader the mods in a pack folder are made for (null when there are no mods): each jar says so in its own
 * manifest (fabric.mod.json, quilt.mod.json, META-INF/neoforge.mods.toml, META-INF/mods.toml); the most common wins.
 */
function detectLoader(base) {
  let jars = [];
  try { jars = fs.readdirSync(path.join(base, 'mods')).filter((f) => f.endsWith('.jar')); } catch { return null; }
  const votes = {};
  for (const j of jars.slice(0, 80)) {
    try {
      const z = new AdmZip(path.join(base, 'mods', j));
      const l = z.getEntry('META-INF/neoforge.mods.toml') ? 'neoforge' : z.getEntry('quilt.mod.json') ? 'quilt'
        : z.getEntry('fabric.mod.json') ? 'fabric' : z.getEntry('META-INF/mods.toml') ? 'forge' : null;
      if (l) votes[l] = (votes[l] || 0) + 1;
    } catch {}
  }
  // a Quilt pack also runs Fabric mods
  if (votes.quilt) votes.quilt += votes.fabric || 0;
  const best = Object.entries(votes).sort((a, b) => b[1] - a[1])[0];
  return best ? best[0] : null;
}

/** A pack that says "vanilla" but has mods (an old export lost its loader): use the loader the mods are made for. */
function fixLoader(p) {
  if (!p || p.loader !== 'vanilla') return p;
  const l = detectLoader(dir(p.id));
  return l ? save({ ...p, loader: l, loaderVersion: null }) : p;
}

/** What an instance key stands for: its Minecraft version, loader and folder (plain versions use Fabric). */
function profile(key) {
  if (key && key.startsWith('pack:')) {
    const p = fixLoader(get(key.slice(5)));
    if (!p) throw new Error('That modpack does not exist anymore.');
    return { key, pack: p, mc: p.mc, loader: p.loader, dir: dir(p.id) };
  }
  return { key, pack: null, mc: key, loader: 'fabric', dir: store.paths.instance(key) };
}

function newId(name) {
  const slug = String(name).toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '').slice(0, 24) || 'pack';
  let id = slug, n = 2;
  while (fs.existsSync(dir(id))) id = `${slug}-${n++}`;
  return id;
}

function create({ name, mc, loader, loaderVersion = null, icon = null, source = { type: 'custom' }, slimeMod = true, boost = false }) {
  name = String(name || '').trim().slice(0, 40);
  if (!name) throw new Error('Give your modpack a name.');
  if (!/^[\w.-]+$/.test(String(mc || ''))) throw new Error('Pick a Minecraft version.');
  if (!LOADERS.includes(loader)) throw new Error('Pick a mod loader.');
  if (icon != null && (typeof icon !== 'string' || icon.length > 400000 || !/^(https:|data:image\/)/.test(icon))) icon = null;
  const pack = { id: newId(name), name, mc, loader, loaderVersion, icon, source, created: Date.now(), slimeMod: slimeMod !== false, boost: boost === true && loader !== 'vanilla' };
  fs.mkdirSync(path.join(dir(pack.id), 'mods'), { recursive: true });
  return save(pack);
}

function update(id, patch) {
  const p = get(id);
  if (!p) throw new Error('That modpack does not exist anymore.');
  const allowed = {};
  if (typeof patch.name === 'string' && patch.name.trim()) allowed.name = patch.name.trim().slice(0, 40);
  if (typeof patch.slimeMod === 'boolean') allowed.slimeMod = patch.slimeMod;
  if (typeof patch.boost === 'boolean') allowed.boost = patch.boost && p.loader !== 'vanilla';
  if (typeof patch.played === 'number') allowed.played = patch.played;
  // 2.21: your own picture for the pack (a small data: image from packs:pickIcon). The picture it came
  // with (Modrinth / CurseForge) is kept, so "Use the original picture" can bring it back.
  if ('icon' in patch) {
    const ok = patch.icon === null || (typeof patch.icon === 'string' && /^data:image\/(png|jpeg);base64,/.test(patch.icon) && patch.icon.length < 400000);
    if (!ok) throw new Error('That picture does not work – use a PNG or JPG.');
    if (p.iconOriginal === undefined) allowed.iconOriginal = p.icon && !/^data:/.test(p.icon) ? p.icon : null;
    allowed.icon = patch.icon;
  }
  if (patch.restoreIcon === true) { allowed.icon = p.iconOriginal || null; }
  // 2.38.1: Minecraft and loader version can change after the pack was made. A new Minecraft resets the loader
  // version (an old pin rarely exists for the new one) unless one is given with it.
  if (typeof patch.mc === 'string' && /^[\w.-]{2,30}$/.test(patch.mc) && patch.mc !== p.mc) {
    allowed.mc = patch.mc;
    allowed.loaderVersion = null;
    allowed.mcBefore = p.mc;
  }
  if ('loaderVersion' in patch && p.loader !== 'vanilla') {
    const v = patch.loaderVersion;
    if (v !== null && !(typeof v === 'string' && /^[\w.+-]{1,60}$/.test(v))) throw new Error('That loader version does not work.');
    allowed.loaderVersion = v;
  }
  return save({ ...p, ...allowed });
}

function remove(id) {
  if (!get(id)) return;
  fs.rmSync(dir(id), { recursive: true, force: true });
}

// ---------------------------------------------------------------- downloads
async function download(url, dest, sha1) {
  const res = await fetch(url, { headers: HEADERS, redirect: 'follow' });
  if (!res.ok) throw new Error(`Download failed (${res.status}) – ${path.basename(dest)}`);
  const buf = Buffer.from(await res.arrayBuffer());
  if (sha1 && crypto.createHash('sha1').update(buf).digest('hex') !== sha1.toLowerCase()) throw new Error(`${path.basename(dest)} is damaged (checksum mismatch).`);
  fs.mkdirSync(path.dirname(dest), { recursive: true });
  fs.writeFileSync(dest + '.part', buf);
  fs.renameSync(dest + '.part', dest);
  return { buf, url: res.url };
}

/** Runs async jobs a few at a time, reporting progress after each. */
async function pool(jobs, size, onDone) {
  let next = 0, done = 0;
  const errors = [];
  await Promise.all(Array.from({ length: Math.min(size, jobs.length) }, async () => {
    while (next < jobs.length) {
      const job = jobs[next++];
      try { await job(); } catch (e) { errors.push(e.message); }
      onDone(++done, jobs.length);
    }
  }));
  return errors;
}

/** A path from a pack file must stay inside the instance (no "../" tricks). */
function inside(base, rel) {
  const p = path.resolve(base, rel);
  if (p !== base && !p.startsWith(base + path.sep)) throw new Error(`Unsafe path in modpack: ${rel}`);
  return p;
}

function extractOverrides(zip, folders, to) {
  for (const e of zip.getEntries()) {
    if (e.isDirectory) continue;
    const top = folders.find((f) => e.entryName.startsWith(f + '/'));
    if (!top) continue;
    const dest = inside(to, e.entryName.slice(top.length + 1));
    fs.mkdirSync(path.dirname(dest), { recursive: true });
    fs.writeFileSync(dest, e.getData());
  }
}

// ---------------------------------------------------------------- safety check
// Every mod of an imported pack should be one that is on Modrinth or CurseForge. A jar that is on neither (packed into
// the pack, or downloaded from somewhere else) could be anything, so the player is asked before the import goes on.
let confirmUnknown = null;
const setConfirm = (fn) => { confirmUnknown = fn; };
const sha1 = (buf) => crypto.createHash('sha1').update(buf).digest('hex');

/** CurseForge's file fingerprint: MurmurHash2 (seed 1) of the file without whitespace bytes. */
function cfFingerprint(buf) {
  const bytes = buf.filter((b) => b !== 9 && b !== 10 && b !== 13 && b !== 32);
  const m = 0x5bd1e995, len = bytes.length;
  let h = (1 ^ len) >>> 0, i = 0;
  while (len - i >= 4) {
    let k = bytes[i] | (bytes[i + 1] << 8) | (bytes[i + 2] << 16) | (bytes[i + 3] << 24);
    k = Math.imul(k, m); k ^= k >>> 24; k = Math.imul(k, m);
    h = Math.imul(h, m) ^ k;
    i += 4;
  }
  switch (len - i) {
    case 3: h ^= bytes[i + 2] << 16; // fall through
    case 2: h ^= bytes[i + 1] << 8; // fall through
    case 1: h ^= bytes[i]; h = Math.imul(h, m);
  }
  h ^= h >>> 13; h = Math.imul(h, m); h ^= h >>> 15;
  return h >>> 0;
}

const ON_MODRINTH = /^https:\/\/cdn\.modrinth\.com\//i, ON_CURSEFORGE = /^https:\/\/((edge|mediafilez)\.forgecdn\.net|www\.curseforge\.com\/api\/v1\/mods)\//i;

/** Which of these jars ({ name, sha1, buf? }) neither Modrinth nor CurseForge know. */
async function unknownJars(jars) {
  if (!jars.length) return [];
  let known = {};
  try {
    const res = await fetch(`${MODRINTH}/version_files`, {
      method: 'POST', headers: { ...HEADERS, 'Content-Type': 'application/json' },
      body: JSON.stringify({ hashes: jars.map((j) => j.sha1), algorithm: 'sha1' }),
    });
    if (res.ok) known = await res.json();
  } catch {}
  let left = jars.filter((j) => !known[j.sha1]);
  const withBuf = left.filter((j) => j.buf);
  if (withBuf.length) {
    try {
      const prints = withBuf.map((j) => cfFingerprint(j.buf));
      const res = await fetch(`${CF_PROXY}/fingerprints`, {
        method: 'POST', headers: { ...HEADERS, 'Content-Type': 'application/json' }, body: JSON.stringify({ fingerprints: prints }),
      });
      if (res.ok) {
        const data = (await res.json()).data || {};
        const hit = new Set((data.exactFingerprints || data.exactMatches?.map((x) => x.file && x.file.fileFingerprint) || []).map(Number));
        left = left.filter((j) => !(j.buf && hit.has(cfFingerprint(j.buf))));
      }
    } catch {}
  }
  return left.map((j) => j.name);
}

/** Mods of a pack that are on neither Modrinth nor CurseForge; asks the player whether to go on when there are any. */
async function checkMods(zip, files, packName) {
  const jars = [];
  for (const f of files || []) {
    if (!/\.jar$/i.test(f.path || '')) continue;
    const urls = f.downloads || [];
    if (urls.some((u) => ON_MODRINTH.test(u) || ON_CURSEFORGE.test(u))) continue;
    jars.push({ name: path.basename(f.path), sha1: (f.hashes && f.hashes.sha1 || '').toLowerCase() });
  }
  for (const e of zip.getEntries()) {
    if (e.isDirectory || !/^(client-overrides|overrides)\/mods\/.+\.jar$/i.test(e.entryName)) continue;
    const buf = e.getData();
    jars.push({ name: path.basename(e.entryName), sha1: sha1(buf), buf });
  }
  const unknown = await unknownJars(jars);
  if (!unknown.length || !confirmUnknown) return;
  const go = await confirmUnknown({ pack: packName, mods: unknown });
  if (!go) {
    const err = new Error('Import stopped.');
    err.cancelled = true;
    throw err;
  }
}

// ---------------------------------------------------------------- Modrinth (.mrpack)
const MR_LOADERS = { 'fabric-loader': 'fabric', 'quilt-loader': 'quilt', forge: 'forge', neoforge: 'neoforge' };

async function importMrpack(buf, extra, progress) {
  const zip = new AdmZip(buf);
  const indexEntry = zip.getEntry('modrinth.index.json');
  if (!indexEntry) throw new Error('This is not a Modrinth modpack (modrinth.index.json is missing).');
  const index = JSON.parse(indexEntry.getData().toString('utf8'));
  const deps = index.dependencies || {};
  const loaderKey = Object.keys(MR_LOADERS).find((k) => deps[k]);
  // a Slime pack also names its loader in slime.json (older exports of Forge packs had no loader version, so the
  // index had no loader at all)
  const loader = loaderKey ? MR_LOADERS[loaderKey] : LOADERS.includes(extra.loader) ? extra.loader : 'vanilla';
  progress({ stage: 'Checking the mods', percent: 0 });
  await checkMods(zip, index.files, extra.name || index.name || 'Modpack');
  const pack = create({
    name: extra.name || index.name || 'Modpack', mc: deps.minecraft, loader,
    loaderVersion: loaderKey ? deps[loaderKey] : extra.loaderVersion || null, icon: extra.icon || null,
    source: { type: 'modrinth', version: index.versionId || null, ...(extra.source || {}) },
  });
  const base = dir(pack.id);
  try {
    const files = (index.files || []).filter((f) => !f.env || f.env.client !== 'unsupported');
    progress({ stage: `Downloading ${files.length} files`, percent: 0 });
    const errors = await pool(files.map((f) => async () => {
      const dest = inside(base, f.path);
      let last;
      for (const url of f.downloads || []) {
        try { return void (await download(url, dest, f.hashes && f.hashes.sha1)); } catch (e) { last = e; }
      }
      throw last || new Error(`No download for ${f.path}`);
    }), 6, (n, total) => progress({ stage: `Downloading files · ${n}/${total}`, percent: (n / total) * 95 }));
    progress({ stage: 'Copying settings', percent: 97 });
    extractOverrides(zip, ['overrides', 'client-overrides'], base);
    if (errors.length) save({ ...get(pack.id), missing: errors.slice(0, 20) });
    fixLoader(get(pack.id));
    progress({ stage: 'Done', percent: 100 });
    return { pack: get(pack.id), missing: errors };
  } catch (e) {
    remove(pack.id);
    throw e;
  }
}

// ---------------------------------------------------------------- CurseForge (.zip with manifest.json)
/** "fabric-0.16.10" → fabric, 0.16.10 ("forge-47.2.0", "neoforge-21.1.80", "quilt-0.26.0"). */
function cfLoader(manifest) {
  const list = (manifest.minecraft && manifest.minecraft.modLoaders) || [];
  const l = list.find((x) => x.primary) || list[0];
  if (!l) return { loader: 'vanilla', version: null };
  const m = /^([a-z]+)-(.+)$/.exec(l.id);
  return m && LOADERS.includes(m[1]) ? { loader: m[1], version: m[2] } : { loader: 'vanilla', version: null };
}

/** Where a downloaded CurseForge file goes: jars are mods; zips are shader packs or resource packs. */
function cfFolder(name, buf) {
  if (name.endsWith('.jar')) return 'mods';
  try {
    const z = new AdmZip(buf);
    if (z.getEntries().some((e) => e.entryName.startsWith('shaders/'))) return 'shaderpacks';
  } catch {}
  return 'resourcepacks';
}

async function importCurseforge(buf, extra, progress) {
  const zip = new AdmZip(buf);
  const entry = zip.getEntry('manifest.json');
  if (!entry) throw new Error('This is not a CurseForge modpack (manifest.json is missing).');
  const manifest = JSON.parse(entry.getData().toString('utf8'));
  const { loader, version } = cfLoader(manifest);
  // the manifest's files come from CurseForge itself; only jars packed into the pack need checking
  progress({ stage: 'Checking the mods', percent: 0 });
  await checkMods(zip, [], extra.name || manifest.name || 'Modpack');
  const pack = create({
    name: extra.name || manifest.name || 'Modpack', mc: manifest.minecraft && manifest.minecraft.version, loader, loaderVersion: version,
    icon: extra.icon || null, source: { type: 'curseforge', version: manifest.version || null, ...(extra.source || {}) },
  });
  const base = dir(pack.id);
  try {
    const files = (manifest.files || []).filter((f) => f.required !== false);
    progress({ stage: `Downloading ${files.length} files`, percent: 0 });
    const tmp = path.join(base, '.cf-download');
    const errors = await pool(files.map((f) => async () => {
      // the download link redirects to the CDN, whose URL ends in the real file name
      const part = path.join(tmp, `${f.projectID}-${f.fileID}`);
      let got;
      try {
        got = await download(CF_DOWNLOAD(f.projectID, f.fileID), part);
      } catch {
        const info = await (await fetch(`${CF_PROXY}/mods/${f.projectID}/files/${f.fileID}`, { headers: HEADERS })).json();
        if (!info.data || !info.data.downloadUrl) throw new Error(`CurseForge file ${f.projectID}/${f.fileID} can't be downloaded`);
        got = await download(info.data.downloadUrl, part);
      }
      const name = decodeURIComponent(new URL(got.url).pathname.split('/').pop() || `${f.fileID}.jar`);
      const dest = inside(base, path.join(cfFolder(name, got.buf), name));
      fs.mkdirSync(path.dirname(dest), { recursive: true });
      fs.renameSync(part, dest);
    }), 6, (n, total) => progress({ stage: `Downloading files · ${n}/${total}`, percent: (n / total) * 95 }));
    fs.rmSync(tmp, { recursive: true, force: true });
    progress({ stage: 'Copying settings', percent: 97 });
    extractOverrides(zip, [manifest.overrides || 'overrides'], base);
    if (errors.length) save({ ...get(pack.id), missing: errors.slice(0, 20) });
    progress({ stage: 'Done', percent: 100 });
    return { pack: get(pack.id), missing: errors };
  } catch (e) {
    remove(pack.id);
    throw e;
  }
}

/** A modpack file picked by the player: Slime .slimepack, Modrinth .mrpack or CurseForge .zip. */
async function importFile(file, progress) {
  const buf = fs.readFileSync(file);
  const zip = new AdmZip(buf);
  const slimeEntry = zip.getEntry('slime.json');
  if (slimeEntry && zip.getEntry('modrinth.index.json')) {
    // a Slime pack: a .mrpack with the pack's icon and Slime settings
    let meta = {};
    try { meta = JSON.parse(slimeEntry.getData().toString('utf8')) || {}; } catch {}
    const icon = typeof meta.icon === 'string' && /^(https:|data:image\/)/.test(meta.icon) ? meta.icon : null;
    const r = await importMrpack(buf, {
      name: typeof meta.name === 'string' ? meta.name : undefined, icon, source: { type: 'slime' },
      loader: typeof meta.loader === 'string' ? meta.loader : undefined, loaderVersion: typeof meta.loaderVersion === 'string' ? meta.loaderVersion : undefined,
    }, progress);
    if (meta.slimeMod === false) r.pack = update(r.pack.id, { slimeMod: false });
    return r;
  }
  if (zip.getEntry('modrinth.index.json')) return importMrpack(buf, {}, progress);
  if (zip.getEntry('manifest.json')) return importCurseforge(buf, {}, progress);
  throw new Error('That file is not a Slime (.slimepack), Modrinth (.mrpack) or CurseForge (.zip) modpack.');
}

// ---------------------------------------------------------------- export (.mrpack)
// What goes into an exported pack: the game's own content, never worlds, logs or the player's Slime account.
const EXPORT_FOLDERS = ['mods', 'config', 'resourcepacks', 'shaderpacks', 'defaultconfigs', 'kubejs', 'global_packs'];
const EXPORT_FILES = ['options.txt', 'servers.dat'];
const EXPORT_SKIP = [/^mods\/slimeclient\.jar$/i, /^config\/slimeclient/i, /\.(part|log|tmp)$/i, /(^|\/)\.cf-download\//];
// a Slime pack also keeps the Slime Client setup (modules, HUD) – never the account or cosmetics files
const SLIME_SKIP = [/^mods\/slimeclient\.jar$/i, /^config\/slimeclient(?!\.json$)/i, /\.(part|log|tmp)$/i, /(^|\/)\.cf-download\//];

function walk(base, rel, out, skip = EXPORT_SKIP) {
  let entries = [];
  try { entries = fs.readdirSync(path.join(base, rel), { withFileTypes: true }); } catch { return out; }
  for (const e of entries) {
    const r = rel ? `${rel}/${e.name}` : e.name;
    if (e.isDirectory()) walk(base, r, out, skip);
    else if (e.isFile() && !skip.some((x) => x.test(r))) out.push(r);
  }
  return out;
}

/** The loader version a pack runs on (packs made here may not have it written down). */
async function loaderVersionOf(p) {
  if (p.loaderVersion) return p.loaderVersion;
  try {
    if (p.loader === 'fabric') return (await json(`https://meta.fabricmc.net/v2/versions/loader/${p.mc}`))[0].loader.version;
    if (p.loader === 'quilt') return require('./game').newestQuilt(await json(`https://meta.quiltmc.org/v3/versions/loader/${p.mc}`));
    // Forge / NeoForge: the version the game was started with (game.js picks the same when none is written down)
    if (p.loader === 'forge') {
      const promos = (await json('https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json')).promos;
      return promos[`${p.mc}-recommended`] || promos[`${p.mc}-latest`] || null;
    }
    if (p.loader === 'neoforge') {
      const prefix = p.mc.replace(/^1\./, '') + (/^\d{2}\.\d+$/.test(p.mc) ? '.0.' : '.'); // 26.1 → 26.1.0.x
      const all = (await json('https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge')).versions || [];
      return all.filter((v) => v.startsWith(prefix) && !/beta|alpha/.test(v)).pop() || all.filter((v) => v.startsWith(prefix)).pop() || null;
    }
  } catch {}
  return null;
}

/**
 * Saves a pack as a Modrinth .mrpack (Slime Client, the Modrinth App, Prism … all import it). Mods Modrinth knows are
 * linked by hash, so the file stays small; everything else (configs, other jars, resource packs) goes in "overrides".
 * format 'slime': the same file as a .slimepack, plus slime.json (icon, Slime mod on/off) and the Slime Client setup
 * (config/slimeclient.json: modules and HUD), so another Slime player gets the pack exactly as it was.
 */
async function exportPack(id, file, progress = () => {}, format = 'modrinth') {
  const p = get(id);
  if (!p) throw new Error('That modpack does not exist anymore.');
  return exportFrom(p, dir(id), file, progress, format);
}

/** A plain version (not a modpack) as a pack: Fabric with the Slime mod, its folder. */
function asPack(key) {
  if (String(key).startsWith('pack:')) {
    const p = get(key.slice(5));
    if (!p) throw new Error('That modpack does not exist anymore.');
    return { p, base: dir(p.id) };
  }
  const prof = profile(key);
  return { p: { id: key, name: `Minecraft ${prof.mc}`, mc: prof.mc, loader: 'fabric', loaderVersion: null, icon: null, slimeMod: true, source: { type: 'custom' } }, base: prof.dir };
}

/** What a profile has in it right now (names and sizes) – sharing uploads again only when this changes. */
function signature(key) {
  const { p, base } = asPack(key);
  const rels = [...EXPORT_FOLDERS.flatMap((f) => walk(base, f, [], SLIME_SKIP)), 'options.txt'].sort();
  const h = crypto.createHash('sha1').update(`${p.name}|${p.mc}|${p.loader}|${p.loaderVersion}`);
  for (const r of rels) { try { const s = fs.statSync(path.join(base, r)); h.update(`${r}:${s.size}:${Math.floor(s.mtimeMs)}\n`); } catch {} }
  return h.digest('hex');
}

/** How many mods, resource packs and shaders a profile has. */
function counts(key) {
  const { base } = asPack(key);
  const n = (d, re) => { try { return fs.readdirSync(path.join(base, d)).filter((f) => re.test(f) && f.toLowerCase() !== 'slimeclient.jar').length; } catch { return 0; } };
  return { mods: n('mods', /\.jar$/i), resourcepacks: n('resourcepacks', /\.zip$|^[^.]+$/i), shaders: n('shaderpacks', /\.zip$/i) };
}

/**
 * 2.26.2: "Share my modpack with friends" – the profile you play as a .slimepack (every mod, resource pack, shader,
 * config and options.txt; never servers, worlds or your account). Mods on CurseForge are linked too, so it stays small.
 */
async function exportShare(key, file, progress = () => {}) {
  const { p, base } = asPack(key);
  const r = await exportFrom(p, base, file, progress, 'slime', { curseforge: true, skipFiles: ['servers.dat'] });
  return { ...r, pack: { name: p.name, mc: p.mc, loader: p.loader, icon: typeof p.icon === 'string' && /^https:/.test(p.icon) ? p.icon : null }, ...counts(key) };
}

async function exportFrom(p, base, file, progress = () => {}, format = 'modrinth', opts = {}) {
  const slime = format === 'slime';
  progress({ stage: 'Collecting files', percent: 5 });
  const rels = [...EXPORT_FOLDERS.flatMap((f) => walk(base, f, [], slime ? SLIME_SKIP : EXPORT_SKIP)),
    ...EXPORT_FILES.filter((f) => !(opts.skipFiles || []).includes(f) && fs.existsSync(path.join(base, f)))];
  // jars and packs Modrinth hosts become download links
  const linkable = rels.filter((r) => /^(mods|resourcepacks|shaderpacks)\/[^/]+\.(jar|zip)$/i.test(r));
  const sha1 = {};
  for (const r of linkable) sha1[r] = crypto.createHash('sha1').update(fs.readFileSync(path.join(base, r))).digest('hex');
  let known = {};
  if (linkable.length) {
    progress({ stage: `Looking up ${linkable.length} files on Modrinth`, percent: 25 });
    try {
      const res = await fetch(`${MODRINTH}/version_files`, {
        method: 'POST', headers: { ...HEADERS, 'Content-Type': 'application/json' },
        body: JSON.stringify({ hashes: Object.values(sha1), algorithm: 'sha1' }),
      });
      if (res.ok) known = await res.json();
    } catch {} // offline: everything goes into overrides
  }
  const files = [], overrides = [];
  for (const r of rels) {
    const v = sha1[r] && known[sha1[r]];
    const f = v && (v.files || []).find((x) => x.hashes && x.hashes.sha1 === sha1[r]);
    if (f) files.push({ path: r, hashes: { sha1: f.hashes.sha1, sha512: f.hashes.sha512 }, env: { client: 'required', server: 'optional' }, downloads: [f.url], fileSize: f.size });
    else overrides.push(r);
  }
  // a shared pack also links the files CurseForge knows (Forge packs have many mods only there)
  const cfCandidates = opts.curseforge ? overrides.filter((r) => sha1[r]) : [];
  if (cfCandidates.length) {
    progress({ stage: `Looking up ${cfCandidates.length} files on CurseForge`, percent: 40 });
    try {
      const bufs = Object.fromEntries(cfCandidates.map((r) => [r, fs.readFileSync(path.join(base, r))]));
      const prints = Object.fromEntries(cfCandidates.map((r) => [r, cfFingerprint(bufs[r])]));
      const res = await fetch(`${CF_PROXY}/fingerprints`, {
        method: 'POST', headers: { ...HEADERS, 'Content-Type': 'application/json' }, body: JSON.stringify({ fingerprints: Object.values(prints) }),
      });
      const matches = res.ok ? ((await res.json()).data || {}).exactMatches || [] : [];
      const byPrint = new Map(matches.filter((m) => m.file).map((m) => [Number(m.file.fileFingerprint), m.file]));
      for (const r of cfCandidates) {
        const f = byPrint.get(prints[r]);
        if (!f) continue;
        const url = f.downloadUrl || CF_DOWNLOAD(f.modId, f.id);
        files.push({ path: r, hashes: { sha1: sha1[r], sha512: crypto.createHash('sha512').update(bufs[r]).digest('hex') }, env: { client: 'required', server: 'optional' }, downloads: [url], fileSize: bufs[r].length });
        overrides.splice(overrides.indexOf(r), 1);
      }
    } catch {} // CurseForge unreachable: those files go in as they are
  }
  progress({ stage: 'Packing', percent: 60 });
  const deps = { minecraft: p.mc };
  const lv = await loaderVersionOf(p);
  const key = { fabric: 'fabric-loader', quilt: 'quilt-loader', forge: 'forge', neoforge: 'neoforge' }[p.loader];
  if (key && lv) deps[key] = lv;
  const index = { formatVersion: 1, game: 'minecraft', versionId: (p.source && p.source.version) || '1.0.0', name: p.name, summary: 'Made with Slime Client', files, dependencies: deps };
  const zip = new AdmZip();
  zip.addFile('modrinth.index.json', Buffer.from(JSON.stringify(index, null, 2)));
  if (slime) {
    const icon = typeof p.icon === 'string' && p.icon.length < 400000 ? p.icon : null;
    zip.addFile('slime.json', Buffer.from(JSON.stringify({ format: 1, name: p.name, icon, slimeMod: p.slimeMod !== false, mc: p.mc, loader: p.loader, loaderVersion: lv, exported: Date.now() }, null, 2)));
  }
  overrides.forEach((r, i) => {
    zip.addFile(`overrides/${r}`, fs.readFileSync(path.join(base, r)));
    if (i % 25 === 0) progress({ stage: `Packing · ${i}/${overrides.length}`, percent: 60 + (i / Math.max(1, overrides.length)) * 35 });
  });
  fs.writeFileSync(file + '.part', zip.toBuffer());
  fs.renameSync(file + '.part', file);
  progress({ stage: 'Done', percent: 100 });
  return { file, linked: files.length, included: overrides.length, format: slime ? 'slime' : 'modrinth' };
}

// ---------------------------------------------------------------- browsing
async function json(url) {
  const res = await fetch(url, { headers: HEADERS });
  if (!res.ok) throw new Error(`Request failed (${res.status})`);
  return res.json();
}

/** Modpacks on Modrinth or CurseForge matching a search. */
async function search(source, query = '', offset = 0) {
  if (source === 'curseforge') {
    const q = new URLSearchParams({ gameId: '432', classId: '4471', searchFilter: query, pageSize: '24', index: String(offset), sortField: query ? '1' : '2', sortOrder: 'desc' });
    let data;
    try { data = await json(`${CF_PROXY}/mods/search?${q}`); } catch { throw new Error('CurseForge is unreachable right now – try again, or import the pack file instead.'); }
    return {
      total: Math.min(data.pagination ? data.pagination.totalCount : 0, 10000),
      hits: data.data.map((m) => ({
        id: String(m.id), source, title: m.name, author: (m.authors && m.authors[0] && m.authors[0].name) || '', description: m.summary,
        icon: m.logo && m.logo.thumbnailUrl, downloads: m.downloadCount,
        versions: [...new Set((m.latestFilesIndexes || []).map((f) => f.gameVersion))].slice(0, 3),
      })),
    };
  }
  const q = new URLSearchParams({ query, facets: JSON.stringify([['project_type:modpack']]), index: query ? 'relevance' : 'downloads', offset: String(offset), limit: '24' });
  const data = await json(`${MODRINTH}/search?${q}`);
  return {
    total: data.total_hits,
    hits: data.hits.map((h) => ({
      id: h.project_id, source: 'modrinth', title: h.title, author: h.author, description: h.description, icon: h.icon_url, downloads: h.downloads,
      versions: (h.versions || []).filter((v) => /^\d+\.\d+(\.\d+)?$/.test(v)).slice(-3).reverse(),
    })),
  };
}

/** Installs the newest release of a modpack straight from Modrinth or CurseForge. */
async function install(source, id, progress) {
  progress({ stage: 'Finding the newest version', percent: 0 });
  if (source === 'curseforge') {
    const [mod, files] = await Promise.all([json(`${CF_PROXY}/mods/${id}`), json(`${CF_PROXY}/mods/${id}/files?pageSize=20`)]);
    const list = files.data.filter((f) => f.isAvailable !== false && !f.isServerPack);
    const file = list.find((f) => f.releaseType === 1) || list[0];
    if (!file) throw new Error('That modpack has no files to download.');
    progress({ stage: 'Downloading the modpack', percent: 2 });
    let buf;
    try {
      buf = Buffer.from(await (await fetch(CF_DOWNLOAD(id, file.id), { headers: HEADERS })).arrayBuffer());
      new AdmZip(buf);
    } catch {
      buf = Buffer.from(await (await fetch(file.downloadUrl, { headers: HEADERS })).arrayBuffer());
    }
    return importCurseforge(buf, { name: mod.data.name, icon: mod.data.logo && mod.data.logo.thumbnailUrl, source: { project: String(id) } }, progress);
  }
  const [project, versions] = await Promise.all([json(`${MODRINTH}/project/${id}`), json(`${MODRINTH}/project/${id}/version`)]);
  const v = versions.find((x) => x.version_type === 'release') || versions[0];
  if (!v) throw new Error('That modpack has no versions to download.');
  const file = v.files.find((f) => f.primary) || v.files[0];
  progress({ stage: 'Downloading the modpack', percent: 2 });
  const res = await fetch(file.url, { headers: HEADERS });
  if (!res.ok) throw new Error(`Download failed (${res.status})`);
  return importMrpack(Buffer.from(await res.arrayBuffer()), { name: project.title, icon: project.icon_url, source: { project: id } }, progress);
}

module.exports = { list, get, create, update, remove, dir, profile, importFile, exportPack, exportShare, signature, counts, search, install, LOADERS, setConfirm, cfFingerprint };
