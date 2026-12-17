// 2.28: the mod config editor. Finds a mod's config files in the instance's config folder (by the mod's ids and name),
// reads and writes them – only inside that folder, a backup of the first version is kept (<file>.slime-bak).
const fs = require('fs');
const path = require('path');
const { paths } = require('./store');

const EXT = /\.(json5?|toml|properties|cfg|ya?ml|ini|txt|conf)$/i;
const MAX = 512 * 1024;
const norm = (s) => String(s || '').toLowerCase().replace(/[^a-z0-9]/g, '');
const configDir = (version) => path.join(paths.instance(version), 'config');

function walk(dir, rel = '', depth = 0, out = []) {
  let items = [];
  try { items = fs.readdirSync(path.join(dir, rel), { withFileTypes: true }); } catch { return out; }
  for (const d of items) {
    const r = rel ? `${rel}/${d.name}` : d.name;
    if (d.isDirectory() && depth < 3) walk(dir, r, depth + 1, out);
    else if (d.isFile() && EXT.test(d.name)) out.push(r);
    if (out.length > 3000) break;
  }
  return out;
}

/** A path inside the config folder, or an error. */
function safe(version, rel) {
  const base = configDir(version);
  const full = path.resolve(base, String(rel || ''));
  if (!full.startsWith(base + path.sep) || !EXT.test(full)) throw new Error('That is not a config file.');
  return full;
}

/**
 * The config files of the mod in `file` (a jar in the mods folder): [{ path, size, time }], best matches first.
 * Matches files and folders named like one of the mod's ids or its name (sodium-options.json, config/iris.properties,
 * config/xaero/…).
 */
function forMod(version, file) {
  if (!file || /[\\/]/.test(file)) throw new Error('Unknown mod.');
  const jar = path.join(paths.instance(version), 'mods', file);
  let ids = [], name = '';
  try { const j = require('./moddoctor').readJar(jar); ids = j.ids || []; name = j.name || ''; } catch {}
  if (!ids.length) ids = [file.replace(/\.jar$/i, '').replace(/[-_+][\d.].*$/, '')];
  const keys = [...new Set([...ids, name].map(norm).filter((k) => k.length >= 3 && !['minecraft', 'java', 'fabric', 'forge', 'neoforge', 'mod', 'api', 'lib'].includes(k)))];
  if (!keys.length) return [];
  const all = walk(configDir(version));
  const scored = [];
  for (const rel of all) {
    const parts = rel.split('/');
    const first = norm(parts[0].replace(EXT, '')), whole = norm(rel.replace(EXT, ''));
    let score = 0;
    for (const k of keys) {
      if (first === k) score = Math.max(score, 3);
      else if (first.startsWith(k)) score = Math.max(score, 2);
      else if (k.length >= 5 && whole.includes(k)) score = Math.max(score, 1);
    }
    if (!score) continue;
    let st = null;
    try { st = fs.statSync(path.join(configDir(version), rel)); } catch { continue; }
    if (st.size > MAX) continue;
    scored.push({ path: rel, size: st.size, time: st.mtimeMs, score });
  }
  return scored.sort((a, b) => b.score - a.score || a.path.localeCompare(b.path)).slice(0, 40).map(({ score, ...f }) => f);
}

function read(version, rel) {
  const full = safe(version, rel);
  const st = fs.statSync(full);
  if (st.size > MAX) throw new Error('That file is too big to edit here.');
  return { path: rel, text: fs.readFileSync(full, 'utf8'), time: st.mtimeMs };
}

/** Saves the file; .json must still be valid JSON. Keeps the very first version as <file>.slime-bak. */
function write(version, rel, text) {
  const full = safe(version, rel);
  text = String(text);
  if (Buffer.byteLength(text) > MAX) throw new Error('That is too much text.');
  if (/\.json$/i.test(full)) {
    try { JSON.parse(text); } catch (e) { throw new Error(`That is not valid JSON any more: ${e.message}`); }
  }
  const bak = full + '.slime-bak';
  try { if (fs.existsSync(full) && !fs.existsSync(bak)) fs.copyFileSync(full, bak); } catch {}
  fs.writeFileSync(full + '.slime-tmp', text);
  fs.renameSync(full + '.slime-tmp', full);
  return { path: rel, time: fs.statSync(full).mtimeMs, backup: fs.existsSync(bak) };
}

/** Puts the first version (from before Slime Client changed it) back. */
function restore(version, rel) {
  const full = safe(version, rel);
  const bak = full + '.slime-bak';
  if (!fs.existsSync(bak)) throw new Error('There is no older version of this file.');
  fs.copyFileSync(bak, full);
  return read(version, rel);
}

// ---------------------------------------------------------------- 2.28: RAM recommendation
/**
 * How much memory this version or modpack wants: by its loader, how many mods it has, an active shader and big
 * resource packs – never more than ~60 % of the PC. { mb, mods, loader, reasons: [..], pcGb }
 */
function ramAdvice(key) {
  const os = require('os');
  const inst = paths.instance(key);
  let prof = { loader: 'fabric' };
  try { prof = require('./packs').profile(key) || prof; } catch {}
  const count = (dir, re) => { try { return fs.readdirSync(path.join(inst, dir)).filter((f) => re.test(f)).length; } catch { return 0; } };
  const size = (dir) => { let n = 0; try { for (const f of fs.readdirSync(path.join(inst, dir))) { try { n += fs.statSync(path.join(inst, dir, f)).size; } catch {} } } catch {} return n; };
  const mods = count('mods', /\.jar$/i);
  const heavy = prof.loader === 'forge' || prof.loader === 'neoforge';
  let mb = prof.loader === 'vanilla' ? 2048 : heavy ? 3072 : 2048;
  const reasons = [];
  if (mods) { mb += mods * (heavy ? 45 : 30); reasons.push(`${mods} mods`); }
  if (heavy) reasons.push(prof.loader === 'forge' ? 'Forge' : 'NeoForge');
  let shader = false;
  try { shader = /^shaderPack=(?!$)(?!OFF$)/m.test(fs.readFileSync(path.join(inst, 'config', 'iris.properties'), 'utf8')) && /^enableShaders=true/m.test(fs.readFileSync(path.join(inst, 'config', 'iris.properties'), 'utf8')); } catch {}
  if (shader) { mb += 1024; reasons.push('shaders'); }
  const rp = size('resourcepacks');
  if (rp > 150 * 1024 * 1024) { mb += 1024; reasons.push('big resource packs'); }
  const pcGb = Math.floor(os.totalmem() / 1024 ** 3);
  const cap = Math.max(2048, Math.min(16384, Math.floor(pcGb * 0.6) * 1024));
  mb = Math.min(cap, Math.max(2048, Math.ceil(mb / 512) * 512));
  return { mb, mods, loader: prof.loader, reasons, pcGb, capped: mb === cap && cap < 16384 };
}

module.exports = { forMod, read, write, restore, ramAdvice };
