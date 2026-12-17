// Modpacks from the other launchers on this PC: the Modrinth App, CurseForge and Prism Launcher.
// scan() finds the launchers that are installed and lists their modpacks (name, Minecraft version, loader,
// icon); importInstance() copies one over into a new Slime pack – mods, configs, resource & shader packs,
// settings and worlds – so nothing has to be dragged around by hand. The other launcher's files are only
// read, never changed.
const fs = require('fs');
const fsp = fs.promises;
const os = require('os');
const path = require('path');
const crypto = require('crypto');
const packs = require('./packs');
const sqlite = require('./sqliteread');

const HOME = os.homedir();
const APPDATA = process.env.APPDATA || path.join(HOME, 'AppData', 'Roaming');
const LOADERS = ['vanilla', 'fabric', 'quilt', 'forge', 'neoforge'];

// launcher bookkeeping, caches and logs stay behind (top-level names in the instance folder)
const SKIP = new Set([
  'logs', 'crash-reports', 'screenshots', 'downloads', 'natives', '.cache', '.mixin.out', '.curseclient', '.fabric', '.quilt',
  'minecraftinstance.json', 'manifest.json', 'modlist.html', 'install-journal.json', 'instance.cfg', 'mmc-pack.json',
  'profile.json', 'usercache.json', 'usernamecache.json', 'slime-pack.json', 'slime-mods.json',
]);

// what the last scan found, by id – an import only accepts folders that came from a scan
let found = new Map();

const exists = (p) => { try { return fs.existsSync(p); } catch { return false; } };

function readJson(file) {
  try { return JSON.parse(fs.readFileSync(file, 'utf8').replace(/^﻿/, '')); } catch { return null; }
}

function countMods(dir) {
  try { return fs.readdirSync(path.join(dir, 'mods')).filter((f) => f.endsWith('.jar')).length; } catch { return 0; }
}

/** A small local image as a data: URL (the launcher page can show those), null if missing or too big. */
function iconUrl(file) {
  try {
    if (!file || !exists(file)) return null;
    const buf = fs.readFileSync(file);
    if (buf.length > 1024 * 1024) return null;
    const ext = path.extname(file).slice(1).toLowerCase();
    const type = ext === 'jpg' || ext === 'jpeg' ? 'image/jpeg' : ext === 'webp' ? 'image/webp' : ext === 'gif' ? 'image/gif' : 'image/png';
    return `data:${type};base64,${buf.toString('base64')}`;
  } catch {
    return null;
  }
}

/** Fills in the fields every entry has and why it can't be imported, if it can't. */
function entry(launcher, e) {
  const loader = LOADERS.includes(e.loader) ? e.loader : null;
  const mc = /^[\w.-]+$/.test(String(e.mc || '')) && /^\d/.test(String(e.mc)) ? String(e.mc) : null;
  let problem = null;
  if (!exists(e.dir)) problem = 'Folder not found';
  else if (!mc) problem = 'Unknown Minecraft version';
  else if (!loader) problem = `Loader “${e.loader || '?'}” is not supported`;
  const id = crypto.createHash('sha1').update(`${launcher}|${e.dir}`).digest('hex').slice(0, 16);
  return {
    id, launcher, name: String(e.name || path.basename(e.dir)).trim() || 'Modpack', mc: mc || String(e.mc || '?'),
    loader: loader || String(e.loader || '?'), loaderVersion: e.loaderVersion || null, icon: e.icon || null,
    dir: e.dir, played: Number(e.played) || 0, mods: exists(e.dir) ? countMods(e.dir) : 0, problem,
  };
}

// ---------------------------------------------------------------- Modrinth App
async function modrinth() {
  const base = path.join(APPDATA, 'ModrinthApp');
  const db = path.join(base, 'app.db');
  if (!exists(db)) return null;
  let profiles = path.join(base, 'profiles');
  try {
    const [s] = await sqlite.query(db, 'SELECT custom_dir FROM settings LIMIT 1');
    if (s && s.custom_dir && exists(path.join(s.custom_dir, 'profiles'))) profiles = path.join(s.custom_dir, 'profiles');
  } catch {}
  let rows;
  try {
    // the current app: one row per instance, version and loader in its applied content set
    rows = await sqlite.query(db, `SELECT i.path, i.name, i.icon_path AS icon, i.last_played AS played,
      c.game_version AS mc, c.loader AS loader, c.loader_version AS loaderVersion
      FROM instances i LEFT JOIN instance_content_sets c ON c.id = i.applied_content_set_id`);
  } catch {
    // older versions of the app kept everything in "profiles"
    rows = await sqlite.query(db, `SELECT path, name, icon_path AS icon, last_played AS played,
      game_version AS mc, mod_loader AS loader, mod_loader_version AS loaderVersion FROM profiles`);
  }
  return rows.map((r) => entry('modrinth', {
    name: r.name, mc: r.mc, loader: String(r.loader || '').toLowerCase(), loaderVersion: r.loaderVersion,
    icon: iconUrl(r.icon), dir: path.join(profiles, r.path), played: typeof r.played === 'number' ? r.played * 1000 : Date.parse(r.played) || 0,
  }));
}

// ---------------------------------------------------------------- CurseForge
const CF_TYPES = { 1: 'forge', 4: 'fabric', 5: 'quilt', 6: 'neoforge' };

function curseforgeRoots() {
  const roots = [path.join(HOME, 'curseforge', 'minecraft', 'Instances'), path.join(HOME, 'Documents', 'curseforge', 'minecraft', 'Instances')];
  // a moved modding folder: the CurseForge app remembers it in its settings
  for (const f of [path.join(APPDATA, 'CurseForge', 'storage.json'), path.join(APPDATA, 'Curseforge', 'storage.json')]) {
    const j = readJson(f);
    const dir = j && (j.minecraftSettings && j.minecraftSettings.modsFolder || j['minecraft-settings'] && j['minecraft-settings'].modsFolder);
    if (dir) roots.unshift(path.join(dir, 'Instances'));
  }
  return [...new Set(roots)].filter(exists);
}

function curseforge() {
  const roots = curseforgeRoots();
  if (!roots.length) return null;
  const out = [];
  for (const root of roots) {
    let names = [];
    try { names = fs.readdirSync(root, { withFileTypes: true }).filter((d) => d.isDirectory()).map((d) => d.name); } catch {}
    for (const name of names) {
      const dir = path.join(root, name);
      const j = readJson(path.join(dir, 'minecraftinstance.json'));
      if (!j) continue;
      const b = j.baseModLoader;
      let loader = 'vanilla', loaderVersion = null;
      if (b) {
        const m = /^([a-z]+)-/.exec(String(b.name || ''));
        loader = (m && LOADERS.includes(m[1]) && m[1]) || CF_TYPES[b.type] || String(b.name || '?');
        loaderVersion = b.forgeVersion || null;
      }
      out.push(entry('curseforge', {
        name: j.name || name, mc: (b && b.minecraftVersion) || j.gameVersion, loader, loaderVersion,
        icon: iconUrl(j.profileImagePath) || iconUrl(path.join(dir, 'icon.png')),
        dir, played: Date.parse(j.lastPlayed) || Date.parse(j.installDate) || 0,
      }));
    }
  }
  return out;
}

// ---------------------------------------------------------------- Prism Launcher / PolyMC
const PRISM_UIDS = { 'net.fabricmc.fabric-loader': 'fabric', 'org.quiltmc.quilt-loader': 'quilt', 'net.minecraftforge': 'forge', 'net.neoforged': 'neoforge' };

function prism() {
  const roots = [path.join(APPDATA, 'PrismLauncher'), path.join(APPDATA, 'PolyMC')].filter((r) => exists(path.join(r, 'instances')));
  if (!roots.length) return null;
  const out = [];
  for (const root of roots) {
    const inst = path.join(root, 'instances');
    let names = [];
    try { names = fs.readdirSync(inst, { withFileTypes: true }).filter((d) => d.isDirectory() && !d.name.startsWith('_')).map((d) => d.name); } catch {}
    for (const name of names) {
      const base = path.join(inst, name);
      const pack = readJson(path.join(base, 'mmc-pack.json'));
      if (!pack) continue;
      let cfg = {};
      try {
        for (const line of fs.readFileSync(path.join(base, 'instance.cfg'), 'utf8').split(/\r?\n/)) {
          const i = line.indexOf('=');
          if (i > 0) cfg[line.slice(0, i).trim()] = line.slice(i + 1).trim();
        }
      } catch {}
      const comps = pack.components || [];
      const mcComp = comps.find((c) => c.uid === 'net.minecraft');
      const lc = comps.find((c) => PRISM_UIDS[c.uid]);
      const dir = exists(path.join(base, '.minecraft')) ? path.join(base, '.minecraft') : path.join(base, 'minecraft');
      const icon = cfg.iconKey ? iconUrl(path.join(root, 'icons', `${cfg.iconKey}.png`)) || iconUrl(path.join(base, `${cfg.iconKey}.png`)) : null;
      out.push(entry('prism', {
        name: cfg.name || name, mc: mcComp && mcComp.version, loader: lc ? PRISM_UIDS[lc.uid] : 'vanilla', loaderVersion: lc ? lc.version : null,
        icon, dir, played: Number(cfg.lastLaunchTime) || 0,
      }));
    }
  }
  return out;
}

// ---------------------------------------------------------------- scan & import
const LAUNCHERS = [
  { id: 'modrinth', label: 'Modrinth App', scan: modrinth },
  { id: 'curseforge', label: 'CurseForge', scan: curseforge },
  { id: 'prism', label: 'Prism Launcher', scan: prism },
];

/** The launchers installed on this PC, each with its modpacks (most recently played first). */
async function scan() {
  const next = new Map();
  const result = [];
  for (const l of LAUNCHERS) {
    let list = null, error = null;
    try { list = await l.scan(); } catch (e) { error = e.message; list = []; }
    if (list === null) continue; // not installed
    list.sort((a, b) => b.played - a.played || a.name.localeCompare(b.name));
    for (const e of list) next.set(e.id, e);
    result.push({ id: l.id, label: l.label, error, instances: list.map(({ dir, ...rest }) => rest) });
  }
  found = next;
  return result;
}

/** Every file below dir (top-level SKIP names left out), with sizes. */
async function listFiles(dir) {
  const out = [];
  async function walk(rel) {
    let items;
    try { items = await fsp.readdir(path.join(dir, rel), { withFileTypes: true }); } catch { return; }
    for (const it of items) {
      if (!rel && SKIP.has(it.name)) continue;
      const r = rel ? path.join(rel, it.name) : it.name;
      if (it.isDirectory()) await walk(r);
      else if (it.isFile()) {
        try { out.push({ rel: r, size: (await fsp.stat(path.join(dir, r))).size }); } catch {}
      }
    }
  }
  await walk('');
  return out;
}

/** Copies one scanned modpack into a new Slime pack. */
async function importInstance(id, progress) {
  const e = found.get(id);
  if (!e) throw new Error('That modpack was not found anymore – open the import again.');
  if (e.problem) throw new Error(`${e.name}: ${e.problem}.`);
  const label = (LAUNCHERS.find((l) => l.id === e.launcher) || {}).label || e.launcher;
  progress({ stage: `Reading ${e.name}`, percent: 0 });
  const files = await listFiles(e.dir);
  const pack = packs.create({
    name: e.name, mc: e.mc, loader: e.loader, loaderVersion: e.loaderVersion, icon: e.icon,
    source: { type: e.launcher === 'curseforge' ? 'curseforge' : e.launcher === 'modrinth' ? 'modrinth' : 'custom', from: label },
  });
  const base = packs.dir(pack.id);
  try {
    const total = files.reduce((s, f) => s + f.size, 0) || 1;
    let done = 0, n = 0, last = 0;
    const queue = files.slice();
    await Promise.all(Array.from({ length: 8 }, async () => {
      while (queue.length) {
        const f = queue.shift();
        const dest = path.join(base, f.rel);
        await fsp.mkdir(path.dirname(dest), { recursive: true });
        await fsp.copyFile(path.join(e.dir, f.rel), dest);
        done += f.size;
        n++;
        const now = Date.now();
        if (now - last > 120 || n === files.length) {
          last = now;
          progress({ stage: `Copying from ${label} · ${n}/${files.length} files`, percent: (done / total) * 99 });
        }
      }
    }));
    progress({ stage: 'Done', percent: 100 });
    return { pack: packs.get(pack.id), missing: [] };
  } catch (err) {
    packs.remove(pack.id);
    throw new Error(`Copying ${e.name} failed – ${err.message}`);
  }
}

module.exports = { scan, importInstance };
